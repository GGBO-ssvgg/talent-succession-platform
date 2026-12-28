package com.tp.archive.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.tp.archive.dto.ArchiveS2Dtos;
import com.tp.archive.entity.Department;
import com.tp.archive.entity.Employee;
import com.tp.archive.entity.PerformanceRecord;
import com.tp.archive.entity.Position;
import com.tp.archive.entity.PotentialAssessment;
import com.tp.archive.entity.TalentReview;
import com.tp.archive.entity.TalentReviewItem;
import com.tp.archive.mapper.DepartmentMapper;
import com.tp.archive.mapper.EmployeeMapper;
import com.tp.archive.mapper.PerformanceRecordMapper;
import com.tp.archive.mapper.PositionMapper;
import com.tp.archive.mapper.PotentialAssessmentMapper;
import com.tp.archive.mapper.TalentReviewItemMapper;
import com.tp.archive.mapper.TalentReviewMapper;
import com.tp.common.BizException;
import com.tp.common.PageResult;
import com.tp.common.ScopeHelper;
import com.tp.system.CurrentUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

/** 人才盘点：批次、九宫格计算、校准结论维护（S2）。 */
@Service
public class TalentReviewService {

    /** 九宫格展示顺序：潜力 H/M/L 自上而下，绩效 L/M/H 自左向右。 */
    private static final Map<String, String[]> GRID = new LinkedHashMap<>();

    static {
        GRID.put("H-L", new String[]{"潜力待释放", "查找绩效阻碍，调整岗位"});
        GRID.put("H-M", new String[]{"潜力新星", "加速培养，轮岗历练"});
        GRID.put("H-H", new String[]{"超级明星", "加速晋升与关键岗位历练"});
        GRID.put("M-L", new String[]{"待提升", "制定个人改进计划"});
        GRID.put("M-M", new String[]{"中坚力量", "稳步发展，专项能力提升"});
        GRID.put("M-H", new String[]{"核心骨干", "扩大职责并纳入继任池"});
        GRID.put("L-L", new String[]{"需优化", "重点辅导或岗位调整"});
        GRID.put("L-M", new String[]{"绩效改进", "绩效面谈 + 3 个月改进期"});
        GRID.put("L-H", new String[]{"待观察", "绩效突出但潜力待验证，安排挑战任务"});
    }

    private final TalentReviewMapper reviewMapper;
    private final TalentReviewItemMapper itemMapper;
    private final EmployeeMapper employeeMapper;
    private final PositionMapper positionMapper;
    private final DepartmentMapper departmentMapper;
    private final PerformanceRecordMapper recordMapper;
    private final PotentialAssessmentMapper potentialMapper;

    public TalentReviewService(TalentReviewMapper reviewMapper,
                               TalentReviewItemMapper itemMapper,
                               EmployeeMapper employeeMapper,
                               PositionMapper positionMapper,
                               DepartmentMapper departmentMapper,
                               PerformanceRecordMapper recordMapper,
                               PotentialAssessmentMapper potentialMapper) {
        this.reviewMapper = reviewMapper;
        this.itemMapper = itemMapper;
        this.employeeMapper = employeeMapper;
        this.positionMapper = positionMapper;
        this.departmentMapper = departmentMapper;
        this.recordMapper = recordMapper;
        this.potentialMapper = potentialMapper;
    }

    public PageResult<ArchiveS2Dtos.ReviewVO> page(ArchiveS2Dtos.ReviewQuery q) {
        var wrapper = Wrappers.<TalentReview>lambdaQuery()
                .like(StringUtils.hasText(q.getKeyword()), TalentReview::getReviewName, q.getKeyword())
                .eq(StringUtils.hasText(q.getPeriod()), TalentReview::getPeriod, q.getPeriod())
                .eq(q.getStatus() != null, TalentReview::getStatus, q.getStatus())
                .orderByDesc(TalentReview::getPeriod)
                .orderByDesc(TalentReview::getId);
        Page<TalentReview> page = reviewMapper.selectPage(
                new Page<>(Math.max(q.getPageNo(), 1), Math.min(Math.max(q.getPageSize(), 1), 100)), wrapper);
        return PageResult.of(page, page.getRecords().stream().map(this::toVO).toList());
    }

    @Transactional
    public Long create(ArchiveS2Dtos.ReviewSaveRequest req) {
        TalentReview review = new TalentReview();
        review.setReviewNo("PD" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + ThreadLocalRandom.current().nextInt(10, 99));
        review.setReviewName(req.reviewName().trim());
        review.setPeriod(req.period().trim());
        review.setScopeDesc(req.scopeDesc());
        review.setStartDate(req.startDate());
        review.setEndDate(req.endDate());
        review.setStatus(0);
        review.setItemCount(0);
        review.setRemark(req.remark());
        reviewMapper.insert(review);
        return review.getId();
    }

    /** 按最新绩效与潜力重算九宫格，已有结论保留手工备注。 */
    @Transactional
    public int calculate(Long reviewId, CurrentUser user) {
        TalentReview review = requireReview(reviewId);
        if (review.getStatus() != null && review.getStatus() == 3) {
            throw new BizException(400, "盘点批次已归档，不能重算");
        }
        List<Employee> employees = employeeMapper.selectList(Wrappers.<Employee>lambdaQuery()
                .ne(Employee::getStatus, 3));
        Map<Long, Position> positions = positionMapper.selectList(null).stream()
                .collect(Collectors.toMap(Position::getId, p -> p, (a, b) -> a));
        Map<Long, PerformanceRecord> latestPerf = latestPerformance();
        Map<Long, PotentialAssessment> latestPotential = latestPotential();
        Map<Long, TalentReviewItem> existing = itemMapper.selectList(Wrappers.<TalentReviewItem>lambdaQuery()
                        .eq(TalentReviewItem::getReviewId, reviewId))
                .stream().collect(Collectors.toMap(TalentReviewItem::getEmployeeId, i -> i, (a, b) -> a));

        int changed = 0;
        for (Employee employee : employees) {
            PerformanceRecord perf = latestPerf.get(employee.getId());
            PotentialAssessment potential = latestPotential.get(employee.getId());
            if (perf == null && potential == null) {
                continue;
            }
            BigDecimal perfScore = perf == null ? BigDecimal.ZERO : nullSafe(perf.getScore());
            BigDecimal potScore = potential == null ? BigDecimal.ZERO : nullSafe(potential.getTotalScore());
            String perfLevel = level(perfScore, true);
            String potLevel = level(potScore, false);
            String cell = potLevel + "-" + perfLevel;
            String[] config = GRID.getOrDefault(cell, new String[]{"未分类", "补充评估"});

            TalentReviewItem item = existing.get(employee.getId());
            if (item == null) {
                item = new TalentReviewItem();
                item.setReviewId(reviewId);
                item.setEmployeeId(employee.getId());
                item.setEmployeeNo(employee.getEmployeeNo());
                item.setEmployeeName(employee.getName());
                item.setDeptId(employee.getDeptId());
                Position pos = positions.get(employee.getPositionId());
                item.setPositionName(pos == null ? "" : pos.getPositionName());
                item.setPerformanceScore(perfScore);
                item.setPotentialScore(potScore);
                item.setPerformanceLevel(perfLevel);
                item.setPotentialLevel(potLevel);
                item.setGridCell(cell);
                item.setActionSuggestion(config[0] + "：" + config[1]);
                item.setIsKeyTalent(isKeyTalent(perfScore, potScore) ? 1 : 0);
                item.setRemark("系统按最新绩效与潜力计算");
                itemMapper.insert(item);
            } else {
                item.setEmployeeNo(employee.getEmployeeNo());
                item.setEmployeeName(employee.getName());
                item.setDeptId(employee.getDeptId());
                Position pos = positions.get(employee.getPositionId());
                item.setPositionName(pos == null ? "" : pos.getPositionName());
                item.setPerformanceScore(perfScore);
                item.setPotentialScore(potScore);
                item.setPerformanceLevel(perfLevel);
                item.setPotentialLevel(potLevel);
                item.setGridCell(cell);
                if (!StringUtils.hasText(item.getActionSuggestion())) {
                    item.setActionSuggestion(config[0] + "：" + config[1]);
                }
                item.setIsKeyTalent(isKeyTalent(perfScore, potScore) ? 1 : 0);
                itemMapper.updateById(item);
            }
            changed++;
        }
        review.setItemCount(changed);
        if (review.getStatus() == null || review.getStatus() == 0) {
            review.setStatus(1);
        }
        reviewMapper.updateById(review);
        return changed;
    }

    public PageResult<ArchiveS2Dtos.ReviewItemVO> items(Long reviewId,
                                                        ArchiveS2Dtos.ReviewItemQuery q,
                                                        CurrentUser user) {
        requireReview(reviewId);
        var wrapper = Wrappers.<TalentReviewItem>lambdaQuery()
                .eq(TalentReviewItem::getReviewId, reviewId)
                .eq(StringUtils.hasText(q.getGridCell()), TalentReviewItem::getGridCell, q.getGridCell())
                .eq(q.getDeptId() != null, TalentReviewItem::getDeptId, q.getDeptId())
                .eq(q.getIsKeyTalent() != null, TalentReviewItem::getIsKeyTalent, q.getIsKeyTalent())
                .and(StringUtils.hasText(q.getKeyword()), w -> w
                        .like(TalentReviewItem::getEmployeeName, q.getKeyword())
                        .or().like(TalentReviewItem::getEmployeeNo, q.getKeyword()))
                .orderByDesc(TalentReviewItem::getIsKeyTalent)
                .orderByDesc(TalentReviewItem::getPerformanceScore)
                .orderByAsc(TalentReviewItem::getId);
        ScopeHelper.apply(wrapper, TalentReviewItem::getDeptId,
                TalentReviewItem::getEmployeeId, user);
        Page<TalentReviewItem> page = itemMapper.selectPage(
                new Page<>(Math.max(q.getPageNo(), 1), Math.min(Math.max(q.getPageSize(), 1), 100)), wrapper);
        Map<Long, String> deptNames = departmentMapper.selectList(null).stream()
                .collect(Collectors.toMap(Department::getId, Department::getDeptName, (a, b) -> a));
        return PageResult.of(page, page.getRecords().stream().map(i -> toItemVO(i, deptNames)).toList());
    }

    public ArchiveS2Dtos.ReviewDetailVO detail(Long reviewId, CurrentUser user) {
        TalentReview review = requireReview(reviewId);
        var wrapper = Wrappers.<TalentReviewItem>lambdaQuery()
                .eq(TalentReviewItem::getReviewId, reviewId);
        ScopeHelper.apply(wrapper, TalentReviewItem::getDeptId,
                TalentReviewItem::getEmployeeId, user);
        List<TalentReviewItem> items = itemMapper.selectList(wrapper);
        Map<String, Long> counts = items.stream()
                .collect(Collectors.groupingBy(TalentReviewItem::getGridCell, Collectors.counting()));
        List<ArchiveS2Dtos.GridCellVO> cells = new ArrayList<>();
        for (Map.Entry<String, String[]> entry : GRID.entrySet()) {
            cells.add(new ArchiveS2Dtos.GridCellVO(entry.getKey(), entry.getValue()[0],
                    counts.getOrDefault(entry.getKey(), 0L), entry.getValue()[1]));
        }
        long keyCount = items.stream()
                .filter(i -> i.getIsKeyTalent() != null && i.getIsKeyTalent() == 1)
                .count();
        return new ArchiveS2Dtos.ReviewDetailVO(toVO(review), cells, items.size(), keyCount);
    }

    @Transactional
    public void updateItem(Long reviewId, Long itemId,
                           ArchiveS2Dtos.ReviewItemUpdateRequest req, CurrentUser user) {
        TalentReviewItem item = itemMapper.selectById(itemId);
        if (item == null || !item.getReviewId().equals(reviewId)) {
            throw new BizException(404, "盘点明细不存在");
        }
        if (user.dataScope() != null && user.dataScope() != 1) {
            if (user.dataScope() == 2 && !user.deptId().equals(item.getDeptId())) {
                throw new BizException(403, "无权维护其他部门盘点明细");
            }
            if (user.dataScope() == 3 && (user.employeeId() == null
                    || !user.employeeId().equals(item.getEmployeeId()))) {
                throw new BizException(403, "无权维护他人盘点明细");
            }
        }
        if (req.actionSuggestion() != null) {
            item.setActionSuggestion(req.actionSuggestion());
        }
        if (req.isKeyTalent() != null) {
            item.setIsKeyTalent(req.isKeyTalent());
        }
        if (req.remark() != null) {
            item.setRemark(req.remark());
        }
        itemMapper.updateById(item);
    }

    @Transactional
    public void close(Long reviewId) {
        TalentReview review = requireReview(reviewId);
        if (review.getStatus() != null && review.getStatus() == 3) {
            throw new BizException(400, "盘点批次已归档");
        }
        review.setStatus(3);
        reviewMapper.updateById(review);
    }

    private Map<Long, PerformanceRecord> latestPerformance() {
        List<PerformanceRecord> records = recordMapper.selectList(Wrappers.<PerformanceRecord>lambdaQuery()
                .orderByDesc(PerformanceRecord::getPerfYear)
                .orderByDesc(PerformanceRecord::getId));
        Map<Long, PerformanceRecord> result = new LinkedHashMap<>();
        for (PerformanceRecord record : records) {
            result.putIfAbsent(record.getEmployeeId(), record);
        }
        return result;
    }

    private Map<Long, PotentialAssessment> latestPotential() {
        List<PotentialAssessment> rows = potentialMapper.selectList(Wrappers.<PotentialAssessment>lambdaQuery()
                .orderByDesc(PotentialAssessment::getAssessYear)
                .orderByDesc(PotentialAssessment::getId));
        Map<Long, PotentialAssessment> result = new LinkedHashMap<>();
        for (PotentialAssessment row : rows) {
            result.putIfAbsent(row.getEmployeeId(), row);
        }
        return result;
    }

    private String level(BigDecimal score, boolean performance) {
        BigDecimal high = BigDecimal.valueOf(80);
        BigDecimal mid = performance ? BigDecimal.valueOf(60) : BigDecimal.valueOf(65);
        if (score.compareTo(high) >= 0) {
            return "H";
        }
        return score.compareTo(mid) >= 0 ? "M" : "L";
    }

    private boolean isKeyTalent(BigDecimal perf, BigDecimal potential) {
        return (perf.compareTo(BigDecimal.valueOf(80)) >= 0 && potential.compareTo(BigDecimal.valueOf(65)) >= 0)
                || (perf.compareTo(BigDecimal.valueOf(60)) >= 0 && potential.compareTo(BigDecimal.valueOf(80)) >= 0);
    }

    private BigDecimal nullSafe(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private TalentReview requireReview(Long id) {
        TalentReview review = reviewMapper.selectById(id);
        if (review == null) {
            throw new BizException(404, "盘点批次不存在");
        }
        return review;
    }

    private ArchiveS2Dtos.ReviewVO toVO(TalentReview r) {
        return new ArchiveS2Dtos.ReviewVO(r.getId(), r.getReviewNo(), r.getReviewName(), r.getPeriod(),
                r.getScopeDesc(), r.getStartDate(), r.getEndDate(), r.getStatus(), r.getItemCount(),
                r.getRemark(), r.getCreateTime());
    }

    private ArchiveS2Dtos.ReviewItemVO toItemVO(TalentReviewItem i, Map<Long, String> deptNames) {
        String[] config = GRID.getOrDefault(i.getGridCell(), new String[]{"未分类", ""});
        return new ArchiveS2Dtos.ReviewItemVO(
                i.getId(), i.getReviewId(), i.getEmployeeId(), i.getEmployeeNo(), i.getEmployeeName(),
                i.getDeptId(), deptNames.getOrDefault(i.getDeptId(), ""), i.getPositionName(),
                i.getPerformanceScore(), i.getPotentialScore(), i.getPerformanceLevel(),
                i.getPotentialLevel(), i.getGridCell(), config[0], i.getActionSuggestion(),
                i.getIsKeyTalent(), i.getRemark());
    }
}

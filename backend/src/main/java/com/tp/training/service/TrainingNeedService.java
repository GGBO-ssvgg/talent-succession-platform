package com.tp.training.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.tp.archive.entity.Department;
import com.tp.archive.entity.Employee;
import com.tp.archive.entity.Position;
import com.tp.archive.mapper.DepartmentMapper;
import com.tp.archive.mapper.EmployeeMapper;
import com.tp.archive.mapper.PositionMapper;
import com.tp.common.BizException;
import com.tp.common.PageResult;
import com.tp.common.ScopeHelper;
import com.tp.system.CurrentUser;
import com.tp.training.dto.TrainingNeedDtos;
import com.tp.training.entity.TrainingNeed;
import com.tp.training.mapper.TrainingNeedMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

/** 培训需求：三层需求来源 → 优先级排序 → 审批 → 转项目。 */
@Service
public class TrainingNeedService {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final TrainingNeedMapper needMapper;
    private final DepartmentMapper departmentMapper;
    private final EmployeeMapper employeeMapper;
    private final PositionMapper positionMapper;

    public TrainingNeedService(TrainingNeedMapper needMapper,
                               DepartmentMapper departmentMapper,
                               EmployeeMapper employeeMapper,
                               PositionMapper positionMapper) {
        this.needMapper = needMapper;
        this.departmentMapper = departmentMapper;
        this.employeeMapper = employeeMapper;
        this.positionMapper = positionMapper;
    }

    public PageResult<TrainingNeedDtos.NeedVO> page(long pageNo, long pageSize, String keyword,
                                                    Integer status, Long deptId, String needType,
                                                    CurrentUser user) {
        var wrapper = Wrappers.<TrainingNeed>lambdaQuery()
                .like(StringUtils.hasText(keyword), TrainingNeed::getNeedTitle, keyword)
                .eq(status != null, TrainingNeed::getStatus, status)
                .eq(deptId != null, TrainingNeed::getDeptId, deptId)
                .eq(StringUtils.hasText(needType), TrainingNeed::getNeedType, needType)
                .orderByDesc(TrainingNeed::getPriorityScore)
                .orderByDesc(TrainingNeed::getId);
        ScopeHelper.apply(wrapper, TrainingNeed::getDeptId, TrainingNeed::getEmployeeId, user);
        Page<TrainingNeed> page = needMapper.selectPage(
                new Page<>(Math.max(pageNo, 1), Math.min(Math.max(pageSize, 1), 100)), wrapper);
        return PageResult.of(page, toVOs(page.getRecords()));
    }

    public TrainingNeedDtos.NeedSummary summary(CurrentUser user) {
        var wrapper = Wrappers.<TrainingNeed>lambdaQuery();
        ScopeHelper.apply(wrapper, TrainingNeed::getDeptId, TrainingNeed::getEmployeeId, user);
        List<TrainingNeed> rows = needMapper.selectList(wrapper);
        long pending = rows.stream().filter(n -> n.getStatus() != null && n.getStatus() == 0).count();
        long approved = rows.stream().filter(n -> n.getStatus() != null && n.getStatus() == 1).count();
        long toProgram = rows.stream().filter(n -> n.getStatus() != null && n.getStatus() == 2).count();
        long rejected = rows.stream().filter(n -> n.getStatus() != null && n.getStatus() == 3).count();
        BigDecimal avg = BigDecimal.ZERO;
        if (!rows.isEmpty()) {
            avg = rows.stream().map(n -> n.getPriorityScore() == null ? BigDecimal.ZERO : n.getPriorityScore())
                    .reduce(BigDecimal.ZERO, BigDecimal::add)
                    .divide(BigDecimal.valueOf(rows.size()), 2, RoundingMode.HALF_UP);
        }
        return new TrainingNeedDtos.NeedSummary(rows.size(), pending, approved, toProgram, rejected, avg);
    }

    @Transactional
    public Long save(Long id, TrainingNeedDtos.NeedSaveRequest req, CurrentUser user) {
        TrainingNeed need = id == null ? new TrainingNeed() : requireVisible(id, user);
        if (need.getStatus() != null && need.getStatus() != 0) {
            throw new BizException(400, "已评审的需求不能再编辑");
        }
        Department dept = departmentMapper.selectById(req.deptId());
        if (dept == null) {
            throw new BizException(404, "部门不存在");
        }
        if (req.employeeId() != null) {
            Employee employee = employeeMapper.selectById(req.employeeId());
            if (employee == null) {
                throw new BizException(404, "员工不存在");
            }
        }
        if (id == null) {
            need.setNeedNo("XQ" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                    + String.format("%02d", ThreadLocalRandom.current().nextInt(100)));
            need.setProposerId(user.id());
            need.setStatus(0);
        }
        need.setNeedTitle(req.needTitle());
        need.setNeedType(StringUtils.hasText(req.needType()) ? req.needType() : "INDIVIDUAL");
        need.setDeptId(req.deptId());
        need.setPositionId(req.positionId());
        need.setEmployeeId(req.employeeId());
        need.setSource(StringUtils.hasText(req.source()) ? req.source() : "PERF");
        need.setBusinessImpact(clamp(req.businessImpact(), 3));
        need.setCoverageNum(req.coverageNum() == null || req.coverageNum() < 0 ? 0 : req.coverageNum());
        need.setUrgency(clamp(req.urgency(), 3));
        need.setCostControl(clamp(req.costControl(), 3));
        BigDecimal score = priorityScore(need);
        need.setPriorityScore(score);
        need.setPriorityLevel(score.compareTo(BigDecimal.valueOf(80)) >= 0 ? "P1"
                : score.compareTo(BigDecimal.valueOf(60)) >= 0 ? "P2" : "P3");
        need.setDescription(req.description());
        if (id == null) {
            needMapper.insert(need);
        } else {
            needMapper.updateById(need);
        }
        return need.getId();
    }

    @Transactional
    public void approve(Long id, CurrentUser user) {
        TrainingNeed need = requireVisible(id, user);
        if (need.getStatus() != null && need.getStatus() != 0) {
            throw new BizException(400, "仅待评审需求可批准");
        }
        need.setStatus(1);
        needMapper.updateById(need);
    }

    @Transactional
    public void reject(Long id, CurrentUser user) {
        TrainingNeed need = requireVisible(id, user);
        if (need.getStatus() != null && need.getStatus() != 0) {
            throw new BizException(400, "仅待评审需求可驳回");
        }
        need.setStatus(3);
        needMapper.updateById(need);
    }

    @Transactional
    public void toProgram(Long id, CurrentUser user) {
        TrainingNeed need = requireVisible(id, user);
        if (need.getStatus() == null || need.getStatus() != 1) {
            throw new BizException(400, "仅已批准需求可转培训项目");
        }
        need.setStatus(2);
        needMapper.updateById(need);
    }

    private BigDecimal priorityScore(TrainingNeed need) {
        BigDecimal impact = BigDecimal.valueOf(need.getBusinessImpact())
                .divide(BigDecimal.valueOf(5), 4, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(40));
        BigDecimal coverage = BigDecimal.valueOf(Math.min(need.getCoverageNum(), 50))
                .divide(BigDecimal.valueOf(50), 4, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(30));
        BigDecimal urgency = BigDecimal.valueOf(need.getUrgency())
                .divide(BigDecimal.valueOf(5), 4, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(20));
        BigDecimal cost = BigDecimal.valueOf(need.getCostControl())
                .divide(BigDecimal.valueOf(5), 4, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(10));
        BigDecimal score = impact.add(coverage).add(urgency).add(cost);
        if (score.compareTo(HUNDRED) > 0) {
            score = HUNDRED;
        }
        return score.setScale(2, RoundingMode.HALF_UP);
    }

    private int clamp(Integer value, int fallback) {
        int v = value == null ? fallback : value;
        return Math.max(1, Math.min(v, 5));
    }

    private TrainingNeed requireVisible(Long id, CurrentUser user) {
        TrainingNeed need = needMapper.selectById(id);
        if (need == null) {
            throw new BizException(404, "培训需求不存在");
        }
        if (user.dataScope() != null && user.dataScope() != 1) {
            if (user.dataScope() == 2 && !user.deptId().equals(need.getDeptId())) {
                throw new BizException(403, "无权操作其他部门需求");
            }
            if (user.dataScope() == 3 && (need.getEmployeeId() == null
                    || !need.getEmployeeId().equals(user.employeeId()))) {
                throw new BizException(403, "无权操作他人需求");
            }
        }
        return need;
    }

    private List<TrainingNeedDtos.NeedVO> toVOs(List<TrainingNeed> rows) {
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<Long, String> deptNames = departmentMapper.selectList(null).stream()
                .collect(Collectors.toMap(Department::getId, Department::getDeptName, (a, b) -> a));
        Map<Long, Employee> employees = employeeMapper.selectBatchIds(
                        rows.stream().map(TrainingNeed::getEmployeeId).filter(java.util.Objects::nonNull)
                                .distinct().toList())
                .stream().collect(Collectors.toMap(Employee::getId, e -> e, (a, b) -> a));
        Map<Long, Position> positions = positionMapper.selectBatchIds(
                        rows.stream().map(TrainingNeed::getPositionId).filter(java.util.Objects::nonNull)
                                .distinct().toList())
                .stream().collect(Collectors.toMap(Position::getId, p -> p, (a, b) -> a));
        return rows.stream().map(n -> {
            Employee e = n.getEmployeeId() == null ? null : employees.get(n.getEmployeeId());
            Position p = n.getPositionId() == null ? null : positions.get(n.getPositionId());
            return new TrainingNeedDtos.NeedVO(
                    n.getId(), n.getNeedNo(), n.getNeedTitle(), n.getNeedType(), n.getDeptId(),
                    deptNames.getOrDefault(n.getDeptId(), ""), n.getPositionId(),
                    p == null ? "" : p.getPositionName(), n.getEmployeeId(), e == null ? "" : e.getName(),
                    n.getSource(), n.getBusinessImpact(), n.getCoverageNum(), n.getUrgency(),
                    n.getCostControl(), n.getPriorityScore(), n.getPriorityLevel(), n.getStatus(),
                    n.getProposerId(), "", n.getDescription(), n.getCreateTime());
        }).toList();
    }
}

package com.tp.succession.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.tp.archive.entity.Department;
import com.tp.archive.entity.Employee;
import com.tp.archive.entity.EmployeeSkill;
import com.tp.archive.entity.PerformanceRecord;
import com.tp.archive.entity.Position;
import com.tp.archive.entity.PotentialAssessment;
import com.tp.archive.mapper.DepartmentMapper;
import com.tp.archive.mapper.EmployeeMapper;
import com.tp.archive.mapper.EmployeeSkillMapper;
import com.tp.archive.mapper.PerformanceRecordMapper;
import com.tp.archive.mapper.PositionMapper;
import com.tp.archive.mapper.PotentialAssessmentMapper;
import com.tp.common.ExcelExport;
import com.tp.succession.dto.PoolCalcExcelRow;
import com.tp.succession.dto.PoolChurnDtos.PoolCalcResult;
import com.tp.succession.dto.PoolChurnDtos.PoolCalcVO;
import com.tp.succession.dto.PoolChurnDtos.PoolConfigSaveRequest;
import com.tp.succession.dto.PoolChurnDtos.PoolConfigVO;
import com.tp.succession.dto.PoolChurnDtos.PoolMemberVO;
import com.tp.succession.entity.KeyPosition;
import com.tp.succession.entity.SuccessionCandidate;
import com.tp.succession.entity.TalentPoolCalc;
import com.tp.succession.entity.TalentPoolConfig;
import com.tp.succession.mapper.KeyPositionMapper;
import com.tp.succession.mapper.SuccessionCandidateMapper;
import com.tp.succession.mapper.TalentPoolCalcMapper;
import com.tp.succession.mapper.TalentPoolConfigMapper;
import com.tp.system.CurrentUser;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 人才池容量测算。
 *
 * 需求人数 = ceil(现有人数 × (1 + 业务增长率%) + 现有人数 × 年流动率% × 储备比)
 * 缺口 = 需求人数 - 现有人数（负数表示冗余）
 *
 * 层级按岗位编码前缀聚合（M 管理序列 / P 专业序列），不细到每级，便于业务理解。
 */
@Service
public class TalentPoolService {

    private final TalentPoolConfigMapper configMapper;
    private final TalentPoolCalcMapper calcMapper;
    private final EmployeeMapper employeeMapper;
    private final PositionMapper positionMapper;
    private final DepartmentMapper departmentMapper;
    private final EmployeeSkillMapper employeeSkillMapper;
    private final PerformanceRecordMapper performanceRecordMapper;
    private final PotentialAssessmentMapper potentialMapper;
    private final SuccessionCandidateMapper candidateMapper;
    private final KeyPositionMapper keyPositionMapper;

    /** 分层人才池入池门槛：司龄 ≥ 1 年、绩效 A/B/S 或 ≥ 80 分、潜力 ≥ 70。 */
    private static final BigDecimal POOL_MIN_WORK_YEARS = BigDecimal.valueOf(1);
    private static final BigDecimal POOL_MIN_PERF_SCORE = BigDecimal.valueOf(80);
    private static final BigDecimal POOL_MIN_POTENTIAL = BigDecimal.valueOf(70);
    private static final Set<String> POOL_GOOD_RATINGS = Set.of("S", "A", "B");

    public TalentPoolService(TalentPoolConfigMapper configMapper,
                             TalentPoolCalcMapper calcMapper,
                             EmployeeMapper employeeMapper,
                             PositionMapper positionMapper,
                             DepartmentMapper departmentMapper,
                             EmployeeSkillMapper employeeSkillMapper,
                             PerformanceRecordMapper performanceRecordMapper,
                             PotentialAssessmentMapper potentialMapper,
                             SuccessionCandidateMapper candidateMapper,
                             KeyPositionMapper keyPositionMapper) {
        this.configMapper = configMapper;
        this.calcMapper = calcMapper;
        this.employeeMapper = employeeMapper;
        this.positionMapper = positionMapper;
        this.departmentMapper = departmentMapper;
        this.employeeSkillMapper = employeeSkillMapper;
        this.performanceRecordMapper = performanceRecordMapper;
        this.potentialMapper = potentialMapper;
        this.candidateMapper = candidateMapper;
        this.keyPositionMapper = keyPositionMapper;
    }

    public List<PoolConfigVO> configs(CurrentUser user) {
        var wrapper = Wrappers.<TalentPoolConfig>lambdaQuery().orderByAsc(TalentPoolConfig::getDeptId);
        if (user.dataScope() != null && user.dataScope() != 1) {
            wrapper.eq(TalentPoolConfig::getDeptId, user.deptId());
        }
        List<TalentPoolConfig> configs = configMapper.selectList(wrapper);
        Map<Long, String> deptNames = departmentNames();
        Map<String, Integer> current = currentCounts();

        return configs.stream().map(c -> {
            int currentNum = current.getOrDefault(c.getDeptId() + "|" + c.getPositionLevel(), 0);
            int demand = demandOf(c, currentNum);
            return new PoolConfigVO(c.getId(), c.getDeptId(), deptNames.getOrDefault(c.getDeptId(), ""),
                    c.getPositionLevel(), c.getTurnoverRate(), c.getGrowthRate(), c.getReserveRatio(),
                    c.getMinCapacity(), currentNum, demand, demand - currentNum);
        }).toList();
    }

    @Transactional
    public Long saveConfig(PoolConfigSaveRequest req, CurrentUser user) {
        if (user.dataScope() != null && user.dataScope() != 1
                && !Objects.equals(req.deptId(), user.deptId())) {
            throw new com.tp.common.BizException(1403, "只能配置本部门的人才池参数");
        }
        TalentPoolConfig exists = configMapper.selectOne(Wrappers.<TalentPoolConfig>lambdaQuery()
                .eq(TalentPoolConfig::getDeptId, req.deptId())
                .eq(TalentPoolConfig::getPositionLevel, req.positionLevel()));
        TalentPoolConfig config = exists == null ? new TalentPoolConfig() : exists;
        config.setDeptId(req.deptId());
        config.setPositionLevel(req.positionLevel());
        config.setTurnoverRate(req.turnoverRate());
        config.setGrowthRate(req.growthRate());
        config.setReserveRatio(req.reserveRatio());
        config.setMinCapacity(req.minCapacity() == null ? 1 : req.minCapacity());
        if (exists == null) {
            configMapper.insert(config);
        } else {
            configMapper.updateById(config);
        }
        return config.getId();
    }

    @Transactional
    public PoolCalcResult calc(CurrentUser user) {
        List<PoolConfigVO> configs = configs(user);
        LocalDate today = LocalDate.now();
        int totalGap = 0;
        for (PoolConfigVO config : configs) {
            calcMapper.delete(Wrappers.<TalentPoolCalc>lambdaQuery()
                    .eq(TalentPoolCalc::getConfigId, config.id())
                    .eq(TalentPoolCalc::getCalcDate, today));
            TalentPoolCalc calc = new TalentPoolCalc();
            calc.setConfigId(config.id());
            calc.setDeptId(config.deptId());
            calc.setPositionLevel(config.positionLevel());
            calc.setCurrentNum(config.currentNum());
            calc.setDemandNum(config.demandNum());
            calc.setGapNum(config.gapNum());
            calc.setCalcDate(today);
            calcMapper.insert(calc);
            totalGap += Math.max(0, config.gapNum());
        }
        return new PoolCalcResult(configs.size(), totalGap,
                "已测算 " + configs.size() + " 组配置，合计缺口 " + totalGap + " 人");
    }

    public List<PoolCalcVO> results(CurrentUser user) {
        var wrapper = Wrappers.<TalentPoolCalc>lambdaQuery().orderByDesc(TalentPoolCalc::getCalcDate);
        if (user.dataScope() != null && user.dataScope() != 1) {
            wrapper.eq(TalentPoolCalc::getDeptId, user.deptId());
        }
        List<TalentPoolCalc> list = calcMapper.selectList(wrapper);
        Map<Long, String> deptNames = departmentNames();

        Map<String, TalentPoolCalc> latest = new HashMap<>();
        for (TalentPoolCalc calc : list) {
            latest.putIfAbsent(calc.getConfigId() + "@" + calc.getCalcDate(), calc);
        }
        return latest.values().stream()
                .sorted((a, b) -> Long.compare(
                        Objects.requireNonNullElse(a.getDeptId(), 0L),
                        Objects.requireNonNullElse(b.getDeptId(), 0L)))
                .map(c -> new PoolCalcVO(c.getDeptId(), deptNames.getOrDefault(c.getDeptId(), ""),
                        c.getPositionLevel(), c.getCurrentNum(), c.getDemandNum(), c.getGapNum(), c.getCalcDate()))
                .toList();
    }

    /**
     * 人才池缺口清单导出。
     * 直接按当前配置实时测算，而不是导出 talent_pool_calc 快照——
     * 快照在重新导库后是空的（需页面点一次「测算」），导出就没有内容了。
     */
    public void exportResults(CurrentUser user, HttpServletResponse response) {
        List<PoolCalcExcelRow> rows = configs(user).stream().map(c -> {
            PoolCalcExcelRow row = new PoolCalcExcelRow();
            row.setDeptName(c.deptName());
            row.setPositionLevel("M".equals(c.positionLevel()) ? "管理序列 M" : "专业序列 P");
            row.setCurrentNum(c.currentNum());
            row.setDemandNum(c.demandNum());
            row.setGapNum(c.gapNum());
            row.setGapDesc(c.gapNum() > 0 ? "缺 " + c.gapNum() + " 人"
                    : c.gapNum() < 0 ? "冗余 " + (-c.gapNum()) + " 人" : "持平");
            row.setCalcDate(LocalDate.now());
            return row;
        }).toList();
        ExcelExport.write(response, rows, PoolCalcExcelRow.class, "人才池缺口清单");
    }

    /**
     * 分层人才池成员名单。
     *
     * 入池门槛（演示口径，写死在服务里，便于答辩解释）：在职 + 司龄 ≥ 1 年
     * + 最近一次绩效评级 A/B/S 或分数 ≥ 80 + 最近一次潜力总分 ≥ 70。
     * 层级由当前岗位层级映射：M3/M4 高层后备，M2/P5/P6 中层骨干，P3/P4 基层储备。
     */
    public List<PoolMemberVO> members(CurrentUser user) {
        List<Employee> employees = employeeMapper.selectList(Wrappers.<Employee>lambdaQuery()
                .eq(Employee::getStatus, 1)
                .orderByAsc(Employee::getDeptId)
                .orderByAsc(Employee::getId));
        if (user.dataScope() != null && user.dataScope() != 1) {
            employees = employees.stream()
                    .filter(e -> Objects.equals(e.getDeptId(), user.deptId()))
                    .toList();
        }
        if (employees.isEmpty()) {
            return List.of();
        }
        List<Long> employeeIds = employees.stream().map(Employee::getId).toList();
        Map<Long, Position> positions = positionMapper.selectList(null).stream()
                .collect(Collectors.toMap(Position::getId, p -> p));
        Map<Long, String> deptNames = departmentNames();
        Map<Long, PerformanceRecord> perf = latestPerformance(employeeIds);
        Map<Long, PotentialAssessment> potential = latestPotential(employeeIds);
        Map<Long, Integer> skillCounts = employeeSkillMapper.selectList(
                        Wrappers.<EmployeeSkill>lambdaQuery().in(EmployeeSkill::getEmployeeId, employeeIds))
                .stream().collect(Collectors.groupingBy(EmployeeSkill::getEmployeeId, Collectors.summingInt(s -> 1)));
        Map<Long, String> successionTags = successionTags(employeeIds);

        List<PoolMemberVO> result = new ArrayList<>();
        for (Employee employee : employees) {
            BigDecimal workYears = employee.getWorkYears() == null ? BigDecimal.ZERO : employee.getWorkYears();
            if (workYears.compareTo(POOL_MIN_WORK_YEARS) < 0) {
                continue;
            }
            PerformanceRecord record = perf.get(employee.getId());
            PotentialAssessment assessment = potential.get(employee.getId());
            boolean perfOk = record != null
                    && (POOL_GOOD_RATINGS.contains(record.getRating())
                    || (record.getScore() != null && record.getScore().compareTo(POOL_MIN_PERF_SCORE) >= 0));
            boolean potentialOk = assessment != null
                    && assessment.getTotalScore() != null
                    && assessment.getTotalScore().compareTo(POOL_MIN_POTENTIAL) >= 0;
            if (!perfOk || !potentialOk) {
                continue;
            }
            Position position = positions.get(employee.getPositionId());
            String level = position == null || position.getPositionLevel() == null ? "" : position.getPositionLevel();
            String layer = poolLayer(level);
            if (layer == null) {
                continue;
            }
            String reason = "绩效 " + (record.getRating() == null ? "-" : record.getRating())
                    + "（" + plain(record.getScore()) + "）+ 潜力 " + plain(assessment.getTotalScore())
                    + "（" + (assessment.getLevel() == null ? "-" : assessment.getLevel()) + "）"
                    + " + 司龄 " + plain(workYears) + " 年";
            result.add(new PoolMemberVO(
                    employee.getId(), employee.getName(), employee.getDeptId(),
                    deptNames.getOrDefault(employee.getDeptId(), ""),
                    position == null ? "未分配岗位" : position.getPositionName(),
                    level, layer,
                    record.getRating(), record.getScore(),
                    assessment.getTotalScore(), assessment.getLevel(),
                    workYears, skillCounts.getOrDefault(employee.getId(), 0),
                    reason, successionTags.getOrDefault(employee.getId(), "")));
        }
        result.sort(Comparator
                .comparingInt((PoolMemberVO m) -> layerOrder(m.poolLayer()))
                .thenComparing(PoolMemberVO::potentialScore, Comparator.nullsLast(Comparator.reverseOrder())));
        return result;
    }

    /** 岗位层级 → 池层级：M3/M4 高层后备、M2/P5/P6 中层骨干、P3/P4 基层储备，其它不进池。 */
    private String poolLayer(String positionLevel) {
        if (positionLevel == null || positionLevel.isBlank()) {
            return null;
        }
        return switch (positionLevel) {
            case "M3", "M4" -> "HIGH";
            case "M2", "P5", "P6" -> "MID";
            case "P3", "P4" -> "BASE";
            default -> null;
        };
    }

    private int layerOrder(String layer) {
        return switch (layer) {
            case "HIGH" -> 0;
            case "MID" -> 1;
            default -> 2;
        };
    }

    private String plain(BigDecimal value) {
        return value == null ? "-" : value.setScale(1, RoundingMode.HALF_UP).toPlainString();
    }

    private Map<Long, PerformanceRecord> latestPerformance(List<Long> employeeIds) {
        List<PerformanceRecord> records = performanceRecordMapper.selectList(
                Wrappers.<PerformanceRecord>lambdaQuery()
                        .in(PerformanceRecord::getEmployeeId, employeeIds)
                        .orderByDesc(PerformanceRecord::getPerfYear));
        Map<Long, PerformanceRecord> latest = new HashMap<>();
        for (PerformanceRecord record : records) {
            latest.putIfAbsent(record.getEmployeeId(), record);
        }
        return latest;
    }

    private Map<Long, PotentialAssessment> latestPotential(List<Long> employeeIds) {
        List<PotentialAssessment> list = potentialMapper.selectList(
                Wrappers.<PotentialAssessment>lambdaQuery()
                        .in(PotentialAssessment::getEmployeeId, employeeIds)
                        .orderByDesc(PotentialAssessment::getAssessYear));
        Map<Long, PotentialAssessment> latest = new HashMap<>();
        for (PotentialAssessment assessment : list) {
            latest.putIfAbsent(assessment.getEmployeeId(), assessment);
        }
        return latest;
    }

    /** 员工与关键岗位候选池的关系：已确认接班 > 在候选池 > 未进池。 */
    private Map<Long, String> successionTags(List<Long> employeeIds) {
        List<SuccessionCandidate> candidates = candidateMapper.selectList(
                Wrappers.<SuccessionCandidate>lambdaQuery()
                        .in(SuccessionCandidate::getCandidateId, employeeIds)
                        .ne(SuccessionCandidate::getStatus, 3));
        if (candidates.isEmpty()) {
            return Map.of();
        }
        Map<Long, String> positionNames = keyPositionMapper.selectList(null).stream()
                .collect(Collectors.toMap(KeyPosition::getId, kp -> {
                    Position position = positionMapper.selectById(kp.getPositionId());
                    return position == null ? "关键岗位" : position.getPositionName();
                }));
        Map<Long, String> tags = new HashMap<>();
        for (SuccessionCandidate candidate : candidates) {
            String name = positionNames.getOrDefault(candidate.getKeyPositionId(), "关键岗位");
            String tag = candidate.getStatus() != null && candidate.getStatus() == 2
                    ? "已确认为「" + name + "」接班人"
                    : "在「" + name + "」候选池";
            tags.merge(candidate.getCandidateId(), tag, (a, b) -> a.contains("已确认") ? a : b);
        }
        return tags;
    }

    private int demandOf(TalentPoolConfig config, int currentNum) {
        double growth = config.getGrowthRate() == null ? 0 : config.getGrowthRate().doubleValue();
        double turnover = config.getTurnoverRate() == null ? 0 : config.getTurnoverRate().doubleValue();
        double reserve = config.getReserveRatio() == null ? 0 : config.getReserveRatio().doubleValue();
        double demand = currentNum * (1 + growth / 100) + currentNum * turnover / 100 * reserve;
        return (int) Math.ceil(BigDecimal.valueOf(demand).setScale(2, RoundingMode.HALF_UP).doubleValue());
    }

    private Map<Long, String> departmentNames() {
        return departmentMapper.selectList(null).stream()
                .collect(Collectors.toMap(Department::getId, Department::getDeptName));
    }

    private Map<String, Integer> currentCounts() {
        Map<Long, Position> positions = positionMapper.selectList(null).stream()
                .collect(Collectors.toMap(Position::getId, p -> p));
        Map<String, Integer> counts = new HashMap<>();
        List<Employee> employees = employeeMapper.selectList(Wrappers.<Employee>lambdaQuery()
                .eq(Employee::getStatus, 1));
        for (Employee employee : employees) {
            Position position = positions.get(employee.getPositionId());
            if (position == null || position.getPositionLevel() == null) {
                continue;
            }
            String prefix = position.getPositionLevel().substring(0, 1);
            counts.merge(employee.getDeptId() + "|" + prefix, 1, Integer::sum);
        }
        return counts;
    }
}

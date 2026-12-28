package com.tp.succession.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.tp.archive.entity.Department;
import com.tp.archive.entity.Employee;
import com.tp.archive.entity.EmployeeJobHistory;
import com.tp.archive.entity.EmployeeSkill;
import com.tp.archive.entity.PerformanceRecord;
import com.tp.archive.entity.Position;
import com.tp.archive.entity.PotentialAssessment;
import com.tp.archive.mapper.DepartmentMapper;
import com.tp.archive.mapper.EmployeeJobHistoryMapper;
import com.tp.archive.mapper.EmployeeMapper;
import com.tp.archive.mapper.EmployeeSkillMapper;
import com.tp.archive.mapper.PerformanceRecordMapper;
import com.tp.archive.mapper.PositionMapper;
import com.tp.archive.mapper.PotentialAssessmentMapper;
import com.tp.succession.dto.SuccessionS2Dtos;
import com.tp.succession.entity.ChurnModelFactor;
import com.tp.succession.entity.ChurnRiskSnapshot;
import com.tp.succession.entity.ChurnWarning;
import com.tp.succession.mapper.ChurnModelFactorMapper;
import com.tp.succession.mapper.ChurnRiskSnapshotMapper;
import com.tp.succession.mapper.ChurnWarningMapper;
import com.tp.system.CurrentUser;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * 流失风险分析：规则分（预警）与模型分（评分卡）双口径。
 *
 * 评分卡 6 因子：工龄段 / 绩效趋势 / 潜力 / 技能广度 / 预警历史 / 晋升停滞。
 * 模型分 = Σ(因子分 × 权重) / 100；因子贡献 = 平均因子分 × 权重 / 100。
 */
@Service
public class ChurnAnalysisService {

    private static final Map<String, String> TENURE_BANDS = new LinkedHashMap<>();

    static {
        TENURE_BANDS.put("<1 年", "0");
        TENURE_BANDS.put("1~3 年", "1");
        TENURE_BANDS.put("3~5 年", "3");
        TENURE_BANDS.put("5~10 年", "5");
        TENURE_BANDS.put("10 年以上", "10");
    }

    private final ChurnWarningMapper warningMapper;
    private final ChurnModelFactorMapper factorMapper;
    private final ChurnRiskSnapshotMapper snapshotMapper;
    private final EmployeeMapper employeeMapper;
    private final PositionMapper positionMapper;
    private final DepartmentMapper departmentMapper;
    private final PerformanceRecordMapper performanceMapper;
    private final PotentialAssessmentMapper potentialMapper;
    private final EmployeeSkillMapper skillMapper;
    private final EmployeeJobHistoryMapper jobHistoryMapper;

    public ChurnAnalysisService(ChurnWarningMapper warningMapper,
                                ChurnModelFactorMapper factorMapper,
                                ChurnRiskSnapshotMapper snapshotMapper,
                                EmployeeMapper employeeMapper,
                                PositionMapper positionMapper,
                                DepartmentMapper departmentMapper,
                                PerformanceRecordMapper performanceMapper,
                                PotentialAssessmentMapper potentialMapper,
                                EmployeeSkillMapper skillMapper,
                                EmployeeJobHistoryMapper jobHistoryMapper) {
        this.warningMapper = warningMapper;
        this.factorMapper = factorMapper;
        this.snapshotMapper = snapshotMapper;
        this.employeeMapper = employeeMapper;
        this.positionMapper = positionMapper;
        this.departmentMapper = departmentMapper;
        this.performanceMapper = performanceMapper;
        this.potentialMapper = potentialMapper;
        this.skillMapper = skillMapper;
        this.jobHistoryMapper = jobHistoryMapper;
    }

    public List<ChurnModelFactor> factors() {
        return factorMapper.selectList(Wrappers.<ChurnModelFactor>lambdaQuery()
                .eq(ChurnModelFactor::getEnabled, 1)
                .orderByAsc(ChurnModelFactor::getSortNo));
    }

    public Long saveFactor(Long id, ChurnModelFactor req) {
        ChurnModelFactor factor = id == null ? new ChurnModelFactor() : factorMapper.selectById(id);
        if (factor == null) {
            throw new com.tp.common.BizException(404, "评分卡因子不存在");
        }
        factor.setFactorName(req.getFactorName());
        factor.setFactorType(req.getFactorType() == null ? "RISK" : req.getFactorType());
        factor.setWeight(req.getWeight() == null ? BigDecimal.ZERO : req.getWeight());
        factor.setCalcRule(req.getCalcRule());
        factor.setEnabled(req.getEnabled() == null ? 1 : req.getEnabled());
        factor.setDescription(req.getDescription());
        factor.setSortNo(req.getSortNo() == null ? 0 : req.getSortNo());
        if (id == null) {
            factor.setFactorCode(req.getFactorCode());
            factorMapper.insert(factor);
        } else {
            factorMapper.updateById(factor);
        }
        return factor.getId();
    }

    public SuccessionS2Dtos.ChurnAnalysisVO analysis(CurrentUser user) {
        List<ChurnModelFactor> factors = factors();
        List<ChurnWarning> latest = latestWarnings(user);
        List<ChurnRiskSnapshot> snapshots = scopedSnapshots(user);
        List<SuccessionS2Dtos.DeptRiskRow> deptRisks = deptRisks(snapshots);
        List<SuccessionS2Dtos.TrendPoint> trend = trend(snapshots);

        if (latest.isEmpty()) {
            return new SuccessionS2Dtos.ChurnAnalysisVO(0, 0, 0, 0, BigDecimal.ZERO, 0, 0,
                    List.of(), List.of(), List.of(), List.of(),
                    factors.stream().map(f -> new SuccessionS2Dtos.ChurnFactorVO(
                            f.getId(), f.getFactorCode(), f.getFactorName(), f.getFactorType(), f.getWeight(),
                            BigDecimal.ZERO, BigDecimal.ZERO, f.getCalcRule(), f.getDescription()))
                            .toList(),
                    trend, deptRisks, List.of(), LocalDateTime.now());
        }

        List<Long> employeeIds = latest.stream().map(ChurnWarning::getEmployeeId).distinct().toList();
        Map<Long, Employee> employees = employeeMapper.selectBatchIds(employeeIds).stream()
                .collect(Collectors.toMap(Employee::getId, e -> e, (a, b) -> a));
        Map<Long, Position> positions = positionMapper.selectList(null).stream()
                .collect(Collectors.toMap(Position::getId, p -> p, (a, b) -> a));
        Map<Long, String> deptNames = departmentMapper.selectList(null).stream()
                .collect(Collectors.toMap(Department::getId, Department::getDeptName, (a, b) -> a));
        Map<Long, List<PerformanceRecord>> perfByEmployee = performanceMapper.selectList(
                        Wrappers.<PerformanceRecord>lambdaQuery()
                                .in(PerformanceRecord::getEmployeeId, employeeIds)
                                .eq(PerformanceRecord::getPerfPeriod, "YEAR")
                                .orderByDesc(PerformanceRecord::getPerfYear))
                .stream().collect(Collectors.groupingBy(PerformanceRecord::getEmployeeId));
        Map<Long, BigDecimal> potential = new LinkedHashMap<>();
        for (PotentialAssessment assessment : potentialMapper.selectList(
                Wrappers.<PotentialAssessment>lambdaQuery()
                        .in(PotentialAssessment::getEmployeeId, employeeIds)
                        .orderByDesc(PotentialAssessment::getAssessYear))) {
            potential.putIfAbsent(assessment.getEmployeeId(),
                    assessment.getTotalScore() == null ? BigDecimal.valueOf(60) : assessment.getTotalScore());
        }
        Map<Long, Long> skillCount = skillMapper.selectList(Wrappers.<EmployeeSkill>lambdaQuery()
                        .in(EmployeeSkill::getEmployeeId, employeeIds))
                .stream().collect(Collectors.groupingBy(EmployeeSkill::getEmployeeId, Collectors.counting()));
        Map<Long, LocalDate> positionStart = positionStarts(employeeIds);
        BigDecimal totalWeight = factors.stream().map(ChurnModelFactor::getWeight)
                .filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);

        // 逐人评分
        Map<String, BigDecimal> factorScoreSum = new HashMap<>();
        List<SuccessionS2Dtos.ModelRow> modelRows = new ArrayList<>();
        int high = 0;
        int mid = 0;
        int low = 0;
        long open = 0;
        BigDecimal riskSum = BigDecimal.ZERO;

        for (ChurnWarning warning : latest) {
            Employee employee = employees.get(warning.getEmployeeId());
            if (employee == null) {
                continue;
            }
            Map<String, BigDecimal> scores = factorScores(employee, warning, perfByEmployee,
                    potential, skillCount, positionStart);
            BigDecimal modelScore = BigDecimal.ZERO;
            String topFactor = "";
            BigDecimal topContribution = BigDecimal.ZERO;
            for (ChurnModelFactor factor : factors) {
                BigDecimal weight = factor.getWeight() == null ? BigDecimal.ZERO : factor.getWeight();
                BigDecimal score = scores.getOrDefault(factor.getFactorCode(), BigDecimal.ZERO);
                BigDecimal contribution = score.multiply(weight)
                        .divide(BigDecimal.valueOf(100), 4, RoundingMode.HALF_UP);
                modelScore = modelScore.add(contribution);
                factorScoreSum.merge(factor.getFactorCode(), score, BigDecimal::add);
                if (contribution.compareTo(topContribution) > 0) {
                    topContribution = contribution;
                    topFactor = factor.getFactorName();
                }
            }
            if (totalWeight.compareTo(BigDecimal.ZERO) > 0 && totalWeight.compareTo(BigDecimal.valueOf(100)) != 0) {
                modelScore = modelScore.multiply(BigDecimal.valueOf(100))
                        .divide(totalWeight, 2, RoundingMode.HALF_UP);
            }
            modelScore = clamp(modelScore);
            int level = modelScore.compareTo(BigDecimal.valueOf(70)) >= 0 ? 3
                    : modelScore.compareTo(BigDecimal.valueOf(50)) >= 0 ? 2 : 1;
            switch (warning.getWarningLevel() == null ? 1 : warning.getWarningLevel()) {
                case 3 -> high++;
                case 2 -> mid++;
                default -> low++;
            }
            if (warning.getHandleStatus() != null && warning.getHandleStatus() <= 1) {
                open++;
            }
            riskSum = riskSum.add(warning.getRiskScore() == null ? BigDecimal.ZERO : warning.getRiskScore());
            Position position = positions.get(employee.getPositionId());
            modelRows.add(new SuccessionS2Dtos.ModelRow(
                    employee.getId(), employee.getName(), deptNames.getOrDefault(employee.getDeptId(), ""),
                    position == null ? "" : position.getPositionName(),
                    warning.getRiskScore() == null ? BigDecimal.ZERO : warning.getRiskScore(),
                    modelScore, level, topFactor));
        }
        modelRows.sort(Comparator.comparing(SuccessionS2Dtos.ModelRow::modelScore).reversed());

        long modelHigh = modelRows.stream().filter(r -> r.modelScore().compareTo(BigDecimal.valueOf(70)) >= 0).count();
        BigDecimal avgRisk = latest.isEmpty() ? BigDecimal.ZERO
                : riskSum.divide(BigDecimal.valueOf(latest.size()), 1, RoundingMode.HALF_UP);

        List<SuccessionS2Dtos.ChurnFactorVO> factorVOs = factors.stream().map(f -> {
            BigDecimal avgScore = factorScoreSum.getOrDefault(f.getFactorCode(), BigDecimal.ZERO)
                    .divide(BigDecimal.valueOf(latest.size()), 2, RoundingMode.HALF_UP);
            BigDecimal contribution = avgScore.multiply(f.getWeight() == null ? BigDecimal.ZERO : f.getWeight())
                    .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
            return new SuccessionS2Dtos.ChurnFactorVO(f.getId(), f.getFactorCode(), f.getFactorName(),
                    f.getFactorType(), f.getWeight(), avgScore, contribution, f.getCalcRule(), f.getDescription());
        }).toList();

        return new SuccessionS2Dtos.ChurnAnalysisVO(
                latest.size(), high, mid, low, avgRisk, open, modelHigh,
                distribution(latest, deptNames, 10),
                tenureDistribution(latest, employees),
                performanceDistribution(latest, employees, perfByEmployee),
                positionDistribution(latest, employees, positions),
                factorVOs, trend, deptRisks,
                modelRows.stream().limit(15).toList(),
                LocalDateTime.now());
    }

    // ---------- 因子计算 ----------

    private Map<String, BigDecimal> factorScores(Employee employee, ChurnWarning warning,
                                                 Map<Long, List<PerformanceRecord>> perfByEmployee,
                                                 Map<Long, BigDecimal> potential,
                                                 Map<Long, Long> skillCount,
                                                 Map<Long, LocalDate> positionStart) {
        Map<String, BigDecimal> scores = new HashMap<>();
        double tenure = employee.getHireDate() == null ? 3
                : ChronoUnit.DAYS.between(employee.getHireDate(), LocalDate.now()) / 365.25;
        scores.put("TENURE", BigDecimal.valueOf(tenure < 1 ? 80 : tenure < 3 ? 65 : tenure < 5 ? 50
                : tenure < 10 ? 30 : 15));

        List<PerformanceRecord> records = perfByEmployee.getOrDefault(employee.getId(), List.of());
        double trendScore = 50;
        if (records.size() >= 2 && records.get(0).getScore() != null && records.get(1).getScore() != null) {
            double slope = records.get(0).getScore().doubleValue() - records.get(1).getScore().doubleValue();
            trendScore = Math.max(0, Math.min(100, 50 - slope * 10));
        }
        scores.put("PERF_TREND", BigDecimal.valueOf(trendScore).setScale(2, RoundingMode.HALF_UP));

        BigDecimal potentialScore = potential.getOrDefault(employee.getId(), BigDecimal.valueOf(60));
        scores.put("POTENTIAL", clamp(BigDecimal.valueOf(100).subtract(potentialScore)));

        long skills = skillCount.getOrDefault(employee.getId(), 0L);
        scores.put("SKILL_BREADTH", BigDecimal.valueOf(Math.max(0, 100 - skills * 10)));

        scores.put("WARNING_HISTORY", warning.getRiskScore() == null ? BigDecimal.ZERO : warning.getRiskScore());

        LocalDate start = positionStart.getOrDefault(employee.getId(), employee.getHireDate());
        double stagnation = start == null ? 0 : ChronoUnit.DAYS.between(start, LocalDate.now()) / 365.25;
        scores.put("STAGNATION", BigDecimal.valueOf(Math.min(100, stagnation * 15))
                .setScale(2, RoundingMode.HALF_UP));
        return scores;
    }

    private Map<Long, LocalDate> positionStarts(List<Long> employeeIds) {
        Map<Long, LocalDate> result = new LinkedHashMap<>();
        for (EmployeeJobHistory history : jobHistoryMapper.selectList(
                Wrappers.<EmployeeJobHistory>lambdaQuery()
                        .in(EmployeeJobHistory::getEmployeeId, employeeIds)
                        .orderByDesc(EmployeeJobHistory::getStartDate))) {
            if (history.getEndDate() == null) {
                result.putIfAbsent(history.getEmployeeId(), history.getStartDate());
            }
        }
        return result;
    }

    // ---------- 分布 ----------

    private List<SuccessionS2Dtos.DistributionItem> distribution(List<ChurnWarning> warnings,
                                                                 Map<Long, String> deptNames,
                                                                 int limit) {
        Map<String, List<ChurnWarning>> grouped = warnings.stream()
                .collect(Collectors.groupingBy(w -> deptNames.getOrDefault(w.getDeptId(), "未知部门")));
        return grouped.entrySet().stream()
                .map(e -> new SuccessionS2Dtos.DistributionItem(
                        e.getKey(), e.getValue().size(),
                        ratio(e.getValue().size(), warnings.size()),
                        avgRisk(e.getValue())))
                .sorted(Comparator.comparing(SuccessionS2Dtos.DistributionItem::count).reversed())
                .limit(limit)
                .toList();
    }

    private List<SuccessionS2Dtos.DistributionItem> tenureDistribution(List<ChurnWarning> warnings,
                                                                      Map<Long, Employee> employees) {
        Map<String, List<ChurnWarning>> grouped = new LinkedHashMap<>();
        for (String band : TENURE_BANDS.keySet()) {
            grouped.put(band, new ArrayList<>());
        }
        for (ChurnWarning warning : warnings) {
            Employee employee = employees.get(warning.getEmployeeId());
            double years = employee == null || employee.getHireDate() == null ? 3
                    : ChronoUnit.DAYS.between(employee.getHireDate(), LocalDate.now()) / 365.25;
            String band = years < 1 ? "<1 年" : years < 3 ? "1~3 年" : years < 5 ? "3~5 年"
                    : years < 10 ? "5~10 年" : "10 年以上";
            grouped.computeIfAbsent(band, k -> new ArrayList<>()).add(warning);
        }
        return grouped.entrySet().stream()
                .map(e -> new SuccessionS2Dtos.DistributionItem(e.getKey(), e.getValue().size(),
                        ratio(e.getValue().size(), warnings.size()), avgRisk(e.getValue())))
                .toList();
    }

    private List<SuccessionS2Dtos.DistributionItem> performanceDistribution(
            List<ChurnWarning> warnings,
            Map<Long, Employee> employees,
            Map<Long, List<PerformanceRecord>> perfByEmployee) {
        Map<String, List<ChurnWarning>> grouped = new LinkedHashMap<>();
        for (String band : List.of("A（≥85）", "B+（75~85）", "B（60~75）", "C（<60）")) {
            grouped.put(band, new ArrayList<>());
        }
        for (ChurnWarning warning : warnings) {
            List<PerformanceRecord> records = perfByEmployee.getOrDefault(warning.getEmployeeId(), List.of());
            double score = records.isEmpty() || records.get(0).getScore() == null
                    ? 60 : records.get(0).getScore().doubleValue();
            String band = score >= 85 ? "A（≥85）" : score >= 75 ? "B+（75~85）"
                    : score >= 60 ? "B（60~75）" : "C（<60）";
            grouped.computeIfAbsent(band, k -> new ArrayList<>()).add(warning);
        }
        return grouped.entrySet().stream()
                .map(e -> new SuccessionS2Dtos.DistributionItem(e.getKey(), e.getValue().size(),
                        ratio(e.getValue().size(), warnings.size()), avgRisk(e.getValue())))
                .toList();
    }

    private List<SuccessionS2Dtos.DistributionItem> positionDistribution(
            List<ChurnWarning> warnings,
            Map<Long, Employee> employees,
            Map<Long, Position> positions) {
        Map<String, List<ChurnWarning>> grouped = new HashMap<>();
        for (ChurnWarning warning : warnings) {
            Employee employee = employees.get(warning.getEmployeeId());
            Position position = employee == null ? null : positions.get(employee.getPositionId());
            String level = position == null || position.getPositionLevel() == null
                    ? "未知" : position.getPositionLevel();
            grouped.computeIfAbsent(level, k -> new ArrayList<>()).add(warning);
        }
        return grouped.entrySet().stream()
                .map(e -> new SuccessionS2Dtos.DistributionItem(e.getKey(), e.getValue().size(),
                        ratio(e.getValue().size(), warnings.size()), avgRisk(e.getValue())))
                .sorted(Comparator.comparing(SuccessionS2Dtos.DistributionItem::count).reversed())
                .limit(10)
                .toList();
    }

    private BigDecimal avgRisk(List<ChurnWarning> warnings) {
        if (warnings.isEmpty()) {
            return BigDecimal.ZERO;
        }
        BigDecimal sum = warnings.stream().map(w -> w.getRiskScore() == null ? BigDecimal.ZERO : w.getRiskScore())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return sum.divide(BigDecimal.valueOf(warnings.size()), 1, RoundingMode.HALF_UP);
    }

    private BigDecimal ratio(long count, long total) {
        if (total <= 0) {
            return BigDecimal.ZERO;
        }
        return BigDecimal.valueOf(count).divide(BigDecimal.valueOf(total), 4, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(100)).setScale(1, RoundingMode.HALF_UP);
    }

    // ---------- 趋势与部门 ----------

    private List<SuccessionS2Dtos.TrendPoint> trend(List<ChurnRiskSnapshot> snapshots) {
        Map<String, List<ChurnRiskSnapshot>> grouped = snapshots.stream()
                .collect(Collectors.groupingBy(ChurnRiskSnapshot::getPeriod, TreeMap::new, Collectors.toList()));
        return grouped.entrySet().stream().map(e -> {
            long warning = e.getValue().stream().mapToLong(s -> s.getWarningCount() == null ? 0 : s.getWarningCount()).sum();
            long churn = e.getValue().stream().mapToLong(s -> s.getChurnCount() == null ? 0 : s.getChurnCount()).sum();
            BigDecimal avgRisk = e.getValue().stream().map(ChurnRiskSnapshot::getAvgRisk)
                    .filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add)
                    .divide(BigDecimal.valueOf(Math.max(1, e.getValue().size())), 1, RoundingMode.HALF_UP);
            BigDecimal riskIndex = e.getValue().stream().map(ChurnRiskSnapshot::getRiskIndex)
                    .filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add)
                    .divide(BigDecimal.valueOf(Math.max(1, e.getValue().size())), 1, RoundingMode.HALF_UP);
            return new SuccessionS2Dtos.TrendPoint(e.getKey(), warning, churn, avgRisk, riskIndex);
        }).toList();
    }

    private List<SuccessionS2Dtos.DeptRiskRow> deptRisks(List<ChurnRiskSnapshot> snapshots) {
        if (snapshots.isEmpty()) {
            return List.of();
        }
        String latestPeriod = snapshots.stream().map(ChurnRiskSnapshot::getPeriod).max(String::compareTo).orElse("");
        return snapshots.stream().filter(s -> latestPeriod.equals(s.getPeriod()))
                .sorted(Comparator.comparing(ChurnRiskSnapshot::getRiskIndex).reversed())
                .map(s -> new SuccessionS2Dtos.DeptRiskRow(s.getDeptId(), s.getDeptName(),
                        s.getEmployeeCount(), s.getAvgRisk(), s.getHighCount(), s.getWarningCount(),
                        s.getChurnCount(), s.getRiskIndex(), Integer.parseInt(s.getPeriod().substring(0, 4))))
                .toList();
    }

    private List<ChurnRiskSnapshot> scopedSnapshots(CurrentUser user) {
        var wrapper = Wrappers.<ChurnRiskSnapshot>lambdaQuery().orderByAsc(ChurnRiskSnapshot::getPeriod);
        if (user.dataScope() != null && user.dataScope() != 1) {
            wrapper.eq(ChurnRiskSnapshot::getDeptId, user.deptId());
        }
        return snapshotMapper.selectList(wrapper);
    }

    // ---------- 预警 ----------

    private List<ChurnWarning> latestWarnings(CurrentUser user) {
        var wrapper = Wrappers.<ChurnWarning>lambdaQuery()
                .orderByDesc(ChurnWarning::getWarningTime)
                .orderByDesc(ChurnWarning::getId);
        if (user.dataScope() != null && user.dataScope() != 1) {
            wrapper.eq(ChurnWarning::getDeptId, user.deptId());
        }
        Map<Long, ChurnWarning> latest = new LinkedHashMap<>();
        for (ChurnWarning warning : warningMapper.selectList(wrapper)) {
            latest.putIfAbsent(warning.getEmployeeId(), warning);
        }
        return new ArrayList<>(latest.values());
    }

    private BigDecimal clamp(BigDecimal value) {
        if (value.compareTo(BigDecimal.ZERO) < 0) {
            return BigDecimal.ZERO;
        }
        if (value.compareTo(BigDecimal.valueOf(100)) > 0) {
            return BigDecimal.valueOf(100);
        }
        return value.setScale(2, RoundingMode.HALF_UP);
    }
}

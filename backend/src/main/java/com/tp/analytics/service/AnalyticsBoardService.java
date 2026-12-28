package com.tp.analytics.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.tp.analytics.dto.AnalyticsS2Dtos;
import com.tp.archive.entity.Department;
import com.tp.archive.entity.Employee;
import com.tp.archive.entity.EmployeeMovement;
import com.tp.archive.entity.PerformanceRecord;
import com.tp.archive.entity.Position;
import com.tp.archive.entity.PotentialAssessment;
import com.tp.archive.mapper.DepartmentMapper;
import com.tp.archive.mapper.EmployeeMapper;
import com.tp.archive.mapper.EmployeeMovementMapper;
import com.tp.archive.mapper.PerformanceRecordMapper;
import com.tp.archive.mapper.PositionMapper;
import com.tp.archive.mapper.PotentialAssessmentMapper;
import com.tp.promotion.entity.PromotionCandidate;
import com.tp.promotion.entity.PromotionCase;
import com.tp.promotion.entity.PromotionPlan;
import com.tp.promotion.entity.PromotionReview;
import com.tp.promotion.entity.PromotionSimulation;
import com.tp.promotion.mapper.PromotionCandidateMapper;
import com.tp.promotion.mapper.PromotionCaseMapper;
import com.tp.promotion.mapper.PromotionPlanMapper;
import com.tp.promotion.mapper.PromotionReviewMapper;
import com.tp.promotion.mapper.PromotionSimulationMapper;
import com.tp.succession.entity.ChurnWarning;
import com.tp.succession.entity.KeyPosition;
import com.tp.succession.entity.PositionRisk;
import com.tp.succession.entity.SuccessionCandidate;
import com.tp.succession.mapper.ChurnWarningMapper;
import com.tp.succession.mapper.KeyPositionMapper;
import com.tp.succession.mapper.PositionRiskMapper;
import com.tp.succession.mapper.SuccessionCandidateMapper;
import com.tp.common.CalcUtil;
import com.tp.system.CurrentUser;
import com.tp.training.entity.CreditRecord;
import com.tp.training.entity.TrainingAttendance;
import com.tp.training.entity.TrainingEnrollment;
import com.tp.training.entity.TrainingEvaluation;
import com.tp.training.entity.TrainingProgram;
import com.tp.training.entity.TrainingSession;
import com.tp.training.mapper.CreditRecordMapper;
import com.tp.training.mapper.TrainingAttendanceMapper;
import com.tp.training.mapper.TrainingEnrollmentMapper;
import com.tp.training.mapper.TrainingEvaluationMapper;
import com.tp.training.mapper.TrainingProgramMapper;
import com.tp.training.mapper.TrainingSessionMapper;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

import static com.tp.common.CalcUtil.average;

/**
 * 五类专题看板的聚合口径。
 * 所有数字来自现有业务表；数据权限按用户 dataScope 收敛。
 */
@Service
public class AnalyticsBoardService {

    private final EmployeeMapper employeeMapper;
    private final DepartmentMapper departmentMapper;
    private final PositionMapper positionMapper;
    private final PerformanceRecordMapper performanceMapper;
    private final PotentialAssessmentMapper potentialMapper;
    private final EmployeeMovementMapper movementMapper;
    private final KeyPositionMapper keyPositionMapper;
    private final SuccessionCandidateMapper candidateMapper;
    private final PositionRiskMapper riskMapper;
    private final ChurnWarningMapper warningMapper;
    private final TrainingProgramMapper programMapper;
    private final TrainingEnrollmentMapper enrollmentMapper;
    private final TrainingAttendanceMapper attendanceMapper;
    private final TrainingEvaluationMapper evaluationMapper;
    private final TrainingSessionMapper sessionMapper;
    private final CreditRecordMapper creditMapper;
    private final PromotionPlanMapper planMapper;
    private final PromotionCandidateMapper promotionCandidateMapper;
    private final PromotionReviewMapper reviewMapper;
    private final PromotionCaseMapper caseMapper;
    private final PromotionSimulationMapper simulationMapper;

    public AnalyticsBoardService(EmployeeMapper employeeMapper,
                                 DepartmentMapper departmentMapper,
                                 PositionMapper positionMapper,
                                 PerformanceRecordMapper performanceMapper,
                                 PotentialAssessmentMapper potentialMapper,
                                 EmployeeMovementMapper movementMapper,
                                 KeyPositionMapper keyPositionMapper,
                                 SuccessionCandidateMapper candidateMapper,
                                 PositionRiskMapper riskMapper,
                                 ChurnWarningMapper warningMapper,
                                 TrainingProgramMapper programMapper,
                                 TrainingEnrollmentMapper enrollmentMapper,
                                 TrainingAttendanceMapper attendanceMapper,
                                 TrainingEvaluationMapper evaluationMapper,
                                 TrainingSessionMapper sessionMapper,
                                 CreditRecordMapper creditMapper,
                                 PromotionPlanMapper planMapper,
                                 PromotionCandidateMapper promotionCandidateMapper,
                                 PromotionReviewMapper reviewMapper,
                                 PromotionCaseMapper caseMapper,
                                 PromotionSimulationMapper simulationMapper) {
        this.employeeMapper = employeeMapper;
        this.departmentMapper = departmentMapper;
        this.positionMapper = positionMapper;
        this.performanceMapper = performanceMapper;
        this.potentialMapper = potentialMapper;
        this.movementMapper = movementMapper;
        this.keyPositionMapper = keyPositionMapper;
        this.candidateMapper = candidateMapper;
        this.riskMapper = riskMapper;
        this.warningMapper = warningMapper;
        this.programMapper = programMapper;
        this.enrollmentMapper = enrollmentMapper;
        this.attendanceMapper = attendanceMapper;
        this.evaluationMapper = evaluationMapper;
        this.sessionMapper = sessionMapper;
        this.creditMapper = creditMapper;
        this.planMapper = planMapper;
        this.promotionCandidateMapper = promotionCandidateMapper;
        this.reviewMapper = reviewMapper;
        this.caseMapper = caseMapper;
        this.simulationMapper = simulationMapper;
    }

    // ---------------- 人力资本 ----------------

    public AnalyticsS2Dtos.CapitalVO capital(CurrentUser user) {
        List<Employee> employees = scopedEmployees(user);
        List<Employee> active = employees.stream()
                .filter(e -> e.getStatus() != null && e.getStatus() != 3).toList();
        Map<Long, String> deptNames = departmentNames();
        Map<Long, Position> positions = positionMap();
        Map<Long, BigDecimal> perf = latestPerf();
        Map<Long, BigDecimal> potential = latestPotential();

        List<KeyPosition> keys = scopedKeyPositions(user);
        Map<Long, List<SuccessionCandidate>> candidates = candidateGroups(
                keys.stream().map(KeyPosition::getId).toList());
        Map<Long, Long> warnings = openWarnings(user).stream()
                .collect(Collectors.groupingBy(ChurnWarning::getDeptId, Collectors.counting()));

        long covered = keys.stream().filter(k -> !candidates.getOrDefault(k.getId(), List.of()).isEmpty()).count();
        BigDecimal avgAge = average(active.stream().map(this::age)
                .filter(Objects::nonNull).map(BigDecimal::valueOf).toList());
        BigDecimal avgTenure = average(active.stream().map(this::tenure).filter(Objects::nonNull).toList());

        List<AnalyticsS2Dtos.Kpi> kpis = List.of(
                kpi("headcount", "在职总人数", "人", active.size(), "含试用，不含离职"),
                kpi("avg_age", "平均年龄", "岁", avgAge, "按出生日期计算"),
                kpi("avg_tenure", "平均司龄", "年", avgTenure, "按入职日期计算"),
                kpi("key_coverage", "关键岗位覆盖", "%", percent(covered, keys.size()), "至少 1 名继任候选")
        );

        return new AnalyticsS2Dtos.CapitalVO(kpis,
                distribution(active.stream().map(e -> blank(e.getEducation(), "未填写")).toList()),
                distribution(active.stream().map(this::ageBand).toList()),
                distribution(active.stream().map(this::tenureBand).toList()),
                distribution(active.stream()
                        .map(e -> {
                            Position p = positions.get(e.getPositionId());
                            return p == null || p.getPositionLevel() == null ? "未知"
                                    : p.getPositionLevel().startsWith("M") ? "M 管理" : "P 专业";
                        }).toList()),
                yearlyFlow(employees),
                deptCapitalRows(active, deptNames, positions, perf, potential, keys, candidates, warnings));
    }

    private List<AnalyticsS2Dtos.DeptCapitalRow> deptCapitalRows(
            List<Employee> active, Map<Long, String> deptNames, Map<Long, Position> positions,
            Map<Long, BigDecimal> perf, Map<Long, BigDecimal> potential,
            List<KeyPosition> keys, Map<Long, List<SuccessionCandidate>> candidates,
            Map<Long, Long> warnings) {
        Map<Long, List<Employee>> byDept = active.stream().collect(Collectors.groupingBy(Employee::getDeptId));
        Map<Long, List<KeyPosition>> keysByDept = keys.stream()
                .collect(Collectors.groupingBy(KeyPosition::getDeptId));

        return byDept.entrySet().stream().map(entry -> {
            List<Employee> list = entry.getValue();
            List<KeyPosition> deptKeys = keysByDept.getOrDefault(entry.getKey(), List.of());
            long covered = deptKeys.stream().filter(k -> !candidates.getOrDefault(k.getId(), List.of()).isEmpty()).count();
            return new AnalyticsS2Dtos.DeptCapitalRow(
                    entry.getKey(), deptNames.getOrDefault(entry.getKey(), ""), list.size(),
                    average(list.stream().map(e -> perf.get(e.getId())).filter(Objects::nonNull).toList()),
                    average(list.stream().map(e -> potential.get(e.getId())).filter(Objects::nonNull).toList()),
                    deptKeys.size(), percent(covered, deptKeys.size()),
                    warnings.getOrDefault(entry.getKey(), 0L).intValue());
        }).sorted((a, b) -> Integer.compare(b.headcount(), a.headcount())).toList();
    }

    // ---------------- 人才流动 ----------------

    public AnalyticsS2Dtos.FlowVO flow(CurrentUser user) {
        List<Employee> employees = scopedEmployees(user);
        Map<Long, String> deptNames = departmentNames();
        Map<Long, Position> positions = positionMap();
        int year = LocalDate.now().getYear();
        List<EmployeeMovement> movements = scopedMovements(user);
        List<EmployeeMovement> internal = movements.stream()
                .filter(m -> "TRANSFER".equals(m.getMovementType()) || "PROMOTION".equals(m.getMovementType()))
                .filter(m -> m.getEffectiveDate() != null && m.getEffectiveDate().getYear() == year)
                .toList();

        long inflow = employees.stream().filter(e -> e.getHireDate() != null
                && e.getHireDate().getYear() == year).count();
        long outflow = employees.stream().filter(e -> e.getStatus() != null && e.getStatus() == 3
                && e.getLeaveDate() != null && e.getLeaveDate().getYear() == year).count();
        long active = employees.stream().filter(e -> e.getStatus() != null && e.getStatus() != 3).count();

        Map<Long, List<Employee>> byDept = employees.stream()
                .filter(e -> e.getStatus() != null && e.getStatus() != 3)
                .collect(Collectors.groupingBy(Employee::getDeptId));
        Map<Long, Long> deptInflow = employees.stream().filter(e -> e.getHireDate() != null
                        && e.getHireDate().getYear() == year)
                .collect(Collectors.groupingBy(Employee::getDeptId, Collectors.counting()));
        Map<Long, Long> deptOutflow = employees.stream().filter(e -> e.getStatus() != null && e.getStatus() == 3
                        && e.getLeaveDate() != null && e.getLeaveDate().getYear() == year)
                .collect(Collectors.groupingBy(Employee::getDeptId, Collectors.counting()));
        Map<Long, Long> deptMove = internal.stream().filter(m -> m.getToDeptId() != null)
                .collect(Collectors.groupingBy(EmployeeMovement::getToDeptId, Collectors.counting()));

        List<AnalyticsS2Dtos.FlowDeptRow> deptRows = byDept.entrySet().stream().map(e -> {
            long in = deptInflow.getOrDefault(e.getKey(), 0L);
            long out = deptOutflow.getOrDefault(e.getKey(), 0L);
            return new AnalyticsS2Dtos.FlowDeptRow(e.getKey(), deptNames.getOrDefault(e.getKey(), ""),
                    e.getValue().size(), in, out, in - out,
                    deptMove.getOrDefault(e.getKey(), 0L), percent(out, e.getValue().size()));
        }).sorted((a, b) -> Long.compare(b.inflow() + b.outflow(), a.inflow() + a.outflow())).toList();

        List<AnalyticsS2Dtos.MovementRow> recent = movements.stream()
                .sorted(Comparator.comparing(EmployeeMovement::getCreateTime,
                        Comparator.nullsLast(Comparator.naturalOrder())).reversed())
                .limit(10)
                .map(m -> new AnalyticsS2Dtos.MovementRow(m.getMovementNo(), m.getEmployeeName(),
                        m.getMovementType(), deptNames.getOrDefault(m.getFromDeptId(), "—"),
                        deptNames.getOrDefault(m.getToDeptId(), "—"), m.getEffectiveDate(), m.getStatus()))
                .toList();

        return new AnalyticsS2Dtos.FlowVO(
                List.of(kpi("inflow", "年度入职", "人", inflow, year + " 年"),
                        kpi("outflow", "年度离职", "人", outflow, year + " 年"),
                        kpi("churn_rate", "年度离职率", "%", percent(outflow, active + outflow), "离职/（在职+离职）"),
                        kpi("internal_move", "内部异动", "人次", internal.size(), "调岗 + 晋升")),
                yearlyFlow(employees),
                monthlyFlow(employees, year),
                positionFlow(employees, positions, year),
                deptRows,
                distribution(movements.stream().map(m -> movementTypeLabel(m.getMovementType())).toList()),
                recent);
    }

    private List<AnalyticsS2Dtos.MonthFlow> monthlyFlow(List<Employee> employees, int year) {
        long[] inflow = new long[13];
        long[] outflow = new long[13];
        for (Employee e : employees) {
            if (e.getHireDate() != null && e.getHireDate().getYear() == year) {
                inflow[e.getHireDate().getMonthValue()]++;
            }
            if (e.getStatus() != null && e.getStatus() == 3 && e.getLeaveDate() != null
                    && e.getLeaveDate().getYear() == year) {
                outflow[e.getLeaveDate().getMonthValue()]++;
            }
        }
        List<AnalyticsS2Dtos.MonthFlow> rows = new ArrayList<>();
        for (int month = 1; month <= 12; month++) {
            rows.add(new AnalyticsS2Dtos.MonthFlow(month, inflow[month], outflow[month]));
        }
        return rows;
    }

    private List<AnalyticsS2Dtos.PositionFlowRow> positionFlow(
            List<Employee> employees, Map<Long, Position> positions, int year) {
        Map<Long, long[]> byPosition = new HashMap<>();
        for (Employee e : employees) {
            boolean hired = e.getHireDate() != null && e.getHireDate().getYear() == year;
            boolean left = e.getStatus() != null && e.getStatus() == 3 && e.getLeaveDate() != null
                    && e.getLeaveDate().getYear() == year;
            if (!hired && !left) {
                continue;
            }
            long[] counts = byPosition.computeIfAbsent(e.getPositionId(), key -> new long[2]);
            if (hired) {
                counts[0]++;
            }
            if (left) {
                counts[1]++;
            }
        }
        List<AnalyticsS2Dtos.PositionFlowRow> rows = byPosition.entrySet().stream()
                .map(entry -> {
                    Position position = positions.get(entry.getKey());
                    return new AnalyticsS2Dtos.PositionFlowRow(
                            position == null ? "未分配岗位" : position.getPositionName(),
                            entry.getValue()[0], entry.getValue()[1]);
                })
                .sorted(Comparator.comparingLong(
                        (AnalyticsS2Dtos.PositionFlowRow r) -> r.inflow() + r.outflow()).reversed())
                .toList();
        if (rows.size() <= 8) {
            return rows;
        }
        List<AnalyticsS2Dtos.PositionFlowRow> top = new ArrayList<>(rows.subList(0, 8));
        long otherIn = 0;
        long otherOut = 0;
        for (AnalyticsS2Dtos.PositionFlowRow row : rows.subList(8, rows.size())) {
            otherIn += row.inflow();
            otherOut += row.outflow();
        }
        top.add(new AnalyticsS2Dtos.PositionFlowRow("其他岗位", otherIn, otherOut));
        return top;
    }

    // ---------------- 梯队健康 ----------------

    public AnalyticsS2Dtos.SuccessionVO succession(CurrentUser user) {
        List<KeyPosition> keys = scopedKeyPositions(user);
        Map<Long, String> deptNames = departmentNames();
        Map<Long, Position> positions = positionMap();
        Map<Long, List<SuccessionCandidate>> candidates = candidateGroups(
                keys.stream().map(KeyPosition::getId).toList());
        Map<Long, Integer> risks = latestRiskLevels(keys.stream().map(KeyPosition::getId).toList());

        long covered = keys.stream().filter(k -> !candidates.getOrDefault(k.getId(), List.of()).isEmpty()).count();
        long sufficient = keys.stream().filter(k -> {
            long ready = candidates.getOrDefault(k.getId(), List.of()).stream()
                    .filter(c -> !"TWO_YEAR".equals(c.getReadiness())).count();
            return ready >= (k.getMinReserve() == null ? 1 : k.getMinReserve());
        }).count();
        long highRisk = risks.values().stream().filter(v -> v == 3).count();

        Map<Long, List<KeyPosition>> keysByDept = keys.stream()
                .collect(Collectors.groupingBy(KeyPosition::getDeptId));
        List<AnalyticsS2Dtos.SuccessionDeptRow> deptRows = keysByDept.entrySet().stream().map(e -> {
            List<KeyPosition> deptKeys = e.getValue();
            long cov = deptKeys.stream().filter(k -> !candidates.getOrDefault(k.getId(), List.of()).isEmpty()).count();
            long suf = deptKeys.stream().filter(k -> {
                long ready = candidates.getOrDefault(k.getId(), List.of()).stream()
                        .filter(c -> !"TWO_YEAR".equals(c.getReadiness())).count();
                return ready >= (k.getMinReserve() == null ? 1 : k.getMinReserve());
            }).count();
            int deptHigh = (int) deptKeys.stream().filter(k -> risks.getOrDefault(k.getId(), 1) == 3).count();
            return new AnalyticsS2Dtos.SuccessionDeptRow(e.getKey(), deptNames.getOrDefault(e.getKey(), ""),
                    deptKeys.size(), (int) cov, (int) suf, percent(cov, deptKeys.size()), deptHigh);
        }).sorted((a, b) -> Integer.compare(b.keyPositions(), a.keyPositions())).toList();

        List<AnalyticsS2Dtos.GapRow> gaps = keys.stream().map(k -> {
            List<SuccessionCandidate> list = candidates.getOrDefault(k.getId(), List.of());
            long immediate = list.stream().filter(c -> "IMMEDIATE".equals(c.getReadiness())).count();
            long one = list.stream().filter(c -> "ONE_YEAR".equals(c.getReadiness())).count();
            long two = list.stream().filter(c -> "TWO_YEAR".equals(c.getReadiness())).count();
            BigDecimal expected = BigDecimal.valueOf(immediate)
                    .add(BigDecimal.valueOf(one).multiply(BigDecimal.valueOf(0.6)))
                    .add(BigDecimal.valueOf(two).multiply(BigDecimal.valueOf(0.3)));
            int reserve = k.getMinReserve() == null ? 1 : k.getMinReserve();
            BigDecimal coverage = expected.divide(BigDecimal.valueOf(reserve), 2, RoundingMode.HALF_UP)
                    .multiply(BigDecimal.valueOf(100));
            Position p = positions.get(k.getPositionId());
            return new AnalyticsS2Dtos.GapRow(p == null ? "未知岗位" : p.getPositionName(),
                    deptNames.getOrDefault(k.getDeptId(), ""), reserve, immediate, one, two,
                    expected.setScale(1, RoundingMode.HALF_UP),
                    coverage.setScale(1, RoundingMode.HALF_UP), risks.getOrDefault(k.getId(), 1));
        }).filter(g -> g.coverage().compareTo(BigDecimal.valueOf(100)) < 0)
                .sorted(Comparator.comparing(AnalyticsS2Dtos.GapRow::coverage)).toList();

        List<AnalyticsS2Dtos.PositionReadiness> positionReadiness = new ArrayList<>();
        for (KeyPosition k : keys) {
            List<SuccessionCandidate> list = candidates.getOrDefault(k.getId(), List.of());
            long immediate = 0;
            long oneYear = 0;
            long twoYear = 0;
            for (SuccessionCandidate candidate : list) {
                String readiness = candidate.getReadiness() == null ? "ONE_YEAR" : candidate.getReadiness();
                if ("IMMEDIATE".equals(readiness)) {
                    immediate++;
                } else if ("ONE_YEAR".equals(readiness)) {
                    oneYear++;
                } else {
                    twoYear++;
                }
            }
            Position position = positions.get(k.getPositionId());
            positionReadiness.add(new AnalyticsS2Dtos.PositionReadiness(
                    position == null ? "未知岗位" : position.getPositionName(),
                    deptNames.getOrDefault(k.getDeptId(), ""), immediate, oneYear, twoYear));
        }
        positionReadiness.sort(Comparator.comparingLong(
                (AnalyticsS2Dtos.PositionReadiness r) -> r.immediate() + r.oneYear() + r.twoYear()).reversed());

        return new AnalyticsS2Dtos.SuccessionVO(
                List.of(kpi("key_positions", "关键岗位", "个", keys.size(), "已纳管"),
                        kpi("team_integrity", "梯队完整度", "%", percent(covered, keys.size()), "至少 1 名候选"),
                        kpi("reserve_adequacy", "储备充足率", "%", percent(sufficient, keys.size()), "即时+1 年 ≥ 储备要求"),
                        kpi("high_risk", "高危岗位", "个", highRisk, "最近一次风险评估")),
                positionReadiness, deptRows, gaps);
    }

    // ---------------- 培训效能 ----------------

    public AnalyticsS2Dtos.TrainingVO training(CurrentUser user, Integer year, Long deptId) {
        int creditYear = year == null ? LocalDate.now().getYear() : year;
        Long scopeDept = user.dataScope() != null && user.dataScope() != 1 ? user.deptId() : deptId;

        List<TrainingProgram> allPrograms = programMapper.selectList(Wrappers.<TrainingProgram>lambdaQuery()
                .orderByDesc(TrainingProgram::getStartDate));
        List<TrainingProgram> programs;
        List<TrainingEnrollment> enrollments;
        if (scopeDept == null) {
            programs = allPrograms;
            List<Long> allIds = allPrograms.stream().map(TrainingProgram::getId).toList();
            enrollments = allIds.isEmpty() ? List.of()
                    : enrollmentMapper.selectList(Wrappers.<TrainingEnrollment>lambdaQuery()
                    .in(TrainingEnrollment::getProgramId, allIds));
        } else {
            enrollments = enrollmentMapper.selectList(Wrappers.<TrainingEnrollment>lambdaQuery()
                    .eq(TrainingEnrollment::getDeptId, scopeDept));
            Set<Long> involvedIds = enrollments.stream().map(TrainingEnrollment::getProgramId)
                    .collect(Collectors.toSet());
            programs = allPrograms.stream()
                    .filter(p -> Objects.equals(p.getDeptId(), scopeDept) || involvedIds.contains(p.getId()))
                    .toList();
        }
        List<Long> programIds = programs.stream().map(TrainingProgram::getId).toList();
        Map<Long, String> deptNames = departmentNames();
        List<TrainingAttendance> attendance = programIds.isEmpty() ? List.of()
                : attendanceMapper.selectList(Wrappers.<TrainingAttendance>lambdaQuery()
                .in(TrainingAttendance::getProgramId, programIds));
        List<TrainingEvaluation> evaluations = programIds.isEmpty() ? List.of()
                : evaluationMapper.selectList(Wrappers.<TrainingEvaluation>lambdaQuery()
                .in(TrainingEvaluation::getProgramId, programIds));
        // 出勤率只统计已结束场次的签到，未开始场次即使存在签到记录也不计入
        List<TrainingSession> sessions = programIds.isEmpty() ? List.of()
                : sessionMapper.selectList(Wrappers.<TrainingSession>lambdaQuery()
                .in(TrainingSession::getProgramId, programIds));
        Set<Long> heldSessionIds = sessions.stream()
                .filter(s -> s.getStatus() != null && s.getStatus() == 2)
                .map(TrainingSession::getId).collect(Collectors.toSet());
        attendance = attendance.stream()
                .filter(a -> heldSessionIds.contains(a.getSessionId())).toList();
        List<CreditRecord> allCredits = creditMapper.selectList(Wrappers.<CreditRecord>lambdaQuery());
        if (scopeDept != null) {
            attendance = attendance.stream().filter(a -> Objects.equals(a.getDeptId(), scopeDept)).toList();
            evaluations = evaluations.stream().filter(e -> Objects.equals(e.getDeptId(), scopeDept)).toList();
            allCredits = allCredits.stream().filter(c -> Objects.equals(c.getDeptId(), scopeDept)).toList();
        }

        List<Integer> creditYears = allCredits.stream().map(CreditRecord::getYear)
                .filter(Objects::nonNull).distinct().sorted(Comparator.reverseOrder()).toList();
        if (creditYears.isEmpty()) {
            creditYears = List.of(creditYear);
        }
        List<CreditRecord> credits = allCredits.stream()
                .filter(c -> Objects.equals(c.getYear(), creditYear)).toList();

        Map<Long, List<TrainingEnrollment>> enrollByProgram = enrollments.stream()
                .collect(Collectors.groupingBy(TrainingEnrollment::getProgramId));
        Map<Long, List<TrainingAttendance>> attendByProgram = attendance.stream()
                .collect(Collectors.groupingBy(TrainingAttendance::getProgramId));
        Map<Long, List<TrainingEvaluation>> evalByProgram = evaluations.stream()
                .collect(Collectors.groupingBy(TrainingEvaluation::getProgramId));

        List<AnalyticsS2Dtos.TrainingProgramRow> rows = programs.stream().map(p -> {
            List<TrainingEnrollment> enroll = enrollByProgram.getOrDefault(p.getId(), List.of());
            int enrolled = (int) enroll.stream().filter(e -> e.getStatus() != null
                    && (e.getStatus() == 1 || e.getStatus() == 2 || e.getStatus() == 4)).count();
            int completed = (int) enroll.stream().filter(e -> e.getStatus() != null && e.getStatus() == 4).count();
            List<TrainingAttendance> attend = attendByProgram.getOrDefault(p.getId(), List.of());
            long present = attend.stream().filter(a -> a.getStatus() != null
                    && (a.getStatus() == 1 || a.getStatus() == 2)).count();
            List<TrainingEvaluation> evals = evalByProgram.getOrDefault(p.getId(), List.of());
            BigDecimal budgetPerPerson = p.getBudget() == null || p.getTargetNum() == null || p.getTargetNum() == 0
                    ? BigDecimal.ZERO
                    : p.getBudget().divide(BigDecimal.valueOf(p.getTargetNum()), 2, RoundingMode.HALF_UP);
            BigDecimal actualPerPerson = p.getActualCost() == null
                    || p.getActualCost().compareTo(BigDecimal.ZERO) <= 0 || enrolled <= 0
                    ? BigDecimal.ZERO
                    : p.getActualCost().divide(BigDecimal.valueOf(enrolled), 2, RoundingMode.HALF_UP);
            return new AnalyticsS2Dtos.TrainingProgramRow(
                    p.getId(), p.getProgramName(), deptNames.getOrDefault(p.getDeptId(), ""), p.getStatus(),
                    enrolled, completed, percent(present, attend.size()),
                    average(evals.stream().map(TrainingEvaluation::getL1Score).filter(Objects::nonNull).toList()),
                    average(evals.stream().map(TrainingEvaluation::getL2Score).filter(Objects::nonNull).toList()),
                    average(evals.stream().map(TrainingEvaluation::getL3Score).filter(Objects::nonNull).toList()),
                    average(evals.stream().map(TrainingEvaluation::getL4Value).filter(Objects::nonNull).toList()),
                    average(evals.stream().map(TrainingEvaluation::getRoi).filter(Objects::nonNull).toList()),
                    actualPerPerson, budgetPerPerson,
                    p.getStartDate(), p.getEndDate(), p.getTargetNum(),
                    p.getBudget(), p.getActualCost(), evals.size());
        }).toList();

        // 报名人次统计已开展项目；完成率只统计已结项项目，避免把进行中/报名中的学员计入分母
        long totalEnroll = rows.stream()
                .filter(r -> r.status() != null && (r.status() == 1 || r.status() == 2 || r.status() == 3))
                .mapToLong(AnalyticsS2Dtos.TrainingProgramRow::enrolled).sum();
        long endedEnroll = rows.stream().filter(r -> r.status() != null && r.status() == 3)
                .mapToLong(AnalyticsS2Dtos.TrainingProgramRow::enrolled).sum();
        long totalComplete = rows.stream().filter(r -> r.status() != null && r.status() == 3)
                .mapToLong(AnalyticsS2Dtos.TrainingProgramRow::completed).sum();
        long totalAttendance = attendance.size();
        long present = attendance.stream().filter(a -> a.getStatus() != null
                && (a.getStatus() == 1 || a.getStatus() == 2)).count();
        BigDecimal totalCredit = credits.stream().map(c -> c.getCredit() == null ? BigDecimal.ZERO : c.getCredit())
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        Set<Long> endedIds = programs.stream()
                .filter(p -> p.getStatus() != null && p.getStatus() == 3)
                .map(TrainingProgram::getId).collect(Collectors.toSet());
        List<BigDecimal> roiValues = evaluations.stream()
                .filter(e -> endedIds.contains(e.getProgramId()))
                .map(TrainingEvaluation::getRoi)
                .filter(v -> v != null && v.compareTo(BigDecimal.ZERO) > 0)
                .toList();
        BigDecimal avgRoi = average(roiValues);

        Map<String, Long> completedByMonth = new TreeMap<>();
        for (TrainingEnrollment e : enrollments) {
            if (e.getStatus() != null && e.getStatus() == 4 && e.getCompletedAt() != null) {
                completedByMonth.merge(e.getCompletedAt()
                        .format(DateTimeFormatter.ofPattern("yyyy-MM")), 1L, Long::sum);
            }
        }

        long activeEmployees = scopedEmployees(user).stream()
                .filter(e -> e.getStatus() != null && e.getStatus() != 3)
                .filter(e -> scopeDept == null || Objects.equals(e.getDeptId(), scopeDept))
                .count();
        long participants = enrollments.stream()
                .filter(e -> e.getStatus() != null && (e.getStatus() == 1 || e.getStatus() == 2 || e.getStatus() == 4))
                .map(TrainingEnrollment::getEmployeeId).distinct().count();

        BigDecimal totalBudget = BigDecimal.ZERO;
        BigDecimal totalActual = BigDecimal.ZERO;
        for (TrainingProgram p : programs) {
            if (p.getStatus() != null && p.getStatus() == 4) continue;
            if (scopeDept != null && !Objects.equals(p.getDeptId(), scopeDept)) continue;
            if (p.getBudget() != null) {
                totalBudget = totalBudget.add(p.getBudget());
            }
            if (p.getActualCost() != null) {
                totalActual = totalActual.add(p.getActualCost());
            }
        }
        BigDecimal budgetExecution = totalBudget.compareTo(BigDecimal.ZERO) <= 0 ? BigDecimal.ZERO
                : totalActual.multiply(BigDecimal.valueOf(100)).divide(totalBudget, 1, RoundingMode.HALF_UP);

        List<AnalyticsS2Dtos.DeptOption> deptOptions = deptNames.entrySet().stream()
                .filter(e -> scopeDept == null || Objects.equals(e.getKey(), scopeDept))
                .sorted(Map.Entry.comparingByKey())
                .map(e -> new AnalyticsS2Dtos.DeptOption(e.getKey(), e.getValue()))
                .toList();

        long activePrograms = programs.stream()
                .filter(p -> p.getStatus() != null && (p.getStatus() == 1 || p.getStatus() == 2 || p.getStatus() == 3))
                .count();

        return new AnalyticsS2Dtos.TrainingVO(
                List.of(kpi("program_count", "培训项目", "个", activePrograms, "已开展（报名中+进行中+已结项）"),
                        kpi("enrolled", "报名人次", "人次", totalEnroll, "状态报名/录取/完成"),
                        kpi("completion_rate", "完成率", "%", percent(totalComplete, endedEnroll), "完成/报名（已结项项目）"),
                        kpi("attendance_rate", "出勤率", "%", percent(present, totalAttendance), "出勤+迟到/已结束场次签到"),
                        kpi("avg_roi", "平均 ROI", "%", avgRoi, "已结项项目评估记录 " + roiValues.size() + " 条"),
                        kpi("coverage", "培训覆盖率", "%", percent(participants, activeEmployees), "参训人数/在职人数"),
                        kpi("budget_execution", "预算执行率", "%", budgetExecution, "实际成本/预算（不含取消项目）"),
                        kpi("total_credit", "年度学分", "分", totalCredit, creditYear + " 年 课程+认证+带教")),
                rows,
                creditSourceDist(credits),
                completedByMonth.entrySet().stream()
                        .map(e -> new AnalyticsS2Dtos.MonthlyPoint(e.getKey(), e.getValue().intValue()))
                        .toList(),
                deptOptions, creditYear, creditYears, roiValues.size(),
                LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")));
    }

    /** 学分来源分布：按学分数值合计，比例为其占年度总学分的比重。 */
    private List<AnalyticsS2Dtos.CreditSource> creditSourceDist(List<CreditRecord> credits) {
        Map<String, BigDecimal> sums = new LinkedHashMap<>();
        for (CreditRecord c : credits) {
            BigDecimal value = c.getCredit() == null ? BigDecimal.ZERO : c.getCredit();
            sums.merge(sourceLabel(c.getSourceType()), value, BigDecimal::add);
        }
        BigDecimal total = sums.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        return sums.entrySet().stream()
                .map(e -> new AnalyticsS2Dtos.CreditSource(e.getKey(), e.getValue(),
                        total.compareTo(BigDecimal.ZERO) <= 0 ? BigDecimal.ZERO
                                : e.getValue().multiply(BigDecimal.valueOf(100))
                                .divide(total, 1, RoundingMode.HALF_UP)))
                .sorted(Comparator.comparing(AnalyticsS2Dtos.CreditSource::credit).reversed())
                .toList();
    }

    // ---------------- 晋升效能 ----------------

    public AnalyticsS2Dtos.PromotionVO promotion(CurrentUser user, Integer year, Long deptId) {
        Long scopeDept = user.dataScope() != null && user.dataScope() != 1 ? user.deptId() : deptId;

        List<PromotionPlan> allPlans = planMapper.selectList(Wrappers.<PromotionPlan>lambdaQuery());
        List<PromotionCandidate> candidates = promotionCandidateMapper.selectList(
                Wrappers.<PromotionCandidate>lambdaQuery());
        List<PromotionReview> reviews = reviewMapper.selectList(Wrappers.<PromotionReview>lambdaQuery());
        List<PromotionCase> cases = caseMapper.selectList(Wrappers.<PromotionCase>lambdaQuery());
        List<PromotionSimulation> simulations = simulationMapper.selectList(
                Wrappers.<PromotionSimulation>lambdaQuery());
        if (scopeDept != null) {
            candidates = candidates.stream().filter(c -> Objects.equals(c.getDeptId(), scopeDept)).toList();
            reviews = reviews.stream().filter(r -> Objects.equals(r.getDeptId(), scopeDept)).toList();
            cases = cases.stream().filter(c -> Objects.equals(c.getDeptId(), scopeDept)).toList();
            Set<Long> deptEmployeeIds = scopedEmployees(user).stream()
                    .filter(e -> Objects.equals(e.getDeptId(), scopeDept))
                    .map(Employee::getId).collect(Collectors.toSet());
            simulations = simulations.stream()
                    .filter(s -> deptEmployeeIds.contains(s.getEmployeeId())).toList();
        }
        List<PromotionPlan> plans = allPlans;
        if (scopeDept != null) {
            Set<Long> involvedPlanIds = candidates.stream().map(PromotionCandidate::getPlanId)
                    .collect(Collectors.toSet());
            plans = allPlans.stream().filter(p -> involvedPlanIds.contains(p.getId())).toList();
        }

        List<Integer> caseYears = cases.stream().map(PromotionCase::getDecisionYear)
                .filter(Objects::nonNull).distinct().sorted(Comparator.reverseOrder()).toList();
        List<PromotionCase> scopedCases = year == null ? cases
                : cases.stream().filter(c -> Objects.equals(c.getDecisionYear(), year)).toList();

        Map<Long, Position> positions = positionMap();

        Map<Long, List<PromotionCandidate>> byPlan = candidates.stream()
                .collect(Collectors.groupingBy(PromotionCandidate::getPlanId));
        List<AnalyticsS2Dtos.PromotionPlanRow> planRows = plans.stream().map(p -> {
            List<PromotionCandidate> list = byPlan.getOrDefault(p.getId(), List.of());
            int qualified = (int) list.stream().filter(c -> c.getQualified() != null && c.getQualified() == 1).count();
            Position position = positions.get(p.getTargetPositionId());
            return new AnalyticsS2Dtos.PromotionPlanRow(
                    p.getId(), p.getPlanName(), position == null ? "未指定岗位" : position.getPositionName(),
                    list.size(), qualified, percent(qualified, list.size()),
                    average(list.stream().map(PromotionCandidate::getComprehensiveScore)
                            .filter(Objects::nonNull).toList()));
        }).sorted(Comparator.comparing(AnalyticsS2Dtos.PromotionPlanRow::candidateCount).reversed()).toList();

        Map<Long, List<PromotionCandidate>> byPlanForReview = candidates.stream()
                .collect(Collectors.groupingBy(PromotionCandidate::getPlanId));
        List<AnalyticsS2Dtos.PromotionReviewRow> reviewRows = reviews.stream().map(r -> {
            List<PromotionCandidate> list = r.getPlanId() == null ? List.of()
                    : byPlanForReview.getOrDefault(r.getPlanId(), List.of());
            // 通过 = 已提名(2)/已晋升(3)；分母只取已产生结果的候选，草稿/评分中不计算通过率
            int passed = (int) list.stream().filter(c -> c.getStatus() != null
                    && (c.getStatus() == 2 || c.getStatus() == 3)).count();
            int decided = (int) list.stream().filter(c -> c.getStatus() != null
                    && (c.getStatus() == 2 || c.getStatus() == 3 || c.getStatus() == 4)).count();
            boolean finished = r.getStatus() != null && (r.getStatus() == 2 || r.getStatus() == 3);
            return new AnalyticsS2Dtos.PromotionReviewRow(
                    r.getId(), r.getReviewName(), deptName(r.getDeptId(), user), r.getStatus(),
                    list.size(), passed, decided,
                    !finished || decided == 0 ? null : percent(passed, decided));
        }).toList();

        Map<Integer, List<PromotionCase>> byYear = scopedCases.stream()
                .filter(c -> c.getDecisionYear() != null)
                .collect(Collectors.groupingBy(PromotionCase::getDecisionYear, LinkedHashMap::new, Collectors.toList()));
        List<AnalyticsS2Dtos.CaseYearRow> caseTrend = byYear.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(e -> new AnalyticsS2Dtos.CaseYearRow(e.getKey(),
                        e.getValue().stream().filter(c -> "PROMOTED".equals(c.getDecisionResult())).count(),
                        e.getValue().stream().filter(c -> "REJECTED".equals(c.getDecisionResult())).count()))
                .toList();

        Map<Long, String> deptNames = departmentNames();
        List<AnalyticsS2Dtos.DeptOption> deptOptions = deptNames.entrySet().stream()
                .filter(e -> user.dataScope() == null || user.dataScope() == 1
                        || Objects.equals(e.getKey(), user.deptId()))
                .sorted(Map.Entry.comparingByKey())
                .map(e -> new AnalyticsS2Dtos.DeptOption(e.getKey(), e.getValue()))
                .toList();

        int qualified = (int) candidates.stream().filter(c -> c.getQualified() != null && c.getQualified() == 1).count();
        long promoted = scopedCases.stream().filter(c -> "PROMOTED".equals(c.getDecisionResult())).count();
        return new AnalyticsS2Dtos.PromotionVO(
                List.of(kpi("plan_count", "晋升方案", "个", plans.size(), "已产生候选的方案"),
                        kpi("candidate_count", "候选人数", "人", candidates.size(), "方案运行结果"),
                        kpi("qualified_rate", "候选达标率", "%", percent(qualified, candidates.size()), "硬条件全部满足"),
                        kpi("review_count", "评审会", "场", reviews.size(), "含草稿/已关闭"),
                        kpi("case_pass_rate", "案例通过率", "%", percent(promoted, scopedCases.size()),
                                year == null ? "历史案例口径" : year + " 年案例"),
                        kpi("simulation_count", "模拟次数", "次", simulations.size(), "晋升适配模拟")),
                planRows, reviewRows, caseTrend, deptOptions, caseYears, year,
                LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")));
    }

    // ---------------- 工具 ----------------

    private List<Employee> scopedEmployees(CurrentUser user) {
        var wrapper = Wrappers.<Employee>lambdaQuery();
        if (user.dataScope() != null && user.dataScope() != 1) {
            wrapper.eq(Employee::getDeptId, user.deptId());
        }
        return employeeMapper.selectList(wrapper);
    }

    private List<KeyPosition> scopedKeyPositions(CurrentUser user) {
        var wrapper = Wrappers.<KeyPosition>lambdaQuery();
        if (user.dataScope() != null && user.dataScope() != 1) {
            wrapper.eq(KeyPosition::getDeptId, user.deptId());
        }
        return keyPositionMapper.selectList(wrapper);
    }

    private List<EmployeeMovement> scopedMovements(CurrentUser user) {
        var wrapper = Wrappers.<EmployeeMovement>lambdaQuery();
        if (user.dataScope() != null && user.dataScope() != 1) {
            wrapper.eq(EmployeeMovement::getToDeptId, user.deptId());
        }
        return movementMapper.selectList(wrapper);
    }

    private List<ChurnWarning> openWarnings(CurrentUser user) {
        var wrapper = Wrappers.<ChurnWarning>lambdaQuery().in(ChurnWarning::getHandleStatus, 0, 1);
        if (user.dataScope() != null && user.dataScope() != 1) {
            wrapper.eq(ChurnWarning::getDeptId, user.deptId());
        }
        return warningMapper.selectList(wrapper);
    }

    private Map<Long, List<SuccessionCandidate>> candidateGroups(List<Long> keyIds) {
        if (keyIds.isEmpty()) {
            return Map.of();
        }
        return candidateMapper.selectList(Wrappers.<SuccessionCandidate>lambdaQuery()
                        .in(SuccessionCandidate::getKeyPositionId, keyIds)
                        .ne(SuccessionCandidate::getStatus, 3))
                .stream().collect(Collectors.groupingBy(SuccessionCandidate::getKeyPositionId));
    }

    private Map<Long, Integer> latestRiskLevels(List<Long> keyIds) {
        if (keyIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, Integer> result = new HashMap<>();
        riskMapper.selectList(Wrappers.<PositionRisk>lambdaQuery()
                        .in(PositionRisk::getKeyPositionId, keyIds)
                        .orderByDesc(PositionRisk::getAssessDate))
                .forEach(r -> result.putIfAbsent(r.getKeyPositionId(), r.getRiskLevel()));
        return result;
    }

    private Map<Long, BigDecimal> latestPerf() {
        Map<Long, BigDecimal> result = new HashMap<>();
        for (PerformanceRecord record : performanceMapper.selectList(Wrappers.<PerformanceRecord>lambdaQuery()
                .eq(PerformanceRecord::getPerfPeriod, "YEAR")
                .orderByDesc(PerformanceRecord::getPerfYear))) {
            result.putIfAbsent(record.getEmployeeId(), record.getScore());
        }
        return result;
    }

    private Map<Long, BigDecimal> latestPotential() {
        Map<Long, BigDecimal> result = new HashMap<>();
        for (PotentialAssessment assessment : potentialMapper.selectList(
                Wrappers.<PotentialAssessment>lambdaQuery().orderByDesc(PotentialAssessment::getAssessYear))) {
            result.putIfAbsent(assessment.getEmployeeId(), assessment.getTotalScore());
        }
        return result;
    }

    private Map<Long, String> departmentNames() {
        return departmentMapper.selectList(null).stream()
                .collect(Collectors.toMap(Department::getId, Department::getDeptName, (a, b) -> a));
    }

    private Map<Long, Position> positionMap() {
        return positionMapper.selectList(null).stream()
                .collect(Collectors.toMap(Position::getId, p -> p, (a, b) -> a));
    }

    private String deptName(Long deptId, CurrentUser user) {
        if (deptId == null) {
            return "全公司";
        }
        return departmentNames().getOrDefault(deptId, "");
    }

    private List<AnalyticsS2Dtos.YearPoint> yearlyFlow(List<Employee> employees) {
        int current = LocalDate.now().getYear();
        Map<Integer, Long> in = employees.stream().filter(e -> e.getHireDate() != null)
                .collect(Collectors.groupingBy(e -> e.getHireDate().getYear(), Collectors.counting()));
        Map<Integer, Long> out = employees.stream().filter(e -> e.getStatus() != null && e.getStatus() == 3
                        && e.getLeaveDate() != null)
                .collect(Collectors.groupingBy(e -> e.getLeaveDate().getYear(), Collectors.counting()));
        List<AnalyticsS2Dtos.YearPoint> points = new ArrayList<>();
        for (int y = current - 4; y <= current; y++) {
            points.add(new AnalyticsS2Dtos.YearPoint(y, in.getOrDefault(y, 0L), out.getOrDefault(y, 0L)));
        }
        return points;
    }

    private List<AnalyticsS2Dtos.Distribution> distribution(List<String> labels) {
        if (labels.isEmpty()) {
            return List.of();
        }
        Map<String, Long> counts = labels.stream()
                .collect(Collectors.groupingBy(s -> s, LinkedHashMap::new, Collectors.counting()));
        long total = labels.size();
        return counts.entrySet().stream()
                .map(e -> new AnalyticsS2Dtos.Distribution(e.getKey(), e.getValue(),
                        percent(e.getValue(), total)))
                .sorted(Comparator.comparing(AnalyticsS2Dtos.Distribution::count).reversed())
                .toList();
    }

    private String ageBand(Employee e) {
        Integer age = age(e);
        if (age == null) return "未知";
        return age < 25 ? "25 岁以下" : age < 30 ? "25~30" : age < 35 ? "30~35" : age < 40 ? "35~40" : "40 岁以上";
    }

    private Integer age(Employee e) {
        return e.getBirthDate() == null ? null
                : (int) ChronoUnit.YEARS.between(e.getBirthDate(), LocalDate.now());
    }

    private String tenureBand(Employee e) {
        BigDecimal years = tenure(e);
        if (years == null) return "未知";
        double v = years.doubleValue();
        return v < 1 ? "1 年以内" : v < 3 ? "1~3 年" : v < 5 ? "3~5 年" : v < 10 ? "5~10 年" : "10 年以上";
    }

    private BigDecimal tenure(Employee e) {
        return e.getHireDate() == null ? null
                : BigDecimal.valueOf(ChronoUnit.DAYS.between(e.getHireDate(), LocalDate.now()) / 365.25)
                .setScale(1, RoundingMode.HALF_UP);
    }

    private String movementTypeLabel(String type) {
        return switch (type == null ? "" : type) {
            case "ONBOARD" -> "入职";
            case "REGULAR" -> "转正";
            case "TRANSFER" -> "调岗";
            case "PROMOTION" -> "晋升";
            case "LEAVE" -> "离职";
            default -> "其他";
        };
    }

    private String sourceLabel(String type) {
        return switch (type == null ? "" : type) {
            case "COURSE" -> "课程";
            case "CERT" -> "认证";
            case "MENTOR" -> "带教";
            default -> "其他";
        };
    }

    private String blank(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }

    /** 看板百分比统一保留 1 位小数。 */
    private BigDecimal percent(long part, long total) {
        return CalcUtil.percent(part, total, 1);
    }

    private AnalyticsS2Dtos.Kpi kpi(String code, String label, String unit, long value, String hint) {
        return new AnalyticsS2Dtos.Kpi(code, label, unit, BigDecimal.valueOf(value), hint);
    }

    private AnalyticsS2Dtos.Kpi kpi(String code, String label, String unit, BigDecimal value, String hint) {
        return new AnalyticsS2Dtos.Kpi(code, label, unit, value, hint);
    }
}

package com.tp.succession.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.tp.archive.entity.Department;
import com.tp.archive.entity.Employee;
import com.tp.archive.entity.Position;
import com.tp.archive.mapper.DepartmentMapper;
import com.tp.archive.mapper.EmployeeMapper;
import com.tp.archive.mapper.PositionMapper;
import com.tp.common.BizException;
import com.tp.common.ScopeHelper;
import com.tp.succession.dto.SuccessionS2Dtos;
import com.tp.succession.entity.ChurnWarning;
import com.tp.succession.entity.KeyPosition;
import com.tp.succession.entity.SuccessionCandidate;
import com.tp.succession.entity.VacancySimulation;
import com.tp.succession.mapper.ChurnWarningMapper;
import com.tp.succession.mapper.KeyPositionMapper;
import com.tp.succession.mapper.SuccessionCandidateMapper;
import com.tp.succession.mapper.VacancySimulationMapper;
import com.tp.system.CurrentUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 继任供给预测与空缺影响模拟。
 *
 * 供给期望 = IMMEDIATE×1.0 + ONE_YEAR×0.6 + TWO_YEAR×0.3
 * 覆盖率 = 供给期望 / 最低储备要求 × 100
 * 空缺影响 = 关键度×30% + 岗位唯一性×25% + 现任流失风险×25% + 储备缺口×20%
 */
@Service
public class SuccessionForecastService {

    private final KeyPositionMapper keyPositionMapper;
    private final SuccessionCandidateMapper candidateMapper;
    private final EmployeeMapper employeeMapper;
    private final PositionMapper positionMapper;
    private final DepartmentMapper departmentMapper;
    private final ChurnWarningMapper warningMapper;
    private final VacancySimulationMapper simulationMapper;

    public SuccessionForecastService(KeyPositionMapper keyPositionMapper,
                                     SuccessionCandidateMapper candidateMapper,
                                     EmployeeMapper employeeMapper,
                                     PositionMapper positionMapper,
                                     DepartmentMapper departmentMapper,
                                     ChurnWarningMapper warningMapper,
                                     VacancySimulationMapper simulationMapper) {
        this.keyPositionMapper = keyPositionMapper;
        this.candidateMapper = candidateMapper;
        this.employeeMapper = employeeMapper;
        this.positionMapper = positionMapper;
        this.departmentMapper = departmentMapper;
        this.warningMapper = warningMapper;
        this.simulationMapper = simulationMapper;
    }

    public List<SuccessionS2Dtos.SupplyRow> supply(CurrentUser user) {
        var wrapper = Wrappers.<KeyPosition>lambdaQuery()
                .eq(KeyPosition::getStatus, 1)
                .orderByDesc(KeyPosition::getCriticalLevel)
                .orderByAsc(KeyPosition::getId);
        ScopeHelper.apply(wrapper, KeyPosition::getDeptId, KeyPosition::getDeptId, user);
        List<KeyPosition> keyPositions = keyPositionMapper.selectList(wrapper);
        if (keyPositions.isEmpty()) {
            return List.of();
        }

        Map<Long, Position> positions = positionMapper.selectList(null).stream()
                .collect(Collectors.toMap(Position::getId, p -> p, (a, b) -> a));
        Map<Long, String> deptNames = departmentNames();
        Map<Long, Map<String, Long>> readiness = candidateReadiness();
        Map<Long, Employee> incumbents = incumbents();
        Map<Long, BigDecimal> incumbentRisk = incumbentRisks();

        return keyPositions.stream().map(kp -> {
            Map<String, Long> count = readiness.getOrDefault(kp.getId(), Map.of());
            long immediate = count.getOrDefault("IMMEDIATE", 0L);
            long oneYear = count.getOrDefault("ONE_YEAR", 0L);
            long twoYear = count.getOrDefault("TWO_YEAR", 0L);
            BigDecimal expected = BigDecimal.valueOf(immediate)
                    .add(BigDecimal.valueOf(oneYear).multiply(BigDecimal.valueOf(0.6)))
                    .add(BigDecimal.valueOf(twoYear).multiply(BigDecimal.valueOf(0.3)))
                    .setScale(2, RoundingMode.HALF_UP);
            int reserve = kp.getMinReserve() == null ? 1 : kp.getMinReserve();
            BigDecimal coverage = expected.compareTo(BigDecimal.ZERO) <= 0
                    ? BigDecimal.ZERO
                    : expected.divide(BigDecimal.valueOf(reserve), 4, RoundingMode.HALF_UP)
                    .multiply(BigDecimal.valueOf(100)).setScale(1, RoundingMode.HALF_UP);
            if (coverage.compareTo(BigDecimal.valueOf(999)) > 0) {
                coverage = BigDecimal.valueOf(999);
            }
            BigDecimal gap = BigDecimal.valueOf(reserve).subtract(expected);
            if (gap.compareTo(BigDecimal.ZERO) < 0) {
                gap = BigDecimal.ZERO;
            }
            Position position = positions.get(kp.getPositionId());
            Employee incumbent = incumbents.get(kp.getId());
            return new SuccessionS2Dtos.SupplyRow(
                    kp.getId(), kp.getPositionId(), position == null ? "未知岗位" : position.getPositionName(),
                    kp.getDeptId(), deptNames.getOrDefault(kp.getDeptId(), ""), kp.getCriticalLevel(),
                    reserve, immediate, oneYear, twoYear, expected, coverage,
                    gap.setScale(1, RoundingMode.HALF_UP),
                    incumbent == null ? "—" : incumbent.getName(),
                    incumbentRisk.getOrDefault(kp.getId(), BigDecimal.ZERO));
        }).sorted((a, b) -> a.coverage().compareTo(b.coverage())).toList();
    }

    @Transactional
    public List<SuccessionS2Dtos.VacancyVO> simulate(SuccessionS2Dtos.VacancyRequest req, CurrentUser user) {
        var wrapper = Wrappers.<KeyPosition>lambdaQuery()
                .eq(KeyPosition::getStatus, 1)
                .eq(req != null && req.keyPositionId() != null, KeyPosition::getId,
                        req == null ? null : req.keyPositionId());
        ScopeHelper.apply(wrapper, KeyPosition::getDeptId, KeyPosition::getDeptId, user);
        List<KeyPosition> keyPositions = keyPositionMapper.selectList(wrapper);
        if (keyPositions.isEmpty()) {
            throw new BizException(404, "没有可模拟的关键岗位");
        }

        Map<Long, Position> positions = positionMapper.selectList(null).stream()
                .collect(Collectors.toMap(Position::getId, p -> p, (a, b) -> a));
        Map<String, Long> nameCount = positions.values().stream()
                .collect(Collectors.groupingBy(Position::getPositionName, Collectors.counting()));
        Map<Long, Map<String, Long>> readiness = candidateReadiness();
        Map<Long, Employee> incumbents = incumbents();
        Map<Long, BigDecimal> incumbentRisk = incumbentRisks();
        Map<Long, String> deptNames = departmentNames();
        String scenario = req == null || !org.springframework.util.StringUtils.hasText(req.scenario())
                ? "IMMEDIATE" : req.scenario();
        String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));

        int index = 0;
        for (KeyPosition kp : keyPositions) {
            Map<String, Long> count = readiness.getOrDefault(kp.getId(), Map.of());
            long immediate = count.getOrDefault("IMMEDIATE", 0L);
            long oneYear = count.getOrDefault("ONE_YEAR", 0L);
            long twoYear = count.getOrDefault("TWO_YEAR", 0L);
            BigDecimal expected = BigDecimal.valueOf(immediate)
                    .add(BigDecimal.valueOf(oneYear).multiply(BigDecimal.valueOf(0.6)))
                    .add(BigDecimal.valueOf(twoYear).multiply(BigDecimal.valueOf(0.3)));
            int reserve = kp.getMinReserve() == null ? 1 : kp.getMinReserve();
            BigDecimal coverage = expected.compareTo(BigDecimal.ZERO) <= 0 ? BigDecimal.ZERO
                    : expected.divide(BigDecimal.valueOf(reserve), 4, RoundingMode.HALF_UP)
                    .multiply(BigDecimal.valueOf(100));
            BigDecimal reserveGap = BigDecimal.valueOf(100).subtract(coverage.min(BigDecimal.valueOf(100)));

            Position position = positions.get(kp.getPositionId());
            String positionName = position == null ? "未知岗位" : position.getPositionName();
            BigDecimal uniqueness = BigDecimal.valueOf(nameCount.getOrDefault(positionName, 1L) <= 1 ? 100
                    : nameCount.get(positionName) == 2 ? 70 : 40);
            int critical = kp.getCriticalLevel() == null ? 1 : kp.getCriticalLevel();
            BigDecimal criticalScore = BigDecimal.valueOf(switch (critical) {
                case 3 -> 100;
                case 2 -> 70;
                default -> 40;
            });
            BigDecimal risk = incumbentRisk.getOrDefault(kp.getId(), BigDecimal.ZERO);
            BigDecimal impact = criticalScore.multiply(BigDecimal.valueOf(0.3))
                    .add(uniqueness.multiply(BigDecimal.valueOf(0.25)))
                    .add(risk.multiply(BigDecimal.valueOf(0.25)))
                    .add(reserveGap.multiply(BigDecimal.valueOf(0.2)))
                    .setScale(2, RoundingMode.HALF_UP);
            int level = impact.compareTo(BigDecimal.valueOf(75)) >= 0 ? 3
                    : impact.compareTo(BigDecimal.valueOf(50)) >= 0 ? 2 : 1;

            VacancySimulation simulation = new VacancySimulation();
            simulation.setSimulationNo("VS" + stamp + String.format("%03d", index++));
            simulation.setKeyPositionId(kp.getId());
            simulation.setPositionId(kp.getPositionId());
            simulation.setDeptId(kp.getDeptId());
            simulation.setPositionName(positionName);
            simulation.setCriticalLevel(critical);
            Employee incumbent = incumbents.get(kp.getId());
            simulation.setIncumbentId(incumbent == null ? null : incumbent.getId());
            simulation.setIncumbentName(incumbent == null ? null : incumbent.getName());
            simulation.setIncumbentRisk(risk);
            simulation.setUniquenessScore(uniqueness);
            simulation.setReserveGapScore(reserveGap.setScale(2, RoundingMode.HALF_UP));
            simulation.setImpactScore(impact);
            simulation.setImpactLevel(level);
            simulation.setScenario(scenario);
            simulation.setSimulateDate(LocalDate.now());
            simulation.setAffectedDesc("影响 " + deptNames.getOrDefault(kp.getDeptId(), "")
                    + " 的 " + positionName + " 岗位");
            simulation.setSuggestion(level == 3
                    ? "立即启动继任沟通，同步外部寻访，设置 30 天过渡方案"
                    : level == 2
                    ? "优先内部继任，6 个月内完成培养与交接，外部渠道保持热备"
                    : "内部轮岗过渡即可，保留继任候选并年度复盘");
            simulationMapper.insert(simulation);
        }

        // 本轮插入后按影响分倒序返回
        List<VacancySimulation> created = simulationMapper.selectList(Wrappers.<VacancySimulation>lambdaQuery()
                .likeRight(VacancySimulation::getSimulationNo, "VS" + stamp)
                .orderByDesc(VacancySimulation::getImpactScore));
        return created.stream().map(s -> returnVO(s, deptNames)).toList();
    }

    public List<SuccessionS2Dtos.VacancyVO> vacancies(CurrentUser user) {
        var wrapper = Wrappers.<VacancySimulation>lambdaQuery()
                .orderByDesc(VacancySimulation::getSimulateDate)
                .orderByDesc(VacancySimulation::getId);
        ScopeHelper.apply(wrapper, VacancySimulation::getDeptId, VacancySimulation::getDeptId, user);
        Map<Long, String> deptNames = departmentNames();
        return simulationMapper.selectList(wrapper).stream()
                .map(s -> returnVO(s, deptNames)).toList();
    }

    // ---------- 内部 ----------

    private Map<Long, Map<String, Long>> candidateReadiness() {
        return candidateMapper.selectList(Wrappers.<SuccessionCandidate>lambdaQuery()
                        .ne(SuccessionCandidate::getStatus, 3))
                .stream().collect(Collectors.groupingBy(SuccessionCandidate::getKeyPositionId,
                        Collectors.groupingBy(c -> c.getReadiness() == null ? "ONE_YEAR" : c.getReadiness(),
                                Collectors.counting())));
    }

    /** 每个关键岗位取一名现任（同岗位员工按 id 最小）。 */
    private Map<Long, Employee> incumbents() {
        List<Employee> employees = employeeMapper.selectList(Wrappers.<Employee>lambdaQuery()
                .ne(Employee::getStatus, 3).orderByAsc(Employee::getId));
        Map<Long, Employee> firstByPosition = new LinkedHashMap<>();
        for (Employee employee : employees) {
            firstByPosition.putIfAbsent(employee.getPositionId(), employee);
        }
        return keyPositionMapper.selectList(Wrappers.<KeyPosition>lambdaQuery()
                        .eq(KeyPosition::getStatus, 1)).stream()
                .filter(kp -> firstByPosition.containsKey(kp.getPositionId()))
                .collect(Collectors.toMap(KeyPosition::getId,
                        kp -> firstByPosition.get(kp.getPositionId()), (a, b) -> a));
    }

    /** 现任最近一条预警风险分。 */
    private Map<Long, BigDecimal> incumbentRisks() {
        Map<Long, Employee> incumbents = incumbents();
        Map<Long, BigDecimal> result = new HashMap<>();
        for (Map.Entry<Long, Employee> entry : incumbents.entrySet()) {
            ChurnWarning warning = warningMapper.selectOne(Wrappers.<ChurnWarning>lambdaQuery()
                    .eq(ChurnWarning::getEmployeeId, entry.getValue().getId())
                    .orderByDesc(ChurnWarning::getWarningTime)
                    .orderByDesc(ChurnWarning::getId)
                    .last("LIMIT 1"));
            result.put(entry.getKey(), warning == null || warning.getRiskScore() == null
                    ? BigDecimal.ZERO : warning.getRiskScore());
        }
        return result;
    }

    private Map<Long, String> departmentNames() {
        return departmentMapper.selectList(null).stream()
                .collect(Collectors.toMap(Department::getId, Department::getDeptName, (a, b) -> a));
    }

    private SuccessionS2Dtos.VacancyVO returnVO(VacancySimulation s, Map<Long, String> deptNames) {
        return new SuccessionS2Dtos.VacancyVO(
                s.getId(), s.getSimulationNo(), s.getKeyPositionId(), s.getPositionId(),
                s.getPositionName(), s.getDeptId(), deptNames.getOrDefault(s.getDeptId(), ""),
                s.getCriticalLevel(), s.getIncumbentName(), s.getIncumbentRisk(),
                s.getUniquenessScore(), s.getReserveGapScore(), s.getImpactScore(),
                s.getImpactLevel(), s.getScenario(), s.getSimulateDate(),
                s.getAffectedDesc(), s.getSuggestion());
    }
}

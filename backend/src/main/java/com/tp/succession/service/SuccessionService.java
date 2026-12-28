package com.tp.succession.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.tp.archive.entity.Department;
import com.tp.archive.entity.Employee;
import com.tp.archive.entity.EmployeeSkill;
import com.tp.archive.entity.PerformanceRecord;
import com.tp.archive.entity.Position;
import com.tp.archive.entity.PotentialAssessment;
import com.tp.archive.entity.Skill;
import com.tp.archive.mapper.DepartmentMapper;
import com.tp.archive.mapper.EmployeeMapper;
import com.tp.archive.mapper.EmployeeSkillMapper;
import com.tp.archive.mapper.PerformanceRecordMapper;
import com.tp.archive.mapper.PositionMapper;
import com.tp.archive.mapper.PotentialAssessmentMapper;
import com.tp.archive.mapper.SkillMapper;
import com.tp.common.BizException;
import com.tp.common.ExcelExport;
import com.tp.succession.dto.RiskExcelRow;
import com.tp.succession.dto.SuccessionCandidateExcelRow;
import com.tp.succession.dto.SuccessionDtos.CandidateLogVO;
import com.tp.succession.dto.SuccessionDtos.CandidateVO;
import com.tp.succession.dto.SuccessionDtos.CompetencyItem;
import com.tp.succession.dto.SuccessionDtos.CompetencyVO;
import com.tp.succession.dto.SuccessionDtos.GenerateResult;
import com.tp.succession.dto.SuccessionDtos.KeyPositionSaveRequest;
import com.tp.succession.dto.SuccessionDtos.KeyPositionVO;
import com.tp.succession.dto.SuccessionDtos.RiskAssessResult;
import com.tp.succession.dto.SuccessionDtos.RiskVO;
import com.tp.succession.entity.KeyPosition;
import com.tp.succession.entity.PositionCompetency;
import com.tp.succession.entity.PositionRisk;
import com.tp.succession.entity.SuccessionCandidate;
import com.tp.succession.entity.SuccessionCandidateLog;
import com.tp.succession.entity.SuccessionPlan;
import com.tp.succession.entity.SuccessionPlanCandidate;
import com.tp.succession.mapper.KeyPositionMapper;
import com.tp.succession.mapper.PositionCompetencyMapper;
import com.tp.succession.mapper.PositionRiskMapper;
import com.tp.succession.mapper.SuccessionCandidateLogMapper;
import com.tp.succession.mapper.SuccessionCandidateMapper;
import com.tp.succession.mapper.SuccessionPlanCandidateMapper;
import com.tp.succession.mapper.SuccessionPlanMapper;
import com.tp.system.CurrentUser;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 梯队规划：关键岗位、胜任力、继任候选排序、岗位风险评估。
 *
 * 候选得分 = 技能匹配 40% + 绩效 30% + 潜力 30%。
 * 数据缺失时绩效/潜力按 60 分中性值处理，避免新人被一票否决。
 */
@Service
public class SuccessionService {

    private static final BigDecimal W_MATCH = BigDecimal.valueOf(0.4);
    private static final BigDecimal W_PERF = BigDecimal.valueOf(0.3);
    private static final BigDecimal W_POTENTIAL = BigDecimal.valueOf(0.3);
    private static final BigDecimal NEUTRAL = BigDecimal.valueOf(60);

    /** 候选状态：1 候选 / 2 已确认 / 3 淘汰。淘汰者不参与空缺与储备计算。 */
    private static final int STATUS_CANDIDATE = 1;
    private static final int STATUS_CONFIRMED = 2;
    private static final int STATUS_REJECTED = 3;

    /** 培养计划内候选的状态：4 淘汰（与 succession_plan_candidate.status 注释一致）。 */
    private static final int PLAN_CANDIDATE_REJECTED = 4;

    private final KeyPositionMapper keyPositionMapper;
    private final PositionCompetencyMapper competencyMapper;
    private final SuccessionCandidateMapper candidateMapper;
    private final SuccessionCandidateLogMapper candidateLogMapper;
    private final SuccessionPlanMapper planMapper;
    private final SuccessionPlanCandidateMapper planCandidateMapper;
    private final PositionRiskMapper riskMapper;

    private final PositionMapper positionMapper;
    private final DepartmentMapper departmentMapper;
    private final EmployeeMapper employeeMapper;
    private final EmployeeSkillMapper employeeSkillMapper;
    private final SkillMapper skillMapper;
    private final PerformanceRecordMapper performanceRecordMapper;
    private final PotentialAssessmentMapper potentialMapper;

    public SuccessionService(KeyPositionMapper keyPositionMapper,
                             PositionCompetencyMapper competencyMapper,
                             SuccessionCandidateMapper candidateMapper,
                             SuccessionCandidateLogMapper candidateLogMapper,
                             SuccessionPlanMapper planMapper,
                             SuccessionPlanCandidateMapper planCandidateMapper,
                             PositionRiskMapper riskMapper,
                             PositionMapper positionMapper,
                             DepartmentMapper departmentMapper,
                             EmployeeMapper employeeMapper,
                             EmployeeSkillMapper employeeSkillMapper,
                             SkillMapper skillMapper,
                             PerformanceRecordMapper performanceRecordMapper,
                             PotentialAssessmentMapper potentialMapper) {
        this.keyPositionMapper = keyPositionMapper;
        this.competencyMapper = competencyMapper;
        this.candidateMapper = candidateMapper;
        this.candidateLogMapper = candidateLogMapper;
        this.planMapper = planMapper;
        this.planCandidateMapper = planCandidateMapper;
        this.riskMapper = riskMapper;
        this.positionMapper = positionMapper;
        this.departmentMapper = departmentMapper;
        this.employeeMapper = employeeMapper;
        this.employeeSkillMapper = employeeSkillMapper;
        this.skillMapper = skillMapper;
        this.performanceRecordMapper = performanceRecordMapper;
        this.potentialMapper = potentialMapper;
    }

    public List<KeyPositionVO> list(CurrentUser user) {
        var wrapper = Wrappers.<KeyPosition>lambdaQuery().orderByDesc(KeyPosition::getCriticalLevel);
        if (user.dataScope() != null && user.dataScope() != 1) {
            wrapper.eq(KeyPosition::getDeptId, user.deptId());
        }
        List<KeyPosition> positions = keyPositionMapper.selectList(wrapper);
        if (positions.isEmpty()) {
            return List.of();
        }

        Map<Long, Position> positionMap = positionMapper.selectBatchIds(
                        positions.stream().map(KeyPosition::getPositionId).distinct().toList())
                .stream().collect(Collectors.toMap(Position::getId, p -> p));
        Map<Long, String> deptNames = departmentMapper.selectList(null).stream()
                .collect(Collectors.toMap(Department::getId, Department::getDeptName));
        List<Employee> employees = employeeMapper.selectList(Wrappers.<Employee>lambdaQuery()
                .eq(Employee::getStatus, 1)
                .in(Employee::getPositionId, positions.stream().map(KeyPosition::getPositionId).toList()));
        Map<Long, Employee> incumbents = employees.stream()
                .collect(Collectors.toMap(Employee::getPositionId, e -> e, (a, b) -> a));

        List<SuccessionCandidate> candidates = candidateMapper.selectList(
                Wrappers.<SuccessionCandidate>lambdaQuery()
                        .in(SuccessionCandidate::getKeyPositionId, positions.stream().map(KeyPosition::getId).toList()));
        Map<Long, List<SuccessionCandidate>> candidateMap = candidates.stream()
                .collect(Collectors.groupingBy(SuccessionCandidate::getKeyPositionId));

        Map<Long, Integer> riskLevels = latestRiskLevels(positions.stream().map(KeyPosition::getId).toList());

        return positions.stream().map(kp -> {
            Position position = positionMap.get(kp.getPositionId());
            Employee incumbent = incumbents.get(kp.getPositionId());
            List<SuccessionCandidate> list = candidateMap.getOrDefault(kp.getId(), List.of());
            int inPool = countByStatus(list, STATUS_CANDIDATE);
            int confirmed = countByStatus(list, STATUS_CONFIRMED);
            int rejected = countByStatus(list, STATUS_REJECTED);
            // 淘汰候选不再代表"可用储备"，最高分只在有效候选里取
            BigDecimal best = list.stream()
                    .filter(c -> !isRejected(c))
                    .map(SuccessionCandidate::getTotalScore)
                    .filter(Objects::nonNull)
                    .max(Comparator.naturalOrder()).orElse(null);
            return new KeyPositionVO(
                    kp.getId(), kp.getPositionId(),
                    position == null ? "未知岗位" : position.getPositionName(),
                    position == null ? "" : position.getPositionLevel(),
                    kp.getDeptId(), deptNames.getOrDefault(kp.getDeptId(), ""),
                    incumbent == null ? null : incumbent.getId(),
                    incumbent == null ? "空缺" : incumbent.getName(),
                    kp.getCriticalLevel(), kp.getMinReserve(), kp.getImpactDesc(),
                    inPool, confirmed, rejected, best, riskLevels.get(kp.getId()));
        }).toList();
    }

    public Map<Long, Integer> latestRiskLevels(List<Long> keyPositionIds) {
        List<PositionRisk> risks = riskMapper.selectList(Wrappers.<PositionRisk>lambdaQuery()
                .in(PositionRisk::getKeyPositionId, keyPositionIds)
                .orderByDesc(PositionRisk::getAssessDate));
        Map<Long, Integer> result = new HashMap<>();
        for (PositionRisk risk : risks) {
            result.putIfAbsent(risk.getKeyPositionId(), risk.getRiskLevel());
        }
        return result;
    }

    public Long create(KeyPositionSaveRequest req, CurrentUser user) {
        Long exists = keyPositionMapper.selectCount(Wrappers.<KeyPosition>lambdaQuery()
                .eq(KeyPosition::getPositionId, req.positionId()));
        if (exists != null && exists > 0) {
            throw new BizException(2401, "该岗位已在关键岗位列表中");
        }
        Position position = positionMapper.selectById(req.positionId());
        if (position == null) {
            throw new BizException(2402, "岗位不存在");
        }
        KeyPosition kp = new KeyPosition();
        kp.setPositionId(position.getId());
        kp.setDeptId(position.getDeptId());
        kp.setCriticalLevel(req.criticalLevel());
        kp.setMinReserve(req.minReserve() == null ? 1 : req.minReserve());
        kp.setImpactDesc(req.impactDesc());
        kp.setStatus(1);
        keyPositionMapper.insert(kp);
        return kp.getId();
    }

    public void update(Long id, KeyPositionSaveRequest req) {
        KeyPosition kp = new KeyPosition();
        kp.setId(id);
        kp.setCriticalLevel(req.criticalLevel());
        kp.setMinReserve(req.minReserve());
        kp.setImpactDesc(req.impactDesc());
        keyPositionMapper.updateById(kp);
    }

    @Transactional
    public void delete(Long id) {
        keyPositionMapper.deleteById(id);
        candidateMapper.deleteByKeyPosition(id);
        candidateLogMapper.deleteByKeyPosition(id);
        // 岗位没了，挂在它下面的培养计划（含计划内候选）也没有意义
        List<Long> planIds = planMapper.selectList(Wrappers.<SuccessionPlan>lambdaQuery()
                        .eq(SuccessionPlan::getKeyPositionId, id))
                .stream().map(SuccessionPlan::getId).toList();
        if (!planIds.isEmpty()) {
            planCandidateMapper.delete(Wrappers.<SuccessionPlanCandidate>lambdaQuery()
                    .in(SuccessionPlanCandidate::getPlanId, planIds));
            planMapper.delete(Wrappers.<SuccessionPlan>lambdaQuery()
                    .in(SuccessionPlan::getId, planIds));
        }
    }

    public List<CompetencyVO> competencies(Long keyPositionId, CurrentUser user) {
        KeyPosition kp = require(keyPositionId);
        assertDeptScope(kp, user);
        List<PositionCompetency> list = competencyMapper.selectList(
                Wrappers.<PositionCompetency>lambdaQuery().eq(PositionCompetency::getPositionId, kp.getPositionId()));
        if (list.isEmpty()) {
            return List.of();
        }
        Map<Long, Skill> skills = skillMapper.selectBatchIds(
                        list.stream().map(PositionCompetency::getSkillId).toList())
                .stream().collect(Collectors.toMap(Skill::getId, s -> s));
        return list.stream()
                .map(c -> new CompetencyVO(c.getId(), c.getSkillId(),
                        skills.containsKey(c.getSkillId()) ? skills.get(c.getSkillId()).getSkillName() : "已删除技能",
                        c.getRequiredLevel(), c.getWeight()))
                .toList();
    }

    @Transactional
    public void saveCompetencies(Long keyPositionId, List<CompetencyItem> items) {
        KeyPosition kp = require(keyPositionId);
        competencyMapper.deleteByPosition(kp.getPositionId());
        if (items == null) {
            return;
        }
        for (CompetencyItem item : items) {
            PositionCompetency c = new PositionCompetency();
            c.setPositionId(kp.getPositionId());
            c.setSkillId(item.skillId());
            c.setRequiredLevel(item.requiredLevel());
            c.setWeight(item.weight() == null ? BigDecimal.valueOf(20) : item.weight());
            competencyMapper.insert(c);
        }
    }

    @Transactional
    public GenerateResult generate(Long keyPositionId, CurrentUser user) {
        KeyPosition kp = require(keyPositionId);
        assertDeptScope(kp, user);

        Position position = positionMapper.selectById(kp.getPositionId());
        List<PositionCompetency> competencies = competencyMapper.selectList(
                Wrappers.<PositionCompetency>lambdaQuery().eq(PositionCompetency::getPositionId, kp.getPositionId()));
        if (competencies.isEmpty()) {
            throw new BizException(2403, "请先配置该岗位的胜任力要求");
        }
        Map<Long, String> skillNames = skillMapper.selectList(null).stream()
                .collect(Collectors.toMap(Skill::getId, Skill::getSkillName));

        Employee incumbent = employeeMapper.selectOne(Wrappers.<Employee>lambdaQuery()
                .eq(Employee::getPositionId, kp.getPositionId())
                .eq(Employee::getStatus, 1)
                .last("LIMIT 1"));

        List<Employee> pool = employeeMapper.selectList(Wrappers.<Employee>lambdaQuery()
                .eq(Employee::getDeptId, kp.getDeptId())
                .eq(Employee::getStatus, 1)
                .ne(incumbent != null, Employee::getId, incumbent == null ? null : incumbent.getId())
                .last("LIMIT 200"));
        if (pool.isEmpty()) {
            throw new BizException(2404, "该部门暂无可评估的在职员工");
        }

        List<Long> employeeIds = pool.stream().map(Employee::getId).toList();
        Map<Long, Map<Long, Integer>> skillLevels = employeeSkillMapper.selectList(
                        Wrappers.<EmployeeSkill>lambdaQuery().in(EmployeeSkill::getEmployeeId, employeeIds))
                .stream()
                .collect(Collectors.groupingBy(EmployeeSkill::getEmployeeId,
                        Collectors.toMap(EmployeeSkill::getSkillId, EmployeeSkill::getSkillLevel, (a, b) -> a)));

        Map<Long, BigDecimal> perfScores = latestPerformance(employeeIds);
        Map<Long, BigDecimal> potentialScores = latestPotential(employeeIds);
        Map<Long, String> deptNames = departmentMapper.selectList(null).stream()
                .collect(Collectors.toMap(Department::getId, Department::getDeptName));

        List<SuccessionCandidate> scored = new ArrayList<>();
        for (Employee employee : pool) {
            Map<Long, Integer> levels = skillLevels.getOrDefault(employee.getId(), Map.of());
            double weightedSum = 0;
            double weightTotal = 0;
            List<String> gaps = new ArrayList<>();
            for (PositionCompetency competency : competencies) {
                int actual = levels.getOrDefault(competency.getSkillId(), 0);
                int required = competency.getRequiredLevel() == null ? 1 : competency.getRequiredLevel();
                double ratio = Math.min(1.0, actual * 1.0 / required);
                double weight = competency.getWeight() == null ? 20 : competency.getWeight().doubleValue();
                weightedSum += ratio * weight;
                weightTotal += weight;
                if (actual < required) {
                    gaps.add(skillNames.getOrDefault(competency.getSkillId(), "技能")
                            + "(需" + required + "/现" + actual + ")");
                }
            }
            BigDecimal match = weightTotal == 0 ? BigDecimal.ZERO
                    : BigDecimal.valueOf(weightedSum / weightTotal * 100).setScale(2, RoundingMode.HALF_UP);
            BigDecimal perf = perfScores.getOrDefault(employee.getId(), NEUTRAL);
            BigDecimal potential = potentialScores.getOrDefault(employee.getId(), NEUTRAL);
            BigDecimal total = match.multiply(W_MATCH)
                    .add(perf.multiply(W_PERF))
                    .add(potential.multiply(W_POTENTIAL))
                    .setScale(2, RoundingMode.HALF_UP);

            SuccessionCandidate candidate = new SuccessionCandidate();
            candidate.setKeyPositionId(keyPositionId);
            candidate.setCandidateId(employee.getId());
            candidate.setDeptId(kp.getDeptId());
            candidate.setMatchScore(match);
            candidate.setPerfScore(perf);
            candidate.setPotentialScore(potential);
            candidate.setTotalScore(total);
            candidate.setReadiness(total.compareTo(BigDecimal.valueOf(80)) >= 0 ? "IMMEDIATE"
                    : total.compareTo(BigDecimal.valueOf(65)) >= 0 ? "ONE_YEAR" : "TWO_YEAR");
            candidate.setReason("匹配 " + match + "；绩效 " + perf + "；潜力 " + potential
                    + (gaps.isEmpty() ? "；无明显技能缺口" : "；缺口：" + String.join("、", gaps.subList(0, Math.min(2, gaps.size())))));
            candidate.setStatus(1);
            scored.add(candidate);
        }

        scored.sort(Comparator.comparing(SuccessionCandidate::getTotalScore).reversed());
        // 先读取现有候选池的人工结论，再整组重建；避免重建后丢失"已确认 / 已淘汰"
        Map<Long, Integer> manualStatus = candidateMapper.selectList(
                        Wrappers.<SuccessionCandidate>lambdaQuery()
                                .eq(SuccessionCandidate::getKeyPositionId, keyPositionId))
                .stream()
                .filter(c -> c.getStatus() != null && c.getStatus() != STATUS_CANDIDATE)
                .collect(Collectors.toMap(SuccessionCandidate::getCandidateId, SuccessionCandidate::getStatus));
        List<SuccessionCandidate> top = scored.subList(0, Math.min(10, scored.size()));

        // 人工结论优先：重新生成候选池不覆盖已确认 / 已淘汰状态，
        // 否则"点一次生成"就会把答辩现场确认过的接班人全部重置回候选。
        int keptConfirmed = 0;
        int keptRejected = 0;
        for (SuccessionCandidate candidate : top) {
            Integer previous = manualStatus.get(candidate.getCandidateId());
            if (previous == null) {
                continue;
            }
            candidate.setStatus(previous);
            if (previous == STATUS_CONFIRMED) {
                keptConfirmed++;
            } else if (previous == STATUS_REJECTED) {
                keptRejected++;
            }
        }

        candidateMapper.deleteByKeyPosition(keyPositionId);
        int rank = 1;
        for (SuccessionCandidate candidate : top) {
            candidate.setRankNo(rank++);
            candidateMapper.insert(candidate);
        }

        BigDecimal best = scored.isEmpty() ? BigDecimal.ZERO : scored.get(0).getTotalScore();
        String message = "已按 技能40%/绩效30%/潜力30% 生成 " + top.size() + " 名候选"
                + (keptConfirmed + keptRejected > 0
                ? "；保留既有结论：已确认 " + keptConfirmed + " 人、已淘汰 " + keptRejected + " 人"
                : "");
        return new GenerateResult(top.size(), best, message, keptConfirmed, keptRejected);
    }

    public List<CandidateVO> candidates(Long keyPositionId, CurrentUser user) {
        KeyPosition kp = require(keyPositionId);
        assertDeptScope(kp, user);
        List<SuccessionCandidate> list = candidateMapper.selectList(Wrappers.<SuccessionCandidate>lambdaQuery()
                .eq(SuccessionCandidate::getKeyPositionId, keyPositionId)
                .orderByAsc(SuccessionCandidate::getRankNo));
        if (list.isEmpty()) {
            return List.of();
        }
        Map<Long, Employee> employees = employeeMapper.selectBatchIds(
                        list.stream().map(SuccessionCandidate::getCandidateId).toList())
                .stream().collect(Collectors.toMap(Employee::getId, e -> e));
        Map<Long, Position> positions = positionMapper.selectBatchIds(
                        employees.values().stream().map(Employee::getPositionId).distinct().toList())
                .stream().collect(Collectors.toMap(Position::getId, p -> p));
        Map<Long, String> deptNames = departmentMapper.selectList(null).stream()
                .collect(Collectors.toMap(Department::getId, Department::getDeptName));

        return list.stream().map(c -> {
            Employee employee = employees.get(c.getCandidateId());
            Position position = employee == null ? null : positions.get(employee.getPositionId());
            return new CandidateVO(
                    c.getCandidateId(),
                    employee == null ? "已离职员工" : employee.getName(),
                    employee == null ? "" : deptNames.getOrDefault(employee.getDeptId(), ""),
                    position == null ? "" : position.getPositionName(),
                    c.getMatchScore(), c.getPerfScore(), c.getPotentialScore(), c.getTotalScore(),
                    c.getReadiness(), c.getRankNo(), c.getReason(), c.getStatus());
        }).toList();
    }

    public void exportCandidates(Long keyPositionId, CurrentUser user, HttpServletResponse response) {
        List<SuccessionCandidateExcelRow> rows = candidates(keyPositionId, user).stream().map(c -> {
            SuccessionCandidateExcelRow row = new SuccessionCandidateExcelRow();
            row.setRankNo(c.rankNo());
            row.setName(c.name());
            row.setDeptName(c.deptName());
            row.setPositionName(c.positionName());
            row.setMatchScore(c.matchScore());
            row.setPerfScore(c.perfScore());
            row.setPotentialScore(c.potentialScore());
            row.setTotalScore(c.totalScore());
            row.setReadiness(readinessText(c.readiness()));
            row.setStatus(statusText(c.status()));
            row.setReason(c.reason());
            return row;
        }).toList();
        ExcelExport.write(response, rows, SuccessionCandidateExcelRow.class, "继任候选名单");
    }

    /**
     * 候选状态流转：1 候选 / 2 已确认 / 3 淘汰。
     * 淘汰必须写原因（进入审计），每次流转都写一条只增不改的流水。
     */
    @Transactional
    public void updateCandidateStatus(Long keyPositionId, Long candidateId, Integer status,
                                      String remark, CurrentUser user) {
        KeyPosition kp = require(keyPositionId);
        assertDeptScope(kp, user);
        if (status == null || status < STATUS_CANDIDATE || status > STATUS_REJECTED) {
            throw new BizException(2406, "候选状态只能是 1 候选 / 2 已确认 / 3 淘汰");
        }
        SuccessionCandidate candidate = candidateMapper.selectOne(Wrappers.<SuccessionCandidate>lambdaQuery()
                .eq(SuccessionCandidate::getKeyPositionId, keyPositionId)
                .eq(SuccessionCandidate::getCandidateId, candidateId));
        if (candidate == null) {
            throw new BizException(2407, "候选人不在该岗位的候选池中");
        }
        int previous = candidate.getStatus() == null ? STATUS_CANDIDATE : candidate.getStatus();
        if (previous == status) {
            throw new BizException(2408, "该候选人已是「" + statusText(status) + "」状态");
        }
        String trimmed = remark == null ? null : remark.trim();
        if (status == STATUS_REJECTED && (trimmed == null || trimmed.isEmpty())) {
            throw new BizException(2409, "淘汰候选人必须填写原因");
        }

        candidate.setStatus(status);
        candidateMapper.updateById(candidate);

        SuccessionCandidateLog log = new SuccessionCandidateLog();
        log.setKeyPositionId(keyPositionId);
        log.setCandidateId(candidateId);
        log.setFromStatus(previous);
        log.setToStatus(status);
        log.setAction(actionText(previous, status));
        log.setRemark(trimmed);
        log.setOperatorId(user.id());
        candidateLogMapper.insert(log);

        // 淘汰后不再对该人做培养：把该岗位培养计划里此人的候选行置为「淘汰」，恢复候选时需重新加回计划
        if (status == STATUS_REJECTED) {
            List<Long> planIds = planMapper.selectList(Wrappers.<SuccessionPlan>lambdaQuery()
                            .eq(SuccessionPlan::getKeyPositionId, keyPositionId))
                    .stream().map(SuccessionPlan::getId).toList();
            if (!planIds.isEmpty()) {
                planCandidateMapper.update(null, Wrappers.<SuccessionPlanCandidate>lambdaUpdate()
                        .set(SuccessionPlanCandidate::getStatus, PLAN_CANDIDATE_REJECTED)
                        .in(SuccessionPlanCandidate::getPlanId, planIds)
                        .eq(SuccessionPlanCandidate::getEmployeeId, candidateId));
            }
        }
    }

    /** 某位候选人的流转流水，按时间倒序；同样受部门数据范围约束。 */
    public List<CandidateLogVO> candidateLogs(Long keyPositionId, Long candidateId, CurrentUser user) {
        KeyPosition kp = require(keyPositionId);
        assertDeptScope(kp, user);
        return candidateLogMapper.selectList(Wrappers.<SuccessionCandidateLog>lambdaQuery()
                        .eq(SuccessionCandidateLog::getKeyPositionId, keyPositionId)
                        .eq(SuccessionCandidateLog::getCandidateId, candidateId)
                        .orderByDesc(SuccessionCandidateLog::getId))
                .stream()
                .map(l -> new CandidateLogVO(l.getId(), l.getAction(), l.getFromStatus(), l.getToStatus(),
                        l.getRemark(), l.getOperatorId(), l.getCreateTime()))
                .toList();
    }

    private String actionText(int from, int to) {
        if (to == STATUS_CONFIRMED) {
            return "确认接班";
        }
        if (to == STATUS_REJECTED) {
            return "淘汰";
        }
        return from == STATUS_REJECTED ? "恢复候选" : "取消确认";
    }

    private String statusText(Integer status) {
        if (status == null) {
            return "";
        }
        return switch (status) {
            case STATUS_CONFIRMED -> "已确认";
            case STATUS_REJECTED -> "已淘汰";
            default -> "候选";
        };
    }

    private String readinessText(String readiness) {
        if ("IMMEDIATE".equals(readiness)) {
            return "立即可接班";
        }
        if ("ONE_YEAR".equals(readiness)) {
            return "一年内可接班";
        }
        if ("TWO_YEAR".equals(readiness)) {
            return "两年内可接班";
        }
        return readiness == null ? "" : readiness;
    }

    @Transactional
    public RiskAssessResult assessRisk(Long keyPositionId, CurrentUser user) {
        KeyPosition kp = require(keyPositionId);
        assertDeptScope(kp, user);
        List<SuccessionCandidate> all = candidateMapper.selectList(Wrappers.<SuccessionCandidate>lambdaQuery()
                .eq(SuccessionCandidate::getKeyPositionId, keyPositionId));
        // 淘汰是人工结论：已淘汰的人不再代表可用储备，也不应再拉低空缺风险
        List<SuccessionCandidate> candidates = all.stream().filter(c -> !isRejected(c)).toList();
        long rejected = all.size() - candidates.size();

        long ready = candidates.stream()
                .filter(c -> "IMMEDIATE".equals(c.getReadiness()))
                .count();
        // 储备按"一年内可接班"口径计算（IMMEDIATE + ONE_YEAR），否则所有岗位都会判成高危
        long nearReady = candidates.stream()
                .filter(c -> !"TWO_YEAR".equals(c.getReadiness()))
                .count();
        BigDecimal best = candidates.stream().map(SuccessionCandidate::getTotalScore)
                .filter(Objects::nonNull)
                .max(Comparator.naturalOrder()).orElse(BigDecimal.ZERO);

        BigDecimal vacancyRisk = BigDecimal.valueOf(100).subtract(best)
                .max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
        int minReserve = kp.getMinReserve() == null ? 1 : kp.getMinReserve();
        BigDecimal reserveRisk = minReserve <= 0 ? BigDecimal.ZERO
                : BigDecimal.valueOf(Math.max(0, minReserve - nearReady) * 100.0 / minReserve)
                .setScale(2, RoundingMode.HALF_UP);

        BigDecimal score = vacancyRisk.max(reserveRisk);
        int level = score.compareTo(BigDecimal.valueOf(70)) >= 0 ? 3
                : score.compareTo(BigDecimal.valueOf(40)) >= 0 ? 2 : 1;

        Position position = positionMapper.selectById(kp.getPositionId());
        String positionName = position == null ? "未知岗位" : position.getPositionName();
        String desc = "可立即接班 " + ready + " 人、一年内可接班 " + nearReady + " 人（要求储备 " + minReserve
                + " 人），最高候选 " + best + " 分；空缺风险 " + vacancyRisk + "，储备风险 " + reserveRisk
                + (rejected > 0 ? "；已淘汰 " + rejected + " 人不计入储备" : "");
        String scope = "影响岗位：" + positionName + "（关键度 " + kp.getCriticalLevel() + "）";

        PositionRisk risk = riskMapper.selectOne(Wrappers.<PositionRisk>lambdaQuery()
                .eq(PositionRisk::getKeyPositionId, keyPositionId)
                .eq(PositionRisk::getAssessDate, LocalDate.now()));
        boolean insert = risk == null;
        if (insert) {
            risk = new PositionRisk();
            risk.setKeyPositionId(keyPositionId);
            risk.setDeptId(kp.getDeptId());
            risk.setAssessDate(LocalDate.now());
        }
        risk.setRiskLevel(level);
        risk.setVacancyRisk(vacancyRisk);
        risk.setReserveRisk(reserveRisk);
        risk.setRiskDesc(desc);
        risk.setImpactScope(scope);
        if (insert) {
            riskMapper.insert(risk);
        } else {
            riskMapper.updateById(risk);
        }
        return new RiskAssessResult(level, vacancyRisk, reserveRisk, desc, scope);
    }

    public List<RiskVO> risks(CurrentUser user) {
        var wrapper = Wrappers.<PositionRisk>lambdaQuery().orderByDesc(PositionRisk::getAssessDate);
        if (user.dataScope() != null && user.dataScope() != 1) {
            wrapper.eq(PositionRisk::getDeptId, user.deptId());
        }
        List<PositionRisk> list = riskMapper.selectList(wrapper);
        if (list.isEmpty()) {
            return List.of();
        }
        Map<Long, KeyPosition> keyPositions = keyPositionMapper.selectBatchIds(
                        list.stream().map(PositionRisk::getKeyPositionId).distinct().toList())
                .stream().collect(Collectors.toMap(KeyPosition::getId, k -> k));
        Map<Long, Position> positions = positionMapper.selectList(null).stream()
                .collect(Collectors.toMap(Position::getId, p -> p));
        Map<Long, String> deptNames = departmentMapper.selectList(null).stream()
                .collect(Collectors.toMap(Department::getId, Department::getDeptName));

        return list.stream().map(r -> {
            KeyPosition kp = keyPositions.get(r.getKeyPositionId());
            Position position = kp == null ? null : positions.get(kp.getPositionId());
            return new RiskVO(r.getId(), r.getKeyPositionId(),
                    position == null ? "未知岗位" : position.getPositionName(),
                    deptNames.getOrDefault(r.getDeptId(), ""),
                    r.getRiskLevel(), r.getVacancyRisk(), r.getReserveRisk(),
                    r.getRiskDesc(), r.getImpactScope(), r.getAssessDate());
        }).toList();
    }

    public void exportRisks(CurrentUser user, HttpServletResponse response) {
        List<RiskExcelRow> rows = risks(user).stream().map(r -> {
            RiskExcelRow row = new RiskExcelRow();
            row.setPositionName(r.positionName());
            row.setDeptName(r.deptName());
            row.setRiskLevel(riskText(r.riskLevel()));
            row.setVacancyRisk(r.vacancyRisk());
            row.setReserveRisk(r.reserveRisk());
            row.setRiskDesc(r.riskDesc());
            row.setImpactScope(r.impactScope());
            row.setAssessDate(r.assessDate());
            return row;
        }).toList();
        ExcelExport.write(response, rows, RiskExcelRow.class, "关键岗位风险清单");
    }

    private String riskText(Integer level) {
        if (level == null) {
            return "";
        }
        return switch (level) {
            case 3 -> "高风险";
            case 2 -> "中风险";
            default -> "低风险";
        };
    }

    private int countByStatus(List<SuccessionCandidate> candidates, int status) {
        return (int) candidates.stream()
                .filter(c -> c.getStatus() != null && c.getStatus() == status)
                .count();
    }

    private boolean isRejected(SuccessionCandidate candidate) {
        return candidate.getStatus() != null && candidate.getStatus() == STATUS_REJECTED;
    }

    private KeyPosition require(Long id) {
        KeyPosition kp = keyPositionMapper.selectById(id);
        if (kp == null) {
            throw new BizException(2405, "关键岗位不存在");
        }
        return kp;
    }

    private void assertDeptScope(KeyPosition kp, CurrentUser user) {
        if (user.dataScope() != null && user.dataScope() != 1
                && !Objects.equals(kp.getDeptId(), user.deptId())) {
            throw new BizException(1403, "无权限操作该部门的关键岗位");
        }
    }

    private Map<Long, BigDecimal> latestPerformance(List<Long> employeeIds) {
        List<PerformanceRecord> records = performanceRecordMapper.selectList(
                Wrappers.<PerformanceRecord>lambdaQuery()
                        .in(PerformanceRecord::getEmployeeId, employeeIds)
                        .eq(PerformanceRecord::getPerfPeriod, "YEAR")
                        .orderByDesc(PerformanceRecord::getPerfYear));
        Map<Long, BigDecimal> result = new HashMap<>();
        for (PerformanceRecord record : records) {
            result.putIfAbsent(record.getEmployeeId(), record.getScore());
        }
        return result;
    }

    private Map<Long, BigDecimal> latestPotential(List<Long> employeeIds) {
        List<PotentialAssessment> list = potentialMapper.selectList(
                Wrappers.<PotentialAssessment>lambdaQuery()
                        .in(PotentialAssessment::getEmployeeId, employeeIds)
                        .orderByDesc(PotentialAssessment::getAssessYear));
        Map<Long, BigDecimal> result = new HashMap<>();
        for (PotentialAssessment assessment : list) {
            result.putIfAbsent(assessment.getEmployeeId(), assessment.getTotalScore());
        }
        return result;
    }
}

package com.tp.promotion.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import com.tp.promotion.dto.PromotionCandidateExcelRow;
import com.tp.promotion.dto.PromotionDtos.CandidateVO;
import com.tp.promotion.dto.PromotionDtos.CaseSaveRequest;
import com.tp.promotion.dto.PromotionDtos.CaseVO;
import com.tp.promotion.dto.PromotionDtos.ConditionItem;
import com.tp.promotion.dto.PromotionDtos.ConditionVO;
import com.tp.promotion.dto.PromotionDtos.ConversionVO;
import com.tp.promotion.dto.PromotionDtos.DeptConversion;
import com.tp.promotion.dto.PromotionDtos.FilterResult;
import com.tp.promotion.dto.PromotionDtos.FunnelStage;
import com.tp.promotion.dto.PromotionDtos.PlanSaveRequest;
import com.tp.promotion.dto.PromotionDtos.PlanVO;
import com.tp.promotion.dto.PromotionDtos.SensitivityVO;
import com.tp.promotion.dto.PromotionDtos.SimulateRequest;
import com.tp.promotion.dto.PromotionDtos.SimulateVO;
import com.tp.promotion.entity.PromotionCandidate;
import com.tp.promotion.entity.PromotionCase;
import com.tp.promotion.entity.PromotionCondition;
import com.tp.promotion.entity.PromotionPlan;
import com.tp.promotion.entity.PromotionSimulation;
import com.tp.promotion.mapper.PromotionCandidateMapper;
import com.tp.promotion.mapper.PromotionCaseMapper;
import com.tp.promotion.mapper.PromotionConditionMapper;
import com.tp.promotion.mapper.PromotionPlanMapper;
import com.tp.promotion.mapper.PromotionSimulationMapper;
import com.tp.succession.entity.PositionCompetency;
import com.tp.succession.mapper.PositionCompetencyMapper;
import com.tp.system.CurrentUser;
import com.tp.training.entity.CreditRecord;
import com.tp.training.entity.LearningPathInstance;
import com.tp.training.entity.MentorEvaluation;
import com.tp.training.entity.MentorRelation;
import com.tp.training.mapper.CreditRecordMapper;
import com.tp.training.mapper.LearningPathInstanceMapper;
import com.tp.training.mapper.MentorEvaluationMapper;
import com.tp.training.mapper.MentorRelationMapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 晋升决策：筛选方案 → 候选排序 → 多维对比 → 适配模拟。
 *
 * 综合得分 = 各维度加权（权重来自方案条件，未配置时用 绩效40/潜力30/技能20/工龄10）。
 * 硬条件全部满足才算 "qualified"，未满足项写入 failReasons，保证名单可解释。
 */
@Service
public class PromotionService {

    private static final Map<String, String> ITEM_LABELS = Map.of(
            "PERF", "最近绩效", "POTENTIAL", "潜力得分", "SKILL_MATCH", "岗位技能匹配",
            "WORK_YEARS", "工龄", "TRAINING_CREDIT", "培训学分", "MENTOR_EVAL", "导师评价");
    private static final Map<String, BigDecimal> DEFAULT_WEIGHTS = Map.of(
            "PERF", BigDecimal.valueOf(40), "POTENTIAL", BigDecimal.valueOf(30),
            "SKILL_MATCH", BigDecimal.valueOf(20), "WORK_YEARS", BigDecimal.valueOf(10));

    private final PromotionPlanMapper planMapper;
    private final PromotionConditionMapper conditionMapper;
    private final PromotionCandidateMapper candidateMapper;
    private final PromotionCaseMapper caseMapper;
    private final PromotionSimulationMapper simulationMapper;

    private final EmployeeMapper employeeMapper;
    private final EmployeeSkillMapper employeeSkillMapper;
    private final PositionMapper positionMapper;
    private final DepartmentMapper departmentMapper;
    private final PerformanceRecordMapper performanceRecordMapper;
    private final PotentialAssessmentMapper potentialMapper;
    private final PositionCompetencyMapper competencyMapper;
    private final SkillMapper skillMapper;
    private final LearningPathInstanceMapper pathInstanceMapper;
    private final CreditRecordMapper creditRecordMapper;
    private final MentorRelationMapper mentorRelationMapper;
    private final MentorEvaluationMapper mentorEvaluationMapper;

    private final ObjectMapper objectMapper = new ObjectMapper();

    public PromotionService(PromotionPlanMapper planMapper,
                            PromotionConditionMapper conditionMapper,
                            PromotionCandidateMapper candidateMapper,
                            PromotionCaseMapper caseMapper,
                            PromotionSimulationMapper simulationMapper,
                            EmployeeMapper employeeMapper,
                            EmployeeSkillMapper employeeSkillMapper,
                            PositionMapper positionMapper,
                            DepartmentMapper departmentMapper,
                            PerformanceRecordMapper performanceRecordMapper,
                            PotentialAssessmentMapper potentialMapper,
                            PositionCompetencyMapper competencyMapper,
                            SkillMapper skillMapper,
                            LearningPathInstanceMapper pathInstanceMapper,
                            CreditRecordMapper creditRecordMapper,
                            MentorRelationMapper mentorRelationMapper,
                            MentorEvaluationMapper mentorEvaluationMapper) {
        this.planMapper = planMapper;
        this.conditionMapper = conditionMapper;
        this.candidateMapper = candidateMapper;
        this.caseMapper = caseMapper;
        this.simulationMapper = simulationMapper;
        this.employeeMapper = employeeMapper;
        this.employeeSkillMapper = employeeSkillMapper;
        this.positionMapper = positionMapper;
        this.departmentMapper = departmentMapper;
        this.performanceRecordMapper = performanceRecordMapper;
        this.potentialMapper = potentialMapper;
        this.competencyMapper = competencyMapper;
        this.skillMapper = skillMapper;
        this.pathInstanceMapper = pathInstanceMapper;
        this.creditRecordMapper = creditRecordMapper;
        this.mentorRelationMapper = mentorRelationMapper;
        this.mentorEvaluationMapper = mentorEvaluationMapper;
    }

    // ---------- 方案 ----------

    public List<PlanVO> plans() {
        List<PromotionPlan> plans = planMapper.selectList(
                Wrappers.<PromotionPlan>lambdaQuery().orderByDesc(PromotionPlan::getId));
        if (plans.isEmpty()) {
            return List.of();
        }
        Map<Long, String> positionNames = positionNames();
        Map<Long, List<PromotionCondition>> conditions = conditionMapper.selectList(null).stream()
                .collect(Collectors.groupingBy(PromotionCondition::getPlanId));
        Map<Long, Long> counts = candidateMapper.selectList(null).stream()
                .collect(Collectors.groupingBy(PromotionCandidate::getPlanId, Collectors.counting()));

        return plans.stream().map(p -> new PlanVO(
                p.getId(), p.getPlanName(), p.getTargetPositionId(),
                positionNames.getOrDefault(p.getTargetPositionId(), ""),
                p.getDescription(),
                conditions.getOrDefault(p.getId(), List.of()).stream()
                        .map(c -> new ConditionVO(c.getId(), c.getConditionItem(), c.getOperator(),
                                c.getThresholdValue(), c.getWeight()))
                        .toList(),
                counts.getOrDefault(p.getId(), 0L).intValue()
        )).toList();
    }

    @Transactional
    public Long savePlan(Long id, PlanSaveRequest req) {
        PromotionPlan plan = id == null ? new PromotionPlan() : planMapper.selectById(id);
        if (plan == null) {
            throw new BizException(2801, "方案不存在");
        }
        plan.setPlanName(req.planName().trim());
        plan.setTargetPositionId(req.targetPositionId());
        plan.setDescription(req.description());
        plan.setStatus(1);
        if (id == null) {
            planMapper.insert(plan);
        } else {
            planMapper.updateById(plan);
        }

        conditionMapper.delete(Wrappers.<PromotionCondition>lambdaQuery()
                .eq(PromotionCondition::getPlanId, plan.getId()));
        if (req.conditions() != null) {
            int seq = 0;
            for (ConditionItem item : req.conditions()) {
                PromotionCondition condition = new PromotionCondition();
                condition.setPlanId(plan.getId());
                condition.setConditionItem(item.conditionItem());
                condition.setOperator(item.operator());
                condition.setThresholdValue(item.thresholdValue());
                condition.setLogicType("AND");
                condition.setWeight(item.weight() == null
                        ? DEFAULT_WEIGHTS.getOrDefault(item.conditionItem(), BigDecimal.TEN)
                        : item.weight());
                condition.setSortNo(++seq);
                conditionMapper.insert(condition);
            }
        }
        return plan.getId();
    }

    @Transactional
    public void deletePlan(Long id) {
        planMapper.deleteById(id);
        conditionMapper.delete(Wrappers.<PromotionCondition>lambdaQuery().eq(PromotionCondition::getPlanId, id));
        candidateMapper.deleteByPlan(id);
    }

    // ---------- 筛选 ----------

    @Transactional
    public FilterResult runFilter(Long planId, CurrentUser user) {
        PromotionPlan plan = planMapper.selectById(planId);
        if (plan == null) {
            throw new BizException(2802, "方案不存在");
        }
        List<PromotionCondition> conditions = conditionMapper.selectList(
                Wrappers.<PromotionCondition>lambdaQuery().eq(PromotionCondition::getPlanId, planId));
        if (conditions.isEmpty()) {
            throw new BizException(2803, "请先配置筛选条件");
        }

        // 候选人池 = 目标岗位所在部门的在职员工（跨部门晋升在实际业务中极少）
        Long targetDeptId = positionMapper.selectById(plan.getTargetPositionId()).getDeptId();
        var query = Wrappers.<Employee>lambdaQuery()
                .eq(Employee::getStatus, 1)
                .eq(Employee::getDeptId, targetDeptId);
        // 部门经理看本部门，admin 看全公司（但上面已限制了目标部门，所以 dataScope=1 也只会看到目标部门）
        if (user.dataScope() != null && user.dataScope() != 1
                && !Objects.equals(user.deptId(), targetDeptId)) {
            // 非 admin 且不在目标部门 → 无权限筛选
            throw new BizException(1403, "无权限筛选其他部门的晋升候选人");
        }
        List<Employee> pool = employeeMapper.selectList(query);
        if (pool.isEmpty()) {
            throw new BizException(2804, "目标岗位所在部门没有可筛选的在职员工");
        }

        Map<Long, String> deptNames = departmentNames();
        Map<Long, String> positionNames = positionNames();
        Map<Long, PerformanceRecord> perfs = latestPerformance(pool.stream().map(Employee::getId).toList());
        Map<Long, BigDecimal> potentials = latestPotential(pool.stream().map(Employee::getId).toList());
        Map<Long, Integer> targets = competencyTargets(plan.getTargetPositionId());
        Map<Long, Map<Long, Integer>> skills = skillLevels(pool.stream().map(Employee::getId).toList());
        Map<Long, BigDecimal> credits = creditTotals(pool.stream().map(Employee::getId).toList());
        Map<Long, BigDecimal> mentorScores = mentorAverages(pool.stream().map(Employee::getId).toList());

        List<PromotionCandidate> scored = new ArrayList<>();
        for (Employee employee : pool) {
            Map<String, Double> dims = dimensions(employee, targets,
                    skills.getOrDefault(employee.getId(), Map.of()),
                    perfs.get(employee.getId()), potentials.get(employee.getId()),
                    credits.get(employee.getId()), mentorScores.get(employee.getId()));
            BigDecimal total = weightedScore(dims, conditions);
            List<String> fails = new ArrayList<>();
            for (PromotionCondition condition : conditions) {
                Double actual = dims.get(condition.getConditionItem());
                if (actual == null) {
                    continue;
                }
                if (!pass(actual, condition.getOperator(), condition.getThresholdValue())) {
                    fails.add(ITEM_LABELS.getOrDefault(condition.getConditionItem(), condition.getConditionItem())
                            + " " + condition.getOperator() + " " + condition.getThresholdValue()
                            + "（实际 " + BigDecimal.valueOf(actual).setScale(1, RoundingMode.HALF_UP) + "）");
                }
            }
            PromotionCandidate candidate = new PromotionCandidate();
            candidate.setPlanId(planId);
            candidate.setEmployeeId(employee.getId());
            candidate.setDeptId(employee.getDeptId());
            candidate.setComprehensiveScore(total);
            candidate.setDimScores(writeJson(dims));
            candidate.setQualified(fails.isEmpty() ? 1 : 0);
            candidate.setFailReasons(fails.isEmpty() ? null : String.join("；", fails));
            candidate.setStatus(1);
            scored.add(candidate);
        }

        scored.sort(Comparator.comparing(PromotionCandidate::getComprehensiveScore).reversed());
        candidateMapper.deleteByPlan(planId);
        int limit = Math.min(20, scored.size());
        for (int i = 0; i < limit; i++) {
            candidateMapper.insert(scored.get(i));
        }
        long qualified = scored.stream().filter(c -> c.getQualified() == 1).count();
        long qualifiedAll = scored.stream().filter(c -> c.getQualified() == 1).count();

        // 漏斗：在职池 → 硬条件通过 → 入选候选 → 达标
        List<FunnelStage> funnel = new ArrayList<>();
        funnel.add(new FunnelStage("在职员工", pool.size()));
        funnel.add(new FunnelStage("硬条件通过", (int) qualifiedAll));
        funnel.add(new FunnelStage("入选候选", limit));
        long qualifiedInLimit = scored.stream().limit(limit).filter(c -> c.getQualified() == 1).count();
        funnel.add(new FunnelStage("达标", (int) qualifiedInLimit));

        return new FilterResult(limit, (int) qualified,
                "共筛选 " + limit + " 名候选人，其中 " + qualified + " 人满足全部硬条件",
                funnel);
    }

    public List<CandidateVO> candidates(Long planId) {
        List<PromotionCandidate> list = candidateMapper.selectList(Wrappers.<PromotionCandidate>lambdaQuery()
                .eq(PromotionCandidate::getPlanId, planId)
                .orderByDesc(PromotionCandidate::getComprehensiveScore));
        if (list.isEmpty()) {
            return List.of();
        }
        Map<Long, Employee> employees = employeeMapper.selectBatchIds(
                        list.stream().map(PromotionCandidate::getEmployeeId).toList())
                .stream().collect(Collectors.toMap(Employee::getId, e -> e));
        Map<Long, String> deptNames = departmentNames();
        Map<Long, String> positionNames = positionNames();

        return list.stream().map(c -> {
            Employee employee = employees.get(c.getEmployeeId());
            Map<String, Double> dims = readJson(c.getDimScores());
            return new CandidateVO(c.getEmployeeId(),
                    employee == null ? "已离职" : employee.getName(),
                    deptNames.getOrDefault(c.getDeptId(), ""),
                    employee == null ? "" : positionNames.getOrDefault(employee.getPositionId(), ""),
                    c.getComprehensiveScore(),
                    decimal(dims.get("PERF")), decimal(dims.get("POTENTIAL")),
                    decimal(dims.get("SKILL_MATCH")), decimal(dims.get("WORK_YEARS")),
                    c.getQualified(), c.getFailReasons());
        }).toList();
    }

    public void exportCandidates(Long planId, HttpServletResponse response) {
        List<PromotionCandidateExcelRow> rows = candidates(planId).stream().map(c -> {
            PromotionCandidateExcelRow row = new PromotionCandidateExcelRow();
            row.setName(c.name());
            row.setDeptName(c.deptName());
            row.setPositionName(c.positionName());
            row.setComprehensiveScore(c.comprehensiveScore());
            row.setPerfScore(c.perfScore());
            row.setPotentialScore(c.potentialScore());
            row.setSkillMatch(c.skillMatch());
            row.setWorkYears(c.workYears());
            row.setQualified(c.qualified() != null && c.qualified() == 1 ? "达标" : "未达标");
            row.setFailReasons(c.failReasons());
            return row;
        }).toList();
        ExcelExport.write(response, rows, PromotionCandidateExcelRow.class, "晋升候选名单");
    }

    /** 多维对比：对指定员工按目标岗位重新计算维度分（不落库）。 */
    public List<CandidateVO> compare(Long targetPositionId, List<Long> employeeIds) {
        if (employeeIds == null || employeeIds.size() < 2 || employeeIds.size() > 5) {
            throw new BizException(2805, "请选择 2~5 名候选人进行对比");
        }
        List<Employee> employees = employeeMapper.selectBatchIds(employeeIds);
        Map<Long, PerformanceRecord> perfs = latestPerformance(employeeIds);
        Map<Long, BigDecimal> potentials = latestPotential(employeeIds);
        Map<Long, Integer> targets = competencyTargets(targetPositionId);
        Map<Long, Map<Long, Integer>> skills = skillLevels(employeeIds);
        Map<Long, BigDecimal> credits = creditTotals(employeeIds);
        Map<Long, BigDecimal> mentorScores = mentorAverages(employeeIds);
        Map<Long, String> deptNames = departmentNames();
        Map<Long, String> positionNames = positionNames();

        Map<String, BigDecimal> weights = new LinkedHashMap<>();
        DEFAULT_WEIGHTS.forEach(weights::put);
        List<PromotionCondition> fake = weights.entrySet().stream().map(e -> {
            PromotionCondition c = new PromotionCondition();
            c.setConditionItem(e.getKey());
            c.setWeight(e.getValue());
            return c;
        }).toList();

        return employees.stream().map(employee -> {
            Map<String, Double> dims = dimensions(employee, targets,
                    skills.getOrDefault(employee.getId(), Map.of()),
                    perfs.get(employee.getId()), potentials.get(employee.getId()),
                    credits.get(employee.getId()), mentorScores.get(employee.getId()));
            return new CandidateVO(employee.getId(), employee.getName(),
                    deptNames.getOrDefault(employee.getDeptId(), ""),
                    positionNames.getOrDefault(employee.getPositionId(), ""),
                    weightedScore(dims, fake),
                    decimal(dims.get("PERF")), decimal(dims.get("POTENTIAL")),
                    decimal(dims.get("SKILL_MATCH")), decimal(dims.get("WORK_YEARS")),
                    1, null);
        }).toList();
    }

    // ---------- 案例库 ----------

    public List<CaseVO> cases(Long targetPositionId, String keyword) {
        var wrapper = Wrappers.<PromotionCase>lambdaQuery().orderByDesc(PromotionCase::getDecisionYear);
        wrapper.eq(targetPositionId != null, PromotionCase::getTargetPositionId, targetPositionId);
        if (StringUtils.hasText(keyword)) {
            wrapper.and(w -> w.like(PromotionCase::getTags, keyword.trim())
                    .or().like(PromotionCase::getReviewNote, keyword.trim()));
        }
        List<PromotionCase> list = caseMapper.selectList(wrapper);
        if (list.isEmpty()) {
            return List.of();
        }
        Map<Long, String> positionNames = positionNames();
        Map<Long, String> deptNames = departmentNames();
        return list.stream().map(c -> new CaseVO(c.getId(), c.getTargetPositionId(),
                positionNames.getOrDefault(c.getTargetPositionId(), ""),
                deptNames.getOrDefault(c.getDeptId(), ""),
                c.getCandidateProfile(), c.getDecisionResult(), c.getDecisionYear(),
                c.getReviewNote(), c.getTags())).toList();
    }

    public Long saveCase(Long id, CaseSaveRequest req) {
        PromotionCase entity = id == null ? new PromotionCase() : caseMapper.selectById(id);
        if (entity == null) {
            throw new BizException(2806, "案例不存在");
        }
        entity.setTargetPositionId(req.targetPositionId());
        entity.setCandidateProfile(req.candidateProfile());
        entity.setDecisionResult(req.decisionResult());
        entity.setDecisionYear(req.decisionYear());
        entity.setReviewNote(req.reviewNote());
        entity.setTags(req.tags());
        if (id == null) {
            Long deptId = positionMapper.selectById(req.targetPositionId()) == null ? null
                    : positionMapper.selectById(req.targetPositionId()).getDeptId();
            entity.setDeptId(deptId);
            caseMapper.insert(entity);
        } else {
            caseMapper.updateById(entity);
        }
        return entity.getId();
    }

    public void deleteCase(Long id) {
        caseMapper.deleteById(id);
    }

    // ---------- 适配模拟 ----------

    @Transactional
    public SimulateVO simulate(SimulateRequest req, CurrentUser user) {
        Employee employee = employeeMapper.selectById(req.employeeId());
        if (employee == null) {
            throw new BizException(2807, "员工不存在");
        }
        if (user.dataScope() != null && user.dataScope() != 1
                && !Objects.equals(employee.getDeptId(), user.deptId())) {
            throw new BizException(1403, "无权限评估该员工");
        }
        Position position = positionMapper.selectById(req.targetPositionId());
        if (position == null) {
            throw new BizException(2808, "目标岗位不存在");
        }

        Map<Long, Integer> targets = competencyTargets(req.targetPositionId());
        Map<Long, Map<Long, Integer>> skills = skillLevels(List.of(employee.getId()));
        Map<Long, BigDecimal> credits = creditTotals(List.of(employee.getId()));
        Map<Long, BigDecimal> mentorScores = mentorAverages(List.of(employee.getId()));
        Map<String, Double> dims = dimensions(employee, targets,
                skills.getOrDefault(employee.getId(), Map.of()),
                latestPerformance(List.of(employee.getId())).get(employee.getId()),
                latestPotential(List.of(employee.getId())).get(employee.getId()),
                credits.get(employee.getId()), mentorScores.get(employee.getId()));

        BigDecimal fit = BigDecimal.valueOf(
                dims.get("SKILL_MATCH") * 0.5 + dims.get("PERF") * 0.3 + dims.get("POTENTIAL") * 0.2)
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal match = decimal(dims.get("SKILL_MATCH"));

        List<String> risks = new ArrayList<>();
        Map<Long, String> skillNames = skillMapper.selectList(null).stream()
                .collect(Collectors.toMap(Skill::getId, Skill::getSkillName));
        Map<Long, Integer> ownLevels = skills.getOrDefault(employee.getId(), Map.of());
        targets.forEach((skillId, required) -> {
            int actual = ownLevels.getOrDefault(skillId, 0);
            if (actual < required) {
                risks.add(skillNames.getOrDefault(skillId, "技能") + "(需" + required + "/现" + actual + ")");
            }
        });
        if (fit.compareTo(BigDecimal.valueOf(80)) < 0 && risks.isEmpty()) {
            risks.add("综合得分偏低，需观察绩效稳定性");
        }

        String riskDesc = risks.isEmpty() ? "无明显能力缺口" : "能力缺口：" + String.join("、", risks.subList(0, Math.min(3, risks.size())));
        String conclusion = fit.compareTo(BigDecimal.valueOf(80)) >= 0
                ? "适配度高，建议进入晋升流程并安排 3 个月试岗"
                : fit.compareTo(BigDecimal.valueOf(65)) >= 0
                ? "基本适配，建议先补齐关键技能后再晋升"
                : "适配度不足，建议暂缓晋升，优先安排能力培养";

        PromotionSimulation simulation = new PromotionSimulation();
        simulation.setEmployeeId(employee.getId());
        simulation.setTargetPositionId(req.targetPositionId());
        simulation.setPlanId(req.planId());
        simulation.setFitScore(fit);
        simulation.setPositionMatch(match);
        simulation.setRiskDesc(riskDesc);
        simulation.setConclusion(conclusion);
        simulation.setGenerateTime(LocalDateTime.now());
        simulationMapper.insert(simulation);

        return new SimulateVO(employee.getId(), employee.getName(), position.getId(), position.getPositionName(),
                fit, match, riskDesc, conclusion, simulation.getGenerateTime());
    }

    /**
     * 效果敏感性热力图：固定员工和目标岗位，遍历参与率（60~100%）× 通过率（50~100%）组合，
     * 每组算一个"预期晋升提升值"，帮助 HR 评估不同投入力度的 ROI。
     *
     * 提升值 = 基础增益(20) × 参与率 × 通过率 × 适配系数(0.7~1.2)
     */
    public SensitivityVO sensitivity(Long employeeId, Long targetPositionId, CurrentUser user) {
        Employee employee = employeeMapper.selectById(employeeId);
        if (employee == null) throw new BizException(2807, "员工不存在");
        if (user.dataScope() != null && user.dataScope() != 1
                && !Objects.equals(employee.getDeptId(), user.deptId())) {
            throw new BizException(1403, "无权限评估该员工");
        }

        // 先算一下模拟的适配系数
        Map<Long, Integer> targets = competencyTargets(targetPositionId);
        Map<Long, Map<Long, Integer>> skills = skillLevels(List.of(employeeId));
        Map<Long, BigDecimal> credits = creditTotals(List.of(employeeId));
        Map<Long, BigDecimal> mentorScores = mentorAverages(List.of(employeeId));
        Map<String, Double> dims = dimensions(employee, targets,
                skills.getOrDefault(employeeId, Map.of()),
                latestPerformance(List.of(employeeId)).get(employeeId),
                latestPotential(List.of(employeeId)).get(employeeId),
                credits.get(employeeId), mentorScores.get(employeeId));

        // 适配系数：技能匹配分 / 100，映射到 0.7~1.2
        double skillMatch = dims.getOrDefault("SKILL_MATCH", 60.0);
        double fitCoef = 0.7 + (skillMatch / 100) * 0.5;

        // 梯度：参与率 60/70/80/90/100，通过率 50/60/70/80/90/100
        double[] rateSteps = {0.60, 0.70, 0.80, 0.90, 1.00};
        double[] passSteps = {0.50, 0.60, 0.70, 0.80, 0.90, 1.00};
        String[] rateLabels = new String[rateSteps.length];
        String[] passLabels = new String[passSteps.length];
        double[][] heatmap = new double[rateSteps.length][passSteps.length];

        double baseGain = 20;
        double bestValue = -1;
        String bestCombo = "";

        for (int i = 0; i < rateSteps.length; i++) {
            rateLabels[i] = (int) (rateSteps[i] * 100) + "%";
            for (int j = 0; j < passSteps.length; j++) {
                passLabels[j] = (int) (passSteps[j] * 100) + "%";
                double value = baseGain * rateSteps[i] * passSteps[j] * fitCoef;
                heatmap[i][j] = Math.round(value * 100) / 100.0;
                if (value > bestValue) {
                    bestValue = value;
                    bestCombo = "参与率 " + rateLabels[i] + "，通过率 " + passLabels[j];
                }
            }
        }

        // baseValue：默认参与率 80% × 通过率 70%
        double baseValue = baseGain * 0.80 * 0.70 * fitCoef;

        return new SensitivityVO(rateLabels, passLabels, heatmap,
                BigDecimal.valueOf(bestValue).setScale(2, RoundingMode.HALF_UP),
                bestCombo,
                BigDecimal.valueOf(baseValue).setScale(2, RoundingMode.HALF_UP));
    }

    // ---------- 计算 ----------

    private Map<String, Double> dimensions(Employee employee,
                                           Map<Long, Integer> targets,
                                           Map<Long, Integer> ownSkills,
                                           PerformanceRecord perf,
                                           BigDecimal potential,
                                           BigDecimal totalCredit,
                                           BigDecimal avgMentorScore) {
        Map<String, Double> dims = new HashMap<>();
        dims.put("PERF", perf == null || perf.getScore() == null ? 60 : perf.getScore().doubleValue());
        dims.put("POTENTIAL", potential == null ? 60 : potential.doubleValue());
        dims.put("WORK_YEARS", Math.min(100, (employee.getWorkYears() == null ? 0
                : employee.getWorkYears().doubleValue()) * 10));

        if (targets.isEmpty()) {
            dims.put("SKILL_MATCH", 60.0);
        } else {
            double sum = 0;
            for (var entry : targets.entrySet()) {
                int actual = ownSkills.getOrDefault(entry.getKey(), 0);
                sum += Math.min(1.0, actual * 1.0 / entry.getValue());
            }
            dims.put("SKILL_MATCH", sum / targets.size() * 100);
        }

        // 培训学分归一化：min(100, credits / 200 * 100)
        double creditNorm = totalCredit == null ? 60 : Math.min(100, totalCredit.doubleValue() / 200 * 100);
        dims.put("TRAINING_CREDIT", creditNorm);

        // 导师评价：已归一化 0~100
        double mentorNorm = avgMentorScore == null ? 60 : avgMentorScore.doubleValue();
        dims.put("MENTOR_EVAL", mentorNorm);

        return dims;
    }

    private BigDecimal weightedScore(Map<String, Double> dims, List<PromotionCondition> conditions) {
        double total = 0;
        double weightSum = 0;
        for (PromotionCondition condition : conditions) {
            Double value = dims.get(condition.getConditionItem());
            if (value == null) {
                continue;
            }
            double weight = condition.getWeight() == null ? 0 : condition.getWeight().doubleValue();
            total += value * weight;
            weightSum += weight;
        }
        if (weightSum == 0) {
            return BigDecimal.ZERO;
        }
        return BigDecimal.valueOf(total / weightSum).setScale(2, RoundingMode.HALF_UP);
    }

    private boolean pass(double actual, String operator, String threshold) {
        double expected;
        try {
            expected = Double.parseDouble(threshold);
        } catch (NumberFormatException e) {
            return false;
        }
        return switch (operator) {
            case ">=" -> actual >= expected;
            case ">" -> actual > expected;
            case "<=" -> actual <= expected;
            case "<" -> actual < expected;
            case "=" -> Math.abs(actual - expected) < 1e-6;
            case "!=" -> Math.abs(actual - expected) >= 1e-6;
            default -> false;
        };
    }

    private Map<Long, Integer> competencyTargets(Long positionId) {
        List<PositionCompetency> configured = competencyMapper.selectList(
                Wrappers.<PositionCompetency>lambdaQuery().eq(PositionCompetency::getPositionId, positionId));
        Map<Long, Integer> targets = new HashMap<>();
        if (!configured.isEmpty()) {
            for (PositionCompetency c : configured) {
                targets.put(c.getSkillId(), c.getRequiredLevel() == null ? 3 : c.getRequiredLevel());
            }
            return targets;
        }
        List<Employee> peers = employeeMapper.selectList(Wrappers.<Employee>lambdaQuery()
                .eq(Employee::getPositionId, positionId).eq(Employee::getStatus, 1));
        if (peers.isEmpty()) {
            return targets;
        }
        List<EmployeeSkill> skills = employeeSkillMapper.selectList(Wrappers.<EmployeeSkill>lambdaQuery()
                .in(EmployeeSkill::getEmployeeId, peers.stream().map(Employee::getId).toList()));
        skills.stream()
                .filter(s -> s.getSkillLevel() != null && s.getSkillLevel() >= 3)
                .collect(Collectors.groupingBy(EmployeeSkill::getSkillId, Collectors.counting()))
                .entrySet().stream()
                .sorted(Map.Entry.<Long, Long>comparingByValue().reversed())
                .limit(5)
                .forEach(e -> targets.put(e.getKey(), 3));
        return targets;
    }

    private Map<Long, Map<Long, Integer>> skillLevels(List<Long> employeeIds) {
        return employeeSkillMapper.selectList(Wrappers.<EmployeeSkill>lambdaQuery()
                        .in(EmployeeSkill::getEmployeeId, employeeIds))
                .stream()
                .collect(Collectors.groupingBy(EmployeeSkill::getEmployeeId,
                        Collectors.toMap(EmployeeSkill::getSkillId, EmployeeSkill::getSkillLevel, (a, b) -> a)));
    }

    private Map<Long, PerformanceRecord> latestPerformance(List<Long> employeeIds) {
        Map<Long, PerformanceRecord> result = new HashMap<>();
        for (PerformanceRecord record : performanceRecordMapper.selectList(
                Wrappers.<PerformanceRecord>lambdaQuery()
                        .in(PerformanceRecord::getEmployeeId, employeeIds)
                        .eq(PerformanceRecord::getPerfPeriod, "YEAR")
                        .orderByDesc(PerformanceRecord::getPerfYear))) {
            result.putIfAbsent(record.getEmployeeId(), record);
        }
        return result;
    }

    private Map<Long, BigDecimal> latestPotential(List<Long> employeeIds) {
        Map<Long, BigDecimal> result = new HashMap<>();
        for (PotentialAssessment assessment : potentialMapper.selectList(
                Wrappers.<PotentialAssessment>lambdaQuery()
                        .in(PotentialAssessment::getEmployeeId, employeeIds)
                        .orderByDesc(PotentialAssessment::getAssessYear))) {
            result.putIfAbsent(assessment.getEmployeeId(), assessment.getTotalScore());
        }
        return result;
    }

    /** 批量汇总员工累计培训学分。 */
    private Map<Long, BigDecimal> creditTotals(List<Long> employeeIds) {
        List<CreditRecord> records = creditRecordMapper.selectList(
                Wrappers.<CreditRecord>lambdaQuery().in(CreditRecord::getEmployeeId, employeeIds));
        return records.stream()
                .collect(Collectors.groupingBy(CreditRecord::getEmployeeId,
                        Collectors.reducing(BigDecimal.ZERO,
                                r -> r.getCredit() == null ? BigDecimal.ZERO : r.getCredit(),
                                BigDecimal::add)));
    }

    /** 批量汇总员工的导师评价平均分（取 mentorScore，已归一化 0~100）。 */
    private Map<Long, BigDecimal> mentorAverages(List<Long> employeeIds) {
        List<MentorRelation> relations = mentorRelationMapper.selectList(
                Wrappers.<MentorRelation>lambdaQuery().in(MentorRelation::getMenteeId, employeeIds));
        if (relations.isEmpty()) {
            return new HashMap<>();
        }
        Map<Long, Long> relationToMentee = relations.stream()
                .collect(Collectors.toMap(MentorRelation::getId, MentorRelation::getMenteeId, (a, b) -> a));
        List<MentorEvaluation> evaluations = mentorEvaluationMapper.selectList(
                Wrappers.<MentorEvaluation>lambdaQuery().in(MentorEvaluation::getRelationId, relationToMentee.keySet()));
        if (evaluations.isEmpty()) {
            return new HashMap<>();
        }
        Map<Long, List<MentorEvaluation>> grouped = evaluations.stream()
                .filter(e -> e.getMentorScore() != null)
                .collect(Collectors.groupingBy(e -> relationToMentee.get(e.getRelationId())));
        Map<Long, BigDecimal> result = new HashMap<>();
        grouped.forEach((menteeId, evals) -> {
            BigDecimal sum = evals.stream().map(MentorEvaluation::getMentorScore).reduce(BigDecimal.ZERO, BigDecimal::add);
            result.put(menteeId, sum.divide(BigDecimal.valueOf(evals.size()), 2, RoundingMode.HALF_UP));
        });
        return result;
    }

    private Map<Long, String> positionNames() {
        return positionMapper.selectList(null).stream()
                .collect(Collectors.toMap(Position::getId, Position::getPositionName));
    }

    private Map<Long, String> departmentNames() {
        return departmentMapper.selectList(null).stream()
                .collect(Collectors.toMap(Department::getId, Department::getDeptName));
    }

    private BigDecimal decimal(Double value) {
        return value == null ? BigDecimal.ZERO : BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP);
    }

    private String writeJson(Map<String, Double> dims) {
        try {
            return objectMapper.writeValueAsString(dims);
        } catch (Exception e) {
            throw new BizException(2809, "维度数据序列化失败");
        }
    }

    private Map<String, Double> readJson(String json) {
        if (json == null || json.isBlank()) {
            return new HashMap<>();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<Map<String, Double>>() {
            });
        } catch (Exception e) {
            return new HashMap<>();
        }
    }

    // ---------- 培育→晋升 转化率 ----------

    /**
     * 培育→晋升转化率：对比参加培育的员工 vs 未参加培育的员工，在晋升筛选中的达标率差异。
     * 计算公式：
     *   培育组达标率 = 参加培育且达标晋升的员工 / 参加培育的员工
     *   对照组达标率 = 未参加培育但达标晋升的员工 / 未参加培育的员工
     *   培育增益 = 培育组达标率 - 对照组达标率
     */
    public ConversionVO conversion(Long planId) {
        // 1. 确定候选人范围：如果传了 planId，按目标岗位所在部门过滤（和 runFilter 同口径）
        Long scopeDeptId = null;
        PromotionPlan plan = null;
        if (planId != null) {
            plan = planMapper.selectById(planId);
            if (plan != null) {
                scopeDeptId = positionMapper.selectById(plan.getTargetPositionId()).getDeptId();
            }
        }
        // 没有 planId 或找不到 dept → 全公司口径
        var query = Wrappers.<Employee>lambdaQuery().eq(Employee::getStatus, 1);
        if (scopeDeptId != null) {
            query.eq(Employee::getDeptId, scopeDeptId);
        }
        List<Employee> allEmployees = employeeMapper.selectList(query);
        if (allEmployees.isEmpty()) {
            return emptyConversion();
        }
        Set<Long> allIds = allEmployees.stream().map(Employee::getId).collect(Collectors.toSet());

        // 2. 参加过培育的员工（有任何学习路径实例）
        Set<Long> trainedIds = pathInstanceMapper.selectList(null).stream()
                .map(LearningPathInstance::getEmployeeId)
                .filter(allIds::contains)
                .collect(Collectors.toSet());

        // 3. 用对应方案独立复跑硬条件
        if (plan == null) {
            plan = planMapper.selectOne(
                    Wrappers.<PromotionPlan>lambdaQuery().orderByDesc(PromotionPlan::getId).last("LIMIT 1"));
        }
        Set<Long> qualifiedIds = new HashSet<>();
        if (plan != null) {
            List<PromotionCondition> conditions = conditionMapper.selectList(
                    Wrappers.<PromotionCondition>lambdaQuery().eq(PromotionCondition::getPlanId, plan.getId()));
            // 批量预计算维度
            List<Long> idList = new ArrayList<>(allIds);
            Map<Long, PerformanceRecord> perfs = latestPerformance(idList);
            Map<Long, BigDecimal> potentials = latestPotential(idList);
            Map<Long, Integer> targets = competencyTargets(plan.getTargetPositionId());
            Map<Long, Map<Long, Integer>> skills = skillLevels(idList);
            Map<Long, BigDecimal> credits = creditTotals(idList);
            Map<Long, BigDecimal> mentorScores = mentorAverages(idList);

            for (Employee emp : allEmployees) {
                Map<String, Double> dims = dimensions(emp, targets,
                        skills.getOrDefault(emp.getId(), Map.of()),
                        perfs.get(emp.getId()), potentials.get(emp.getId()),
                        credits.get(emp.getId()), mentorScores.get(emp.getId()));
                boolean allPass = true;
                for (PromotionCondition cond : conditions) {
                    Double actual = dims.get(cond.getConditionItem());
                    if (actual == null) continue;
                    if (!pass(actual, cond.getOperator(), cond.getThresholdValue())) {
                        allPass = false; break;
                    }
                }
                if (allPass) qualifiedIds.add(emp.getId());
            }
        }

        // 4. 按培育/未培育分组计算达标数
        int trainedTotal = 0, trainedQualified = 0;
        int controlTotal = 0, controlQualified = 0;
        Map<Long, int[]> deptStats = new HashMap<>();

        for (Employee emp : allEmployees) {
            boolean trained = trainedIds.contains(emp.getId());
            boolean qualified = qualifiedIds.contains(emp.getId());
            long deptId = emp.getDeptId();
            int[] stat = deptStats.computeIfAbsent(deptId, k -> new int[4]);

            if (trained) {
                trainedTotal++; stat[0]++;
                if (qualified) { trainedQualified++; stat[1]++; }
            } else {
                controlTotal++; stat[2]++;
                if (qualified) { controlQualified++; stat[3]++; }
            }
        }

        BigDecimal trainedRate = trainedTotal == 0 ? BigDecimal.ZERO
                : BigDecimal.valueOf(trainedQualified * 100.0 / trainedTotal).setScale(2, RoundingMode.HALF_UP);
        BigDecimal controlRate = controlTotal == 0 ? BigDecimal.ZERO
                : BigDecimal.valueOf(controlQualified * 100.0 / controlTotal).setScale(2, RoundingMode.HALF_UP);
        BigDecimal gain = trainedRate.subtract(controlRate);

        // 5. 按部门拆分
        Map<Long, String> deptNames = departmentNames();
        List<DeptConversion> deptConversions = new ArrayList<>();
        for (var entry : deptStats.entrySet()) {
            int[] s = entry.getValue();
            BigDecimal tr = s[0] == 0 ? BigDecimal.ZERO
                    : BigDecimal.valueOf(s[1] * 100.0 / s[0]).setScale(2, RoundingMode.HALF_UP);
            BigDecimal cr = s[2] == 0 ? BigDecimal.ZERO
                    : BigDecimal.valueOf(s[3] * 100.0 / s[2]).setScale(2, RoundingMode.HALF_UP);
            deptConversions.add(new DeptConversion(
                    entry.getKey(), deptNames.getOrDefault(entry.getKey(), ""),
                    s[0], s[1], tr, s[2], s[3], cr, tr.subtract(cr)));
        }
        deptConversions.sort(Comparator.comparing(DeptConversion::gain).reversed());

        return new ConversionVO(
                trainedTotal, trainedQualified, trainedRate,
                controlTotal, controlQualified, controlRate,
                gain, deptConversions);
    }

    private ConversionVO emptyConversion() {
        return new ConversionVO(0, 0, BigDecimal.ZERO,
                0, 0, BigDecimal.ZERO, BigDecimal.ZERO, List.of());
    }
}

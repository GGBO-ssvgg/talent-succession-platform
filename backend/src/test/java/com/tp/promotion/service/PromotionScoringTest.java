package com.tp.promotion.service;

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
import com.tp.archive.mapper.SkillMapper;
import com.tp.promotion.dto.PromotionDtos.FilterResult;
import com.tp.promotion.dto.PromotionDtos.FunnelStage;
import com.tp.promotion.entity.PromotionCandidate;
import com.tp.promotion.entity.PromotionCondition;
import com.tp.promotion.entity.PromotionPlan;
import com.tp.promotion.mapper.PromotionCandidateMapper;
import com.tp.promotion.mapper.PromotionCaseMapper;
import com.tp.promotion.mapper.PromotionConditionMapper;
import com.tp.promotion.mapper.PromotionPlanMapper;
import com.tp.promotion.mapper.PromotionSimulationMapper;
import com.tp.succession.entity.PositionCompetency;
import com.tp.succession.mapper.PositionCompetencyMapper;
import com.tp.system.CurrentUser;
import com.tp.training.mapper.CreditRecordMapper;
import com.tp.training.mapper.LearningPathInstanceMapper;
import com.tp.training.mapper.MentorEvaluationMapper;
import com.tp.training.mapper.MentorRelationMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 测的是「晋升筛选评分 + 硬条件合格判定」：{@code PromotionService#runFilter}。
 *
 * 口径来源：PromotionService.runFilter(...) 第 222~310 行、dimensions(...) 第 576~609 行、
 * weightedScore(...) 第 611~627 行、pass(...) 第 629~645 行。
 *  1) 综合得分 = Σ(维度分 × 权重) / Σ权重，权重来自 promotion_condition 表，
 *     未配置时默认 绩效40 / 潜力30 / 技能匹配20 / 工龄10；
 *  2) 维度口径：绩效/潜力缺失取 60，工龄分 = min(100, 工龄×10)，
 *     技能匹配 = Σmin(1, 实际/要求) / 岗位要求技能数 × 100；
 *  3) 硬条件用 operator + threshold 逐条比对，任一不满足 → qualified=0 且 failReasons 写入具体差异。
 * 全部 Mapper 用 Mockito 打桩，纯单元测试，不连数据库。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("晋升筛选评分与合格判定")
class PromotionScoringTest {

    private static final long PLAN_ID = 1L;
    private static final long TARGET_POSITION_ID = 200L;
    private static final long DEPT_ID = 10L;

    private static final CurrentUser ADMIN = new CurrentUser(1L, DEPT_ID, 1, null, List.of("admin"), List.of());

    @Mock
    private PromotionPlanMapper planMapper;
    @Mock
    private PromotionConditionMapper conditionMapper;
    @Mock
    private PromotionCandidateMapper candidateMapper;
    @Mock
    private PromotionCaseMapper caseMapper;
    @Mock
    private PromotionSimulationMapper simulationMapper;
    @Mock
    private EmployeeMapper employeeMapper;
    @Mock
    private EmployeeSkillMapper employeeSkillMapper;
    @Mock
    private PositionMapper positionMapper;
    @Mock
    private DepartmentMapper departmentMapper;
    @Mock
    private PerformanceRecordMapper performanceRecordMapper;
    @Mock
    private PotentialAssessmentMapper potentialMapper;
    @Mock
    private PositionCompetencyMapper competencyMapper;
    @Mock
    private SkillMapper skillMapper;
    @Mock
    private LearningPathInstanceMapper pathInstanceMapper;
    @Mock
    private CreditRecordMapper creditRecordMapper;
    @Mock
    private MentorRelationMapper mentorRelationMapper;
    @Mock
    private MentorEvaluationMapper mentorEvaluationMapper;

    private PromotionService service;

    @BeforeEach
    void setUp() {
        service = new PromotionService(planMapper, conditionMapper, candidateMapper, caseMapper,
                simulationMapper, employeeMapper, employeeSkillMapper, positionMapper, departmentMapper,
                performanceRecordMapper, potentialMapper, competencyMapper, skillMapper,
                pathInstanceMapper, creditRecordMapper, mentorRelationMapper, mentorEvaluationMapper);

        PromotionPlan plan = new PromotionPlan();
        plan.setId(PLAN_ID);
        plan.setPlanName("技术总监晋升方案");
        plan.setTargetPositionId(TARGET_POSITION_ID);
        plan.setStatus(1);
        when(planMapper.selectById(PLAN_ID)).thenReturn(plan);

        Position target = new Position();
        target.setId(TARGET_POSITION_ID);
        target.setPositionName("技术总监");
        target.setDeptId(DEPT_ID);
        when(positionMapper.selectById(TARGET_POSITION_ID)).thenReturn(target);
        when(positionMapper.selectList(any())).thenReturn(List.of(target));

        Department dept = new Department();
        dept.setId(DEPT_ID);
        dept.setDeptName("技术部");
        when(departmentMapper.selectList(any())).thenReturn(List.of(dept));

        // 目标岗位胜任力：技能1 需 4 级、技能2 需 2 级
        when(competencyMapper.selectList(any())).thenReturn(List.of(
                competency(1L, 4), competency(2L, 2)));

        when(creditRecordMapper.selectList(any())).thenReturn(List.of());
        when(mentorRelationMapper.selectList(any())).thenReturn(List.of());
    }

    @Test
    @DisplayName("默认权重下按绩效40/潜力30/技能20/工龄10 算出综合得分 76.50 并合格")
    void shouldComputeWeightedScoreWithDefaultWeights() {
        when(conditionMapper.selectList(any())).thenReturn(List.of(
                condition("PERF", ">=", "70", "40"),
                condition("POTENTIAL", ">=", "60", "30"),
                condition("SKILL_MATCH", ">=", "50", "20"),
                condition("WORK_YEARS", ">=", "3", "10")));
        when(employeeMapper.selectList(any())).thenReturn(List.of(employee(301L, "张三", "5")));
        when(performanceRecordMapper.selectList(any())).thenReturn(List.of(perf(301L, 2025, "85")));
        when(potentialMapper.selectList(any())).thenReturn(List.of(potential(301L, 2025, "75")));
        // 技能1 4/4=1.0、技能2 1/2=0.5 → 技能匹配 (1.0+0.5)/2×100 = 75
        when(employeeSkillMapper.selectList(any())).thenReturn(List.of(
                employeeSkill(301L, 1L, 4), employeeSkill(301L, 2L, 1)));

        FilterResult result = service.runFilter(PLAN_ID, ADMIN);

        PromotionCandidate saved = singleInsertedCandidate();
        // (85×40 + 75×30 + 75×20 + 50×10) / (40+30+20+10) = 7650/100 = 76.5
        assertThat(saved.getComprehensiveScore()).isEqualByComparingTo(new BigDecimal("76.50"));
        assertThat(saved.getQualified()).isEqualTo(1);
        assertThat(saved.getFailReasons()).isNull();
        assertThat(saved.getPlanId()).isEqualTo(PLAN_ID);
        assertThat(saved.getEmployeeId()).isEqualTo(301L);
        assertThat(saved.getDeptId()).isEqualTo(DEPT_ID);
        assertThat(saved.getDimScores())
                .contains("\"PERF\":85.0")
                .contains("\"POTENTIAL\":75.0")
                .contains("\"SKILL_MATCH\":75.0")
                .contains("\"WORK_YEARS\":50.0");

        assertThat(result.total()).isEqualTo(1);
        assertThat(result.qualified()).isEqualTo(1);
        assertThat(result.funnel()).extracting(FunnelStage::name)
                .containsExactly("在职员工", "硬条件通过", "入选候选", "达标");
        assertThat(result.funnel()).extracting(FunnelStage::count)
                .containsExactly(1, 1, 1, 1);
    }

    @Test
    @DisplayName("硬条件不满足：qualified=0 且 failReasons 写明差额")
    void shouldMarkUnqualifiedWhenHardConditionFails() {
        when(conditionMapper.selectList(any())).thenReturn(List.of(
                // 绩效门槛抬到 90，候选人 85 分不达标
                condition("PERF", ">=", "90", "40"),
                condition("POTENTIAL", ">=", "60", "30"),
                condition("SKILL_MATCH", ">=", "50", "20"),
                condition("WORK_YEARS", ">=", "3", "10")));
        when(employeeMapper.selectList(any())).thenReturn(List.of(employee(302L, "李四", "5")));
        when(performanceRecordMapper.selectList(any())).thenReturn(List.of(perf(302L, 2025, "85")));
        when(potentialMapper.selectList(any())).thenReturn(List.of(potential(302L, 2025, "75")));
        when(employeeSkillMapper.selectList(any())).thenReturn(List.of(
                employeeSkill(302L, 1L, 4), employeeSkill(302L, 2L, 1)));

        FilterResult result = service.runFilter(PLAN_ID, ADMIN);

        PromotionCandidate saved = singleInsertedCandidate();
        // 权重没变，综合得分仍按同一公式算出 76.5，只是不合格
        assertThat(saved.getComprehensiveScore()).isEqualByComparingTo(new BigDecimal("76.50"));
        assertThat(saved.getQualified()).isZero();
        assertThat(saved.getFailReasons()).isNotBlank();
        assertThat(saved.getFailReasons()).contains("最近绩效").contains(">= 90").contains("实际 85.0");
        assertThat(result.qualified()).isZero();
    }

    @Test
    @DisplayName("自定义权重生效：绩效80/潜力20 → 综合得分 83.00")
    void shouldUseCustomWeightsFromConditionTable() {
        when(conditionMapper.selectList(any())).thenReturn(List.of(
                condition("PERF", ">=", "60", "80"),
                condition("POTENTIAL", ">=", "60", "20")));
        when(employeeMapper.selectList(any())).thenReturn(List.of(employee(303L, "王五", "5")));
        when(performanceRecordMapper.selectList(any())).thenReturn(List.of(perf(303L, 2025, "85")));
        when(potentialMapper.selectList(any())).thenReturn(List.of(potential(303L, 2025, "75")));

        service.runFilter(PLAN_ID, ADMIN);

        PromotionCandidate saved = singleInsertedCandidate();
        // (85×80 + 75×20) / (80+20) = 8300/100 = 83
        assertThat(saved.getComprehensiveScore()).isEqualByComparingTo(new BigDecimal("83.00"));
        assertThat(saved.getQualified()).isEqualTo(1);
    }

    @Test
    @DisplayName("候选按综合得分降序落库，并区分合格与不合格")
    void shouldSortCandidatesByComprehensiveScoreDescending() {
        when(conditionMapper.selectList(any())).thenReturn(List.of(
                condition("PERF", ">=", "80", "40"),
                condition("POTENTIAL", ">=", "60", "30"),
                condition("SKILL_MATCH", ">=", "50", "20"),
                condition("WORK_YEARS", ">=", "3", "10")));
        // 低分员工排在前面，验证算法重排
        when(employeeMapper.selectList(any())).thenReturn(List.of(
                employee(311L, "低分", "1"), employee(312L, "高分", "8")));
        when(performanceRecordMapper.selectList(any())).thenReturn(List.of(
                perf(311L, 2025, "60"), perf(312L, 2025, "95")));
        when(potentialMapper.selectList(any())).thenReturn(List.of(
                potential(311L, 2025, "60"), potential(312L, 2025, "90")));
        // 两人技能都满配 → 技能匹配各 100；差异只来自绩效/潜力/工龄
        when(employeeSkillMapper.selectList(any())).thenReturn(List.of(
                employeeSkill(311L, 1L, 4), employeeSkill(311L, 2L, 2),
                employeeSkill(312L, 1L, 4), employeeSkill(312L, 2L, 2)));

        FilterResult result = service.runFilter(PLAN_ID, ADMIN);

        ArgumentCaptor<PromotionCandidate> captor = ArgumentCaptor.forClass(PromotionCandidate.class);
        verify(candidateMapper, times(2)).insert(captor.capture());
        List<PromotionCandidate> saved = captor.getAllValues();

        // 312：(95×40 + 90×30 + 100×20 + 80×10)/100 = 93；311：(60×40+60×30+100×20+10×10)/100 = 63
        assertThat(saved).extracting(PromotionCandidate::getEmployeeId)
                .containsExactly(312L, 311L);
        assertThat(saved).extracting(c -> c.getComprehensiveScore().toPlainString())
                .containsExactly("93.00", "63.00");
        // 312 绩效 95≥80 且其余条件均满足 → 合格；311 绩效 60<80 → 不合格
        assertThat(saved.get(0).getQualified()).isEqualTo(1);
        assertThat(saved.get(1).getQualified()).isZero();
        assertThat(result.total()).isEqualTo(2);
        assertThat(result.qualified()).isEqualTo(1);
    }

    // ---------- 辅助 ----------

    private PromotionCandidate singleInsertedCandidate() {
        ArgumentCaptor<PromotionCandidate> captor = ArgumentCaptor.forClass(PromotionCandidate.class);
        verify(candidateMapper, times(1)).insert(captor.capture());
        return captor.getValue();
    }

    private static PromotionCondition condition(String item, String operator, String threshold, String weight) {
        PromotionCondition c = new PromotionCondition();
        c.setPlanId(PLAN_ID);
        c.setConditionItem(item);
        c.setOperator(operator);
        c.setThresholdValue(threshold);
        c.setWeight(new BigDecimal(weight));
        return c;
    }

    private static Employee employee(long id, String name, String workYears) {
        Employee e = new Employee();
        e.setId(id);
        e.setName(name);
        e.setDeptId(DEPT_ID);
        e.setPositionId(300L);
        e.setStatus(1);
        e.setWorkYears(new BigDecimal(workYears));
        return e;
    }

    private static PositionCompetency competency(long skillId, int requiredLevel) {
        PositionCompetency c = new PositionCompetency();
        c.setPositionId(TARGET_POSITION_ID);
        c.setSkillId(skillId);
        c.setRequiredLevel(requiredLevel);
        c.setWeight(new BigDecimal("20"));
        return c;
    }

    private static EmployeeSkill employeeSkill(long employeeId, long skillId, int level) {
        EmployeeSkill s = new EmployeeSkill();
        s.setEmployeeId(employeeId);
        s.setSkillId(skillId);
        s.setSkillLevel(level);
        return s;
    }

    private static PerformanceRecord perf(long employeeId, int year, String score) {
        PerformanceRecord r = new PerformanceRecord();
        r.setEmployeeId(employeeId);
        r.setPerfYear(year);
        r.setPerfPeriod("YEAR");
        r.setScore(new BigDecimal(score));
        return r;
    }

    private static PotentialAssessment potential(long employeeId, int year, String score) {
        PotentialAssessment p = new PotentialAssessment();
        p.setEmployeeId(employeeId);
        p.setAssessYear(year);
        p.setTotalScore(new BigDecimal(score));
        return p;
    }
}

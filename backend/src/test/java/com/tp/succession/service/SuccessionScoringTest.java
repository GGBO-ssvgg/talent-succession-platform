package com.tp.succession.service;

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
import com.tp.succession.dto.SuccessionDtos.GenerateResult;
import com.tp.succession.entity.KeyPosition;
import com.tp.succession.entity.PositionCompetency;
import com.tp.succession.entity.SuccessionCandidate;
import com.tp.succession.mapper.KeyPositionMapper;
import com.tp.succession.mapper.PositionCompetencyMapper;
import com.tp.succession.mapper.PositionRiskMapper;
import com.tp.succession.mapper.SuccessionCandidateLogMapper;
import com.tp.succession.mapper.SuccessionCandidateMapper;
import com.tp.succession.mapper.SuccessionPlanCandidateMapper;
import com.tp.succession.mapper.SuccessionPlanMapper;
import com.tp.system.CurrentUser;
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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 测的是「继任候选评分算法」：{@code SuccessionService#generate}。
 *
 * 口径来源：SuccessionService.generate(...) 第 317~360 行。
 *  1) 技能匹配分 = Σ(min(1, 实际等级/要求等级) × 权重) / Σ权重 × 100，单技能封顶 1（匹配分不会超过 100）；
 *  2) 总分 = 0.4×匹配 + 0.3×绩效 + 0.3×潜力，绩效/潜力无记录时取中性值 60；
 *  3) 就绪度：总分 ≥80 IMMEDIATE、≥65 ONE_YEAR、否则 TWO_YEAR。
 * 全部 Mapper 用 Mockito 打桩，纯单元测试，不连数据库。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("继任候选评分算法")
class SuccessionScoringTest {

    private static final long KP_ID = 1L;
    private static final long POSITION_ID = 100L;
    private static final long DEPT_ID = 10L;

    /** dataScope=1 表示全公司可见，避免部门数据范围校验干扰算法口径。 */
    private static final CurrentUser ADMIN = new CurrentUser(1L, DEPT_ID, 1, null, List.of("admin"), List.of());

    @Mock
    private KeyPositionMapper keyPositionMapper;
    @Mock
    private PositionCompetencyMapper competencyMapper;
    @Mock
    private SuccessionCandidateMapper candidateMapper;
    @Mock
    private SuccessionCandidateLogMapper candidateLogMapper;
    @Mock
    private SuccessionPlanMapper planMapper;
    @Mock
    private SuccessionPlanCandidateMapper planCandidateMapper;
    @Mock
    private PositionRiskMapper riskMapper;
    @Mock
    private PositionMapper positionMapper;
    @Mock
    private DepartmentMapper departmentMapper;
    @Mock
    private EmployeeMapper employeeMapper;
    @Mock
    private EmployeeSkillMapper employeeSkillMapper;
    @Mock
    private SkillMapper skillMapper;
    @Mock
    private PerformanceRecordMapper performanceRecordMapper;
    @Mock
    private PotentialAssessmentMapper potentialMapper;

    private SuccessionService service;

    @BeforeEach
    void setUp() {
        service = new SuccessionService(keyPositionMapper, competencyMapper, candidateMapper,
                candidateLogMapper, planMapper, planCandidateMapper, riskMapper,
                positionMapper, departmentMapper, employeeMapper, employeeSkillMapper,
                skillMapper, performanceRecordMapper, potentialMapper);

        KeyPosition kp = new KeyPosition();
        kp.setId(KP_ID);
        kp.setPositionId(POSITION_ID);
        kp.setDeptId(DEPT_ID);
        kp.setCriticalLevel(3);
        kp.setMinReserve(2);
        when(keyPositionMapper.selectById(KP_ID)).thenReturn(kp);

        Position position = new Position();
        position.setId(POSITION_ID);
        position.setPositionName("技术总监");
        position.setDeptId(DEPT_ID);
        when(positionMapper.selectById(POSITION_ID)).thenReturn(position);

        // 岗位在岗者（selectOne）置空，候选池即部门全部在职员工
        when(employeeMapper.selectOne(any())).thenReturn(null);
        when(employeeMapper.selectList(any())).thenReturn(List.of());
        when(skillMapper.selectList(any())).thenReturn(List.of(skill(1L, "架构设计"), skill(2L, "团队管理")));
        when(departmentMapper.selectList(any())).thenReturn(List.of());
        // 已有候选池为空，测试不涉及人工结论保留
        when(candidateMapper.selectList(any())).thenReturn(List.of());
    }

    @Test
    @DisplayName("正常加权：匹配分与总分按公式算出具体数值，就绪度落在 ONE_YEAR")
    void shouldComputeWeightedMatchAndTotalScore() {
        // 要求：技能1 需 4 级权重 30、技能2 需 2 级权重 10
        when(competencyMapper.selectList(any())).thenReturn(List.of(
                competency(1L, 4, "30"), competency(2L, 2, "10")));
        when(employeeMapper.selectList(any())).thenReturn(List.of(employee(101L, "张三")));
        // 实际：技能1 2 级(0.5)、技能2 1 级(0.5) → (0.5×30 + 0.5×10) / 40 × 100 = 50
        when(employeeSkillMapper.selectList(any())).thenReturn(List.of(
                employeeSkill(101L, 1L, 2), employeeSkill(101L, 2L, 1)));
        when(performanceRecordMapper.selectList(any())).thenReturn(List.of(perf(101L, 2025, "80")));
        when(potentialMapper.selectList(any())).thenReturn(List.of(potential(101L, 2025, "70")));

        GenerateResult result = service.generate(KP_ID, ADMIN);

        SuccessionCandidate saved = singleInsertedCandidate();
        assertThat(saved.getMatchScore()).isEqualByComparingTo(new BigDecimal("50.00"));
        assertThat(saved.getPerfScore()).isEqualByComparingTo(new BigDecimal("80"));
        assertThat(saved.getPotentialScore()).isEqualByComparingTo(new BigDecimal("70"));
        // 0.4×50 + 0.3×80 + 0.3×70 = 20 + 24 + 21 = 65
        assertThat(saved.getTotalScore()).isEqualByComparingTo(new BigDecimal("65.00"));
        assertThat(saved.getReadiness()).isEqualTo("ONE_YEAR");
        assertThat(saved.getRankNo()).isEqualTo(1);
        assertThat(saved.getStatus()).isEqualTo(1);
        assertThat(saved.getReason()).contains("缺口：" + "架构设计(需4/现2)");

        assertThat(result.candidateCount()).isEqualTo(1);
        assertThat(result.bestScore()).isEqualByComparingTo(new BigDecimal("65.00"));
    }

    @Test
    @DisplayName("技能超过要求：按 min(1, 实际/要求) 截断，匹配分不超过 100")
    void shouldCapMatchScoreWhenSkillExceedsRequirement() {
        when(competencyMapper.selectList(any())).thenReturn(List.of(
                competency(1L, 4, "30"), competency(2L, 2, "10")));
        when(employeeMapper.selectList(any())).thenReturn(List.of(employee(102L, "李四")));
        // 实际 5 / 4 与 4 / 2 都超过 1，必须被截断为 1
        when(employeeSkillMapper.selectList(any())).thenReturn(List.of(
                employeeSkill(102L, 1L, 5), employeeSkill(102L, 2L, 4)));
        when(performanceRecordMapper.selectList(any())).thenReturn(List.of(perf(102L, 2025, "90")));
        when(potentialMapper.selectList(any())).thenReturn(List.of(potential(102L, 2025, "90")));

        service.generate(KP_ID, ADMIN);

        SuccessionCandidate saved = singleInsertedCandidate();
        assertThat(saved.getMatchScore()).isEqualByComparingTo(new BigDecimal("100.00"));
        assertThat(saved.getMatchScore()).isLessThanOrEqualTo(new BigDecimal("100.00"));
        // 0.4×100 + 0.3×90 + 0.3×90 = 40 + 27 + 27 = 94
        assertThat(saved.getTotalScore()).isEqualByComparingTo(new BigDecimal("94.00"));
        assertThat(saved.getReadiness()).isEqualTo("IMMEDIATE");
        assertThat(saved.getReason()).doesNotContain("缺口：");
    }

    @Test
    @DisplayName("无绩效与潜力记录：两者取中性值 60，总分不因缺数据被一票否决")
    void shouldFallbackToNeutral60WhenPerfAndPotentialMissing() {
        when(competencyMapper.selectList(any())).thenReturn(List.of(
                competency(1L, 4, "30"), competency(2L, 2, "10")));
        when(employeeMapper.selectList(any())).thenReturn(List.of(employee(103L, "王五")));
        // 无任何技能记录 → 匹配分 0
        when(employeeSkillMapper.selectList(any())).thenReturn(List.of());
        when(performanceRecordMapper.selectList(any())).thenReturn(List.of());
        when(potentialMapper.selectList(any())).thenReturn(List.of());

        service.generate(KP_ID, ADMIN);

        SuccessionCandidate saved = singleInsertedCandidate();
        assertThat(saved.getMatchScore()).isEqualByComparingTo(new BigDecimal("0.00"));
        assertThat(saved.getPerfScore()).isEqualByComparingTo(new BigDecimal("60"));
        assertThat(saved.getPotentialScore()).isEqualByComparingTo(new BigDecimal("60"));
        // 0.4×0 + 0.3×60 + 0.3×60 = 36
        assertThat(saved.getTotalScore()).isEqualByComparingTo(new BigDecimal("36.00"));
        assertThat(saved.getReadiness()).isEqualTo("TWO_YEAR");
    }

    @Test
    @DisplayName("候选按总分降序写入并依次写名次 1/2/3")
    void shouldSortCandidatesByTotalScoreDescending() {
        when(competencyMapper.selectList(any())).thenReturn(List.of(
                competency(1L, 4, "30"), competency(2L, 2, "10")));
        // 故意把低分员工排在第一位，验证算法自己会重排
        when(employeeMapper.selectList(any())).thenReturn(List.of(
                employee(203L, "低分"), employee(201L, "高分"), employee(202L, "中分")));
        when(employeeSkillMapper.selectList(any())).thenReturn(List.of(
                // 201 匹配 100 → 总分 0.4×100 + 0.3×70 + 0.3×70 = 82
                employeeSkill(201L, 1L, 4), employeeSkill(201L, 2L, 2),
                // 202 匹配 50 → 0.4×50 + 0.3×90 + 0.3×80 = 71
                employeeSkill(202L, 1L, 2), employeeSkill(202L, 2L, 1)));
        // 203 无技能记录 → 匹配 0、无绩效潜力 → 36
        when(performanceRecordMapper.selectList(any())).thenReturn(List.of(
                perf(201L, 2025, "70"), perf(202L, 2025, "90")));
        when(potentialMapper.selectList(any())).thenReturn(List.of(
                potential(201L, 2025, "70"), potential(202L, 2025, "80")));

        service.generate(KP_ID, ADMIN);

        ArgumentCaptor<SuccessionCandidate> captor = ArgumentCaptor.forClass(SuccessionCandidate.class);
        verify(candidateMapper, times(3)).insert(captor.capture());
        List<SuccessionCandidate> saved = captor.getAllValues();

        assertThat(saved).extracting(SuccessionCandidate::getCandidateId)
                .containsExactly(201L, 202L, 203L);
        assertThat(saved).extracting(SuccessionCandidate::getRankNo)
                .containsExactly(1, 2, 3);
        assertThat(saved).extracting(c -> c.getTotalScore().stripTrailingZeros().toPlainString())
                .containsExactly("82", "71", "36");
        assertThat(saved.get(0).getTotalScore()).isGreaterThan(saved.get(1).getTotalScore());
        assertThat(saved.get(1).getTotalScore()).isGreaterThan(saved.get(2).getTotalScore());
    }

    @Test
    @DisplayName("总分正好 80 分时判定为 IMMEDIATE（下限闭区间）")
    void shouldMarkImmediateWhenTotalScoreIsExactlyEighty() {
        // 单一技能：需 4 级、权重 20，实际 2 级 → 匹配分 50
        when(competencyMapper.selectList(any())).thenReturn(List.of(competency(1L, 4, "20")));
        when(employeeMapper.selectList(any())).thenReturn(List.of(employee(104L, "赵六")));
        when(employeeSkillMapper.selectList(any())).thenReturn(List.of(employeeSkill(104L, 1L, 2)));
        when(performanceRecordMapper.selectList(any())).thenReturn(List.of(perf(104L, 2025, "100")));
        when(potentialMapper.selectList(any())).thenReturn(List.of(potential(104L, 2025, "100")));

        service.generate(KP_ID, ADMIN);

        SuccessionCandidate saved = singleInsertedCandidate();
        assertThat(saved.getMatchScore()).isEqualByComparingTo(new BigDecimal("50.00"));
        // 0.4×50 + 0.3×100 + 0.3×100 = 80
        assertThat(saved.getTotalScore()).isEqualByComparingTo(new BigDecimal("80.00"));
        assertThat(saved.getReadiness()).isEqualTo("IMMEDIATE");
    }

    @Test
    @DisplayName("岗位未配置胜任力：抛 BizException(2403) 且不写候选池")
    void shouldThrowBizExceptionWhenCompetencyNotConfigured() {
        when(competencyMapper.selectList(any())).thenReturn(List.of());

        assertThatThrownBy(() -> service.generate(KP_ID, ADMIN))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("胜任力")
                .satisfies(e -> assertThat(((BizException) e).getCode()).isEqualTo(2403));

        verify(candidateMapper, never()).insert(any());
        verify(candidateMapper, never()).deleteByKeyPosition(any());
    }

    // ---------- 辅助 ----------

    private SuccessionCandidate singleInsertedCandidate() {
        ArgumentCaptor<SuccessionCandidate> captor = ArgumentCaptor.forClass(SuccessionCandidate.class);
        verify(candidateMapper, times(1)).insert(captor.capture());
        return captor.getValue();
    }

    private static Employee employee(long id, String name) {
        Employee e = new Employee();
        e.setId(id);
        e.setName(name);
        e.setDeptId(DEPT_ID);
        e.setStatus(1);
        e.setWorkYears(new BigDecimal("3.0"));
        return e;
    }

    private static PositionCompetency competency(long skillId, int requiredLevel, String weight) {
        PositionCompetency c = new PositionCompetency();
        c.setPositionId(POSITION_ID);
        c.setSkillId(skillId);
        c.setRequiredLevel(requiredLevel);
        c.setWeight(new BigDecimal(weight));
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

    private static Skill skill(long id, String name) {
        Skill s = new Skill();
        s.setId(id);
        s.setSkillName(name);
        return s;
    }
}

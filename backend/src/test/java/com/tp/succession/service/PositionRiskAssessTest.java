package com.tp.succession.service;

import com.tp.archive.entity.Position;
import com.tp.archive.mapper.DepartmentMapper;
import com.tp.archive.mapper.EmployeeMapper;
import com.tp.archive.mapper.EmployeeSkillMapper;
import com.tp.archive.mapper.PerformanceRecordMapper;
import com.tp.archive.mapper.PositionMapper;
import com.tp.archive.mapper.PotentialAssessmentMapper;
import com.tp.archive.mapper.SkillMapper;
import com.tp.succession.dto.SuccessionDtos.RiskAssessResult;
import com.tp.succession.entity.KeyPosition;
import com.tp.succession.entity.PositionRisk;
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
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 测的是「关键岗位风险评级算法」：{@code SuccessionService#assessRisk}。
 *
 * 口径来源：SuccessionService.assessRisk(...) 第 554~614 行。
 *  1) vacancyRisk = max(0, 100 − 最高候选总分)；
 *  2) reserveRisk = max(0, 要求储备 − 一年内可接班人数) × 100 / 要求储备，
 *     其中"一年内可接班" = IMMEDIATE + ONE_YEAR（readiness 不等于 TWO_YEAR）；
 *  3) 岗位风险分 = max(vacancyRisk, reserveRisk)，≥70 判 3 级、≥40 判 2 级、否则 1 级；
 *  4) status=3（已淘汰）的候选不计入最高分与储备人数。
 * 全部 Mapper 用 Mockito 打桩，纯单元测试，不连数据库。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("关键岗位风险评级算法")
class PositionRiskAssessTest {

    private static final long KP_ID = 1L;
    private static final long POSITION_ID = 100L;
    private static final long DEPT_ID = 10L;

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

        Position position = new Position();
        position.setId(POSITION_ID);
        position.setPositionName("技术总监");
        position.setDeptId(DEPT_ID);
        when(positionMapper.selectById(POSITION_ID)).thenReturn(position);
    }

    @Test
    @DisplayName("高风险：储备为 0 人 → reserveRisk=100，判 3 级")
    void shouldRateHighRiskWhenNoReserve() {
        givenKeyPosition(2);
        // 唯一候选只有两年内可接班 → 一年内可接班人数 = 0
        when(candidateMapper.selectList(any())).thenReturn(List.of(
                candidate(201L, "50.00", "TWO_YEAR", 1)));

        RiskAssessResult result = service.assessRisk(KP_ID, ADMIN);

        assertThat(result.vacancyRisk()).isEqualByComparingTo(new BigDecimal("50.00"));
        assertThat(result.reserveRisk()).isEqualByComparingTo(new BigDecimal("100.00"));
        assertThat(result.riskLevel()).isEqualTo(3);
        assertThat(result.riskDesc()).contains("一年内可接班 0 人").contains("要求储备 2 人");

        PositionRisk saved = singleInsertedRisk();
        assertThat(saved.getKeyPositionId()).isEqualTo(KP_ID);
        assertThat(saved.getDeptId()).isEqualTo(DEPT_ID);
        assertThat(saved.getRiskLevel()).isEqualTo(3);
        assertThat(saved.getVacancyRisk()).isEqualByComparingTo(new BigDecimal("50.00"));
        assertThat(saved.getReserveRisk()).isEqualByComparingTo(new BigDecimal("100.00"));
        assertThat(saved.getAssessDate()).isEqualTo(LocalDate.now());
    }

    @Test
    @DisplayName("中风险：储备充足但最高候选仅 60 分 → vacancyRisk=40，判 2 级")
    void shouldRateMediumRiskWhenVacancyRiskIsForty() {
        givenKeyPosition(1);
        when(candidateMapper.selectList(any())).thenReturn(List.of(
                candidate(202L, "60.00", "ONE_YEAR", 1)));

        RiskAssessResult result = service.assessRisk(KP_ID, ADMIN);

        assertThat(result.vacancyRisk()).isEqualByComparingTo(new BigDecimal("40.00"));
        assertThat(result.reserveRisk()).isEqualByComparingTo(new BigDecimal("0.00"));
        assertThat(result.riskLevel()).isEqualTo(2);
    }

    @Test
    @DisplayName("低风险：有可立即接班的人且最高候选 90 分 → 判 1 级")
    void shouldRateLowRiskWhenReadyCandidateExists() {
        givenKeyPosition(1);
        when(candidateMapper.selectList(any())).thenReturn(List.of(
                candidate(203L, "90.00", "IMMEDIATE", 2)));

        RiskAssessResult result = service.assessRisk(KP_ID, ADMIN);

        assertThat(result.vacancyRisk()).isEqualByComparingTo(new BigDecimal("10.00"));
        assertThat(result.reserveRisk()).isEqualByComparingTo(new BigDecimal("0.00"));
        assertThat(result.riskLevel()).isEqualTo(1);
    }

    @Test
    @DisplayName("风险分取两者最大值而非平均：max(70, 50)=70 判 3 级，平均只有 60")
    void shouldTakeMaxOfVacancyAndReserveRisk() {
        givenKeyPosition(4);
        // 一年内可接班 2 人、要求储备 4 人 → reserveRisk = 2×100/4 = 50
        when(candidateMapper.selectList(any())).thenReturn(List.of(
                candidate(204L, "30.00", "IMMEDIATE", 1),
                candidate(205L, "20.00", "IMMEDIATE", 1)));

        RiskAssessResult result = service.assessRisk(KP_ID, ADMIN);

        assertThat(result.vacancyRisk()).isEqualByComparingTo(new BigDecimal("70.00"));
        assertThat(result.reserveRisk()).isEqualByComparingTo(new BigDecimal("50.00"));
        // 取 max → 70 → 3 级；若误用平均则 60 → 2 级
        assertThat(result.riskLevel()).isEqualTo(3);
    }

    @Test
    @DisplayName("已淘汰候选不计入：最高分与储备人数都按有效候选算")
    void shouldExcludeRejectedCandidates() {
        givenKeyPosition(2);
        when(candidateMapper.selectList(any())).thenReturn(List.of(
                // 已淘汰的 95 分 IMMEDIATE，必须被忽略
                candidate(206L, "95.00", "IMMEDIATE", 3),
                candidate(207L, "50.00", "IMMEDIATE", 1),
                candidate(208L, "40.00", "ONE_YEAR", 2)));

        RiskAssessResult result = service.assessRisk(KP_ID, ADMIN);

        // 有效候选最高分 50 → 空缺风险 50（而不是 100−95=5）
        assertThat(result.vacancyRisk()).isEqualByComparingTo(new BigDecimal("50.00"));
        // 一年内可接班 2 人 = 要求储备 2 人 → 储备风险 0
        assertThat(result.reserveRisk()).isEqualByComparingTo(new BigDecimal("0.00"));
        assertThat(result.riskLevel()).isEqualTo(2);
        assertThat(result.riskDesc()).contains("已淘汰 1 人不计入储备").contains("最高候选 50.00 分");
    }

    @Test
    @DisplayName("未配置要求储备时按 1 人兜底")
    void shouldDefaultMinReserveToOne() {
        givenKeyPosition(null);
        when(candidateMapper.selectList(any())).thenReturn(List.of(
                candidate(209L, "45.00", "ONE_YEAR", 1)));

        RiskAssessResult result = service.assessRisk(KP_ID, ADMIN);

        assertThat(result.riskDesc()).contains("要求储备 1 人");
        // 一年内可接班 1 人 = 要求储备 1 人 → 0；空缺风险 100−45 = 55 → 2 级
        assertThat(result.reserveRisk()).isEqualByComparingTo(new BigDecimal("0.00"));
        assertThat(result.vacancyRisk()).isEqualByComparingTo(new BigDecimal("55.00"));
        assertThat(result.riskLevel()).isEqualTo(2);
    }

    // ---------- 辅助 ----------

    private void givenKeyPosition(Integer minReserve) {
        KeyPosition kp = new KeyPosition();
        kp.setId(KP_ID);
        kp.setPositionId(POSITION_ID);
        kp.setDeptId(DEPT_ID);
        kp.setCriticalLevel(3);
        kp.setMinReserve(minReserve);
        when(keyPositionMapper.selectById(KP_ID)).thenReturn(kp);
    }

    private PositionRisk singleInsertedRisk() {
        ArgumentCaptor<PositionRisk> captor = ArgumentCaptor.forClass(PositionRisk.class);
        verify(riskMapper, times(1)).insert(captor.capture());
        return captor.getValue();
    }

    private static SuccessionCandidate candidate(long id, String totalScore, String readiness, int status) {
        SuccessionCandidate c = new SuccessionCandidate();
        c.setKeyPositionId(KP_ID);
        c.setCandidateId(id);
        c.setDeptId(DEPT_ID);
        c.setTotalScore(new BigDecimal(totalScore));
        c.setReadiness(readiness);
        c.setStatus(status);
        return c;
    }
}

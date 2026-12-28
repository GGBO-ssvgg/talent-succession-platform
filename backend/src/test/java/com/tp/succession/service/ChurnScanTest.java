package com.tp.succession.service;

import com.tp.archive.entity.Employee;
import com.tp.archive.entity.EmployeeSkill;
import com.tp.archive.entity.PerformanceRecord;
import com.tp.archive.entity.PotentialAssessment;
import com.tp.archive.mapper.DepartmentMapper;
import com.tp.archive.mapper.EmployeeMapper;
import com.tp.archive.mapper.EmployeeSkillMapper;
import com.tp.archive.mapper.PerformanceRecordMapper;
import com.tp.archive.mapper.PositionMapper;
import com.tp.archive.mapper.PotentialAssessmentMapper;
import com.tp.succession.dto.PoolChurnDtos.ScanResult;
import com.tp.succession.entity.ChurnRule;
import com.tp.succession.entity.ChurnWarning;
import com.tp.succession.mapper.ChurnRuleMapper;
import com.tp.succession.mapper.ChurnWarningLogMapper;
import com.tp.succession.mapper.ChurnWarningMapper;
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
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 测的是「流失预警规则扫描算法」：{@code ChurnService#scan}。
 *
 * 口径来源：ChurnService.scan(...) 第 136~230 行 + matches(...) 第 376~406 行。
 *  1) 规则条件存 JSON 数组 [{field, op, value}]，同一规则内多条条件为 AND；
 *  2) 命中规则的风险分累加，封顶 100，预警等级取命中规则的最高等级；
 *  3) 累加分低于分数线（配置项 tp.churn.min-score，默认 40）不生成预警；
 *  4) 同一员工 30 天内已有未闭环（handleStatus ∈ {0,1}）预警则跳过，计入 skipped；
 *  5) 可用指标字段只有 workYears / perfLatest / perfTrend / potentialScore / skillCount。
 * 全部 Mapper 用 Mockito 打桩，纯单元测试，不连数据库。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("流失预警扫描算法")
class ChurnScanTest {

    private static final long DEPT_ID = 10L;

    private static final CurrentUser ADMIN = new CurrentUser(1L, DEPT_ID, 1, null, List.of("admin"), List.of());

    @Mock
    private ChurnRuleMapper ruleMapper;
    @Mock
    private ChurnWarningMapper warningMapper;
    @Mock
    private ChurnWarningLogMapper logMapper;
    @Mock
    private EmployeeMapper employeeMapper;
    @Mock
    private PositionMapper positionMapper;
    @Mock
    private DepartmentMapper departmentMapper;
    @Mock
    private PerformanceRecordMapper performanceRecordMapper;
    @Mock
    private PotentialAssessmentMapper potentialMapper;
    @Mock
    private EmployeeSkillMapper employeeSkillMapper;

    private ChurnService service;

    @BeforeEach
    void setUp() {
        service = new ChurnService(ruleMapper, warningMapper, logMapper, employeeMapper,
                positionMapper, departmentMapper, performanceRecordMapper, potentialMapper,
                employeeSkillMapper);
        // minScore 由 @Value("${tp.churn.min-score:40}") 注入，脱离 Spring 容器时需手工回填默认分数线
        ReflectionTestUtils.setField(service, "minScore", new BigDecimal("40"));

        when(warningMapper.selectList(any())).thenReturn(List.of());
        when(performanceRecordMapper.selectList(any())).thenReturn(List.of());
        when(potentialMapper.selectList(any())).thenReturn(List.of());
        when(employeeSkillMapper.selectList(any())).thenReturn(List.of());
    }

    @Test
    @DisplayName("命中两条规则：风险分累加 20+25=45，等级取最高 2 级")
    void shouldAccumulateScoreWhenMultipleRulesMatched() {
        when(ruleMapper.selectList(any())).thenReturn(List.of(
                rule("低绩效预警", 20, 1, "[{\"field\":\"perfLatest\",\"op\":\"<=\",\"value\":\"70\"}]"),
                rule("绩效下滑预警", 25, 2, "[{\"field\":\"perfTrend\",\"op\":\"<\",\"value\":\"0\"}]")));
        when(employeeMapper.selectList(any())).thenReturn(List.of(employee(1L, "2")));
        // 最近绩效 65、上一年 75 → perfLatest=65、perfTrend=-10
        when(performanceRecordMapper.selectList(any())).thenReturn(List.of(
                perf(1L, 2025, "65"), perf(1L, 2024, "75")));
        when(employeeSkillMapper.selectList(any())).thenReturn(List.of(
                skill(1L, 501L), skill(1L, 502L)));

        ScanResult result = service.scan(ADMIN);

        assertThat(result.scanned()).isEqualTo(1);
        assertThat(result.created()).isEqualTo(1);
        assertThat(result.skipped()).isZero();

        ChurnWarning saved = singleInsertedWarning();
        assertThat(saved.getEmployeeId()).isEqualTo(1L);
        assertThat(saved.getDeptId()).isEqualTo(DEPT_ID);
        assertThat(saved.getRiskScore()).isEqualByComparingTo(new BigDecimal("45.00"));
        assertThat(saved.getWarningLevel()).isEqualTo(2);
        assertThat(saved.getHandleStatus()).isZero();
        assertThat(saved.getTriggerRules()).contains("低绩效预警").contains("绩效下滑预警");
        assertThat(saved.getTriggerDesc())
                .contains("工龄 2.0 年")
                .contains("最近绩效 65.0")
                .contains("技能 2 项");
        assertThat(saved.getWarningTime()).isNotNull();
    }

    @Test
    @DisplayName("累加分低于分数线：20 分 < 40 不生成预警")
    void shouldFilterOutWhenScoreBelowMinScore() {
        when(ruleMapper.selectList(any())).thenReturn(List.of(
                rule("工龄预警", 20, 1, "[{\"field\":\"workYears\",\"op\":\">=\",\"value\":\"5\"}]")));
        // 工龄 6 年确实命中规则，但单条只有 20 分，低于默认分数线 40
        when(employeeMapper.selectList(any())).thenReturn(List.of(employee(2L, "6")));

        ScanResult result = service.scan(ADMIN);

        assertThat(result.scanned()).isEqualTo(1);
        assertThat(result.created()).isZero();
        assertThat(result.skipped()).isZero();
        verify(warningMapper, never()).insert(any());
    }

    @Test
    @DisplayName("同员工 30 天内已有未关闭预警：跳过并计入 skipped")
    void shouldSkipWhenPendingWarningExistsWithin30Days() {
        when(ruleMapper.selectList(any())).thenReturn(List.of(
                rule("工龄预警", 60, 3, "[{\"field\":\"workYears\",\"op\":\">=\",\"value\":\"5\"}]")));
        when(employeeMapper.selectList(any())).thenReturn(List.of(employee(3L, "6")));
        ChurnWarning pending = new ChurnWarning();
        pending.setEmployeeId(3L);
        pending.setDeptId(DEPT_ID);
        pending.setHandleStatus(1);
        pending.setWarningTime(LocalDateTime.now().minusDays(5));
        when(warningMapper.selectList(any())).thenReturn(List.of(pending));

        ScanResult result = service.scan(ADMIN);

        assertThat(result.scanned()).isEqualTo(1);
        assertThat(result.created()).isZero();
        assertThat(result.skipped()).isEqualTo(1);
        assertThat(result.message()).contains("跳过已有预警 1 人");
        verify(warningMapper, never()).insert(any());
    }

    @Test
    @DisplayName("累加分超过 100 时封顶为 100")
    void shouldCapRiskScoreAtOneHundred() {
        when(ruleMapper.selectList(any())).thenReturn(List.of(
                rule("工龄预警", 60, 3, "[{\"field\":\"workYears\",\"op\":\">=\",\"value\":\"5\"}]"),
                rule("潜力偏低预警", 50, 2, "[{\"field\":\"potentialScore\",\"op\":\"<=\",\"value\":\"60\"}]")));
        when(employeeMapper.selectList(any())).thenReturn(List.of(employee(4L, "6")));
        when(potentialMapper.selectList(any())).thenReturn(List.of(potential(4L, 2025, "50")));

        ScanResult result = service.scan(ADMIN);

        assertThat(result.created()).isEqualTo(1);
        ChurnWarning saved = singleInsertedWarning();
        // 60 + 50 = 110 → 封顶 100
        assertThat(saved.getRiskScore()).isEqualByComparingTo(new BigDecimal("100.00"));
        assertThat(saved.getWarningLevel()).isEqualTo(3);
    }

    @Test
    @DisplayName("同一规则内多条件为 AND：有一条不满足则整条规则不命中")
    void shouldRequireAllConditionsInsideOneRule() {
        when(ruleMapper.selectList(any())).thenReturn(List.of(
                rule("工龄长且低绩效", 45, 2,
                        "[{\"field\":\"workYears\",\"op\":\">=\",\"value\":\"5\"},"
                                + "{\"field\":\"perfLatest\",\"op\":\"<\",\"value\":\"60\"}]")));
        // 工龄 6 年满足，绩效 90 不满足 → AND 不成立
        when(employeeMapper.selectList(any())).thenReturn(List.of(employee(5L, "6")));
        when(performanceRecordMapper.selectList(any())).thenReturn(List.of(perf(5L, 2025, "90")));

        ScanResult result = service.scan(ADMIN);

        assertThat(result.created()).isZero();
        verify(warningMapper, never()).insert(any());
    }

    @Test
    @DisplayName("没有启用的规则时直接返回，不扫描员工")
    void shouldReturnEarlyWhenNoEnabledRule() {
        when(ruleMapper.selectList(any())).thenReturn(List.of());

        ScanResult result = service.scan(ADMIN);

        assertThat(result.scanned()).isZero();
        assertThat(result.created()).isZero();
        assertThat(result.skipped()).isZero();
        assertThat(result.message()).isEqualTo("没有启用的预警规则");
        verify(employeeMapper, never()).selectList(any());
    }

    // ---------- 辅助 ----------

    private ChurnWarning singleInsertedWarning() {
        ArgumentCaptor<ChurnWarning> captor = ArgumentCaptor.forClass(ChurnWarning.class);
        verify(warningMapper, times(1)).insert(captor.capture());
        return captor.getValue();
    }

    private static ChurnRule rule(String name, int riskScore, int level, String conditionJson) {
        ChurnRule r = new ChurnRule();
        r.setRuleName(name);
        r.setRuleCondition(conditionJson);
        r.setRiskScore(BigDecimal.valueOf(riskScore));
        r.setWarningLevel(level);
        r.setEnabled(1);
        return r;
    }

    private static Employee employee(long id, String workYears) {
        Employee e = new Employee();
        e.setId(id);
        e.setName("员工" + id);
        e.setDeptId(DEPT_ID);
        e.setStatus(1);
        e.setWorkYears(new BigDecimal(workYears));
        return e;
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

    private static EmployeeSkill skill(long employeeId, long skillId) {
        EmployeeSkill s = new EmployeeSkill();
        s.setEmployeeId(employeeId);
        s.setSkillId(skillId);
        s.setSkillLevel(3);
        return s;
    }
}

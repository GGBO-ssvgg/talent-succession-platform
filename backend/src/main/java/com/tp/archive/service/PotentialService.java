package com.tp.archive.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tp.archive.dto.PotentialDtos.AssessRequest;
import com.tp.archive.dto.PotentialDtos.AssessmentVO;
import com.tp.archive.dto.PotentialDtos.IndicatorScore;
import com.tp.archive.dto.PotentialDtos.IndicatorVO;
import com.tp.archive.entity.EmployeeSkill;
import com.tp.archive.entity.PerformanceRecord;
import com.tp.archive.entity.PotentialAssessment;
import com.tp.archive.entity.PotentialIndicator;
import com.tp.archive.mapper.EmployeeSkillMapper;
import com.tp.archive.mapper.PerformanceRecordMapper;
import com.tp.archive.mapper.PotentialAssessmentMapper;
import com.tp.archive.mapper.PotentialIndicatorMapper;
import com.tp.common.BizException;
import com.tp.system.CurrentUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 潜力评分模型 v1。
 *
 * 总分 = Σ(指标分值 × 权重) / 100，指标分值统一归一到 0~100。
 * 其中「绩效趋势」「技能广度」由数据自动计算，其余由 HR 评估，避免全凭主观。
 * 输出携带分项贡献度，保证评分可解释（报告中可直接引用）。
 */
@Service
public class PotentialService {

    public static final String CODE_PERF_TREND = "PERF_TREND";
    public static final String CODE_SKILL_BREADTH = "SKILL_BREADTH";
    private static final String MODEL_VERSION = "v1";

    private final PotentialIndicatorMapper indicatorMapper;
    private final PotentialAssessmentMapper assessmentMapper;
    private final PerformanceRecordMapper performanceRecordMapper;
    private final EmployeeSkillMapper employeeSkillMapper;
    private final EmployeeService employeeService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public PotentialService(PotentialIndicatorMapper indicatorMapper,
                            PotentialAssessmentMapper assessmentMapper,
                            PerformanceRecordMapper performanceRecordMapper,
                            EmployeeSkillMapper employeeSkillMapper,
                            EmployeeService employeeService) {
        this.indicatorMapper = indicatorMapper;
        this.assessmentMapper = assessmentMapper;
        this.performanceRecordMapper = performanceRecordMapper;
        this.employeeSkillMapper = employeeSkillMapper;
        this.employeeService = employeeService;
    }

    public List<IndicatorVO> indicators() {
        return indicatorMapper.selectList(Wrappers.<PotentialIndicator>lambdaQuery()
                        .orderByAsc(PotentialIndicator::getSortNo))
                .stream()
                .map(i -> new IndicatorVO(i.getId(), i.getIndicatorCode(), i.getIndicatorName(), i.getWeight()))
                .toList();
    }

    public AssessmentVO get(Long employeeId, Integer year, CurrentUser user) {
        employeeService.get(employeeId, user);
        var wrapper = Wrappers.<PotentialAssessment>lambdaQuery()
                .eq(PotentialAssessment::getEmployeeId, employeeId)
                .orderByDesc(PotentialAssessment::getAssessYear)
                .last("LIMIT 1");
        if (year != null) {
            wrapper = Wrappers.<PotentialAssessment>lambdaQuery()
                    .eq(PotentialAssessment::getEmployeeId, employeeId)
                    .eq(PotentialAssessment::getAssessYear, year);
        }
        PotentialAssessment assessment = assessmentMapper.selectOne(wrapper);
        if (assessment == null) {
            return null;
        }
        return toVO(assessment);
    }

    @Transactional
    public AssessmentVO assess(Long employeeId, AssessRequest req, CurrentUser user) {
        var employee = employeeService.get(employeeId, user);
        List<PotentialIndicator> indicators = indicatorMapper.selectList(
                Wrappers.<PotentialIndicator>lambdaQuery().orderByAsc(PotentialIndicator::getSortNo));
        if (indicators.isEmpty()) {
            throw new BizException(2301, "潜力指标未配置");
        }

        Map<String, BigDecimal> values = new HashMap<>(req.values() == null ? Map.of() : req.values());
        if (!values.containsKey(CODE_PERF_TREND)) {
            values.put(CODE_PERF_TREND, perfTrendScore(employeeId));
        }
        if (!values.containsKey(CODE_SKILL_BREADTH)) {
            values.put(CODE_SKILL_BREADTH, skillBreadthScore(employeeId));
        }

        BigDecimal total = BigDecimal.ZERO;
        for (PotentialIndicator indicator : indicators) {
            BigDecimal value = values.getOrDefault(indicator.getIndicatorCode(), BigDecimal.ZERO);
            total = total.add(value.multiply(indicator.getWeight()));
        }
        total = total.divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);

        PotentialAssessment assessment = assessmentMapper.selectOne(Wrappers.<PotentialAssessment>lambdaQuery()
                .eq(PotentialAssessment::getEmployeeId, employeeId)
                .eq(PotentialAssessment::getAssessYear, req.assessYear()));
        boolean insert = assessment == null;
        if (insert) {
            assessment = new PotentialAssessment();
            assessment.setEmployeeId(employeeId);
            assessment.setDeptId(employee.deptId());
            assessment.setAssessYear(req.assessYear());
        }
        assessment.setIndicatorValues(writeJson(values));
        assessment.setTotalScore(total);
        assessment.setLevel(levelOf(total));
        assessment.setModelVersion(MODEL_VERSION);
        assessment.setAssessorId(user.id());
        if (insert) {
            assessmentMapper.insert(assessment);
        } else {
            assessmentMapper.updateById(assessment);
        }
        return toVO(assessment);
    }

    /** 近 3 年绩效斜率映射到 0~100：上升 10 分/年 ≈ 加分 80。 */
    private BigDecimal perfTrendScore(Long employeeId) {
        List<PerformanceRecord> records = performanceRecordMapper.selectList(
                Wrappers.<PerformanceRecord>lambdaQuery()
                        .eq(PerformanceRecord::getEmployeeId, employeeId)
                        .eq(PerformanceRecord::getPerfPeriod, "YEAR")
                        .orderByAsc(PerformanceRecord::getPerfYear));
        if (records.size() < 2) {
            return BigDecimal.valueOf(50);
        }
        List<PerformanceRecord> recent = records.subList(Math.max(0, records.size() - 3), records.size());
        BigDecimal first = recent.get(0).getScore();
        BigDecimal last = recent.get(recent.size() - 1).getScore();
        double slope = last.subtract(first).doubleValue() / (recent.size() - 1);
        double score = Math.max(0, Math.min(100, 50 + slope * 8));
        return BigDecimal.valueOf(score).setScale(2, RoundingMode.HALF_UP);
    }

    /** 技能广度：技能数量与平均等级共同决定，避免"只会一个技能但很精"。 */
    private BigDecimal skillBreadthScore(Long employeeId) {
        List<EmployeeSkill> skills = employeeSkillMapper.selectList(
                Wrappers.<EmployeeSkill>lambdaQuery().eq(EmployeeSkill::getEmployeeId, employeeId));
        if (skills.isEmpty()) {
            return BigDecimal.ZERO;
        }
        double avgLevel = skills.stream()
                .mapToInt(s -> s.getSkillLevel() == null ? 0 : s.getSkillLevel())
                .average().orElse(0);
        double score = Math.min(100, skills.size() * 6 + avgLevel * 10);
        return BigDecimal.valueOf(score).setScale(2, RoundingMode.HALF_UP);
    }

    private String levelOf(BigDecimal total) {
        if (total.compareTo(BigDecimal.valueOf(85)) >= 0) {
            return "高潜";
        }
        if (total.compareTo(BigDecimal.valueOf(70)) >= 0) {
            return "中潜";
        }
        return "一般";
    }

    private AssessmentVO toVO(PotentialAssessment assessment) {
        Map<String, BigDecimal> values = readJson(assessment.getIndicatorValues());
        List<PotentialIndicator> indicators = indicatorMapper.selectList(
                Wrappers.<PotentialIndicator>lambdaQuery().orderByAsc(PotentialIndicator::getSortNo));

        List<IndicatorScore> scores = new ArrayList<>();
        for (PotentialIndicator indicator : indicators) {
            BigDecimal value = values.getOrDefault(indicator.getIndicatorCode(), BigDecimal.ZERO);
            BigDecimal contribution = value.multiply(indicator.getWeight())
                    .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
            scores.add(new IndicatorScore(
                    indicator.getIndicatorCode(), indicator.getIndicatorName(), indicator.getWeight(),
                    value, contribution,
                    CODE_PERF_TREND.equals(indicator.getIndicatorCode())
                            || CODE_SKILL_BREADTH.equals(indicator.getIndicatorCode())));
        }
        return new AssessmentVO(assessment.getId(), assessment.getAssessYear(), assessment.getTotalScore(),
                assessment.getLevel(), assessment.getModelVersion(), scores);
    }

    private String writeJson(Map<String, BigDecimal> values) {
        try {
            return objectMapper.writeValueAsString(values);
        } catch (Exception e) {
            throw new BizException(2302, "指标数据序列化失败");
        }
    }

    private Map<String, BigDecimal> readJson(String json) {
        if (json == null || json.isBlank()) {
            return new HashMap<>();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<Map<String, BigDecimal>>() {
            });
        } catch (Exception e) {
            return new HashMap<>();
        }
    }

}

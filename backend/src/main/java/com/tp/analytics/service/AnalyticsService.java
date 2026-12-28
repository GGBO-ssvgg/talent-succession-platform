package com.tp.analytics.service;

import com.alibaba.excel.EasyExcel;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.tp.analytics.dto.AnalyticsDtos.DeptStat;
import com.tp.analytics.dto.AnalyticsDtos.ForecastPoint;
import com.tp.analytics.dto.AnalyticsDtos.ModelLogSaveRequest;
import com.tp.analytics.dto.AnalyticsDtos.ModelLogVO;
import com.tp.analytics.dto.AnalyticsDtos.OverviewVO;
import com.tp.analytics.dto.AnalyticsDtos.ReportInstanceVO;
import com.tp.analytics.dto.AnalyticsDtos.ReportTemplateSaveRequest;
import com.tp.analytics.dto.AnalyticsDtos.ReportTemplateVO;
import com.tp.analytics.dto.AnalyticsDtos.RiskDist;
import com.tp.analytics.entity.FlowForecast;
import com.tp.analytics.entity.ModelLog;
import com.tp.analytics.entity.ReportInstance;
import com.tp.analytics.entity.ReportTemplate;
import com.tp.analytics.mapper.FlowForecastMapper;
import com.tp.analytics.mapper.ModelLogMapper;
import com.tp.analytics.mapper.ReportInstanceMapper;
import com.tp.analytics.mapper.ReportTemplateMapper;
import com.tp.archive.entity.Department;
import com.tp.archive.entity.Employee;
import com.tp.archive.entity.PerformanceRecord;
import com.tp.archive.entity.PotentialAssessment;
import com.tp.archive.mapper.DepartmentMapper;
import com.tp.archive.mapper.EmployeeMapper;
import com.tp.archive.mapper.PerformanceRecordMapper;
import com.tp.archive.mapper.PositionMapper;
import com.tp.archive.mapper.PotentialAssessmentMapper;
import com.tp.common.BizException;
import com.tp.succession.entity.ChurnWarning;
import com.tp.succession.entity.KeyPosition;
import com.tp.succession.entity.PositionRisk;
import com.tp.succession.entity.SuccessionCandidate;
import com.tp.succession.mapper.ChurnWarningMapper;
import com.tp.succession.mapper.KeyPositionMapper;
import com.tp.succession.mapper.PositionRiskMapper;
import com.tp.succession.mapper.SuccessionCandidateMapper;
import com.tp.system.CurrentUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.File;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import static com.tp.common.CalcUtil.average;
import static com.tp.common.CalcUtil.percent;

/**
 * 数据分析：健康度概览、部门对比、趋势预测、报表与模型日志。
 *
 * 指标口径统一在此处计算，看板、报表、Agent 共用，避免"同一个流失率三个数"。
 */
@Service
public class AnalyticsService {

    private static final String REPORT_DIR = ".data/reports";

    private final EmployeeMapper employeeMapper;
    private final DepartmentMapper departmentMapper;
    private final PositionMapper positionMapper;
    private final PerformanceRecordMapper performanceRecordMapper;
    private final PotentialAssessmentMapper potentialMapper;
    private final KeyPositionMapper keyPositionMapper;
    private final SuccessionCandidateMapper candidateMapper;
    private final PositionRiskMapper riskMapper;
    private final ChurnWarningMapper warningMapper;
    private final FlowForecastMapper forecastMapper;
    private final ModelLogMapper modelLogMapper;
    private final ReportTemplateMapper templateMapper;
    private final ReportInstanceMapper instanceMapper;

    public AnalyticsService(EmployeeMapper employeeMapper,
                            DepartmentMapper departmentMapper,
                            PositionMapper positionMapper,
                            PerformanceRecordMapper performanceRecordMapper,
                            PotentialAssessmentMapper potentialMapper,
                            KeyPositionMapper keyPositionMapper,
                            SuccessionCandidateMapper candidateMapper,
                            PositionRiskMapper riskMapper,
                            ChurnWarningMapper warningMapper,
                            FlowForecastMapper forecastMapper,
                            ModelLogMapper modelLogMapper,
                            ReportTemplateMapper templateMapper,
                            ReportInstanceMapper instanceMapper) {
        this.employeeMapper = employeeMapper;
        this.departmentMapper = departmentMapper;
        this.positionMapper = positionMapper;
        this.performanceRecordMapper = performanceRecordMapper;
        this.potentialMapper = potentialMapper;
        this.keyPositionMapper = keyPositionMapper;
        this.candidateMapper = candidateMapper;
        this.riskMapper = riskMapper;
        this.warningMapper = warningMapper;
        this.forecastMapper = forecastMapper;
        this.modelLogMapper = modelLogMapper;
        this.templateMapper = templateMapper;
        this.instanceMapper = instanceMapper;
    }

    // ---------- 概览 ----------

    public OverviewVO overview(CurrentUser user) {
        Long deptScope = user.dataScope() != null && user.dataScope() != 1 ? user.deptId() : null;

        var employeeQuery = Wrappers.<Employee>lambdaQuery();
        if (deptScope != null) {
            employeeQuery.eq(Employee::getDeptId, deptScope);
        }
        List<Employee> employees = employeeMapper.selectList(employeeQuery);
        long active = employees.stream().filter(e -> e.getStatus() != null && e.getStatus() == 1).count();
        long left = employees.stream().filter(e -> e.getStatus() != null && e.getStatus() == 3).count();
        long newHire = employees.stream()
                .filter(e -> e.getHireDate() != null && e.getHireDate().isAfter(LocalDate.now().minusYears(1)))
                .count();

        List<KeyPosition> keyPositions = keyPositionMapper.selectList(Wrappers.<KeyPosition>lambdaQuery());
        if (deptScope != null) {
            keyPositions = keyPositions.stream().filter(k -> Objects.equals(k.getDeptId(), deptScope)).toList();
        }
        List<Long> keyIds = keyPositions.stream().map(KeyPosition::getId).toList();
        List<SuccessionCandidate> candidates = keyIds.isEmpty() ? List.of()
                : candidateMapper.selectList(Wrappers.<SuccessionCandidate>lambdaQuery()
                        .in(SuccessionCandidate::getKeyPositionId, keyIds));
        Map<Long, List<SuccessionCandidate>> byPosition = candidates.stream()
                .collect(Collectors.groupingBy(SuccessionCandidate::getKeyPositionId));

        long withCandidate = keyPositions.stream().filter(k -> !byPosition.getOrDefault(k.getId(), List.of()).isEmpty()).count();
        long sufficient = keyPositions.stream().filter(k -> {
            long ready = byPosition.getOrDefault(k.getId(), List.of()).stream()
                    .filter(c -> !"TWO_YEAR".equals(c.getReadiness())).count();
            int min = k.getMinReserve() == null ? 1 : k.getMinReserve();
            return ready >= min;
        }).count();

        Map<Long, Integer> riskLevels = latestRiskLevels(keyIds);
        long highRisk = riskLevels.values().stream().filter(v -> v == 3).count();
        long highWarning = warningMapper.selectCount(Wrappers.<ChurnWarning>lambdaQuery()
                .eq(ChurnWarning::getWarningLevel, 3)
                .eq(deptScope != null, ChurnWarning::getDeptId, deptScope)
                .in(ChurnWarning::getHandleStatus, 0, 1));

        Map<String, Object> metrics = new HashMap<>();
        metrics.put("activeCount", active);
        metrics.put("deptCount", departmentMapper.selectCount(null));
        metrics.put("keyPositionCount", keyPositions.size());
        metrics.put("teamIntegrity", percent(withCandidate, keyPositions.size()));
        metrics.put("reserveAdequacy", percent(sufficient, keyPositions.size()));
        metrics.put("highRiskRatio", percent(highRisk, keyPositions.size()));
        metrics.put("churnRate", percent(left, employees.size()));
        metrics.put("hireRate", percent(newHire, active));
        metrics.put("highWarningCount", highWarning);
        // 口径说明：highWarningCount 是"员工流失预警"，riskDist 是"关键岗位继任风险"，两者不可混用
        metrics.put("highWarningCountScope", "员工流失预警(level=3且未处理)条数");
        metrics.put("riskDistScope", "关键岗位继任风险等级分布，统计对象是关键岗位而非员工");

        return new OverviewVO(metrics, deptStats(employees, deptScope), riskDist(riskLevels));
    }

    private List<DeptStat> deptStats(List<Employee> employees, Long deptScope) {
        Map<Long, String> deptNames = departmentMapper.selectList(null).stream()
                .collect(Collectors.toMap(Department::getId, Department::getDeptName));

        Map<Long, BigDecimal> perfs = latestPerformance();
        Map<Long, BigDecimal> potentials = latestPotential();
        Map<Long, Long> warnings = warningMapper.selectList(Wrappers.<ChurnWarning>lambdaQuery()
                        .in(ChurnWarning::getHandleStatus, 0, 1))
                .stream().collect(Collectors.groupingBy(ChurnWarning::getDeptId, Collectors.counting()));
        Map<Long, Long> keys = keyPositionMapper.selectList(null).stream()
                .collect(Collectors.groupingBy(KeyPosition::getDeptId, Collectors.counting()));

        Map<Long, List<Employee>> byDept = employees.stream()
                .filter(e -> e.getStatus() != null && e.getStatus() == 1)
                .collect(Collectors.groupingBy(Employee::getDeptId));

        return byDept.entrySet().stream()
                .filter(e -> deptScope == null || Objects.equals(e.getKey(), deptScope))
                .map(e -> {
                    List<Employee> list = e.getValue();
                    BigDecimal avgPerf = average(list.stream()
                            .map(x -> perfs.get(x.getId())).filter(Objects::nonNull).toList());
                    BigDecimal avgPotential = average(list.stream()
                            .map(x -> potentials.get(x.getId())).filter(Objects::nonNull).toList());
                    return new DeptStat(e.getKey(), deptNames.getOrDefault(e.getKey(), ""), list.size(),
                            avgPerf, avgPotential,
                            warnings.getOrDefault(e.getKey(), 0L).intValue(),
                            keys.getOrDefault(e.getKey(), 0L).intValue());
                })
                .sorted((a, b) -> Integer.compare(b.headcount(), a.headcount()))
                .toList();
    }

    private List<RiskDist> riskDist(Map<Long, Integer> levels) {
        int high = (int) levels.values().stream().filter(v -> v == 3).count();
        int mid = (int) levels.values().stream().filter(v -> v == 2).count();
        int low = (int) levels.values().stream().filter(v -> v == 1).count();
        return List.of(new RiskDist(3, "岗位高危", high), new RiskDist(2, "岗位中风险", mid),
                new RiskDist(1, "岗位低风险", low));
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

    // ---------- 趋势预测 ----------

    /**
     * 趋势口径：入职只统计历史实际（招聘人数由公司计划决定，不做预测）；
     * 流出按 employee.leave_date 统计历史实际，未来两年取最近 3 年实际均值。
     * 结果写 flow_forecast（仅未来流出预测），附带上下界（±15%）。
     */
    @Transactional
    public List<ForecastPoint> forecast(Long deptId) {
        var query = Wrappers.<Employee>lambdaQuery();
        if (deptId != null) {
            query.eq(Employee::getDeptId, deptId);
        }
        List<Employee> employees = employeeMapper.selectList(query);

        int currentYear = LocalDate.now().getYear();
        Map<Integer, Integer> inflowByYear = new HashMap<>();
        Map<Integer, Integer> outflowByYear = new HashMap<>();
        for (Employee employee : employees) {
            if (employee.getHireDate() != null) {
                inflowByYear.merge(employee.getHireDate().getYear(), 1, Integer::sum);
            }
            if (employee.getStatus() != null && employee.getStatus() == 3 && employee.getLeaveDate() != null) {
                outflowByYear.merge(employee.getLeaveDate().getYear(), 1, Integer::sum);
            }
        }

        List<Integer> years = new ArrayList<>();
        List<Double> inflow = new ArrayList<>();
        List<Double> outflow = new ArrayList<>();
        for (int y = currentYear - 4; y <= currentYear; y++) {
            years.add(y);
            inflow.add((double) inflowByYear.getOrDefault(y, 0));
            outflow.add((double) outflowByYear.getOrDefault(y, 0));
        }

        // 未来流出取最近 3 年实际均值，避免单年波动
        double recent = outflow.subList(Math.max(0, outflow.size() - 3), outflow.size()).stream()
                .mapToDouble(Double::doubleValue).average().orElse(0);

        List<ForecastPoint> points = new ArrayList<>();
        for (int i = 0; i < years.size(); i++) {
            points.add(point("INFLOW", years.get(i), inflow.get(i), false));
            points.add(point("OUTFLOW", years.get(i), outflow.get(i), false));
        }
        for (int i = 1; i <= 2; i++) {
            points.add(point("OUTFLOW", currentYear + i, recent, true));
        }

        LocalDate today = LocalDate.now();
        // 唯一索引 (dept_id, metric_code, forecast_period) 不含 calc_date，
        // 重算前按部门清空全部历史预测，否则跨天重算会唯一键冲突
        forecastMapper.deleteByDept(deptId == null ? 0L : deptId);
        for (ForecastPoint point : points) {
            if (!point.forecast()) {
                continue;
            }
            FlowForecast entity = new FlowForecast();
            entity.setDeptId(deptId == null ? 0L : deptId);
            entity.setMetricCode(point.metricCode());
            entity.setForecastPeriod(point.period());
            entity.setForecastValue(point.value());
            entity.setLowerBound(point.lower());
            entity.setUpperBound(point.upper());
            entity.setCalcDate(today);
            forecastMapper.insert(entity);
        }
        return points;
    }

    private ForecastPoint point(String code, int year, double value, boolean future) {
        BigDecimal v = BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP);
        BigDecimal delta = v.multiply(BigDecimal.valueOf(0.15)).setScale(2, RoundingMode.HALF_UP);
        return new ForecastPoint(code, String.valueOf(year), v,
                v.subtract(delta).max(BigDecimal.ZERO), v.add(delta), future);
    }

    // ---------- 模型日志 ----------

    public List<ModelLogVO> modelLogs() {
        return modelLogMapper.selectList(Wrappers.<ModelLog>lambdaQuery()
                        .orderByDesc(ModelLog::getTrainTime).last("LIMIT 50"))
                .stream()
                .map(l -> new ModelLogVO(l.getId(), l.getModelCode(), l.getModelName(), l.getTrainType(),
                        l.getTrainParams(), l.getAccuracy(), l.getDatasetSize(), l.getVersion(),
                        l.getTrainTime(), l.getOperator(), l.getRemark()))
                .toList();
    }

    public Long saveModelLog(ModelLogSaveRequest req) {
        ModelLog log = new ModelLog();
        log.setModelCode(req.modelCode());
        log.setModelName(req.modelName());
        log.setTrainType(req.trainType() == null ? "EVAL" : req.trainType());
        log.setTrainParams(req.trainParams());
        log.setAccuracy(req.accuracy());
        log.setDatasetSize(req.datasetSize());
        log.setVersion(req.version());
        log.setTrainTime(LocalDateTime.now());
        log.setRemark(req.remark());
        modelLogMapper.insert(log);
        return log.getId();
    }

    // ---------- 报表 ----------

    public List<ReportTemplateVO> templates() {
        return templateMapper.selectList(Wrappers.<ReportTemplate>lambdaQuery()
                        .orderByDesc(ReportTemplate::getId))
                .stream()
                .map(t -> new ReportTemplateVO(t.getId(), t.getTemplateName(), t.getBizModule(),
                        t.getDescription(), t.getConfigJson(), t.getStatus()))
                .toList();
    }

    public Long saveTemplate(Long id, ReportTemplateSaveRequest req) {
        ReportTemplate template = id == null ? new ReportTemplate() : templateMapper.selectById(id);
        if (template == null) {
            throw new BizException(2901, "模板不存在");
        }
        template.setTemplateName(req.templateName());
        template.setBizModule(req.bizModule());
        template.setDescription(req.description());
        template.setConfigJson(req.configJson());
        template.setStatus(1);
        if (id == null) {
            templateMapper.insert(template);
        } else {
            templateMapper.updateById(template);
        }
        return template.getId();
    }

    public void deleteTemplate(Long id) {
        templateMapper.deleteById(id);
    }

    @Transactional
    public Long generateReport(Long templateId, CurrentUser user) {
        ReportTemplate template = templateMapper.selectById(templateId);
        if (template == null) {
            throw new BizException(2902, "模板不存在");
        }
        long start = System.currentTimeMillis();
        List<String> head = List.of("部门", "在职人数", "平均绩效", "平均潜力", "开放预警", "关键岗位");
        List<List<Object>> data = new ArrayList<>();
        for (DeptStat stat : overview(user).deptCompare()) {
            data.add(List.of(stat.deptName(), stat.headcount(), stat.avgPerf(), stat.avgPotential(),
                    stat.warningCount(), stat.keyPositions()));
        }

        ReportInstance instance = new ReportInstance();
        instance.setTemplateId(templateId);
        instance.setTemplateName(template.getTemplateName());
        instance.setFileFormat("EXCEL");
        instance.setCreatorId(user.id());
        instance.setDeptId(user.deptId());
        instance.setGenerateTime(LocalDateTime.now());
        try {
            File dir = new File(REPORT_DIR);
            if (!dir.exists()) {
                dir.mkdirs();
            }
            String fileName = "report-" + System.currentTimeMillis() + ".xlsx";
            File file = new File(dir, fileName);
            List<List<String>> excelHead = head.stream().map(List::of).toList();
            EasyExcel.write(file).head(excelHead).sheet("人才盘点").doWrite(data);

            instance.setFilePath(file.getAbsolutePath());
            instance.setStatus(1);
            instance.setCostMs((int) (System.currentTimeMillis() - start));
            instanceMapper.insert(instance);
            return instance.getId();
        } catch (Exception e) {
            instance.setStatus(2);
            instance.setErrorMsg(e.getMessage());
            instanceMapper.insert(instance);
            throw new BizException(2903, "报表生成失败：" + e.getMessage());
        }
    }

    public ReportInstance instance(Long id) {
        ReportInstance instance = instanceMapper.selectById(id);
        if (instance == null) {
            throw new BizException(2904, "报表不存在");
        }
        return instance;
    }

    public List<ReportInstanceVO> instances(CurrentUser user) {
        var wrapper = Wrappers.<ReportInstance>lambdaQuery()
                .orderByDesc(ReportInstance::getGenerateTime);
        if (user.dataScope() != null && user.dataScope() == 2) {
            wrapper.eq(ReportInstance::getDeptId, user.deptId());
        } else if (user.dataScope() != null && user.dataScope() == 3) {
            wrapper.eq(ReportInstance::getCreatorId, user.id());
        }
        return instanceMapper.selectList(wrapper).stream()
                .map(i -> new ReportInstanceVO(i.getId(), i.getTemplateName(), i.getFileFormat(),
                        i.getStatus(), i.getErrorMsg(), i.getGenerateTime(), i.getCostMs()))
                .toList();
    }

    // ---------- 工具 ----------

    private Map<Long, BigDecimal> latestPerformance() {
        Map<Long, BigDecimal> result = new HashMap<>();
        for (PerformanceRecord record : performanceRecordMapper.selectList(
                Wrappers.<PerformanceRecord>lambdaQuery()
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
}

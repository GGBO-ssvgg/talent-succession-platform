package com.tp.succession.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import com.tp.common.BizException;
import com.tp.common.ExcelExport;
import com.tp.succession.dto.ChurnWarningExcelRow;
import com.tp.succession.dto.PoolChurnDtos.ChurnRuleSaveRequest;
import com.tp.succession.dto.PoolChurnDtos.ChurnRuleVO;
import com.tp.succession.dto.PoolChurnDtos.ChurnWarningVO;
import com.tp.succession.dto.PoolChurnDtos.RuleCondition;
import com.tp.succession.dto.PoolChurnDtos.ScanResult;
import com.tp.succession.dto.PoolChurnDtos.WarningLogVO;
import com.tp.succession.entity.ChurnRule;
import com.tp.succession.entity.ChurnWarning;
import com.tp.succession.entity.ChurnWarningLog;
import com.tp.succession.mapper.ChurnRuleMapper;
import com.tp.succession.mapper.ChurnWarningLogMapper;
import com.tp.succession.mapper.ChurnWarningMapper;
import com.tp.system.CurrentUser;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 流失预警：规则引擎 + 定时扫描 + 处置流转。
 *
 * 规则条件为 AND 组合，命中后累加风险分（上限 100），等级取最高。
 * 同一员工 30 天内存在未闭环预警时不重复生成，避免刷屏。
 */
@Service
public class ChurnService {

    private static final Set<String> FIELDS = Set.of(
            "workYears", "perfLatest", "perfTrend", "potentialScore", "skillCount");

    @org.springframework.beans.factory.annotation.Value("${tp.churn.min-score:40}")
    private java.math.BigDecimal minScore;

    private final ChurnRuleMapper ruleMapper;
    private final ChurnWarningMapper warningMapper;
    private final ChurnWarningLogMapper logMapper;
    private final EmployeeMapper employeeMapper;
    private final PositionMapper positionMapper;
    private final DepartmentMapper departmentMapper;
    private final PerformanceRecordMapper performanceRecordMapper;
    private final PotentialAssessmentMapper potentialMapper;
    private final EmployeeSkillMapper employeeSkillMapper;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public ChurnService(ChurnRuleMapper ruleMapper,
                        ChurnWarningMapper warningMapper,
                        ChurnWarningLogMapper logMapper,
                        EmployeeMapper employeeMapper,
                        PositionMapper positionMapper,
                        DepartmentMapper departmentMapper,
                        PerformanceRecordMapper performanceRecordMapper,
                        PotentialAssessmentMapper potentialMapper,
                        EmployeeSkillMapper employeeSkillMapper) {
        this.ruleMapper = ruleMapper;
        this.warningMapper = warningMapper;
        this.logMapper = logMapper;
        this.employeeMapper = employeeMapper;
        this.positionMapper = positionMapper;
        this.departmentMapper = departmentMapper;
        this.performanceRecordMapper = performanceRecordMapper;
        this.potentialMapper = potentialMapper;
        this.employeeSkillMapper = employeeSkillMapper;
    }

    // ---------- 规则 ----------

    public List<ChurnRuleVO> rules() {
        return ruleMapper.selectList(Wrappers.<ChurnRule>lambdaQuery().orderByAsc(ChurnRule::getId))
                .stream()
                .map(r -> new ChurnRuleVO(r.getId(), r.getRuleName(), readConditions(r.getRuleCondition()),
                        r.getRiskScore(), r.getWarningLevel(), r.getEnabled(), r.getNotifyTo()))
                .toList();
    }

    public Long saveRule(Long id, ChurnRuleSaveRequest req) {
        for (RuleCondition condition : req.conditions()) {
            if (!FIELDS.contains(condition.field())) {
                throw new BizException(2501, "不支持的规则字段：" + condition.field());
            }
        }
        ChurnRule rule = id == null ? new ChurnRule() : ruleMapper.selectById(id);
        if (rule == null) {
            throw new BizException(2502, "规则不存在");
        }
        rule.setRuleName(req.ruleName());
        rule.setRuleCondition(writeConditions(req.conditions()));
        rule.setRiskScore(req.riskScore());
        rule.setWarningLevel(req.warningLevel());
        rule.setEnabled(req.enabled() == null ? 1 : req.enabled());
        rule.setNotifyTo(req.notifyTo());
        if (id == null) {
            ruleMapper.insert(rule);
        } else {
            ruleMapper.updateById(rule);
        }
        return rule.getId();
    }

    public void deleteRule(Long id) {
        ruleMapper.deleteById(id);
    }

    // ---------- 扫描 ----------

    @Transactional
    public ScanResult scan(CurrentUser user) {
        List<ChurnRule> rules = ruleMapper.selectList(Wrappers.<ChurnRule>lambdaQuery()
                .eq(ChurnRule::getEnabled, 1));
        if (rules.isEmpty()) {
            return new ScanResult(0, 0, 0, "没有启用的预警规则");
        }

        var employeeQuery = Wrappers.<Employee>lambdaQuery().eq(Employee::getStatus, 1);
        if (user.dataScope() != null && user.dataScope() != 1) {
            employeeQuery.eq(Employee::getDeptId, user.deptId());
        }
        List<Employee> employees = employeeMapper.selectList(employeeQuery);
        if (employees.isEmpty()) {
            return new ScanResult(0, 0, 0, "没有可扫描的在职员工");
        }

        List<Long> ids = employees.stream().map(Employee::getId).toList();
        Map<Long, List<PerformanceRecord>> perfByEmployee = performanceRecordMapper.selectList(
                        Wrappers.<PerformanceRecord>lambdaQuery()
                                .in(PerformanceRecord::getEmployeeId, ids)
                                .eq(PerformanceRecord::getPerfPeriod, "YEAR")
                                .orderByDesc(PerformanceRecord::getPerfYear))
                .stream().collect(Collectors.groupingBy(PerformanceRecord::getEmployeeId));
        Map<Long, BigDecimal> potentialByEmployee = new HashMap<>();
        for (PotentialAssessment assessment : potentialMapper.selectList(
                Wrappers.<PotentialAssessment>lambdaQuery()
                        .in(PotentialAssessment::getEmployeeId, ids)
                        .orderByDesc(PotentialAssessment::getAssessYear))) {
            potentialByEmployee.putIfAbsent(assessment.getEmployeeId(), assessment.getTotalScore());
        }
        Map<Long, Long> skillCount = employeeSkillMapper.selectList(
                        Wrappers.<EmployeeSkill>lambdaQuery().in(EmployeeSkill::getEmployeeId, ids))
                .stream().collect(Collectors.groupingBy(EmployeeSkill::getEmployeeId, Collectors.counting()));

        LocalDateTime since = LocalDateTime.now().minusDays(30);
        Set<Long> pending = new HashSet<>();
        for (ChurnWarning warning : warningMapper.selectList(Wrappers.<ChurnWarning>lambdaQuery()
                .in(ChurnWarning::getEmployeeId, ids)
                .in(ChurnWarning::getHandleStatus, 0, 1)
                .ge(ChurnWarning::getWarningTime, since))) {
            pending.add(warning.getEmployeeId());
        }

        int created = 0;
        int skipped = 0;
        List<ChurnWarning> toInsert = new ArrayList<>();

        for (Employee employee : employees) {
            if (pending.contains(employee.getId())) {
                skipped++;
                continue;
            }
            Map<String, Double> metrics = metricsOf(employee, perfByEmployee, potentialByEmployee, skillCount);
            List<String> matchedNames = new ArrayList<>();
            BigDecimal score = BigDecimal.ZERO;
            int level = 0;

            for (ChurnRule rule : rules) {
                if (matches(rule, metrics)) {
                    matchedNames.add(rule.getRuleName());
                    score = score.add(rule.getRiskScore() == null ? BigDecimal.ZERO : rule.getRiskScore());
                    level = Math.max(level, rule.getWarningLevel() == null ? 1 : rule.getWarningLevel());
                }
            }
            if (matchedNames.isEmpty()) {
                continue;
            }
            score = score.min(BigDecimal.valueOf(100));
            // 单一弱信号不预警：需多信号共振或单条强规则达到分数线
            if (score.compareTo(minScore) < 0) {
                continue;
            }

            ChurnWarning warning = new ChurnWarning();
            warning.setEmployeeId(employee.getId());
            warning.setDeptId(employee.getDeptId());
            warning.setRiskScore(score.setScale(2, RoundingMode.HALF_UP));
            warning.setWarningLevel(level);
            warning.setTriggerRules(matchedNames.toString());
            warning.setTriggerDesc("命中规则：" + String.join("、", matchedNames)
                    + "；工龄 " + metrics.get("workYears") + " 年，最近绩效 " + metrics.get("perfLatest")
                    + "，技能 " + metrics.get("skillCount").intValue() + " 项");
            warning.setWarningTime(LocalDateTime.now());
            warning.setHandleStatus(0);
            toInsert.add(warning);
        }

        for (ChurnWarning warning : toInsert) {
            warningMapper.insert(warning);
            created++;
        }
        return new ScanResult(employees.size(), created, skipped,
                "扫描 " + employees.size() + " 人，新增预警 " + created + " 条，跳过已有预警 " + skipped + " 人");
    }

    // ---------- 预警清单与处置 ----------

    public List<ChurnWarningVO> warnings(CurrentUser user, Integer status, Integer level) {
        var wrapper = Wrappers.<ChurnWarning>lambdaQuery()
                .orderByDesc(ChurnWarning::getWarningLevel)
                .orderByDesc(ChurnWarning::getRiskScore);
        if (user.dataScope() != null && user.dataScope() != 1) {
            wrapper.eq(ChurnWarning::getDeptId, user.deptId());
        }
        wrapper.eq(status != null, ChurnWarning::getHandleStatus, status)
                .eq(level != null, ChurnWarning::getWarningLevel, level);

        List<ChurnWarning> list = warningMapper.selectList(wrapper);
        if (list.isEmpty()) {
            return List.of();
        }
        Map<Long, Employee> employees = employeeMapper.selectBatchIds(
                        list.stream().map(ChurnWarning::getEmployeeId).distinct().toList())
                .stream().collect(Collectors.toMap(Employee::getId, e -> e));
        Map<Long, Position> positions = positionMapper.selectList(null).stream()
                .collect(Collectors.toMap(Position::getId, p -> p));
        Map<Long, String> deptNames = departmentMapper.selectList(null).stream()
                .collect(Collectors.toMap(Department::getId, Department::getDeptName));

        return list.stream().map(w -> {
            Employee employee = employees.get(w.getEmployeeId());
            Position position = employee == null ? null : positions.get(employee.getPositionId());
            return new ChurnWarningVO(w.getId(), w.getEmployeeId(),
                    employee == null ? "已离职" : employee.getName(),
                    deptNames.getOrDefault(w.getDeptId(), ""),
                    position == null ? "" : position.getPositionName(),
                    w.getRiskScore(), w.getWarningLevel(), w.getTriggerDesc(), w.getWarningTime(),
                    w.getHandleStatus(), w.getHandlerId() == null ? null : "HR#" + w.getHandlerId(), w.getHandleTime());
        }).toList();
    }

    @Transactional
    public void handle(Long warningId, Integer status, String remark, CurrentUser user) {
        ChurnWarning warning = warningMapper.selectById(warningId);
        if (warning == null) {
            throw new BizException(2503, "预警记录不存在");
        }
        if (user.dataScope() != null && user.dataScope() != 1
                && !Objects.equals(warning.getDeptId(), user.deptId())) {
            throw new BizException(1403, "无权限处置该部门预警");
        }
        warning.setHandleStatus(status);
        warning.setHandlerId(user.id());
        warning.setHandleTime(LocalDateTime.now());
        warningMapper.updateById(warning);

        ChurnWarningLog log = new ChurnWarningLog();
        log.setWarningId(warningId);
        log.setAction(switch (status) {
            case 1 -> "跟进中";
            case 2 -> "已解除";
            case 3 -> "误报";
            default -> "待处理";
        });
        log.setRemark(remark);
        log.setOperatorId(user.id());
        logMapper.insert(log);
    }

    public List<WarningLogVO> logs(Long warningId, CurrentUser user) {
        ChurnWarning warning = warningMapper.selectById(warningId);
        if (warning == null) {
            throw new BizException(2503, "预警记录不存在");
        }
        if (user.dataScope() != null && user.dataScope() != 1
                && !Objects.equals(warning.getDeptId(), user.deptId())) {
            throw new BizException(1403, "无权限查看该部门预警的处置记录");
        }
        return logMapper.selectList(Wrappers.<ChurnWarningLog>lambdaQuery()
                        .eq(ChurnWarningLog::getWarningId, warningId)
                        .orderByDesc(ChurnWarningLog::getId))
                .stream()
                .map(l -> new WarningLogVO(l.getId(), l.getAction(), l.getRemark(), l.getOperatorId(), l.getCreateTime()))
                .toList();
    }

    /** 预警清单导出：按当前筛选条件与数据范围导出，口径与页面完全一致。 */
    public void exportWarnings(CurrentUser user, Integer status, Integer level, HttpServletResponse response) {
        List<ChurnWarningExcelRow> rows = warnings(user, status, level).stream().map(w -> {
            ChurnWarningExcelRow row = new ChurnWarningExcelRow();
            row.setEmployeeName(w.employeeName());
            row.setDeptName(w.deptName());
            row.setPositionName(w.positionName());
            row.setRiskScore(w.riskScore());
            row.setWarningLevel(levelText(w.warningLevel()));
            row.setTriggerDesc(w.triggerDesc());
            row.setWarningTime(w.warningTime());
            row.setHandleStatus(handleStatusText(w.handleStatus()));
            row.setHandlerName(w.handlerName());
            row.setHandleTime(w.handleTime());
            return row;
        }).toList();
        ExcelExport.write(response, rows, ChurnWarningExcelRow.class, "流失预警清单");
    }

    private String levelText(Integer level) {
        if (level == null) {
            return "";
        }
        return switch (level) {
            case 3 -> "高危";
            case 2 -> "警告";
            default -> "提示";
        };
    }

    private String handleStatusText(Integer status) {
        if (status == null) {
            return "";
        }
        return switch (status) {
            case 1 -> "跟进中";
            case 2 -> "已解除";
            case 3 -> "误报";
            default -> "待处理";
        };
    }

    // ---------- 内部 ----------

    private Map<String, Double> metricsOf(Employee employee,
                                          Map<Long, List<PerformanceRecord>> perfByEmployee,
                                          Map<Long, BigDecimal> potentialByEmployee,
                                          Map<Long, Long> skillCount) {
        List<PerformanceRecord> records = perfByEmployee.getOrDefault(employee.getId(), List.of());
        double latest = records.isEmpty() ? 60 : records.get(0).getScore().doubleValue();
        double trend = 0;
        if (records.size() >= 2) {
            trend = latest - records.get(1).getScore().doubleValue();
        }
        Map<String, Double> metrics = new HashMap<>();
        metrics.put("workYears", employee.getWorkYears() == null ? 0 : employee.getWorkYears().doubleValue());
        metrics.put("perfLatest", latest);
        metrics.put("perfTrend", trend);
        metrics.put("potentialScore", potentialByEmployee.getOrDefault(employee.getId(), BigDecimal.valueOf(60)).doubleValue());
        metrics.put("skillCount", skillCount.getOrDefault(employee.getId(), 0L).doubleValue());
        return metrics;
    }

    private boolean matches(ChurnRule rule, Map<String, Double> metrics) {
        List<RuleCondition> conditions = readConditions(rule.getRuleCondition());
        if (conditions.isEmpty()) {
            return false;
        }
        for (RuleCondition condition : conditions) {
            Double actual = metrics.get(condition.field());
            if (actual == null) {
                return false;
            }
            double expected;
            try {
                expected = Double.parseDouble(condition.value());
            } catch (NumberFormatException e) {
                return false;
            }
            boolean ok = switch (condition.op()) {
                case ">=" -> actual >= expected;
                case ">" -> actual > expected;
                case "<=" -> actual <= expected;
                case "<" -> actual < expected;
                case "=" -> Math.abs(actual - expected) < 1e-6;
                case "!=" -> Math.abs(actual - expected) >= 1e-6;
                default -> false;
            };
            if (!ok) {
                return false;
            }
        }
        return true;
    }

    private List<RuleCondition> readConditions(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<RuleCondition>>() {
            });
        } catch (Exception e) {
            return List.of();
        }
    }

    private String writeConditions(List<RuleCondition> conditions) {
        try {
            return objectMapper.writeValueAsString(conditions);
        } catch (Exception e) {
            throw new BizException(2504, "规则条件序列化失败");
        }
    }
}

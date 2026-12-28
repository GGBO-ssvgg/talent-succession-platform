package com.tp.system.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.tp.analytics.entity.ReportInstance;
import com.tp.analytics.entity.SysOperationLog;
import com.tp.analytics.mapper.ReportInstanceMapper;
import com.tp.analytics.mapper.SysOperationLogMapper;
import com.tp.archive.mapper.EmployeeMapper;
import com.tp.succession.mapper.ChurnWarningMapper;
import com.tp.system.entity.AiToolCallLog;
import com.tp.system.entity.SysLoginLog;
import com.tp.system.mapper.AgentSessionMapper;
import com.tp.system.mapper.AiToolCallLogMapper;
import com.tp.system.mapper.SysLoginLogMapper;
import com.tp.system.mapper.SysUserMapper;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** 系统监控：三端健康、数据规模、Agent 调用质量与最近审计。 */
@Service
public class SystemMonitorService {

    private final EmployeeMapper employeeMapper;
    private final ChurnWarningMapper warningMapper;
    private final AgentSessionMapper sessionMapper;
    private final AiToolCallLogMapper toolLogMapper;
    private final SysLoginLogMapper loginLogMapper;
    private final SysOperationLogMapper operationLogMapper;
    private final ReportInstanceMapper reportMapper;
    private final SysUserMapper userMapper;
    private final StringRedisTemplate redisTemplate;

    public SystemMonitorService(EmployeeMapper employeeMapper,
                                ChurnWarningMapper warningMapper,
                                AgentSessionMapper sessionMapper,
                                AiToolCallLogMapper toolLogMapper,
                                SysLoginLogMapper loginLogMapper,
                                SysOperationLogMapper operationLogMapper,
                                ReportInstanceMapper reportMapper,
                                SysUserMapper userMapper,
                                StringRedisTemplate redisTemplate) {
        this.employeeMapper = employeeMapper;
        this.warningMapper = warningMapper;
        this.sessionMapper = sessionMapper;
        this.toolLogMapper = toolLogMapper;
        this.loginLogMapper = loginLogMapper;
        this.operationLogMapper = operationLogMapper;
        this.reportMapper = reportMapper;
        this.userMapper = userMapper;
        this.redisTemplate = redisTemplate;
    }

    public Map<String, Object> monitor() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("services", services());
        result.put("counts", counts());
        result.put("agentStats", agentStats());
        result.put("recentOperations", recentOperations());
        result.put("recentLogins", recentLogins());
        result.put("recentReports", recentReports());
        result.put("generatedAt", LocalDateTime.now().toString());
        return result;
    }

    private List<Map<String, Object>> services() {
        List<Map<String, Object>> list = new ArrayList<>();
        list.add(service("后端服务", "UP", "当前请求正常响应", 0));
        long start = System.currentTimeMillis();
        try {
            employeeMapper.selectCount(null);
            list.add(service("MySQL", "UP", "tp_dev 连接正常", (int) (System.currentTimeMillis() - start)));
        } catch (Exception e) {
            list.add(service("MySQL", "DOWN", e.getMessage(), (int) (System.currentTimeMillis() - start)));
        }

        start = System.currentTimeMillis();
        try {
            redisTemplate.opsForValue().set("tp:monitor:ping", "1", Duration.ofSeconds(10));
            list.add(service("Redis", "UP", "缓存读写正常", (int) (System.currentTimeMillis() - start)));
        } catch (Exception e) {
            list.add(service("Redis", "DOWN", e.getMessage(), (int) (System.currentTimeMillis() - start)));
        }

        start = System.currentTimeMillis();
        try {
            SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
            factory.setConnectTimeout(1000);
            factory.setReadTimeout(2000);
            RestClient client = RestClient.builder().requestFactory(factory).build();
            String body = client.get().uri("http://localhost:8000/health").retrieve().body(String.class);
            list.add(service("Agent 服务", "UP", body == null ? "健康检查通过" : body,
                    (int) (System.currentTimeMillis() - start)));
        } catch (Exception e) {
            list.add(service("Agent 服务", "DOWN", "无法连接 8000：" + e.getMessage(),
                    (int) (System.currentTimeMillis() - start)));
        }
        return list;
    }

    private Map<String, Object> counts() {
        Map<String, Object> counts = new LinkedHashMap<>();
        counts.put("employees", employeeMapper.selectCount(null));
        counts.put("users", userMapper.selectCount(null));
        counts.put("warnings", warningMapper.selectCount(null));
        counts.put("agentSessions", sessionMapper.selectCount(null));
        counts.put("toolCalls", toolLogMapper.selectCount(null));
        counts.put("reportInstances", reportMapper.selectCount(null));
        counts.put("operationLogs", operationLogMapper.selectCount(null));
        counts.put("loginLogs", loginLogMapper.selectCount(null));
        return counts;
    }

    private Map<String, Object> agentStats() {
        List<AiToolCallLog> logs = toolLogMapper.selectList(Wrappers.<AiToolCallLog>lambdaQuery()
                .orderByDesc(AiToolCallLog::getCreateTime).last("LIMIT 1000"));
        long total = logs.size();
        long success = logs.stream().filter(l -> l.getSuccess() != null && l.getSuccess() == 1).count();
        BigDecimal avgCost = logs.stream().map(l -> l.getCostMs() == null ? 0 : l.getCostMs())
                .map(BigDecimal::valueOf).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (total > 0) {
            avgCost = avgCost.divide(BigDecimal.valueOf(total), 1, RoundingMode.HALF_UP);
        }
        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("totalCalls", total);
        stats.put("successCount", success);
        stats.put("successRate", total == 0 ? BigDecimal.ZERO
                : BigDecimal.valueOf(success * 100.0 / total).setScale(1, RoundingMode.HALF_UP));
        stats.put("avgCostMs", avgCost);
        stats.put("topTools", logs.stream().collect(Collectors.groupingBy(AiToolCallLog::getToolName,
                        Collectors.counting())).entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed()).limit(6)
                .map(e -> Map.of("tool", e.getKey(), "count", e.getValue())).toList());
        return stats;
    }

    private List<Map<String, Object>> recentOperations() {
        return operationLogMapper.selectList(Wrappers.<SysOperationLog>lambdaQuery()
                        .orderByDesc(SysOperationLog::getCreateTime).last("LIMIT 10"))
                .stream().map(o -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("userName", o.getUserName());
                    row.put("module", o.getModule());
                    row.put("operation", o.getOperation());
                    row.put("targetType", o.getTargetType());
                    row.put("result", o.getResult());
                    row.put("costMs", o.getCostMs());
                    row.put("createTime", o.getCreateTime());
                    return row;
                }).toList();
    }

    private List<Map<String, Object>> recentLogins() {
        return loginLogMapper.selectList(Wrappers.<SysLoginLog>lambdaQuery()
                        .orderByDesc(SysLoginLog::getLoginTime).last("LIMIT 10"))
                .stream().map(l -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("username", l.getUsername());
                    row.put("success", l.getSuccess());
                    row.put("ip", l.getIp());
                    row.put("failReason", l.getFailReason());
                    row.put("loginTime", l.getLoginTime());
                    return row;
                }).toList();
    }

    private List<Map<String, Object>> recentReports() {
        return reportMapper.selectList(Wrappers.<ReportInstance>lambdaQuery()
                        .orderByDesc(ReportInstance::getGenerateTime).last("LIMIT 8"))
                .stream().map(r -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("templateName", r.getTemplateName());
                    row.put("status", r.getStatus());
                    row.put("costMs", r.getCostMs());
                    row.put("generateTime", r.getGenerateTime());
                    return row;
                }).toList();
    }

    private Map<String, Object> service(String name, String status, String detail, int latencyMs) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("name", name);
        row.put("status", status);
        row.put("detail", detail);
        row.put("latencyMs", latencyMs);
        return row;
    }
}

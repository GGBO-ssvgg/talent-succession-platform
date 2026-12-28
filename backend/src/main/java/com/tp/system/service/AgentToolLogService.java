package com.tp.system.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tp.system.CurrentUser;
import com.tp.system.dto.ToolCallLogDtos.ToolCallLogRequest;
import com.tp.system.entity.AiToolCallLog;
import com.tp.system.mapper.AiToolCallLogMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Agent 工具调用审计：只增不改。
 *
 * 归属字段（user_id / dept_id）取自当前登录身份，工具名、参数、结果摘要由 Agent 上报；
 * 字段按表结构长度截断，避免长参数写库失败。
 */
@Service
@RequiredArgsConstructor
public class AgentToolLogService {

    private static final int ARGS_MAX = 4000;
    private static final int SUMMARY_MAX = 1000;
    private static final int ERROR_MAX = 500;

    private final AiToolCallLogMapper logMapper;
    private final ObjectMapper objectMapper;

    public void save(CurrentUser user, ToolCallLogRequest req) {
        AiToolCallLog row = new AiToolCallLog();
        row.setSessionId(truncate(req.sessionId(), 64));
        row.setAgentKey(truncate(req.agentKey(), 32));
        row.setToolName(truncate(req.toolName(), 64));
        row.setArgs(jsonArgs(req.args()));
        row.setResultSummary(truncate(req.resultSummary(), SUMMARY_MAX));
        row.setSuccess(Boolean.FALSE.equals(req.success()) ? 0 : 1);
        row.setErrorMsg(truncate(req.errorMsg(), ERROR_MAX));
        row.setCostMs(req.costMs());
        row.setUserId(user.id());
        row.setDeptId(user.deptId());
        row.setAdopted(0);
        logMapper.insert(row);
    }

    /** JSON 列只接受合法 JSON；参数解析失败时降级成 JSON 字符串，保证审计不丢。 */
    private String jsonArgs(String args) {
        if (args == null || args.isBlank()) {
            return "{}";
        }
        String text = truncate(args, ARGS_MAX);
        try {
            objectMapper.readTree(text);
            return text;
        } catch (Exception e) {
            try {
                return objectMapper.writeValueAsString(text);
            } catch (Exception ignored) {
                return "{}";
            }
        }
    }

    private String truncate(String value, int max) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.length() > max ? value.substring(0, max) : value;
    }
}

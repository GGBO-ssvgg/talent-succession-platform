package com.tp.system.dto;

/**
 * Agent 工具调用日志上报体。
 *
 * args 是 Agent 侧 json.dumps 后的字符串（对应表上的 JSON 列）；
 * 不含 user_id / dept_id，归属由后端按 token 解析。
 */
public final class ToolCallLogDtos {

    private ToolCallLogDtos() {
    }

    public record ToolCallLogRequest(
            String sessionId,
            String agentKey,
            String toolName,
            String args,
            String resultSummary,
            Boolean success,
            String errorMsg,
            Integer costMs
    ) {
    }
}

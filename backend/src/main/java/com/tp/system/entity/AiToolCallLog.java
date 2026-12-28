package com.tp.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * Agent 工具调用日志（结论溯源依据）。
 *
 * 由 Agent 服务每次调用工具后回调写入；user_id / dept_id 一律取当前登录身份，
 * 不接受调用方传入，避免伪造归属。
 */
@Data
@TableName("ai_tool_call_log")
public class AiToolCallLog {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String sessionId;

    private String agentKey;

    private String toolName;

    /** JSON 字符串，对应表上的 JSON 列。 */
    private String args;

    private String resultSummary;

    private Integer success;

    private String errorMsg;

    private Integer costMs;

    private Long userId;

    private Long deptId;

    private Integer adopted;

    private LocalDateTime createTime;
}

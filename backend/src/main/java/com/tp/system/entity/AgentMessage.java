package com.tp.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** Agent 会话内的一条消息。role 取 user / assistant。 */
@Data
@TableName("ai_agent_message")
public class AgentMessage {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String sessionId;

    private String role;

    private String agentKey;

    private String content;

    private Integer tokens;

    private Integer costMs;

    private LocalDateTime createTime;
}
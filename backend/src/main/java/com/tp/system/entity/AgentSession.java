package com.tp.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * Agent 会话。前端每开一个新会话生成一个 sessionId（UUID），
 * 首条消息写入后自动用该消息截断作为标题。
 */
@Data
@TableName("ai_agent_session")
public class AgentSession {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String sessionId;

    private Long userId;

    private Long deptId;

    private String agentKey;

    private String title;

    private Integer messageCount;

    private Integer tokenUsed;

    private Integer status;

    @TableLogic
    private Integer deleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
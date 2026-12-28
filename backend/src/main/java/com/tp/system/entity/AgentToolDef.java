package com.tp.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("agent_tool_def")
public class AgentToolDef {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String toolName;

    private String toolDesc;

    private String module;

    private String ownerBatch;

    private String paramsSchema;

    private String requiredPerm;

    private Integer readOnly;

    private Integer timeoutSec;

    private Integer status;

    @TableLogic
    private Integer deleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}

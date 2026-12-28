package com.tp.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("agent_tool_permission")
public class AgentToolPermission {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long roleId;

    private Long toolId;

    private Integer allowed;

    private String remark;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}

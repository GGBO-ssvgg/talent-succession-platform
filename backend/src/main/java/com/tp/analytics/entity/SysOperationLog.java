package com.tp.analytics.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 操作审计只增不改，不设逻辑删除字段。 */
@Data
@TableName("sys_operation_log")
public class SysOperationLog {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private String userName;
    private Long deptId;
    private String module;
    private String operation;
    private String targetType;
    private Long targetId;
    private String method;
    private String path;
    private String params;
    private String result;
    private Integer costMs;
    private String ip;
    private LocalDateTime createTime;
}

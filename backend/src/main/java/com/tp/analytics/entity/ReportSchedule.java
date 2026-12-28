package com.tp.analytics.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("report_schedule")
public class ReportSchedule {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String scheduleName;
    private Long templateId;
    private Long deptId;
    private String cronExpr;
    private String recipients;
    private String fileFormat;
    private Integer enabled;
    private LocalDateTime lastRunTime;
    private LocalDateTime nextRunTime;
    private Long creatorId;

    @TableLogic
    private Integer deleted;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}

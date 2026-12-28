package com.tp.analytics.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("report_instance")
public class ReportInstance {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long templateId;

    private String templateName;

    private String paramsJson;

    private String filePath;

    private String fileFormat;

    private Integer status;

    private String errorMsg;

    private Long creatorId;

    private Long deptId;

    private java.time.LocalDateTime generateTime;

    private Integer costMs;

    @TableLogic
    private Integer deleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}

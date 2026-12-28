package com.tp.analytics.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("metric_def")
public class MetricDef {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String metricCode;

    private String metricName;

    private String metricGroup;

    private String unit;

    private String formulaDesc;

    private String sourceTables;

    private Integer scopeType;

    private Integer sortNo;

    private Integer enabled;

    @TableLogic
    private Integer deleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}

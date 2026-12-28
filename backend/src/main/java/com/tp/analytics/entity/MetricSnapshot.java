package com.tp.analytics.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("metric_snapshot")
public class MetricSnapshot {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long metricId;

    private String metricCode;

    private Long deptId;

    private String period;

    private BigDecimal metricValue;

    private LocalDateTime calcTime;

    private Long calcBy;

    private String sourceDesc;
}

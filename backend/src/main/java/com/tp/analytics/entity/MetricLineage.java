package com.tp.analytics.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("metric_lineage")
public class MetricLineage {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long metricId;

    private String metricCode;

    private Integer seqNo;

    private String sourceTable;

    private String sourceField;

    private String transformDesc;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}

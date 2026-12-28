package com.tp.analytics.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("flow_forecast")
public class FlowForecast {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long deptId;

    private String metricCode;

    private String forecastPeriod;

    private java.math.BigDecimal forecastValue;

    private java.math.BigDecimal lowerBound;

    private java.math.BigDecimal upperBound;

    private java.math.BigDecimal actualValue;

    private java.math.BigDecimal mape;

    private java.time.LocalDate calcDate;

    @TableLogic
    private Integer deleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}

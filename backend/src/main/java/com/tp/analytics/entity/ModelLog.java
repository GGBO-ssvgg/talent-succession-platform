package com.tp.analytics.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("ai_model_log")
public class ModelLog {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String modelCode;

    private String modelName;

    private String trainType;

    private String trainParams;

    private java.math.BigDecimal accuracy;

    private Integer datasetSize;

    private String version;

    private java.time.LocalDateTime trainTime;

    private String operator;

    private String remark;

    private LocalDateTime createTime;
}

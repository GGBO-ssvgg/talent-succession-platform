package com.tp.promotion.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("promotion_condition")
public class PromotionCondition {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long planId;

    private String conditionItem;

    private String operator;

    private String thresholdValue;

    private String logicType;

    private java.math.BigDecimal weight;

    private Integer sortNo;

    @TableLogic
    private Integer deleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}

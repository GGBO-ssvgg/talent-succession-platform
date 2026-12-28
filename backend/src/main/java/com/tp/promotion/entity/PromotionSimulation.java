package com.tp.promotion.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("promotion_simulation")
public class PromotionSimulation {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long employeeId;

    private Long targetPositionId;

    private Long planId;

    private java.math.BigDecimal fitScore;

    private java.math.BigDecimal positionMatch;

    private String riskDesc;

    private String conclusion;

    private String reportPath;

    private java.time.LocalDateTime generateTime;

    @TableLogic
    private Integer deleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}

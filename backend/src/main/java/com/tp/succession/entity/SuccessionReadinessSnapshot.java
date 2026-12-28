package com.tp.succession.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("succession_readiness_snapshot")
public class SuccessionReadinessSnapshot {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long planId;

    private Long deptId;

    private LocalDate snapshotDate;

    private Integer candidateTotal;

    private Integer readyTotal;

    private Integer immediateTotal;

    private Integer oneYearTotal;

    private Integer twoYearTotal;

    private BigDecimal achievementRate;

    @TableLogic
    private Integer deleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}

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
@TableName("position_risk")
public class PositionRisk {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long keyPositionId;

    private Long deptId;

    /** 1 低 / 2 中 / 3 高 */
    private Integer riskLevel;

    private BigDecimal vacancyRisk;

    private BigDecimal reserveRisk;

    private String riskDesc;

    private String impactScope;

    private LocalDate assessDate;

    @TableLogic
    private Integer deleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}

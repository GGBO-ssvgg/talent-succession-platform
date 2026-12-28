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
@TableName("churn_intervention")
public class ChurnIntervention {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String interventionNo;

    private Long warningId;

    private Long employeeId;

    private Long deptId;

    private Long measureId;

    private String measureName;

    private BigDecimal riskScoreBefore;

    private BigDecimal riskScoreAfter;

    private BigDecimal effectRate;

    private Long ownerId;

    private LocalDate startDate;

    private LocalDate planEndDate;

    /** 0 进行中 / 1 已完成 / 2 已终止 */
    private Integer status;

    private LocalDateTime closeTime;

    private String remark;

    @TableLogic
    private Integer deleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}

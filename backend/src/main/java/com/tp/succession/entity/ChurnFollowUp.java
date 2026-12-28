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
@TableName("churn_follow_up")
public class ChurnFollowUp {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long interventionId;

    /** 30 / 60 / 90 天 */
    private Integer followDay;

    private LocalDate followDate;

    private BigDecimal riskScore;

    private String effectDesc;

    private Long operatorId;

    private String remark;

    @TableLogic
    private Integer deleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}

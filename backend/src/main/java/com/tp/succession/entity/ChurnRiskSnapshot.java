package com.tp.succession.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("churn_risk_snapshot")
public class ChurnRiskSnapshot {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long deptId;
    private String deptName;
    private String period;
    private Integer employeeCount;
    private BigDecimal avgRisk;
    private Integer highCount;
    private Integer warningCount;
    private Integer churnCount;
    private BigDecimal riskIndex;

    @TableLogic
    private Integer deleted;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}

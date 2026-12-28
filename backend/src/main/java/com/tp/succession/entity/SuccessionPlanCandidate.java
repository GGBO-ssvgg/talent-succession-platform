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
@TableName("succession_plan_candidate")
public class SuccessionPlanCandidate {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long planId;

    private Long employeeId;

    private Long deptId;

    private String readiness;

    private BigDecimal readinessScore;

    private String actionPlan;

    private LocalDate targetDate;

    /** 1 候选 / 2 培养中 / 3 已就绪 / 4 淘汰 */
    private Integer status;

    private String remark;

    @TableLogic
    private Integer deleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}

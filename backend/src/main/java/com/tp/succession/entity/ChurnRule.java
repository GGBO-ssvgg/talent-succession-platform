package com.tp.succession.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("churn_rule")
public class ChurnRule {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String ruleName;

    /** JSON 数组：[{field, op, value}]，多条为 AND */
    private String ruleCondition;

    private BigDecimal riskScore;

    private Integer warningLevel;

    private Integer enabled;

    private String notifyTo;

    @TableLogic
    private Integer deleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}

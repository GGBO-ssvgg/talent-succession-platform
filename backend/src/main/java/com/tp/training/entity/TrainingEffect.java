package com.tp.training.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("training_effect")
public class TrainingEffect {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long instanceId;

    private Long employeeId;

    private Long deptId;

    private java.math.BigDecimal joinRate;

    private java.math.BigDecimal passRate;

    private java.math.BigDecimal scoreBefore;

    private java.math.BigDecimal scoreAfter;

    private java.math.BigDecimal improveValue;

    private Integer simulateFlag;

    @TableLogic
    private Integer deleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}

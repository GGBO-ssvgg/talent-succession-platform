package com.tp.training.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("training_evaluation")
public class TrainingEvaluation {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long programId;
    private Long employeeId;
    private Long deptId;
    private String employeeName;
    private BigDecimal l1Score;
    private BigDecimal l2Score;
    private BigDecimal l3Score;
    private BigDecimal l4Value;
    private BigDecimal roi;
    private LocalDate evaluatedAt;
    private String comment;

    @TableLogic
    private Integer deleted;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}

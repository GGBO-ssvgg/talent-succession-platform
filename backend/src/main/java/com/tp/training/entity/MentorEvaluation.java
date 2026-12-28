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
@TableName("mentor_evaluation")
public class MentorEvaluation {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long relationId;
    private Integer stageNo;
    private BigDecimal mentorScore;
    private BigDecimal menteeScore;
    private String comment;
    private LocalDate evaluatedAt;

    @TableLogic
    private Integer deleted;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}

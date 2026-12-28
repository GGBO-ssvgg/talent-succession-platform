package com.tp.training.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("training_need")
public class TrainingNeed {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String needNo;

    private String needTitle;

    private String needType;

    private Long deptId;

    private Long positionId;

    private Long employeeId;

    private String source;

    private Integer businessImpact;

    private Integer coverageNum;

    private Integer urgency;

    private Integer costControl;

    private BigDecimal priorityScore;

    private String priorityLevel;

    private Integer status;

    private Long proposerId;

    private String description;

    @TableLogic
    private Integer deleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}

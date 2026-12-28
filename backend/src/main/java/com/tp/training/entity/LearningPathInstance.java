package com.tp.training.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("learning_path_instance")
public class LearningPathInstance {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long templateId;

    private Long employeeId;

    private Long deptId;

    private Long targetPosition;

    private String gapSkills;

    private java.time.LocalDate startDate;

    private java.time.LocalDate endDate;

    private java.math.BigDecimal progress;

    private Integer status;

    private String generatedBy;

    @TableLogic
    private Integer deleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}

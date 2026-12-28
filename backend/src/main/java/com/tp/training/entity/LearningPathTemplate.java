package com.tp.training.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("learning_path_template")
public class LearningPathTemplate {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String templateName;

    private Long targetPositionId;

    private String applicableLevel;

    private java.math.BigDecimal totalHours;

    private String description;

    private Integer status;

    @TableLogic
    private Integer deleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}

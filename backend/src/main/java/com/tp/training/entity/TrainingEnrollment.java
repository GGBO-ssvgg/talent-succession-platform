package com.tp.training.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("training_enrollment")
public class TrainingEnrollment {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long programId;
    private Long employeeId;
    private Long deptId;
    private String employeeName;
    private String source;
    private LocalDateTime enrollTime;
    /** 1已报名 2已录取 3已退出 4已完成 */
    private Integer status;
    private BigDecimal score;
    private LocalDateTime completedAt;
    private String remark;

    @TableLogic
    private Integer deleted;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}

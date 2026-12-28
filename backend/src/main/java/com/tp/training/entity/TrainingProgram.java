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
@TableName("training_program")
public class TrainingProgram {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String programNo;
    private String programName;
    private String programType;
    private Long deptId;
    private Long courseId;
    private Long ownerId;
    private String trainer;
    private LocalDate startDate;
    private LocalDate endDate;
    private String location;
    private BigDecimal budget;
    private BigDecimal actualCost;
    private Integer targetNum;
    private Integer enrolledNum;
    /** 0策划 1报名中 2进行中 3已结项 4已取消 */
    private Integer status;
    private String description;

    @TableLogic
    private Integer deleted;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}

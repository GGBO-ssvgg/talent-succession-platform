package com.tp.training.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("course")
public class Course {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long categoryId;

    private String courseName;

    private String courseType;

    /** 覆盖技能 ID，逗号分隔 */
    private String skillIds;

    /** 适用岗位 ID，逗号分隔 */
    private String applicablePos;

    private Integer difficulty;

    private java.math.BigDecimal durationHours;

    private String provider;

    private String outline;

    private Integer status;

    @TableLogic
    private Integer deleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}

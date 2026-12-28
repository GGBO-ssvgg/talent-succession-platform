package com.tp.archive.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("performance_goal")
public class PerformanceGoal {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long cycleId;
    private Long employeeId;
    private Long deptId;
    private String goalName;
    private String goalType;
    private BigDecimal weight;
    private String targetValue;
    private String unit;
    private BigDecimal selfScore;
    private BigDecimal leaderScore;
    private BigDecimal finalScore;
    /** 0草稿 1已确认 2自评完成 3已评定 */
    private Integer status;
    private String remark;

    @TableLogic
    private Integer deleted;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}

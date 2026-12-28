package com.tp.archive.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("performance_calibration")
public class PerformanceCalibration {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long cycleId;
    private Long employeeId;
    private String employeeName;
    private Long deptId;
    private BigDecimal beforeScore;
    private BigDecimal afterScore;
    private String beforeRating;
    private String afterRating;
    private String adjustReason;
    private Long calibratorId;
    private LocalDateTime calibrateTime;

    @TableLogic
    private Integer deleted;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}

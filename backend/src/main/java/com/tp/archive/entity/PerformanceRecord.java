package com.tp.archive.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("performance_record")
public class PerformanceRecord {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long employeeId;

    private Long deptId;

    private Integer perfYear;

    private String perfPeriod;

    private BigDecimal score;

    private String rating;

    private Integer rankInDept;

    private String comment;

    @TableLogic
    private Integer deleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}

package com.tp.archive.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("performance_cycle")
public class PerformanceCycle {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String cycleCode;
    private String cycleName;
    private String cycleType;
    private Integer year;
    private LocalDate startDate;
    private LocalDate endDate;
    /** 0未开始 1目标制定 2评估中 3已校准 4已关闭 */
    private Integer status;
    private Integer goalCount;
    private String remark;

    @TableLogic
    private Integer deleted;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}

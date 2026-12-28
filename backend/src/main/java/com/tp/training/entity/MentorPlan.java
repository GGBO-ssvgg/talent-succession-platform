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
@TableName("mentor_plan")
public class MentorPlan {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long relationId;
    private Integer stageNo;
    private String stageName;
    private String objective;
    private String action;
    private LocalDate startDate;
    private LocalDate endDate;
    /** 0未开始 1进行中 2已完成 */
    private Integer status;
    private BigDecimal progress;
    private String remark;

    @TableLogic
    private Integer deleted;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}

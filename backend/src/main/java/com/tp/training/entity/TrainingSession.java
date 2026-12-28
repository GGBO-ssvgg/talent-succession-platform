package com.tp.training.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("training_session")
public class TrainingSession {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long programId;
    private String sessionNo;
    private String sessionName;
    private Long courseId;
    private String trainer;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private String location;
    private BigDecimal hours;
    /** 0待开始 1进行中 2已结束 */
    private Integer status;

    @TableLogic
    private Integer deleted;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}

package com.tp.succession.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("retention_measure")
public class RetentionMeasure {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String measureCode;

    private String measureName;

    /** PAY 薪酬 / DEVELOP 发展 / ENV 环境 / CARE 关怀 */
    private String measureType;

    private BigDecimal costEstimate;

    private Integer durationDays;

    private String description;

    private Integer status;

    @TableLogic
    private Integer deleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}

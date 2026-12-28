package com.tp.promotion.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("promotion_review")
public class PromotionReview {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String reviewNo;

    private String reviewName;

    private Integer year;

    private Long deptId;

    private Long planId;

    private Long targetPositionId;

    private String targetLevel;

    private LocalDate reviewDate;

    private BigDecimal passLine;

    private BigDecimal voteRatio;

    private Integer status;

    private Long chairmanId;

    private String remark;

    @TableLogic
    private Integer deleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}

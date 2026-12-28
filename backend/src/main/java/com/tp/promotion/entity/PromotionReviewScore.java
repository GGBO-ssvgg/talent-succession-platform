package com.tp.promotion.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("promotion_review_score")
public class PromotionReviewScore {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long reviewId;

    private Long memberId;

    private Long memberEmployeeId;

    private Long candidateId;

    private Long candidateEmployeeId;

    private Long deptId;

    private BigDecimal score;

    private String comment;

    private BigDecimal finalScore;

    private String result;

    @TableLogic
    private Integer deleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}

package com.tp.promotion.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("promotion_review_member")
public class PromotionReviewMember {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long reviewId;

    private Long deptId;

    private Long employeeId;

    private String roleType;

    private BigDecimal scoreWeight;

    @TableLogic
    private Integer deleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}

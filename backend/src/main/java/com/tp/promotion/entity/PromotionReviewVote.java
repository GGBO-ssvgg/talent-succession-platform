package com.tp.promotion.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("promotion_review_vote")
public class PromotionReviewVote {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long reviewId;

    private Long candidateId;

    private Long candidateEmployeeId;

    private Long deptId;

    private Long memberId;

    private Long memberEmployeeId;

    private String vote;

    private LocalDateTime voteTime;

    private String remark;

    @TableLogic
    private Integer deleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}

package com.tp.promotion.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("promotion_case")
public class PromotionCase {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long targetPositionId;

    private Long deptId;

    private String candidateProfile;

    private String decisionResult;

    private Integer decisionYear;

    private String reviewNote;

    private String tags;

    @TableLogic
    private Integer deleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}

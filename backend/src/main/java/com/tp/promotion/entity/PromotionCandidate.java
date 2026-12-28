package com.tp.promotion.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("promotion_candidate")
public class PromotionCandidate {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long planId;

    private Long employeeId;

    private Long deptId;

    private java.math.BigDecimal comprehensiveScore;

    /** JSON：各维度分值 */
    private String dimScores;

    private Integer qualified;

    private String failReasons;

    private Integer status;

    @TableLogic
    private Integer deleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}

package com.tp.archive.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("talent_review_item")
public class TalentReviewItem {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long reviewId;
    private Long employeeId;
    private String employeeNo;
    private String employeeName;
    private Long deptId;
    private String positionName;
    private BigDecimal performanceScore;
    private BigDecimal potentialScore;
    private String performanceLevel;
    private String potentialLevel;
    private String gridCell;
    private String actionSuggestion;
    private Integer isKeyTalent;
    private String remark;

    @TableLogic
    private Integer deleted;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}

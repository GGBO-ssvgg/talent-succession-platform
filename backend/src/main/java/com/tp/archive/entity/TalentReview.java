package com.tp.archive.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("talent_review")
public class TalentReview {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String reviewNo;
    private String reviewName;
    private String period;
    private String scopeDesc;
    private LocalDate startDate;
    private LocalDate endDate;
    /** 0草稿 1进行中 2已校准 3已归档 */
    private Integer status;
    private Integer itemCount;
    private String remark;

    @TableLogic
    private Integer deleted;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}

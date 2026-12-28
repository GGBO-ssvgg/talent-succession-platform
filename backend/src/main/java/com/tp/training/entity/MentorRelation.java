package com.tp.training.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("mentor_relation")
public class MentorRelation {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long mentorId;
    private Long menteeId;
    private Long deptId;
    private String mentorName;
    private String menteeName;
    private String skillIds;
    private BigDecimal matchScore;
    private String relationType;
    private LocalDate startDate;
    private LocalDate endDate;
    /** 1进行中 2已完成 3已终止 */
    private Integer status;

    @TableLogic
    private Integer deleted;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}

package com.tp.promotion.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("promotion_flow")
public class PromotionFlow {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String flowNo;

    private Long employeeId;

    private Long deptId;

    private Long candidateId;

    private Long targetPositionId;

    private String targetLevel;

    private String currentNode;

    private Integer status;

    private LocalDate startDate;

    private LocalDate finishDate;

    private Long initiatorId;

    private String remark;

    @TableLogic
    private Integer deleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}

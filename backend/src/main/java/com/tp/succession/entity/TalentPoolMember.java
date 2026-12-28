package com.tp.succession.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("talent_pool_member")
public class TalentPoolMember {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long poolId;
    private Long employeeId;
    private Long deptId;
    private String employeeName;
    private String source;
    private BigDecimal matchScore;
    private BigDecimal potentialScore;
    private BigDecimal performanceScore;
    private String readiness;
    private String inReason;
    private LocalDate inDate;
    private LocalDate outDate;
    private String outReason;
    /** 1 在池 / 2 已出池 */
    private Integer status;

    @TableLogic
    private Integer deleted;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}

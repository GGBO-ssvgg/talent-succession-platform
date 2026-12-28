package com.tp.succession.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("succession_candidate")
public class SuccessionCandidate {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long keyPositionId;

    private Long candidateId;

    private Long deptId;

    private BigDecimal matchScore;

    private BigDecimal perfScore;

    private BigDecimal potentialScore;

    private BigDecimal totalScore;

    private String readiness;

    private Integer rankNo;

    private String reason;

    private Integer status;

    @TableLogic
    private Integer deleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}

package com.tp.archive.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("potential_assessment")
public class PotentialAssessment {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long employeeId;

    private Long deptId;

    private Integer assessYear;

    /** JSON 字符串：{指标编码: 分值} */
    private String indicatorValues;

    private BigDecimal totalScore;

    private String level;

    private String modelVersion;

    private Long assessorId;

    @TableLogic
    private Integer deleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}

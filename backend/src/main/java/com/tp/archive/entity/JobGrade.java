package com.tp.archive.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("job_grade")
public class JobGrade {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String gradeCode;
    private String gradeName;
    private Long jobFamilyId;
    private String series;
    private Integer levelNo;
    private BigDecimal minSalary;
    private BigDecimal maxSalary;
    private String description;
    private Integer status;

    @TableLogic
    private Integer deleted;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}

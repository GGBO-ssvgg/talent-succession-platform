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
@TableName("vacancy_simulation")
public class VacancySimulation {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String simulationNo;
    private Long keyPositionId;
    private Long positionId;
    private Long deptId;
    private String positionName;
    private Integer criticalLevel;
    private Long incumbentId;
    private String incumbentName;
    private BigDecimal incumbentRisk;
    private BigDecimal uniquenessScore;
    private BigDecimal reserveGapScore;
    private BigDecimal impactScore;
    private Integer impactLevel;
    private String scenario;
    private LocalDate simulateDate;
    private String affectedDesc;
    private String suggestion;

    @TableLogic
    private Integer deleted;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}

package com.tp.archive.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("employee_skill")
public class EmployeeSkill {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long employeeId;

    private Long deptId;

    private Long skillId;

    /** 1~5 级 */
    private Integer skillLevel;

    private Integer masteryMonths;

    private Integer certFlag;

    private LocalDate lastUseDate;

    @TableLogic
    private Integer deleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}

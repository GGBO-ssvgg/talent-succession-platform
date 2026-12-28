package com.tp.archive.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("employee")
public class Employee {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String employeeNo;

    private String name;

    private Integer gender;

    private LocalDate birthDate;

    private Long deptId;

    private Long positionId;

    private LocalDate hireDate;

    /** 离职日期：status=3 时填写，用于流失趋势统计 */
    private LocalDate leaveDate;

    private String education;

    private BigDecimal workYears;

    private String phone;

    private String email;

    /** 1 在职 / 2 试用 / 3 离职 */
    private Integer status;

    private String remark;

    @TableLogic
    private Integer deleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}

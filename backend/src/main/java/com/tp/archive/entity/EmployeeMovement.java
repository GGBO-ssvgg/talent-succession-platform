package com.tp.archive.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("employee_movement")
public class EmployeeMovement {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String movementNo;
    private Long employeeId;
    private String employeeName;
    private String movementType;
    private Long fromDeptId;
    private Long toDeptId;
    private Long fromPositionId;
    private Long toPositionId;
    private String fromGradeCode;
    private String toGradeCode;
    private LocalDate effectiveDate;
    private String reason;
    private Integer status;
    private Long applicantId;
    private Long approverId;
    private LocalDateTime approveTime;
    private String remark;

    @TableLogic
    private Integer deleted;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}

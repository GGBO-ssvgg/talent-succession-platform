package com.tp.training.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("training_attendance")
public class TrainingAttendance {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long sessionId;
    private Long programId;
    private Long employeeId;
    private Long deptId;
    private String employeeName;
    /** 1出勤 2迟到 3缺席 4请假 */
    private Integer status;
    private LocalDateTime checkinTime;
    private String remark;

    @TableLogic
    private Integer deleted;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}

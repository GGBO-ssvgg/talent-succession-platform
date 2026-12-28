package com.tp.archive.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("data_quality_issue")
public class DataQualityIssue {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long ruleId;
    private Long deptId;
    private Long employeeId;
    private String targetTable;
    private Long targetId;
    private String fieldName;
    private String issueDesc;
    private Integer severity;
    private Integer status;
    private LocalDateTime fixTime;
    private Long fixBy;
    private String scanBatch;

    @TableLogic
    private Integer deleted;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}

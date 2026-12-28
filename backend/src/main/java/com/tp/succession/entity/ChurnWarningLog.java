package com.tp.succession.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 预警处置流水，只增不改，无逻辑删除字段。 */
@Data
@TableName("churn_warning_log")
public class ChurnWarningLog {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long warningId;

    private String action;

    private String remark;

    private Long operatorId;

    private LocalDateTime createTime;
}

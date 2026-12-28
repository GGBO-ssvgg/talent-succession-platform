package com.tp.succession.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("churn_warning")
public class ChurnWarning {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long employeeId;

    private Long deptId;

    private BigDecimal riskScore;

    private Integer warningLevel;

    private String triggerRules;

    private String triggerDesc;

    private LocalDateTime warningTime;

    /** 0 待处理 / 1 跟进中 / 2 已解除 / 3 误报 */
    private Integer handleStatus;

    private Long handlerId;

    private LocalDateTime handleTime;

    @TableLogic
    private Integer deleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}

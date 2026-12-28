package com.tp.succession.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("succession_plan")
public class SuccessionPlan {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String planNo;

    private String planName;

    private Integer year;

    private Long deptId;

    private Long keyPositionId;

    private Integer targetNum;

    private Integer readyNum;

    private BigDecimal achievementRate;

    /** 0 草稿 / 1 执行中 / 2 已完成 / 3 已关闭 */
    private Integer status;

    private Long ownerId;

    private String remark;

    @TableLogic
    private Integer deleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}

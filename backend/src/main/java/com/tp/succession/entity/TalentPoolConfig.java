package com.tp.succession.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("talent_pool_config")
public class TalentPoolConfig {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long deptId;

    private String positionLevel;

    private BigDecimal turnoverRate;

    private BigDecimal growthRate;

    private BigDecimal reserveRatio;

    private Integer minCapacity;

    @TableLogic
    private Integer deleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}

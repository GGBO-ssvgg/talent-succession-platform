package com.tp.succession.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("churn_model_factor")
public class ChurnModelFactor {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String factorCode;
    private String factorName;
    private String factorType;
    private BigDecimal weight;
    private String calcRule;
    private Integer enabled;
    private String description;
    private Integer sortNo;

    @TableLogic
    private Integer deleted;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}

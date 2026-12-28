package com.tp.training.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("certification")
public class Certification {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String certCode;
    private String certName;
    private String certType;
    private String issuer;
    private String level;
    private BigDecimal credit;
    private Integer validMonths;
    private String description;
    private Integer status;

    @TableLogic
    private Integer deleted;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}

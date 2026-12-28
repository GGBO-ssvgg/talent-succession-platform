package com.tp.succession.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("talent_pool_calc")
public class TalentPoolCalc {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long configId;

    private Long deptId;

    private String positionLevel;

    private Integer demandNum;

    private Integer currentNum;

    private Integer gapNum;

    private LocalDate calcDate;

    @TableLogic
    private Integer deleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}

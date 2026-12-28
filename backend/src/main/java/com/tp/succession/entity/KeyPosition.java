package com.tp.succession.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("key_position")
public class KeyPosition {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long positionId;

    private Long deptId;

    /** 关键度 1 低 / 2 中 / 3 高 */
    private Integer criticalLevel;

    private String impactDesc;

    private Integer minReserve;

    private Integer status;

    @TableLogic
    private Integer deleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}

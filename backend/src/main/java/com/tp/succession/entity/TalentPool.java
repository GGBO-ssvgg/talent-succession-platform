package com.tp.succession.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("talent_pool")
public class TalentPool {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String poolCode;
    private String poolName;
    /** HIPO / KEY_POS / BACKUP */
    private String poolType;
    private String description;
    private String criteriaDesc;
    private Integer targetSize;
    private Integer memberCount;
    private Long ownerId;
    private Integer status;

    @TableLogic
    private Integer deleted;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}

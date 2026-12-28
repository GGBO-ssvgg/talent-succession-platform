package com.tp.archive.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("department_headcount")
public class DepartmentHeadcount {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long deptId;
    private Integer year;
    private Integer headcount;
    private Integer onboardCount;
    private Integer gapNum;
    private String remark;

    @TableLogic
    private Integer deleted;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}

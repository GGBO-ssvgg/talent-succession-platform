package com.tp.archive.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("import_batch")
public class ImportBatch {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String batchNo;
    private String bizType;
    private String fileName;
    private Integer totalRows;
    private Integer successRows;
    private Integer failedRows;
    /** 0处理中 1全部成功 2部分失败 3失败 */
    private Integer status;
    private Long operatorId;
    private String operatorName;
    private String errorFile;
    private String remark;

    @TableLogic
    private Integer deleted;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}

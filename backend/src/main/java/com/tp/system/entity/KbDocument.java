package com.tp.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 知识库文档。原文本与切分块分开存，切分与向量化由 Agent 服务完成，
 * 本表只记录状态与进度，避免 Java 侧承担文本处理职责。
 */
@Data
@TableName("kb_document")
public class KbDocument {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 文档标题，回答引用时展示 */
    private String title;

    /** 来源说明，如原始文件名 */
    private String source;

    /** 文档原文 */
    private String content;

    /** 切分块数，向量化完成后回填 */
    private Integer chunkCount;

    /** 0 待向量化 / 1 已就绪 / 2 失败 */
    private Integer status;

    /** 向量化失败原因 */
    private String errorMsg;

    private Long uploaderId;

    @TableLogic
    private Integer deleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}

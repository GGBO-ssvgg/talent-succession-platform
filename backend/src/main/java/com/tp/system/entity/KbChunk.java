package com.tp.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 知识库切分块。vector 以 JSON 数组形式存 LONGTEXT，由 Agent 加载进内存做余弦检索。
 *
 * 之所以不引入向量数据库：当前知识库规模为千级分块，暴力检索为 O(N·d)，
 * 千级规模下单次查询在百毫秒量级，引入独立向量库的运维成本大于收益。
 * 规模上万后应换 ANN 索引（如 HNSW），届时只需替换 Agent 侧的索引实现。
 */
@Data
@TableName("kb_chunk")
public class KbChunk {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long docId;

    /** 文档内序号，从 0 开始 */
    private Integer chunkIndex;

    /** 所属标题，用于引用定位 */
    private String heading;

    private String text;

    /** 向量 JSON 数组 */
    private String vector;

    /** 向量维度，模型被换过时可据此校验 */
    private Integer dim;

    private LocalDateTime createTime;
}

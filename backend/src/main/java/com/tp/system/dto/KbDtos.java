package com.tp.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDateTime;
import java.util.List;

public final class KbDtos {

    private KbDtos() {
    }

    /** 列表视图：不返回正文，避免列表接口响应过大。 */
    public record KbDocVO(
            Long id,
            String title,
            String source,
            Integer chunkCount,
            Integer status,
            String statusText,
            String errorMsg,
            Integer contentLength,
            LocalDateTime createTime
    ) {
    }

    /** 新建文档请求。content 为纯文本或 Markdown。 */
    public record KbDocSaveRequest(
            @NotBlank(message = "标题不能为空") String title,
            String source,
            @NotBlank(message = "正文不能为空") String content
    ) {
    }

    /** 切分块预览：不返回向量，避免响应过大。 */
    public record KbChunkVO(
            Long id,
            Integer chunkIndex,
            String heading,
            String text,
            Integer dim
    ) {
    }

    /** Agent 内部接口：待向量化的文档。 */
    public record KbPendingDoc(Long id, String title, String source, String content) {
    }

    /** Agent 内部接口：一个切分块及其向量。 */
    public record KbChunkPayload(
            @NotNull(message = "块序号不能为空") Integer index,
            String heading,
            @NotBlank(message = "块文本不能为空") String text,
            @NotEmpty(message = "向量不能为空") List<Double> vector
    ) {
    }

    /** Agent 内部接口：提交某文档的全部切分块。 */
    public record KbChunksSubmit(
            @NotEmpty(message = "切分块不能为空") List<KbChunkPayload> chunks
    ) {
    }
}

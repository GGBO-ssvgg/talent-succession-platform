package com.tp.system.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tp.common.BizException;
import com.tp.system.dto.KbDtos.KbChunkPayload;
import com.tp.system.dto.KbDtos.KbChunkVO;
import com.tp.system.dto.KbDtos.KbDocSaveRequest;
import com.tp.system.dto.KbDtos.KbDocVO;
import com.tp.system.dto.KbDtos.KbPendingDoc;
import com.tp.system.entity.KbChunk;
import com.tp.system.entity.KbDocument;
import com.tp.system.mapper.KbChunkMapper;
import com.tp.system.mapper.KbDocumentMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 知识库文档维护。
 *
 * 职责边界（重要）：本服务只负责存取，**不做切分与向量化**。
 * 切分与向量化在 Agent 服务（app/rag/）完成，通过内部接口回写，
 * 因为文本处理与 embedding 依赖 Python 生态，放在 Java 侧反而更绕。
 *
 * 状态流转：0 待向量化 → 1 已就绪 / 2 失败（可重新提交）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class KbService {

    public static final int STATUS_PENDING = 0;
    public static final int STATUS_READY = 1;
    public static final int STATUS_FAILED = 2;

    private static final String[] STATUS_TEXT = {"待向量化", "已就绪", "失败"};
    private static final int MAX_CHUNKS_PER_DOC = 2000;

    private final KbDocumentMapper docMapper;
    private final KbChunkMapper chunkMapper;
    private final ObjectMapper objectMapper;

    public List<KbDocVO> list() {
        return docMapper.selectList(Wrappers.<KbDocument>lambdaQuery()
                        .orderByDesc(KbDocument::getId))
                .stream().map(this::toVO).toList();
    }

    @Transactional
    public KbDocVO create(KbDocSaveRequest req, Long uploaderId) {
        KbDocument doc = new KbDocument();
        doc.setTitle(req.title().trim());
        doc.setSource(req.source() == null ? "" : req.source().trim());
        doc.setContent(req.content());
        doc.setChunkCount(0);
        doc.setStatus(STATUS_PENDING);
        doc.setUploaderId(uploaderId);
        docMapper.insert(doc);
        return toVO(doc);
    }

    /** 删除文档同时清理其切分块，避免残留向量被检索到。 */
    @Transactional
    public void delete(Long id) {
        KbDocument doc = requireDoc(id);
        docMapper.deleteById(doc.getId());
        chunkMapper.delete(Wrappers.<KbChunk>lambdaQuery().eq(KbChunk::getDocId, doc.getId()));
    }

    /** 重新向量化：清空旧块并重置状态，交给 Agent 下次同步时处理。 */
    @Transactional
    public void reset(Long id) {
        KbDocument doc = requireDoc(id);
        chunkMapper.delete(Wrappers.<KbChunk>lambdaQuery().eq(KbChunk::getDocId, doc.getId()));
        doc.setStatus(STATUS_PENDING);
        doc.setChunkCount(0);
        doc.setErrorMsg(null);
        docMapper.updateById(doc);
    }

    public List<KbChunkVO> chunks(Long docId) {
        requireDoc(docId);
        return chunkMapper.selectList(Wrappers.<KbChunk>lambdaQuery()
                        .eq(KbChunk::getDocId, docId)
                        .orderByAsc(KbChunk::getChunkIndex))
                .stream()
                .map(c -> new KbChunkVO(c.getId(), c.getChunkIndex(), c.getHeading(), c.getText(), c.getDim()))
                .toList();
    }

    // ---------- 以下供 Agent 内部接口调用 ----------

    public List<KbPendingDoc> pending() {
        return docMapper.selectList(Wrappers.<KbDocument>lambdaQuery()
                        .eq(KbDocument::getStatus, STATUS_PENDING)
                        .orderByAsc(KbDocument::getId))
                .stream()
                .map(d -> new KbPendingDoc(d.getId(), d.getTitle(), d.getSource(), d.getContent()))
                .toList();
    }

    /**
     * 回写切分块：先删旧块再插新块，保证同一文档不会出现重复块。
     * 维度不一致通常是换了 embedding 模型，直接报错让人处理，而不是静默混存。
     */
    @Transactional
    public int submitChunks(Long docId, List<KbChunkPayload> items) {
        KbDocument doc = requireDoc(docId);
        if (items.size() > MAX_CHUNKS_PER_DOC) {
            throw new BizException(2404, "切分块数超过上限 " + MAX_CHUNKS_PER_DOC);
        }
        Integer dim = items.get(0).vector().size();
        for (KbChunkPayload item : items) {
            if (item.vector().size() != dim) {
                throw new BizException(2404, "同一文档内向量维度不一致");
            }
        }
        chunkMapper.delete(Wrappers.<KbChunk>lambdaQuery().eq(KbChunk::getDocId, doc.getId()));
        for (KbChunkPayload item : items) {
            KbChunk chunk = new KbChunk();
            chunk.setDocId(doc.getId());
            chunk.setChunkIndex(item.index());
            chunk.setHeading(item.heading());
            chunk.setText(item.text());
            chunk.setVector(writeJson(item.vector()));
            chunk.setDim(dim);
            chunkMapper.insert(chunk);
        }
        doc.setStatus(STATUS_READY);
        doc.setChunkCount(items.size());
        doc.setErrorMsg(null);
        docMapper.updateById(doc);
        return items.size();
    }

    @Transactional
    public void markFailed(Long docId, String reason) {
        KbDocument doc = requireDoc(docId);
        doc.setStatus(STATUS_FAILED);
        doc.setErrorMsg(reason == null ? "" : reason.substring(0, Math.min(reason.length(), 480)));
        docMapper.updateById(doc);
    }

    /** 全量块（含向量），供 Agent 构建内存索引。 */
    public List<KbChunk> allChunks() {
        return chunkMapper.selectList(Wrappers.<KbChunk>lambdaQuery()
                .orderByAsc(KbChunk::getDocId)
                .orderByAsc(KbChunk::getChunkIndex));
    }

    /**
     * 全量块 + 文档标题，供 Agent 构建索引与生成引用。
     * vector 保持 JSON 字符串，解析交给调用方，避免 Java 侧做无意义拆包再打包。
     */
    public List<Map<String, Object>> exportChunks() {
        Map<Long, String> titles = docMapper.selectList(Wrappers.<KbDocument>lambdaQuery())
                .stream().collect(Collectors.toMap(KbDocument::getId, KbDocument::getTitle, (a, b) -> a));
        List<Map<String, Object>> out = new ArrayList<>();
        for (KbChunk c : allChunks()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", c.getId());
            row.put("docId", c.getDocId());
            row.put("docTitle", titles.getOrDefault(c.getDocId(), ""));
            row.put("chunkIndex", c.getChunkIndex());
            row.put("heading", c.getHeading());
            row.put("text", c.getText());
            row.put("vector", c.getVector());
            row.put("dim", c.getDim());
            out.add(row);
        }
        return out;
    }

    private KbDocument requireDoc(Long id) {
        KbDocument doc = docMapper.selectById(id);
        if (doc == null) {
            throw new BizException(2404, "知识库文档不存在");
        }
        return doc;
    }

    private String writeJson(List<Double> vector) {
        try {
            return objectMapper.writeValueAsString(vector);
        } catch (JsonProcessingException e) {
            // 向量是 List<Double>，序列化失败只可能是实现缺陷，直接暴露
            throw new BizException(2404, "向量序列化失败：" + e.getOriginalMessage());
        }
    }

    private KbDocVO toVO(KbDocument d) {
        int status = d.getStatus() == null ? STATUS_PENDING : d.getStatus();
        return new KbDocVO(
                d.getId(), d.getTitle(), d.getSource(), d.getChunkCount(), status,
                status >= 0 && status < STATUS_TEXT.length ? STATUS_TEXT[status] : "未知",
                d.getErrorMsg(),
                d.getContent() == null ? 0 : d.getContent().length(),
                d.getCreateTime() == null ? LocalDateTime.now() : d.getCreateTime());
    }
}

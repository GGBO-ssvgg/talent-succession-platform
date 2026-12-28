package com.tp.system.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.tp.common.R;
import com.tp.system.CurrentUser;
import com.tp.system.CurrentUserService;
import com.tp.system.dto.KbDtos.KbChunkVO;
import com.tp.system.dto.KbDtos.KbChunksSubmit;
import com.tp.system.dto.KbDtos.KbDocSaveRequest;
import com.tp.system.dto.KbDtos.KbDocVO;
import com.tp.system.dto.KbDtos.KbPendingDoc;
import com.tp.system.service.KbService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 知识库维护与检索数据源。
 *
 * 两类接口：
 * 1. 浏览器接口（/documents 等）：走 Sa-Token + 权限码 kb:read / kb:manage
 * 2. Agent 内部接口（/internal/**）：不持有用户 token，用 X-Internal-Token 校验，
 *    与 /llm/runtime 同一套做法，路径在 SaTokenConfig 白名单中放行。
 */
@RestController
@RequestMapping("/api/v1/system/kb")
@RequiredArgsConstructor
public class KbController {

    private final KbService kbService;
    private final CurrentUserService currentUserService;

    @Value("${tp.agent.internal-token:dev-internal-token}")
    private String internalToken;

    // ---------- 浏览器接口 ----------

    @GetMapping("/documents")
    @SaCheckPermission("kb:read")
    public R<List<KbDocVO>> list() {
        return R.ok(kbService.list());
    }

    @PostMapping("/documents")
    @SaCheckPermission("kb:manage")
    public R<KbDocVO> create(@Valid @RequestBody KbDocSaveRequest req) {
        CurrentUser user = currentUserService.current();
        return R.ok(kbService.create(req, user == null ? null : user.id()));
    }

    @DeleteMapping("/documents/{id}")
    @SaCheckPermission("kb:manage")
    public R<Void> delete(@PathVariable Long id) {
        kbService.delete(id);
        return R.ok();
    }

    /** 重新向量化：换 embedding 模型或切分参数调整后使用。 */
    @PostMapping("/documents/{id}/reset")
    @SaCheckPermission("kb:manage")
    public R<Void> reset(@PathVariable Long id) {
        kbService.reset(id);
        return R.ok();
    }

    @GetMapping("/documents/{id}/chunks")
    @SaCheckPermission("kb:read")
    public R<List<KbChunkVO>> chunks(@PathVariable Long id) {
        return R.ok(kbService.chunks(id));
    }

    // ---------- Agent 内部接口 ----------

    @GetMapping("/internal/pending")
    public R<List<KbPendingDoc>> pending(@RequestHeader(value = "X-Internal-Token", required = false) String token) {
        if (!internalToken.equals(token)) {
            return R.fail(1403, "内部令牌校验失败");
        }
        return R.ok(kbService.pending());
    }

    @PostMapping("/internal/documents/{id}/chunks")
    public R<Map<String, Object>> submitChunks(@PathVariable Long id,
                                               @RequestHeader(value = "X-Internal-Token", required = false) String token,
                                               @Valid @RequestBody KbChunksSubmit req) {
        if (!internalToken.equals(token)) {
            return R.fail(1403, "内部令牌校验失败");
        }
        int count = kbService.submitChunks(id, req.chunks());
        return R.ok(Map.of("docId", id, "chunkCount", count));
    }

    @PostMapping("/internal/documents/{id}/fail")
    public R<Void> markFailed(@PathVariable Long id,
                              @RequestHeader(value = "X-Internal-Token", required = false) String token,
                              @RequestBody(required = false) Map<String, String> body) {
        if (!internalToken.equals(token)) {
            return R.fail(1403, "内部令牌校验失败");
        }
        kbService.markFailed(id, body == null ? null : body.get("reason"));
        return R.ok();
    }

    @GetMapping("/internal/chunks")
    public R<List<Map<String, Object>>> exportChunks(@RequestHeader(value = "X-Internal-Token", required = false) String token) {
        if (!internalToken.equals(token)) {
            return R.fail(1403, "内部令牌校验失败");
        }
        return R.ok(kbService.exportChunks());
    }
}

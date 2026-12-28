package com.tp.system.controller;

import com.tp.common.R;
import com.tp.system.CurrentUserService;
import com.tp.system.entity.AgentMessage;
import com.tp.system.service.AgentSessionService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * Agent 会话历史。
 *
 * 浏览器直接调这些接口（带 satoken）；Agent 服务通过 /internal/** 读写，
 * 因为它没有用户身份，需要转发 token 后由后端解析。
 */
@RestController
@RequestMapping("/api/v1/agent/sessions")
@RequiredArgsConstructor
public class AgentSessionController {

    private final AgentSessionService sessionService;
    private final CurrentUserService currentUserService;

    @GetMapping
    public R<List<Map<String, Object>>> list() {
        return R.ok(sessionService.list(currentUserService.current()));
    }

    /** 取某会话的完整消息，前端切换会话时回填。 */
    @GetMapping("/{sessionId}/messages")
    public R<List<AgentMessage>> messages(@PathVariable String sessionId) {
        return R.ok(sessionService.messages(currentUserService.current(), sessionId));
    }

    @PostMapping("/{sessionId}/rename")
    public R<Void> rename(@PathVariable String sessionId,
                          @RequestBody Map<String, String> body) {
        sessionService.rename(currentUserService.current(), sessionId, body.get("title"));
        return R.ok();
    }

    @DeleteMapping("/{sessionId}")
    public R<Void> delete(@PathVariable String sessionId) {
        sessionService.delete(currentUserService.current(), sessionId);
        return R.ok();
    }

    /**
     * Agent 服务专用：读写会话，走内部令牌鉴权。
     * agent 用 satoken 头透传用户 token，后端据此解析身份。
     */
    @RestController
    @RequestMapping("/api/v1/agent/sessions/internal")
    @RequiredArgsConstructor
    public static class InternalController {

        private final AgentSessionService sessionService;
        private final CurrentUserService currentUserService;

        /** 取历史消息（倒序 limit 条），返回已按时间正序。 */
        @GetMapping("/{sessionId}/history")
        public R<List<Map<String, String>>> history(@PathVariable String sessionId,
                                                   @RequestParam(defaultValue = "10") int limit) {
            return R.ok(sessionService.history(currentUserService.current(), sessionId, limit));
        }

        /** 追加一条消息，会话不存在时自动创建。 */
        @PostMapping("/{sessionId}/messages")
        public R<Void> append(@PathVariable String sessionId,
                              @RequestBody Map<String, Object> body) {
            sessionService.append(
                    currentUserService.current(),
                    sessionId,
                    String.valueOf(body.getOrDefault("role", "user")),
                    String.valueOf(body.getOrDefault("content", "")),
                    body.get("costMs") == null ? null : Integer.parseInt(String.valueOf(body.get("costMs"))));
            return R.ok();
        }
    }
}
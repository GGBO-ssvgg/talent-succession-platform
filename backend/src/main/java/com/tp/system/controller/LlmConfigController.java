package com.tp.system.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.tp.common.R;
import com.tp.system.dto.LlmConfigDtos.LlmConfigSaveRequest;
import com.tp.system.dto.LlmConfigDtos.LlmConfigVO;
import com.tp.system.dto.LlmConfigDtos.LlmTestRequest;
import com.tp.system.dto.LlmConfigDtos.LlmTestVO;
import com.tp.system.service.LlmConfigService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 大模型方案配置。管理类接口全部需 system:manage。
 *
 * 另有 /llm/runtime 供 Agent 服务拉取生效方案的明文配置，不暴露给浏览器。
 */
@RestController
@RequestMapping("/api/v1/system/llm")
@RequiredArgsConstructor
public class LlmConfigController {

    private final LlmConfigService llmConfigService;

    /** 与 agent-service 的 INTERNAL_TOKEN 一致，用于保护下发凭据的 runtime 接口。 */
    @Value("${tp.agent.internal-token:dev-internal-token}")
    private String internalToken;

    @GetMapping("/configs")
    @SaCheckPermission("system:manage")
    public R<List<LlmConfigVO>> list() {
        return R.ok(llmConfigService.list());
    }

    @GetMapping("/active")
    @SaCheckPermission("system:manage")
    public R<LlmConfigVO> active() {
        return R.ok(llmConfigService.active());
    }

    @PostMapping("/configs")
    @SaCheckPermission("system:manage")
    public R<LlmConfigVO> create(@Valid @RequestBody LlmConfigSaveRequest req) {
        return R.ok(llmConfigService.save(req));
    }

    @PutMapping("/configs/{id}")
    @SaCheckPermission("system:manage")
    public R<LlmConfigVO> update(@PathVariable Long id,
                                 @Valid @RequestBody LlmConfigSaveRequest req) {
        return R.ok(llmConfigService.save(new LlmConfigSaveRequest(
                id, req.providerName(), req.baseUrl(), req.apiKey(), req.modelName(),
                req.modelHeavy(), req.timeoutSec(), req.isActive(), req.remark())));
    }

    @PostMapping("/configs/{id}/activate")
    @SaCheckPermission("system:manage")
    public R<Void> activate(@PathVariable Long id) {
        llmConfigService.activate(id);
        return R.ok();
    }

    @DeleteMapping("/configs/{id}")
    @SaCheckPermission("system:manage")
    public R<Void> delete(@PathVariable Long id) {
        llmConfigService.delete(id);
        return R.ok();
    }

    /** 测试连接：用表单当前值试，不落库。 */
    @PostMapping("/test")
    @SaCheckPermission("system:manage")
    public R<LlmTestVO> test(@Valid @RequestBody LlmTestRequest req) {
        return R.ok(llmConfigService.test(req, req.id()));
    }

    /**
     * Agent 服务专用：返回生效方案的配置。
     *
     * 安全要点：这里下发的是模型调用所需的凭据，因此必须校验内部令牌。
     * 该路径已加入 Sa-Token 白名单（Agent 不持有用户 token），
     * 如果不加令牌校验，任何能访问 8080 端口的人都能拿到明文 API Key。
     */
    @GetMapping("/runtime")
    public R<Map<String, Object>> runtime(@RequestHeader(value = "X-Internal-Token", required = false) String token) {
        if (!internalToken.equals(token)) {
            // 不回显期望值，避免被探测
            return R.fail(1403, "内部令牌校验失败");
        }
        var c = llmConfigService.activeRaw();
        if (c == null) {
            return R.ok(null);
        }
        return R.ok(Map.of(
                "providerName", c.getProviderName(),
                "baseUrl", c.getBaseUrl(),
                "apiKey", c.getApiKey(),
                "modelName", c.getModelName(),
                "modelHeavy", c.getModelHeavy() == null ? "" : c.getModelHeavy(),
                "timeoutSec", c.getTimeoutSec()));
    }
}
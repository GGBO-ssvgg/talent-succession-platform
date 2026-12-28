package com.tp.system.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.tp.common.BizException;
import com.tp.system.dto.LlmConfigDtos.LlmConfigSaveRequest;
import com.tp.system.dto.LlmConfigDtos.LlmConfigVO;
import com.tp.system.dto.LlmConfigDtos.LlmTestRequest;
import com.tp.system.dto.LlmConfigDtos.LlmTestVO;
import com.tp.system.entity.LlmConfig;
import com.tp.system.mapper.LlmConfigMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;

/**
 * 大模型方案配置维护。
 *
 * 约定：
 * - 同一时刻只允许一条 is_active=1，切换时先把其余置 0
 * - 列表与详情一律脱敏，明文密钥只在保存与测试连接时使用
 * - 生效方案由 Agent 服务在每次对话前拉取，因此这里改完立即生效，无需重启
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LlmConfigService {

    private final LlmConfigMapper configMapper;

    public List<LlmConfigVO> list() {
        return configMapper.selectList(Wrappers.<LlmConfig>lambdaQuery()
                        .orderByDesc(LlmConfig::getIsActive)
                        .orderByDesc(LlmConfig::getUpdateTime))
                .stream().map(this::toVO).toList();
    }

    public LlmConfigVO active() {
        LlmConfig hit = configMapper.selectOne(Wrappers.<LlmConfig>lambdaQuery()
                .eq(LlmConfig::getIsActive, 1)
                .last("limit 1"));
        return hit == null ? null : toVO(hit);
    }

    /**
     * 供 Agent 服务内部调用：返回生效方案的明文配置。
     * 没有配置时返回 null，Agent 回退到 .env。
     */
    public LlmConfig activeRaw() {
        return configMapper.selectOne(Wrappers.<LlmConfig>lambdaQuery()
                .eq(LlmConfig::getIsActive, 1)
                .last("limit 1"));
    }

    @Transactional
    public LlmConfigVO save(LlmConfigSaveRequest req) {
        boolean activate = req.isActive() != null && req.isActive() == 1;
        LlmConfig entity;
        if (req.id() != null) {
            entity = configMapper.selectById(req.id());
            if (entity == null) {
                throw BizException.of("方案不存在");
            }
        } else {
            entity = new LlmConfig();
        }

        boolean keyBlank = req.apiKey() == null || req.apiKey().isBlank();
        if (keyBlank && (entity.getApiKey() == null || entity.getApiKey().isBlank())) {
            throw BizException.of("新方案必须填写 API Key");
        }

        entity.setProviderName(req.providerName().trim());
        entity.setBaseUrl(req.baseUrl().trim());
        if (!keyBlank) {
            entity.setApiKey(req.apiKey().trim());
        }
        entity.setModelName(req.modelName().trim());
        entity.setModelHeavy(req.modelHeavy() == null || req.modelHeavy().isBlank()
                ? null : req.modelHeavy().trim());
        entity.setTimeoutSec(req.timeoutSec() == null || req.timeoutSec() <= 0 ? 30 : req.timeoutSec());
        entity.setIsActive(0);
        entity.setRemark(req.remark());

        if (activate) {
            clearActive();
        }
        if (req.id() == null) {
            configMapper.insert(entity);
        } else {
            configMapper.updateById(entity);
        }
        if (activate) {
            entity.setIsActive(1);
            configMapper.updateById(entity);
        }
        return toVO(entity);
    }

    @Transactional
    public void activate(Long id) {
        LlmConfig entity = configMapper.selectById(id);
        if (entity == null) {
            throw BizException.of("方案不存在");
        }
        clearActive();
        entity.setIsActive(1);
        configMapper.updateById(entity);
    }

    @Transactional
    public void delete(Long id) {
        LlmConfig entity = configMapper.selectById(id);
        if (entity == null) {
            return;
        }
        configMapper.deleteById(id);
        if (entity.getIsActive() != null && entity.getIsActive() == 1) {
            // 删掉生效方案后自动启用最近更新的一条，避免 Agent 直接失联
            List<LlmConfig> rest = configMapper.selectList(Wrappers.<LlmConfig>lambdaQuery()
                    .orderByDesc(LlmConfig::getUpdateTime)
                    .last("limit 1"));
            if (!rest.isEmpty()) {
                rest.get(0).setIsActive(1);
                configMapper.updateById(rest.get(0));
            }
        }
    }

    /**
     * 测试连通性：用表单当前值直接发一次最小 chat 请求，不落库。
     * 密钥为空时沿用该方案已存的明文（编辑场景前端不回填密钥）。
     */
    public LlmTestVO test(LlmTestRequest req, Long configId) {
        String baseUrl = req.baseUrl().trim();
        String apiKey = req.apiKey();
        if ((apiKey == null || apiKey.isBlank()) && configId != null) {
            LlmConfig stored = configMapper.selectById(configId);
            apiKey = stored == null ? null : stored.getApiKey();
        }
        if (apiKey == null || apiKey.isBlank()) {
            return new LlmTestVO(false, "缺少 API Key", null);
        }

        String url = baseUrl.endsWith("/")
                ? baseUrl.substring(0, baseUrl.length() - 1) + "/chat/completions"
                : baseUrl + "/chat/completions";
        String payload = """
                {"model":"%s","messages":[{"role":"user","content":"hi"}],"max_tokens":5,"stream":false}
                """.formatted(req.modelName().trim());

        long start = System.currentTimeMillis();
        // 注意：JDK17 的 HttpClient 不是 AutoCloseable，不能写进 try-with-resources
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
        try {
            HttpRequest httpReq = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(20))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + apiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(payload))
                    .build();
            HttpResponse<String> resp = client.send(httpReq, HttpResponse.BodyHandlers.ofString());
            long cost = System.currentTimeMillis() - start;
            if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                return new LlmTestVO(true, "连接正常", cost);
            }
            String body = resp.body() == null ? "" : resp.body();
            String msg = body.length() > 160 ? body.substring(0, 160) : body;
            return new LlmTestVO(false, "HTTP " + resp.statusCode() + "：" + msg, cost);
        } catch (Exception e) {
            long cost = System.currentTimeMillis() - start;
            log.warn("llm test failed: {}", e.toString());
            return new LlmTestVO(false, e.getClass().getSimpleName() + "：" + e.getMessage(), cost);
        }
    }

    private void clearActive() {
        LlmConfig patch = new LlmConfig();
        patch.setIsActive(0);
        configMapper.update(patch, Wrappers.<LlmConfig>lambdaUpdate()
                .eq(LlmConfig::getIsActive, 1));
    }

    /** 脱敏：只保留前 4 位与后 4 位。 */
    static String mask(String key) {
        if (key == null || key.isBlank()) {
            return "";
        }
        if (key.length() <= 10) {
            return "****";
        }
        return key.substring(0, 4) + "****" + key.substring(key.length() - 4);
    }

    private LlmConfigVO toVO(LlmConfig e) {
        return new LlmConfigVO(
                e.getId(),
                e.getProviderName(),
                e.getBaseUrl(),
                mask(e.getApiKey()),
                e.getApiKey() != null && !e.getApiKey().isBlank(),
                e.getModelName(),
                e.getModelHeavy(),
                e.getTimeoutSec(),
                e.getIsActive(),
                e.getRemark(),
                e.getUpdateTime()
        );
    }
}
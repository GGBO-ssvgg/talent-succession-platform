package com.tp.system.dto;

import jakarta.validation.constraints.NotBlank;

import java.time.LocalDateTime;

public final class LlmConfigDtos {

    private LlmConfigDtos() {
    }

    /** 对外视图：apiKey 脱敏，不回传明文。 */
    public record LlmConfigVO(
            Long id,
            String providerName,
            String baseUrl,
            String apiKeyMasked,
            boolean apiKeySet,
            String modelName,
            String modelHeavy,
            Integer timeoutSec,
            Integer isActive,
            String remark,
            LocalDateTime updateTime
    ) {
    }

    /**
     * 保存请求。id 为空表示新增。
     * apiKey 传空表示"沿用原值"（编辑时前端不回填明文密钥）。
     */
    public record LlmConfigSaveRequest(
            Long id,
            @NotBlank(message = "方案名不能为空") String providerName,
            @NotBlank(message = "接口地址不能为空") String baseUrl,
            String apiKey,
            @NotBlank(message = "模型名称不能为空") String modelName,
            String modelHeavy,
            Integer timeoutSec,
            Integer isActive,
            String remark
    ) {
    }

    /** 测试连接：直接用表单里未保存的值试，不落库。 */
    public record LlmTestRequest(
            Long id,
            @NotBlank(message = "接口地址不能为空") String baseUrl,
            String apiKey,
            @NotBlank(message = "模型名称不能为空") String modelName
    ) {
    }

    public record LlmTestVO(
            boolean success,
            String message,
            Long latencyMs
    ) {
    }
}
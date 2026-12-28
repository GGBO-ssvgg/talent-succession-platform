package com.tp.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 大模型接入方案。允许并存多套，is_active=1 的那套为当前生效方案。
 * Agent 服务每次对话前拉取生效方案，因此切换模型不需要重启 Agent。
 */
@Data
@TableName("llm_config")
public class LlmConfig {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 方案名，如 DeepSeek / 通义千问 / 本地 Ollama */
    private String providerName;

    /** OpenAI 兼容接口根地址，如 https://api.deepseek.com/v1 */
    private String baseUrl;

    /** 接口密钥；对外接口只返回脱敏值 */
    private String apiKey;

    /** 日常问答模型 */
    private String modelName;

    /** 复杂任务模型，为空表示与 modelName 相同 */
    private String modelHeavy;

    private Integer timeoutSec;

    private Integer isActive;

    private String remark;

    @TableLogic
    private Integer deleted;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
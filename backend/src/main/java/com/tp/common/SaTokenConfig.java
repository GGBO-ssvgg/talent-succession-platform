package com.tp.common;

import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.dev33.satoken.stp.StpUtil;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 登录拦截：除登录与探活外，/api/** 必须携带 token。
 * 数据权限（@DataScope）在 Service 层另行处理，见 Docs/00-总览/权限设计.md。
 */
@Configuration
public class SaTokenConfig implements WebMvcConfigurer {

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new SaInterceptor(handle -> StpUtil.checkLogin()))
                .addPathPatterns("/api/**")
                .excludePathPatterns(
                        "/api/v1/auth/login",
                        "/api/v1/system/health",
                        // Agent 服务拉取生效模型配置，不带用户 token（内部接口，仅返回非敏感信息 + 模型参数）
                        "/api/v1/system/llm/runtime",
                        // Agent 服务同步知识库：拉待向量化文档、回写切分块，用 X-Internal-Token 校验
                        "/api/v1/system/kb/internal/**",
                        // Agent 服务读写会话：自己转发用户 token，由后端解析身份
                        "/api/v1/agent/sessions/internal/**"
                );
    }
}

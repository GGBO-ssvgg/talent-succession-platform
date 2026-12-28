package com.tp.system.service;

import com.tp.system.entity.SysLoginLog;
import com.tp.system.mapper.SysLoginLogMapper;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * 登录日志：成功与失败都留痕，失败原因只存粗粒度提示，不记录密码。
 */
@Service
public class LoginLogService {

    private final SysLoginLogMapper loginLogMapper;

    public LoginLogService(SysLoginLogMapper loginLogMapper) {
        this.loginLogMapper = loginLogMapper;
    }

    public void record(Long userId, String username, Long deptId, boolean success, String failReason) {
        SysLoginLog row = new SysLoginLog();
        row.setUserId(userId);
        row.setUsername(truncate(username, 32));
        row.setDeptId(deptId);
        row.setSuccess(success ? 1 : 0);
        row.setFailReason(truncate(failReason, 255));
        try {
            ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            if (attrs != null) {
                HttpServletRequest request = attrs.getRequest();
                row.setIp(truncate(clientIp(request), 64));
                row.setUserAgent(truncate(request.getHeader("User-Agent"), 255));
            }
        } catch (Exception ignored) {
            // 日志采集失败不影响登录主流程
        }
        loginLogMapper.insert(row);
    }

    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

    private String truncate(String value, int max) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.length() > max ? value.substring(0, max) : value;
    }
}

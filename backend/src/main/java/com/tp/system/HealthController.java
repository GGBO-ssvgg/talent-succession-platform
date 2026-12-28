package com.tp.system;

import com.tp.common.R;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/system")
public class HealthController {

    @Value("${spring.application.name}")
    private String appName;

    @Value("${tp.agent.base-url}")
    private String agentBaseUrl;

    @GetMapping("/health")
    public R<Map<String, Object>> health() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("app", appName);
        data.put("time", LocalDateTime.now().toString());
        data.put("agentBaseUrl", agentBaseUrl);
        data.put("status", "UP");
        return R.ok(data);
    }
}

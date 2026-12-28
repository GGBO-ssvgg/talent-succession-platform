package com.tp.system.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.tp.common.R;
import com.tp.system.service.SystemMonitorService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/system/monitor")
public class SystemMonitorController {

    private final SystemMonitorService monitorService;

    public SystemMonitorController(SystemMonitorService monitorService) {
        this.monitorService = monitorService;
    }

    @GetMapping
    @SaCheckPermission("system:monitor:view")
    public R<Map<String, Object>> monitor() {
        return R.ok(monitorService.monitor());
    }
}

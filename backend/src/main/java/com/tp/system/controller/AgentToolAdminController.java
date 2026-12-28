package com.tp.system.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import com.tp.common.PageResult;
import com.tp.common.R;
import com.tp.system.CurrentUserService;
import com.tp.system.dto.AgentToolDtos.CallLogVO;
import com.tp.system.dto.AgentToolDtos.PermissionSaveRequest;
import com.tp.system.dto.AgentToolDtos.RolePermissionVO;
import com.tp.system.dto.AgentToolDtos.ToolSaveRequest;
import com.tp.system.dto.AgentToolDtos.ToolStatsVO;
import com.tp.system.dto.AgentToolDtos.ToolVO;
import com.tp.system.service.AgentToolService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Agent 工具治理接口：工具定义、角色权限矩阵、调用审计。
 * 与运行时工具接口 /api/v1/agent/tools/** 区分，后者供 Python 按用户身份调用。
 */
@RestController
@RequestMapping("/api/v1/agent")
public class AgentToolAdminController {

    private final AgentToolService agentToolService;
    private final CurrentUserService currentUserService;

    public AgentToolAdminController(AgentToolService agentToolService,
                                    CurrentUserService currentUserService) {
        this.agentToolService = agentToolService;
        this.currentUserService = currentUserService;
    }

    @GetMapping("/tools/defs")
    @SaCheckPermission(value = {"agent:tool:list", "agent:tool:manage"}, mode = SaMode.OR)
    public R<List<ToolVO>> defs(@RequestParam(required = false) String keyword,
                                @RequestParam(required = false) String module) {
        return R.ok(agentToolService.tools(keyword, module));
    }

    @PostMapping("/tools/defs")
    @SaCheckPermission("agent:tool:manage")
    public R<Long> create(@Valid @RequestBody ToolSaveRequest req) {
        return R.ok(agentToolService.saveTool(null, req));
    }

    @PutMapping("/tools/defs/{id}")
    @SaCheckPermission("agent:tool:manage")
    public R<Long> update(@PathVariable Long id, @Valid @RequestBody ToolSaveRequest req) {
        return R.ok(agentToolService.saveTool(id, req));
    }

    @GetMapping("/tools/permissions")
    @SaCheckPermission(value = {"agent:tool:list", "agent:tool:manage"}, mode = SaMode.OR)
    public R<List<RolePermissionVO>> permissions() {
        return R.ok(agentToolService.permissions());
    }

    @PutMapping("/tools/permissions")
    @SaCheckPermission("agent:tool:manage")
    public R<Void> savePermissions(@Valid @RequestBody PermissionSaveRequest req) {
        agentToolService.savePermissions(req);
        return R.ok();
    }

    @GetMapping("/audit")
    @SaCheckPermission("agent:audit:view")
    public R<PageResult<CallLogVO>> audit(@RequestParam(defaultValue = "1") long pageNo,
                                          @RequestParam(defaultValue = "10") long pageSize,
                                          @RequestParam(required = false) String toolName,
                                          @RequestParam(required = false) Integer success) {
        return R.ok(agentToolService.callLogs(pageNo, pageSize, toolName, success,
                currentUserService.current()));
    }

    @GetMapping("/audit/stats")
    @SaCheckPermission("agent:audit:view")
    public R<ToolStatsVO> auditStats() {
        return R.ok(agentToolService.stats(currentUserService.current()));
    }
}

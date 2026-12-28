package com.tp.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDateTime;
import java.util.List;

public final class AgentToolDtos {

    private AgentToolDtos() {
    }

    public record ToolVO(
            Long id,
            String toolName,
            String toolDesc,
            String module,
            String ownerBatch,
            String paramsSchema,
            String requiredPerm,
            Integer readOnly,
            Integer timeoutSec,
            Integer status,
            int allowedRoleCount,
            LocalDateTime updateTime
    ) {
    }

    public record ToolSaveRequest(
            @NotBlank(message = "工具名不能为空") String toolName,
            String toolDesc,
            @NotBlank(message = "所属模块不能为空") String module,
            String ownerBatch,
            String paramsSchema,
            String requiredPerm,
            Integer readOnly,
            Integer timeoutSec,
            Integer status
    ) {
    }

    public record RolePermissionVO(
            Long roleId,
            String roleCode,
            String roleName,
            List<Long> toolIds
    ) {
    }

    public record PermissionSaveRequest(
            @NotNull(message = "角色不能为空") Long roleId,
            List<Long> toolIds
    ) {
    }

    public record CallLogVO(
            Long id,
            String sessionId,
            String agentKey,
            String toolName,
            String args,
            String resultSummary,
            Integer success,
            String errorMsg,
            Integer costMs,
            Long userId,
            Long deptId,
            LocalDateTime createTime
    ) {
    }

    public record ToolStatsVO(
            int toolCount,
            int enabledCount,
            int readOnlyCount,
            long callCount,
            long successCount,
            double successRate,
            int avgCostMs,
            String topTool
    ) {
    }
}

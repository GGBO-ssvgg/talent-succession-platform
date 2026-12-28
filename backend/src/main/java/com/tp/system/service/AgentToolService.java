package com.tp.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tp.common.BizException;
import com.tp.common.PageResult;
import com.tp.common.ScopeHelper;
import com.tp.system.CurrentUser;
import com.tp.system.dto.AgentToolDtos.CallLogVO;
import com.tp.system.dto.AgentToolDtos.PermissionSaveRequest;
import com.tp.system.dto.AgentToolDtos.RolePermissionVO;
import com.tp.system.dto.AgentToolDtos.ToolSaveRequest;
import com.tp.system.dto.AgentToolDtos.ToolStatsVO;
import com.tp.system.dto.AgentToolDtos.ToolVO;
import com.tp.system.entity.AgentToolDef;
import com.tp.system.entity.AgentToolPermission;
import com.tp.system.entity.AiToolCallLog;
import com.tp.system.entity.SysRole;
import com.tp.system.mapper.AgentToolDefMapper;
import com.tp.system.mapper.AgentToolPermissionMapper;
import com.tp.system.mapper.AiToolCallLogMapper;
import com.tp.system.mapper.SysRoleMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Agent 工具治理：工具定义、角色权限矩阵、调用审计。
 *
 * 与 Python 侧 registry 的工具名保持一一对应；此处只做治理与展示，
 * 真正的权限校验仍在 Agent 运行时与后端接口双重执行。
 */
@Service
public class AgentToolService {

    private final AgentToolDefMapper toolDefMapper;
    private final AgentToolPermissionMapper permissionMapper;
    private final AiToolCallLogMapper callLogMapper;
    private final SysRoleMapper roleMapper;
    private final ObjectMapper objectMapper;

    public AgentToolService(AgentToolDefMapper toolDefMapper,
                            AgentToolPermissionMapper permissionMapper,
                            AiToolCallLogMapper callLogMapper,
                            SysRoleMapper roleMapper,
                            ObjectMapper objectMapper) {
        this.toolDefMapper = toolDefMapper;
        this.permissionMapper = permissionMapper;
        this.callLogMapper = callLogMapper;
        this.roleMapper = roleMapper;
        this.objectMapper = objectMapper;
    }

    // ---------- 工具定义 ----------

    public List<ToolVO> tools(String keyword, String module) {
        LambdaQueryWrapper<AgentToolDef> qw = Wrappers.lambdaQuery();
        if (StringUtils.hasText(keyword)) {
            qw.and(w -> w.like(AgentToolDef::getToolName, keyword).or()
                    .like(AgentToolDef::getToolDesc, keyword));
        }
        if (StringUtils.hasText(module)) {
            qw.eq(AgentToolDef::getModule, module);
        }
        qw.orderByAsc(AgentToolDef::getModule).orderByAsc(AgentToolDef::getToolName);
        List<AgentToolDef> defs = toolDefMapper.selectList(qw);

        List<AgentToolPermission> permissions = permissionMapper.selectList(
                Wrappers.<AgentToolPermission>lambdaQuery().eq(AgentToolPermission::getAllowed, 1));
        Map<Long, Long> roleCount = permissions.stream()
                .collect(Collectors.groupingBy(AgentToolPermission::getToolId, Collectors.counting()));

        return defs.stream().map(def -> new ToolVO(def.getId(), def.getToolName(), def.getToolDesc(),
                def.getModule(), def.getOwnerBatch(), def.getParamsSchema(), def.getRequiredPerm(),
                def.getReadOnly(), def.getTimeoutSec(), def.getStatus(),
                roleCount.getOrDefault(def.getId(), 0L).intValue(), def.getUpdateTime())).toList();
    }

    @Transactional
    public Long saveTool(Long id, ToolSaveRequest req) {
        String name = req.toolName().trim();
        LambdaQueryWrapper<AgentToolDef> dup = Wrappers.<AgentToolDef>lambdaQuery()
                .eq(AgentToolDef::getToolName, name);
        if (id != null) {
            dup.ne(AgentToolDef::getId, id);
        }
        if (toolDefMapper.selectCount(dup) > 0) {
            throw new BizException(1211, "工具名已存在：" + name);
        }
        String schema = normalizeJson(req.paramsSchema());

        AgentToolDef def = new AgentToolDef();
        def.setToolName(name);
        def.setToolDesc(req.toolDesc());
        def.setModule(req.module());
        def.setOwnerBatch(req.ownerBatch());
        def.setParamsSchema(schema);
        def.setRequiredPerm(req.requiredPerm());
        def.setReadOnly(req.readOnly() == null ? 1 : req.readOnly());
        def.setTimeoutSec(req.timeoutSec() == null ? 10 : req.timeoutSec());
        def.setStatus(req.status() == null ? 1 : req.status());

        if (id == null) {
            toolDefMapper.insert(def);
            return def.getId();
        }
        requireTool(id);
        def.setId(id);
        toolDefMapper.updateById(def);
        return id;
    }

    /** JSON 列只接受合法 JSON；空值统一存 {}，避免工具页解析失败。 */
    private String normalizeJson(String text) {
        if (!StringUtils.hasText(text)) {
            return "{}";
        }
        try {
            objectMapper.readTree(text);
            return text;
        } catch (Exception e) {
            throw new BizException(1212, "参数 Schema 不是合法 JSON");
        }
    }

    // ---------- 权限矩阵 ----------

    public List<RolePermissionVO> permissions() {
        List<SysRole> roles = roleMapper.selectList(Wrappers.<SysRole>lambdaQuery()
                .orderByAsc(SysRole::getId));
        List<AgentToolPermission> rows = permissionMapper.selectList(
                Wrappers.<AgentToolPermission>lambdaQuery().eq(AgentToolPermission::getAllowed, 1));
        Map<Long, List<Long>> byRole = new HashMap<>();
        for (AgentToolPermission row : rows) {
            byRole.computeIfAbsent(row.getRoleId(), k -> new ArrayList<>()).add(row.getToolId());
        }
        return roles.stream()
                .map(role -> new RolePermissionVO(role.getId(), role.getRoleCode(), role.getRoleName(),
                        byRole.getOrDefault(role.getId(), List.of())))
                .toList();
    }

    @Transactional
    public void savePermissions(PermissionSaveRequest req) {
        requireRole(req.roleId());
        permissionMapper.deleteByRoleId(req.roleId());
        if (req.toolIds() == null || req.toolIds().isEmpty()) {
            return;
        }
        // 只接受存在的工具，防止前端传入脏 ID
        List<Long> validIds = toolDefMapper.selectList(Wrappers.<AgentToolDef>lambdaQuery()
                        .in(AgentToolDef::getId, new LinkedHashSet<>(req.toolIds())))
                .stream().map(AgentToolDef::getId).toList();
        for (Long toolId : new LinkedHashSet<>(validIds)) {
            AgentToolPermission row = new AgentToolPermission();
            row.setRoleId(req.roleId());
            row.setToolId(toolId);
            row.setAllowed(1);
            permissionMapper.insert(row);
        }
    }

    // ---------- 调用审计 ----------

    public PageResult<CallLogVO> callLogs(long pageNo, long pageSize, String toolName,
                                          Integer success, CurrentUser user) {
        Page<AiToolCallLog> page = new Page<>(pageNo, Math.min(pageSize, 100));
        LambdaQueryWrapper<AiToolCallLog> qw = Wrappers.lambdaQuery();
        if (StringUtils.hasText(toolName)) {
            qw.like(AiToolCallLog::getToolName, toolName);
        }
        if (success != null) {
            qw.eq(AiToolCallLog::getSuccess, success);
        }
        ScopeHelper.apply(qw, AiToolCallLog::getDeptId, AiToolCallLog::getUserId, user);
        qw.orderByDesc(AiToolCallLog::getCreateTime);
        IPage<AiToolCallLog> result = callLogMapper.selectPage(page, qw);
        return PageResult.of(result, result.getRecords().stream()
                .map(row -> new CallLogVO(row.getId(), row.getSessionId(), row.getAgentKey(),
                        row.getToolName(), row.getArgs(), row.getResultSummary(), row.getSuccess(),
                        row.getErrorMsg(), row.getCostMs(), row.getUserId(), row.getDeptId(),
                        row.getCreateTime()))
                .toList());
    }

    public ToolStatsVO stats(CurrentUser user) {
        List<AgentToolDef> defs = toolDefMapper.selectList(null);
        LambdaQueryWrapper<AiToolCallLog> qw = Wrappers.lambdaQuery();
        ScopeHelper.apply(qw, AiToolCallLog::getDeptId, AiToolCallLog::getUserId, user);
        List<AiToolCallLog> logs = callLogMapper.selectList(qw);

        long success = logs.stream().filter(l -> l.getSuccess() != null && l.getSuccess() == 1).count();
        double rate = logs.isEmpty() ? 0.0
                : BigDecimal.valueOf(success).multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(logs.size()), 1, RoundingMode.HALF_UP).doubleValue();
        int avgCost = logs.isEmpty() ? 0
                : (int) logs.stream().map(AiToolCallLog::getCostMs).filter(java.util.Objects::nonNull)
                .mapToInt(Integer::intValue).average().orElse(0);
        String topTool = logs.stream().collect(Collectors.groupingBy(AiToolCallLog::getToolName, Collectors.counting()))
                .entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse("-");

        return new ToolStatsVO(defs.size(),
                (int) defs.stream().filter(d -> d.getStatus() != null && d.getStatus() == 1).count(),
                (int) defs.stream().filter(d -> d.getReadOnly() != null && d.getReadOnly() == 1).count(),
                logs.size(), success, rate, avgCost, topTool);
    }

    private AgentToolDef requireTool(Long id) {
        AgentToolDef def = toolDefMapper.selectById(id);
        if (def == null) {
            throw new BizException(1210, "工具定义不存在");
        }
        return def;
    }

    private SysRole requireRole(Long roleId) {
        SysRole role = roleMapper.selectById(roleId);
        if (role == null) {
            throw new BizException(1213, "角色不存在");
        }
        return role;
    }
}

package com.tp.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.tp.archive.mapper.DepartmentMapper;
import com.tp.common.BizException;
import com.tp.common.PageResult;
import com.tp.common.PasswordUtil;
import com.tp.system.CurrentUser;
import com.tp.system.dto.UserRoleDtos.LoginLogVO;
import com.tp.system.dto.UserRoleDtos.PermissionIdsRequest;
import com.tp.system.dto.UserRoleDtos.PermissionVO;
import com.tp.system.dto.UserRoleDtos.ResetPasswordRequest;
import com.tp.system.dto.UserRoleDtos.RoleIdsRequest;
import com.tp.system.dto.UserRoleDtos.RoleVO;
import com.tp.system.dto.UserRoleDtos.StatusRequest;
import com.tp.system.dto.UserRoleDtos.UserSaveRequest;
import com.tp.system.dto.UserRoleDtos.UserVO;
import com.tp.system.entity.SysLoginLog;
import com.tp.system.entity.SysPermission;
import com.tp.system.entity.SysRole;
import com.tp.system.entity.SysRolePermission;
import com.tp.system.entity.SysUser;
import com.tp.system.entity.SysUserRole;
import com.tp.system.mapper.SysLoginLogMapper;
import com.tp.system.mapper.SysPermissionMapper;
import com.tp.system.mapper.SysRoleMapper;
import com.tp.system.mapper.SysRolePermissionMapper;
import com.tp.system.mapper.SysUserMapper;
import com.tp.system.mapper.SysUserRoleMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 平台管理：用户、角色、权限点与登录日志。
 *
 * 角色决定功能权限，用户自身的 data_scope 决定行级范围（3 档），
 * 两者都不在前端硬编码，统一从 sys_* 表查询。
 */
@Service
public class UserRoleService {

    private final SysUserMapper userMapper;
    private final SysRoleMapper roleMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final SysRolePermissionMapper rolePermissionMapper;
    private final SysPermissionMapper permissionMapper;
    private final SysLoginLogMapper loginLogMapper;
    private final DepartmentMapper departmentMapper;

    public UserRoleService(SysUserMapper userMapper,
                           SysRoleMapper roleMapper,
                           SysUserRoleMapper userRoleMapper,
                           SysRolePermissionMapper rolePermissionMapper,
                           SysPermissionMapper permissionMapper,
                           SysLoginLogMapper loginLogMapper,
                           DepartmentMapper departmentMapper) {
        this.userMapper = userMapper;
        this.roleMapper = roleMapper;
        this.userRoleMapper = userRoleMapper;
        this.rolePermissionMapper = rolePermissionMapper;
        this.permissionMapper = permissionMapper;
        this.loginLogMapper = loginLogMapper;
        this.departmentMapper = departmentMapper;
    }

    // ---------- 用户 ----------

    public PageResult<UserVO> users(long pageNo, long pageSize, String keyword, Integer status) {
        Page<SysUser> page = new Page<>(pageNo, Math.min(pageSize, 100));
        LambdaQueryWrapper<SysUser> qw = Wrappers.lambdaQuery();
        if (StringUtils.hasText(keyword)) {
            qw.and(w -> w.like(SysUser::getUsername, keyword).or().like(SysUser::getRealName, keyword));
        }
        if (status != null) {
            qw.eq(SysUser::getStatus, status);
        }
        qw.orderByDesc(SysUser::getId);
        IPage<SysUser> result = userMapper.selectPage(page, qw);
        List<SysUser> records = result.getRecords();

        Map<Long, List<Long>> roleIdsByUser = new HashMap<>();
        Map<Long, SysRole> roleMap = new HashMap<>();
        Map<Long, String> deptNames = new HashMap<>();
        if (!records.isEmpty()) {
            List<Long> userIds = records.stream().map(SysUser::getId).toList();
            List<SysUserRole> links = userRoleMapper.selectList(Wrappers.<SysUserRole>lambdaQuery()
                    .in(SysUserRole::getUserId, userIds));
            for (SysUserRole link : links) {
                roleIdsByUser.computeIfAbsent(link.getUserId(), k -> new java.util.ArrayList<>())
                        .add(link.getRoleId());
            }
            Set<Long> roleIds = links.stream().map(SysUserRole::getRoleId)
                    .collect(Collectors.toCollection(LinkedHashSet::new));
            if (!roleIds.isEmpty()) {
                roleMapper.selectBatchIds(roleIds).forEach(role -> roleMap.put(role.getId(), role));
            }
            Set<Long> deptIds = records.stream().map(SysUser::getDeptId)
                    .filter(id -> id != null && id > 0)
                    .collect(Collectors.toCollection(LinkedHashSet::new));
            if (!deptIds.isEmpty()) {
                departmentMapper.selectBatchIds(deptIds)
                        .forEach(dept -> deptNames.put(dept.getId(), dept.getDeptName()));
            }
        }

        List<UserVO> rows = records.stream().map(user -> {
            List<Long> roleIds = roleIdsByUser.getOrDefault(user.getId(), List.of());
            List<String> roleNames = roleIds.stream().map(roleMap::get)
                    .filter(java.util.Objects::nonNull).map(SysRole::getRoleName).toList();
            return new UserVO(user.getId(), user.getUsername(), user.getRealName(),
                    user.getEmployeeId(), user.getDeptId(),
                    deptNames.getOrDefault(user.getDeptId(), ""),
                    user.getDataScope(), user.getStatus(), user.getLastLoginTime(),
                    user.getCreateTime(), roleIds, roleNames);
        }).toList();
        return PageResult.of(result, rows);
    }

    @Transactional
    public Long saveUser(Long id, UserSaveRequest req) {
        String username = req.username().trim();
        LambdaQueryWrapper<SysUser> dup = Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getUsername, username);
        if (id != null) {
            dup.ne(SysUser::getId, id);
        }
        if (userMapper.selectCount(dup) > 0) {
            throw new BizException(1221, "用户名已存在：" + username);
        }

        Integer dataScope = req.dataScope() == null ? 3 : req.dataScope();
        // 本部门 / 仅本人必须落到具体部门；仅本人还必须关联员工档案，否则自助页取不到数
        if ((dataScope == 2 || dataScope == 3) && (req.deptId() == null || req.deptId() <= 0)) {
            throw new BizException(1223, "本部门/仅本人数据范围必须选择所属部门");
        }
        if (req.deptId() != null && req.deptId() > 0
                && departmentMapper.selectById(req.deptId()) == null) {
            throw new BizException(1224, "所属部门不存在");
        }
        if (dataScope == 3 && req.employeeId() == null) {
            throw new BizException(1225, "仅本人数据范围必须关联员工");
        }
        if (id == null && (req.roleIds() == null || req.roleIds().isEmpty())) {
            throw new BizException(1226, "请至少分配一个角色");
        }

        SysUser user = new SysUser();
        user.setUsername(username);
        user.setRealName(req.realName().trim());
        user.setEmployeeId(req.employeeId());
        user.setDeptId(req.deptId());
        user.setDataScope(dataScope);
        user.setStatus(req.status() == null ? 1 : req.status());

        Long userId;
        if (id == null) {
            String raw = StringUtils.hasText(req.password()) ? req.password() : "123456";
            user.setPassword(PasswordUtil.encode(raw));
            userMapper.insert(user);
            userId = user.getId();
        } else {
            SysUser exist = requireUser(id);
            user.setId(exist.getId());
            if (StringUtils.hasText(req.password())) {
                user.setPassword(PasswordUtil.encode(req.password()));
            }
            userMapper.updateById(user);
            userId = id;
        }
        if (req.roleIds() != null) {
            replaceUserRoles(userId, req.roleIds());
        }
        return userId;
    }

    @Transactional
    public void resetPassword(Long id, ResetPasswordRequest req) {
        requireUser(id);
        String raw = req != null && StringUtils.hasText(req.password()) ? req.password() : "123456";
        SysUser patch = new SysUser();
        patch.setId(id);
        patch.setPassword(PasswordUtil.encode(raw));
        userMapper.updateById(patch);
    }

    public void updateStatus(Long id, StatusRequest req) {
        requireUser(id);
        SysUser patch = new SysUser();
        patch.setId(id);
        patch.setStatus(req.status());
        userMapper.updateById(patch);
    }

    // ---------- 角色与权限 ----------

    public List<RoleVO> roles() {
        List<SysRole> roles = roleMapper.selectList(Wrappers.<SysRole>lambdaQuery()
                .orderByAsc(SysRole::getId));
        Map<Long, Long> userCount = userRoleMapper.selectList(null).stream()
                .collect(Collectors.groupingBy(SysUserRole::getRoleId, Collectors.counting()));
        Map<Long, Long> permCount = rolePermissionMapper.selectList(null).stream()
                .collect(Collectors.groupingBy(SysRolePermission::getRoleId, Collectors.counting()));
        return roles.stream().map(role -> new RoleVO(role.getId(), role.getRoleCode(), role.getRoleName(),
                role.getDataScope(), role.getRemark(),
                userCount.getOrDefault(role.getId(), 0L),
                permCount.getOrDefault(role.getId(), 0L))).toList();
    }

    public List<PermissionVO> permissions(String module) {
        LambdaQueryWrapper<SysPermission> qw = Wrappers.lambdaQuery();
        if (StringUtils.hasText(module)) {
            qw.eq(SysPermission::getModule, module);
        }
        qw.orderByAsc(SysPermission::getModule).orderByAsc(SysPermission::getSortNo);
        return permissionMapper.selectList(qw).stream()
                .map(p -> new PermissionVO(p.getId(), p.getPermCode(), p.getPermName(), p.getModule(),
                        p.getPermType(), p.getParentId(), p.getSortNo()))
                .toList();
    }

    /** 角色已持有的权限点 ID，用于权限分配回显。 */
    public List<Long> rolePermissionIds(Long roleId) {
        if (roleMapper.selectById(roleId) == null) {
            throw new BizException(1222, "角色不存在");
        }
        return rolePermissionMapper.selectList(Wrappers.<SysRolePermission>lambdaQuery()
                        .eq(SysRolePermission::getRoleId, roleId))
                .stream().map(SysRolePermission::getPermissionId).toList();
    }

    @Transactional
    public void saveUserRoles(Long userId, RoleIdsRequest req) {
        requireUser(userId);
        replaceUserRoles(userId, req == null ? null : req.roleIds());
    }

    @Transactional
    public void saveRolePermissions(Long roleId, PermissionIdsRequest req) {
        if (roleMapper.selectById(roleId) == null) {
            throw new BizException(1222, "角色不存在");
        }
        rolePermissionMapper.deleteByRoleId(roleId);
        if (req == null || req.permissionIds() == null || req.permissionIds().isEmpty()) {
            return;
        }
        List<Long> validIds = permissionMapper.selectList(Wrappers.<SysPermission>lambdaQuery()
                        .in(SysPermission::getId, new LinkedHashSet<>(req.permissionIds())))
                .stream().map(SysPermission::getId).toList();
        for (Long permId : new LinkedHashSet<>(validIds)) {
            SysRolePermission row = new SysRolePermission();
            row.setRoleId(roleId);
            row.setPermissionId(permId);
            rolePermissionMapper.insert(row);
        }
    }

    private void replaceUserRoles(Long userId, List<Long> roleIds) {
        userRoleMapper.deleteByUserId(userId);
        if (roleIds == null || roleIds.isEmpty()) {
            return;
        }
        List<Long> validIds = roleMapper.selectList(Wrappers.<SysRole>lambdaQuery()
                        .in(SysRole::getId, new LinkedHashSet<>(roleIds)))
                .stream().map(SysRole::getId).toList();
        for (Long roleId : new LinkedHashSet<>(validIds)) {
            SysUserRole row = new SysUserRole();
            row.setUserId(userId);
            row.setRoleId(roleId);
            userRoleMapper.insert(row);
        }
    }

    // ---------- 登录日志 ----------

    public PageResult<LoginLogVO> loginLogs(long pageNo, long pageSize, String keyword,
                                            Integer success, CurrentUser user) {
        Page<SysLoginLog> page = new Page<>(pageNo, Math.min(pageSize, 100));
        LambdaQueryWrapper<SysLoginLog> qw = Wrappers.lambdaQuery();
        if (StringUtils.hasText(keyword)) {
            qw.like(SysLoginLog::getUsername, keyword);
        }
        if (success != null) {
            qw.eq(SysLoginLog::getSuccess, success);
        }
        Integer scope = user.dataScope();
        if (scope != null && scope == 2) {
            qw.eq(SysLoginLog::getDeptId, user.deptId());
        } else if (scope != null && scope == 3) {
            qw.eq(SysLoginLog::getUserId, user.id());
        }
        qw.orderByDesc(SysLoginLog::getLoginTime);
        IPage<SysLoginLog> result = loginLogMapper.selectPage(page, qw);
        return PageResult.of(result, result.getRecords().stream()
                .map(log -> new LoginLogVO(log.getId(), log.getUserId(), log.getUsername(),
                        log.getDeptId(), log.getIp(), log.getUserAgent(), log.getSuccess(),
                        log.getFailReason(), log.getLoginTime()))
                .toList());
    }

    private SysUser requireUser(Long id) {
        SysUser user = userMapper.selectById(id);
        if (user == null) {
            throw new BizException(1220, "用户不存在");
        }
        return user;
    }
}

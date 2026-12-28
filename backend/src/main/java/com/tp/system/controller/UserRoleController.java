package com.tp.system.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import com.tp.common.PageResult;
import com.tp.common.R;
import com.tp.system.CurrentUserService;
import com.tp.system.dto.UserRoleDtos.LoginLogVO;
import com.tp.system.dto.UserRoleDtos.PermissionIdsRequest;
import com.tp.system.dto.UserRoleDtos.PermissionVO;
import com.tp.system.dto.UserRoleDtos.ResetPasswordRequest;
import com.tp.system.dto.UserRoleDtos.RoleIdsRequest;
import com.tp.system.dto.UserRoleDtos.RoleVO;
import com.tp.system.dto.UserRoleDtos.StatusRequest;
import com.tp.system.dto.UserRoleDtos.UserSaveRequest;
import com.tp.system.dto.UserRoleDtos.UserVO;
import com.tp.system.service.UserRoleService;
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
 * 平台管理：用户、角色、权限点与登录日志。
 */
@RestController
@RequestMapping("/api/v1/system")
public class UserRoleController {

    private final UserRoleService userRoleService;
    private final CurrentUserService currentUserService;

    public UserRoleController(UserRoleService userRoleService,
                              CurrentUserService currentUserService) {
        this.userRoleService = userRoleService;
        this.currentUserService = currentUserService;
    }

    @GetMapping("/users")
    @SaCheckPermission(value = {"system:user:list", "system:user:manage"}, mode = SaMode.OR)
    public R<PageResult<UserVO>> users(@RequestParam(defaultValue = "1") long pageNo,
                                       @RequestParam(defaultValue = "10") long pageSize,
                                       @RequestParam(required = false) String keyword,
                                       @RequestParam(required = false) Integer status) {
        return R.ok(userRoleService.users(pageNo, pageSize, keyword, status));
    }

    @PostMapping("/users")
    @SaCheckPermission("system:user:manage")
    public R<Long> create(@Valid @RequestBody UserSaveRequest req) {
        return R.ok(userRoleService.saveUser(null, req));
    }

    @PutMapping("/users/{id}")
    @SaCheckPermission("system:user:manage")
    public R<Long> update(@PathVariable Long id, @Valid @RequestBody UserSaveRequest req) {
        return R.ok(userRoleService.saveUser(id, req));
    }

    @PostMapping("/users/{id}/reset-password")
    @SaCheckPermission("system:user:manage")
    public R<Void> resetPassword(@PathVariable Long id,
                                 @RequestBody(required = false) ResetPasswordRequest req) {
        userRoleService.resetPassword(id, req);
        return R.ok();
    }

    @PostMapping("/users/{id}/status")
    @SaCheckPermission("system:user:manage")
    public R<Void> updateStatus(@PathVariable Long id, @Valid @RequestBody StatusRequest req) {
        userRoleService.updateStatus(id, req);
        return R.ok();
    }

    @PutMapping("/users/{id}/roles")
    @SaCheckPermission("system:role:manage")
    public R<Void> saveUserRoles(@PathVariable Long id, @RequestBody RoleIdsRequest req) {
        userRoleService.saveUserRoles(id, req);
        return R.ok();
    }

    @GetMapping("/roles")
    @SaCheckPermission(value = {"system:user:list", "system:user:manage", "system:role:manage"},
            mode = SaMode.OR)
    public R<List<RoleVO>> roles() {
        return R.ok(userRoleService.roles());
    }

    @GetMapping("/permissions")
    @SaCheckPermission(value = {"system:role:manage", "system:user:list"}, mode = SaMode.OR)
    public R<List<PermissionVO>> permissions(@RequestParam(required = false) String module) {
        return R.ok(userRoleService.permissions(module));
    }

    @GetMapping("/roles/{id}/permissions")
    @SaCheckPermission("system:role:manage")
    public R<List<Long>> rolePermissions(@PathVariable Long id) {
        return R.ok(userRoleService.rolePermissionIds(id));
    }

    @PutMapping("/roles/{id}/permissions")
    @SaCheckPermission("system:role:manage")
    public R<Void> saveRolePermissions(@PathVariable Long id,
                                       @RequestBody PermissionIdsRequest req) {
        userRoleService.saveRolePermissions(id, req);
        return R.ok();
    }

    @GetMapping("/login-logs")
    @SaCheckPermission("system:audit:view")
    public R<PageResult<LoginLogVO>> loginLogs(@RequestParam(defaultValue = "1") long pageNo,
                                               @RequestParam(defaultValue = "10") long pageSize,
                                               @RequestParam(required = false) String keyword,
                                               @RequestParam(required = false) Integer success) {
        return R.ok(userRoleService.loginLogs(pageNo, pageSize, keyword, success,
                currentUserService.current()));
    }
}

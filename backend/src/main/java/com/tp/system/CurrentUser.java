package com.tp.system;

import java.util.List;

/**
 * 当前登录用户上下文。
 * dataScope：1 全部 / 2 本部门 / 3 仅本人（见 Docs/00-总览/权限设计.md）
 */
public record CurrentUser(
        Long id,
        Long deptId,
        Integer dataScope,
        Long employeeId,
        List<String> roles,
        List<String> permissions
) {
}

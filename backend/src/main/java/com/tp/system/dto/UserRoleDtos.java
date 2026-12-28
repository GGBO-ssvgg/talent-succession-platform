package com.tp.system.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.List;

public final class UserRoleDtos {

    private UserRoleDtos() {
    }

    public record UserVO(
            Long id,
            String username,
            String realName,
            Long employeeId,
            Long deptId,
            String deptName,
            Integer dataScope,
            Integer status,
            LocalDateTime lastLoginTime,
            LocalDateTime createTime,
            List<Long> roleIds,
            List<String> roleNames
    ) {
    }

    public record UserSaveRequest(
            @NotBlank(message = "用户名不能为空")
            @Pattern(regexp = "^[A-Za-z][A-Za-z0-9_-]{2,19}$",
                    message = "用户名需以字母开头，3~20 位，仅支持字母、数字、下划线、连字符")
            String username,
            @NotBlank(message = "姓名不能为空")
            @Size(min = 2, max = 20, message = "姓名长度需为 2~20 位")
            String realName,
            Long employeeId,
            @NotNull(message = "部门不能为空") Long deptId,
            @Min(value = 1, message = "数据范围不合法")
            @Max(value = 3, message = "数据范围不合法")
            Integer dataScope,
            @Min(value = 0, message = "状态不合法")
            @Max(value = 1, message = "状态不合法")
            Integer status,
            @Size(min = 6, max = 32, message = "口令长度需为 6~32 位")
            String password,
            List<Long> roleIds
    ) {
    }

    public record ResetPasswordRequest(String password) {
    }

    public record StatusRequest(@NotNull(message = "状态不能为空") Integer status) {
    }

    public record RoleVO(
            Long id,
            String roleCode,
            String roleName,
            Integer dataScope,
            String remark,
            long userCount,
            long permCount
    ) {
    }

    public record PermissionVO(
            Long id,
            String permCode,
            String permName,
            String module,
            Integer permType,
            Long parentId,
            Integer sortNo
    ) {
    }

    public record RoleIdsRequest(List<Long> roleIds) {
    }

    public record PermissionIdsRequest(List<Long> permissionIds) {
    }

    public record LoginLogVO(
            Long id,
            Long userId,
            String username,
            Long deptId,
            String ip,
            String userAgent,
            Integer success,
            String failReason,
            LocalDateTime loginTime
    ) {
    }
}

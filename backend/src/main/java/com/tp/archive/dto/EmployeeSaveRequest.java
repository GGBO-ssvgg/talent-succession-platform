package com.tp.archive.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

public record EmployeeSaveRequest(
        @NotBlank(message = "工号不能为空") @Size(max = 32) String employeeNo,
        @NotBlank(message = "姓名不能为空") @Size(max = 32) String name,
        Integer gender,
        LocalDate birthDate,
        @NotNull(message = "部门不能为空") Long deptId,
        @NotNull(message = "岗位不能为空") Long positionId,
        @NotNull(message = "入职日期不能为空") LocalDate hireDate,
        String education,
        BigDecimal workYears,
        @Pattern(regexp = "^$|^1[3-9]\\d{9}$", message = "手机号格式不正确") String phone,
        @Email(message = "邮箱格式不正确") String email,
        Integer status,
        @Size(max = 255) String remark
) {
}

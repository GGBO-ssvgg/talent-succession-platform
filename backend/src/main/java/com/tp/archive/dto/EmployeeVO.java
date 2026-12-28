package com.tp.archive.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record EmployeeVO(
        Long id,
        String employeeNo,
        String name,
        Integer gender,
        Long deptId,
        String deptName,
        Long positionId,
        String positionName,
        LocalDate hireDate,
        LocalDate birthDate,
        String education,
        BigDecimal workYears,
        String phone,
        String email,
        Integer status,
        String remark,
        int completeness
) {
}

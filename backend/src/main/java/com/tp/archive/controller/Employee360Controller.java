package com.tp.archive.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import com.tp.archive.dto.Employee360VO;
import com.tp.archive.service.EmployeeExtService;
import com.tp.common.R;
import com.tp.system.CurrentUserService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/archive/employees")
public class Employee360Controller {

    private final EmployeeExtService employeeExtService;
    private final CurrentUserService currentUserService;

    public Employee360Controller(EmployeeExtService employeeExtService,
                                 CurrentUserService currentUserService) {
        this.employeeExtService = employeeExtService;
        this.currentUserService = currentUserService;
    }

    @GetMapping("/{id}/360")
    @SaCheckPermission(value = {"employee:list", "employee:self"}, mode = SaMode.OR)
    public R<Employee360VO> get360(@PathVariable Long id) {
        return R.ok(employeeExtService.get360(id, currentUserService.current()));
    }
}

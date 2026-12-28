package com.tp.archive.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import com.tp.archive.dto.EmployeeQuery;
import com.tp.archive.dto.EmployeeSaveRequest;
import com.tp.archive.dto.EmployeeVO;
import com.tp.archive.dto.ImportResult;
import com.tp.archive.service.EmployeeExcelService;
import com.tp.archive.service.EmployeeService;
import com.tp.common.PageResult;
import com.tp.common.R;
import com.tp.system.CurrentUserService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/archive/employees")
public class EmployeeController {

    private final EmployeeService employeeService;
    private final EmployeeExcelService excelService;
    private final CurrentUserService currentUserService;

    public EmployeeController(EmployeeService employeeService,
                              EmployeeExcelService excelService,
                              CurrentUserService currentUserService) {
        this.employeeService = employeeService;
        this.excelService = excelService;
        this.currentUserService = currentUserService;
    }

    @GetMapping
    @SaCheckPermission("employee:list")
    public R<PageResult<EmployeeVO>> page(EmployeeQuery query) {
        return R.ok(employeeService.page(query, currentUserService.current()));
    }

    @GetMapping("/{id}")
    @SaCheckPermission(value = {"employee:list", "employee:self"}, mode = SaMode.OR)
    public R<EmployeeVO> get(@PathVariable Long id) {
        return R.ok(employeeService.get(id, currentUserService.current()));
    }

    @PostMapping
    @SaCheckPermission("employee:create")
    public R<Long> create(@Valid @RequestBody EmployeeSaveRequest req) {
        return R.ok(employeeService.create(req, currentUserService.current()));
    }

    @PutMapping("/{id}")
    @SaCheckPermission("employee:update")
    public R<Void> update(@PathVariable Long id, @Valid @RequestBody EmployeeSaveRequest req) {
        employeeService.update(id, req, currentUserService.current());
        return R.ok();
    }

    @DeleteMapping("/{id}")
    @SaCheckPermission("employee:delete")
    public R<Void> delete(@PathVariable Long id) {
        employeeService.delete(id, currentUserService.current());
        return R.ok();
    }

    @GetMapping("/export")
    @SaCheckPermission("employee:export")
    public void export(EmployeeQuery query, HttpServletResponse response) {
        excelService.export(query, currentUserService.current(), response);
    }

    @GetMapping("/template")
    @SaCheckPermission("employee:import")
    public void template(HttpServletResponse response) {
        excelService.template(response);
    }

    @PostMapping("/import")
    @SaCheckPermission("employee:import")
    public R<ImportResult> importFile(@RequestParam("file") MultipartFile file) {
        return R.ok(excelService.importFile(file, currentUserService.current()));
    }
}

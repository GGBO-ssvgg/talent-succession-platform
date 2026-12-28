package com.tp.archive.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.tp.archive.entity.Department;
import com.tp.archive.entity.Position;
import com.tp.archive.service.OrgService;
import com.tp.common.R;
import com.tp.system.CurrentUserService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/archive")
public class OrgController {

    private final OrgService orgService;
    private final CurrentUserService currentUserService;

    public OrgController(OrgService orgService, CurrentUserService currentUserService) {
        this.orgService = orgService;
        this.currentUserService = currentUserService;
    }

    @GetMapping("/departments")
    @SaCheckPermission("employee:list")
    public R<List<Department>> departments() {
        return R.ok(orgService.departments(currentUserService.current()));
    }

    @GetMapping("/positions")
    @SaCheckPermission("employee:list")
    public R<List<Position>> positions(@RequestParam(required = false) Long deptId) {
        return R.ok(orgService.positions(deptId, currentUserService.current()));
    }
}

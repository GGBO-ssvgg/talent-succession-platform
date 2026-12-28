package com.tp.archive.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import com.tp.archive.dto.SkillDtos.CategoryNode;
import com.tp.archive.dto.SkillDtos.CategorySaveRequest;
import com.tp.archive.dto.SkillDtos.EmployeeSkillSaveRequest;
import com.tp.archive.dto.SkillDtos.EmployeeSkillVO;
import com.tp.archive.dto.SkillDtos.SkillItem;
import com.tp.archive.dto.SkillDtos.SkillSaveRequest;
import com.tp.archive.service.SkillService;
import com.tp.common.R;
import com.tp.system.CurrentUserService;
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

import java.util.List;

@RestController
@RequestMapping("/api/v1/archive")
public class SkillController {

    private final SkillService skillService;
    private final CurrentUserService currentUserService;

    public SkillController(SkillService skillService, CurrentUserService currentUserService) {
        this.skillService = skillService;
        this.currentUserService = currentUserService;
    }

    @GetMapping("/skill-tree")
    @SaCheckPermission("skill:list")
    public R<List<CategoryNode>> tree() {
        return R.ok(skillService.tree());
    }

    @PostMapping("/skill-categories")
    @SaCheckPermission("skill:manage")
    public R<Long> createCategory(@Valid @RequestBody CategorySaveRequest req) {
        return R.ok(skillService.createCategory(req));
    }

    @PutMapping("/skill-categories/{id}")
    @SaCheckPermission("skill:manage")
    public R<Void> updateCategory(@PathVariable Long id, @Valid @RequestBody CategorySaveRequest req) {
        skillService.updateCategory(id, req);
        return R.ok();
    }

    @DeleteMapping("/skill-categories/{id}")
    @SaCheckPermission("skill:manage")
    public R<Void> deleteCategory(@PathVariable Long id) {
        skillService.deleteCategory(id);
        return R.ok();
    }

    @GetMapping("/skills")
    @SaCheckPermission("skill:list")
    public R<List<SkillItem>> skills(@RequestParam(required = false) Long categoryId) {
        return R.ok(skillService.skills(categoryId));
    }

    @PostMapping("/skills")
    @SaCheckPermission("skill:manage")
    public R<Long> createSkill(@Valid @RequestBody SkillSaveRequest req) {
        return R.ok(skillService.createSkill(req));
    }

    @PutMapping("/skills/{id}")
    @SaCheckPermission("skill:manage")
    public R<Void> updateSkill(@PathVariable Long id, @Valid @RequestBody SkillSaveRequest req) {
        skillService.updateSkill(id, req);
        return R.ok();
    }

    @DeleteMapping("/skills/{id}")
    @SaCheckPermission("skill:manage")
    public R<Void> deleteSkill(@PathVariable Long id) {
        skillService.deleteSkill(id);
        return R.ok();
    }

    @GetMapping("/employees/{employeeId}/skills")
    @SaCheckPermission(value = {"skill:list", "employee:self"}, mode = SaMode.OR)
    public R<List<EmployeeSkillVO>> employeeSkills(@PathVariable Long employeeId) {
        return R.ok(skillService.employeeSkills(employeeId, currentUserService.current()));
    }

    @PutMapping("/employees/{employeeId}/skills")
    @SaCheckPermission("skill:manage")
    public R<Void> saveEmployeeSkills(@PathVariable Long employeeId,
                                      @Valid @RequestBody List<EmployeeSkillSaveRequest> items) {
        skillService.saveEmployeeSkills(employeeId, items, currentUserService.current());
        return R.ok();
    }
}

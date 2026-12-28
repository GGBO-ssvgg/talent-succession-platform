package com.tp.succession.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import com.tp.common.R;
import com.tp.succession.dto.SuccessionExtDtos;
import com.tp.succession.service.CompetencyService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/succession/competency-models")
public class CompetencyController {

    private final CompetencyService competencyService;

    public CompetencyController(CompetencyService competencyService) {
        this.competencyService = competencyService;
    }

    @GetMapping
    @SaCheckPermission(value = {"competency:list", "competency:manage"}, mode = SaMode.OR)
    public R<List<SuccessionExtDtos.ModelVO>> models() {
        return R.ok(competencyService.models());
    }

    @PostMapping
    @SaCheckPermission("competency:manage")
    public R<Long> create(@RequestBody SuccessionExtDtos.ModelSaveRequest req) {
        return R.ok(competencyService.save(null, req));
    }

    @PutMapping("/{id}")
    @SaCheckPermission("competency:manage")
    public R<Long> update(@PathVariable Long id, @RequestBody SuccessionExtDtos.ModelSaveRequest req) {
        return R.ok(competencyService.save(id, req));
    }

    @GetMapping("/{id}/items")
    @SaCheckPermission(value = {"competency:list", "competency:manage"}, mode = SaMode.OR)
    public R<List<SuccessionExtDtos.ItemVO>> items(@PathVariable Long id) {
        return R.ok(competencyService.items(id));
    }

    @PostMapping("/{id}/publish")
    @SaCheckPermission("competency:manage")
    public R<Void> publish(@PathVariable Long id) {
        competencyService.publish(id);
        return R.ok();
    }

    @DeleteMapping("/{id}")
    @SaCheckPermission("competency:manage")
    public R<Void> delete(@PathVariable Long id) {
        competencyService.delete(id);
        return R.ok();
    }
}

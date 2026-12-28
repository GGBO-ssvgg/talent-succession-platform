package com.tp.archive.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.tp.archive.dto.QualityDtos;
import com.tp.archive.entity.DataQualityRule;
import com.tp.archive.service.QualityService;
import com.tp.common.PageResult;
import com.tp.common.R;
import com.tp.system.CurrentUserService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/archive/quality")
public class QualityController {

    private final QualityService qualityService;
    private final CurrentUserService currentUserService;

    public QualityController(QualityService qualityService, CurrentUserService currentUserService) {
        this.qualityService = qualityService;
        this.currentUserService = currentUserService;
    }

    @GetMapping("/rules")
    @SaCheckPermission(value = {"quality:list", "quality:manage"}, mode = cn.dev33.satoken.annotation.SaMode.OR)
    public R<List<DataQualityRule>> rules() {
        return R.ok(qualityService.rules());
    }

    @PostMapping("/rules")
    @SaCheckPermission("quality:manage")
    public R<Long> saveRule(@RequestBody DataQualityRule rule) {
        return R.ok(qualityService.saveRule(rule));
    }

    @GetMapping("/issues")
    @SaCheckPermission("quality:list")
    public R<PageResult<QualityDtos.IssueVO>> issues(@RequestParam(defaultValue = "1") long pageNo,
                                                     @RequestParam(defaultValue = "20") long pageSize,
                                                     @RequestParam(required = false) String keyword,
                                                     @RequestParam(required = false) Integer status,
                                                     @RequestParam(required = false) Integer severity,
                                                     @RequestParam(required = false) Long ruleId) {
        return R.ok(qualityService.issues(pageNo, pageSize, keyword, status, severity, ruleId,
                currentUserService.current()));
    }

    @GetMapping("/summary")
    @SaCheckPermission("quality:list")
    public R<QualityDtos.QualitySummary> summary() {
        return R.ok(qualityService.summary(currentUserService.current()));
    }

    @PostMapping("/scan")
    @SaCheckPermission("quality:manage")
    public R<QualityDtos.ScanResult> scan() {
        return R.ok(qualityService.scan(currentUserService.current()));
    }

    @PostMapping("/issues/{id}/fix")
    @SaCheckPermission("quality:manage")
    public R<Void> fix(@PathVariable Long id) {
        qualityService.fix(id, currentUserService.current());
        return R.ok();
    }

    @PostMapping("/issues/{id}/ignore")
    @SaCheckPermission("quality:manage")
    public R<Void> ignore(@PathVariable Long id) {
        qualityService.ignore(id, currentUserService.current());
        return R.ok();
    }
}

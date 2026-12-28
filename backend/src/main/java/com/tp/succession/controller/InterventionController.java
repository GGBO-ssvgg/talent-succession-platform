package com.tp.succession.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import com.tp.common.PageResult;
import com.tp.common.R;
import com.tp.succession.dto.SuccessionExtDtos;
import com.tp.succession.service.InterventionService;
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
@RequestMapping("/api/v1/succession")
public class InterventionController {

    private final InterventionService interventionService;
    private final CurrentUserService currentUserService;

    public InterventionController(InterventionService interventionService,
                                  CurrentUserService currentUserService) {
        this.interventionService = interventionService;
        this.currentUserService = currentUserService;
    }

    @GetMapping("/retention-measures")
    @SaCheckPermission(value = {"churn:intervention:manage", "churn:list"}, mode = SaMode.OR)
    public R<List<SuccessionExtDtos.MeasureVO>> measures() {
        return R.ok(interventionService.measures());
    }

    @PostMapping("/retention-measures")
    @SaCheckPermission("churn:intervention:manage")
    public R<Long> saveMeasure(@RequestBody SuccessionExtDtos.MeasureSaveRequest req) {
        return R.ok(interventionService.saveMeasure(null, req));
    }

    @GetMapping("/churn/interventions")
    @SaCheckPermission(value = {"churn:intervention:manage", "churn:list"}, mode = SaMode.OR)
    public R<PageResult<SuccessionExtDtos.InterventionVO>> page(@RequestParam(defaultValue = "1") long pageNo,
                                                                @RequestParam(defaultValue = "10") long pageSize,
                                                                @RequestParam(required = false) String keyword,
                                                                @RequestParam(required = false) Integer status,
                                                                @RequestParam(required = false) Long deptId) {
        return R.ok(interventionService.page(pageNo, pageSize, keyword, status, deptId,
                currentUserService.current()));
    }

    @PostMapping("/churn/interventions")
    @SaCheckPermission("churn:intervention:manage")
    public R<Long> create(@RequestBody SuccessionExtDtos.InterventionCreateRequest req) {
        return R.ok(interventionService.create(req, currentUserService.current()));
    }

    @GetMapping("/churn/interventions/effect")
    @SaCheckPermission(value = {"churn:intervention:manage", "churn:list"}, mode = SaMode.OR)
    public R<SuccessionExtDtos.EffectSummary> effect() {
        return R.ok(interventionService.effect(currentUserService.current()));
    }

    @GetMapping("/churn/interventions/{id}/follow-ups")
    @SaCheckPermission(value = {"churn:intervention:manage", "churn:list"}, mode = SaMode.OR)
    public R<List<SuccessionExtDtos.FollowUpVO>> followUps(@PathVariable Long id) {
        return R.ok(interventionService.followUps(id, currentUserService.current()));
    }

    @PostMapping("/churn/interventions/{id}/follow-ups")
    @SaCheckPermission("churn:intervention:manage")
    public R<Void> addFollowUp(@PathVariable Long id,
                               @RequestBody SuccessionExtDtos.FollowUpRequest req) {
        interventionService.addFollowUp(id, req, currentUserService.current());
        return R.ok();
    }

    @PostMapping("/churn/interventions/{id}/close")
    @SaCheckPermission("churn:intervention:manage")
    public R<Void> close(@PathVariable Long id) {
        interventionService.close(id, currentUserService.current());
        return R.ok();
    }
}

package com.tp.succession.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import com.tp.common.PageResult;
import com.tp.common.R;
import com.tp.succession.dto.SuccessionExtDtos;
import com.tp.succession.service.SuccessionPlanService;
import com.tp.system.CurrentUserService;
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
@RequestMapping("/api/v1/succession/plans")
public class SuccessionPlanController {

    private final SuccessionPlanService planService;
    private final CurrentUserService currentUserService;

    public SuccessionPlanController(SuccessionPlanService planService,
                                    CurrentUserService currentUserService) {
        this.planService = planService;
        this.currentUserService = currentUserService;
    }

    @GetMapping
    @SaCheckPermission(value = {"succession:plan:list", "succession:plan:manage"}, mode = SaMode.OR)
    public R<PageResult<SuccessionExtDtos.PlanVO>> page(@RequestParam(defaultValue = "1") long pageNo,
                                                        @RequestParam(defaultValue = "10") long pageSize,
                                                        @RequestParam(required = false) String keyword,
                                                        @RequestParam(required = false) Integer year,
                                                        @RequestParam(required = false) Integer status,
                                                        @RequestParam(required = false) Long deptId) {
        return R.ok(planService.page(pageNo, pageSize, keyword, year, status, deptId,
                currentUserService.current()));
    }

    @GetMapping("/{id}")
    @SaCheckPermission(value = {"succession:plan:list", "succession:plan:manage"}, mode = SaMode.OR)
    public R<SuccessionExtDtos.PlanVO> detail(@PathVariable Long id) {
        return R.ok(planService.detail(id, currentUserService.current()));
    }

    @PostMapping
    @SaCheckPermission("succession:plan:manage")
    public R<Long> create(@RequestBody SuccessionExtDtos.PlanSaveRequest req) {
        return R.ok(planService.save(null, req, currentUserService.current()));
    }

    @PutMapping("/{id}")
    @SaCheckPermission("succession:plan:manage")
    public R<Long> update(@PathVariable Long id, @RequestBody SuccessionExtDtos.PlanSaveRequest req) {
        return R.ok(planService.save(id, req, currentUserService.current()));
    }

    @PostMapping("/{id}/generate")
    @SaCheckPermission("succession:plan:manage")
    public R<Integer> generate(@PathVariable Long id) {
        return R.ok(planService.generate(id, currentUserService.current()));
    }

    @PostMapping("/{id}/publish")
    @SaCheckPermission("succession:plan:manage")
    public R<Void> publish(@PathVariable Long id) {
        planService.publish(id, currentUserService.current());
        return R.ok();
    }

    @GetMapping("/{id}/candidates")
    @SaCheckPermission(value = {"succession:plan:list", "succession:plan:manage"}, mode = SaMode.OR)
    public R<List<SuccessionExtDtos.PlanCandidateVO>> candidates(@PathVariable Long id) {
        return R.ok(planService.candidates(id, currentUserService.current()));
    }

    @PutMapping("/{id}/candidates/{candidateId}")
    @SaCheckPermission("succession:plan:manage")
    public R<Void> updateCandidate(@PathVariable Long id, @PathVariable Long candidateId,
                                   @RequestBody SuccessionExtDtos.CandidateUpdateRequest req) {
        planService.updateCandidate(id, candidateId, req, currentUserService.current());
        return R.ok();
    }

    @GetMapping("/{id}/readiness")
    @SaCheckPermission(value = {"succession:plan:list", "succession:plan:manage"}, mode = SaMode.OR)
    public R<SuccessionExtDtos.ReadinessVO> readiness(@PathVariable Long id) {
        return R.ok(planService.readiness(id, currentUserService.current()));
    }

    @PostMapping("/{id}/snapshot")
    @SaCheckPermission("succession:plan:manage")
    public R<SuccessionExtDtos.ReadinessVO> snapshot(@PathVariable Long id) {
        return R.ok(planService.snapshot(id, currentUserService.current()));
    }
}

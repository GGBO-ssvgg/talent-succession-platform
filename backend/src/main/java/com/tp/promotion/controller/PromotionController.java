package com.tp.promotion.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.tp.common.R;
import com.tp.promotion.dto.PromotionDtos.CandidateVO;
import com.tp.promotion.dto.PromotionDtos.CaseSaveRequest;
import com.tp.promotion.dto.PromotionDtos.CaseVO;
import com.tp.promotion.dto.PromotionDtos.ConversionVO;
import com.tp.promotion.dto.PromotionDtos.FilterResult;
import com.tp.promotion.dto.PromotionDtos.PlanSaveRequest;
import com.tp.promotion.dto.PromotionDtos.PlanVO;
import com.tp.promotion.dto.PromotionDtos.SensitivityVO;
import com.tp.promotion.dto.PromotionDtos.SimulateRequest;
import com.tp.promotion.dto.PromotionDtos.SimulateVO;
import com.tp.promotion.service.PromotionService;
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

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/promotion")
public class PromotionController {

    private final PromotionService promotionService;
    private final CurrentUserService currentUserService;

    public PromotionController(PromotionService promotionService, CurrentUserService currentUserService) {
        this.promotionService = promotionService;
        this.currentUserService = currentUserService;
    }

    @GetMapping("/plans")
    @SaCheckPermission("promotion:filter")
    public R<List<PlanVO>> plans() {
        return R.ok(promotionService.plans());
    }

    @PostMapping("/plans")
    @SaCheckPermission("promotion:filter")
    public R<Long> createPlan(@Valid @RequestBody PlanSaveRequest req) {
        return R.ok(promotionService.savePlan(null, req));
    }

    @PutMapping("/plans/{id}")
    @SaCheckPermission("promotion:filter")
    public R<Long> updatePlan(@PathVariable Long id, @Valid @RequestBody PlanSaveRequest req) {
        return R.ok(promotionService.savePlan(id, req));
    }

    @DeleteMapping("/plans/{id}")
    @SaCheckPermission("promotion:filter")
    public R<Void> deletePlan(@PathVariable Long id) {
        promotionService.deletePlan(id);
        return R.ok();
    }

    @PostMapping("/plans/{id}/run")
    @SaCheckPermission("promotion:filter")
    public R<FilterResult> run(@PathVariable Long id) {
        return R.ok(promotionService.runFilter(id, currentUserService.current()));
    }

    @GetMapping("/plans/{id}/candidates")
    @SaCheckPermission("promotion:compare")
    public R<List<CandidateVO>> candidates(@PathVariable Long id) {
        return R.ok(promotionService.candidates(id));
    }

    @GetMapping("/plans/{id}/candidates/export")
    @SaCheckPermission("promotion:compare")
    public void exportCandidates(@PathVariable Long id, HttpServletResponse response) {
        promotionService.exportCandidates(id, response);
    }

    @PostMapping("/compare")
    @SaCheckPermission("promotion:compare")
    public R<List<CandidateVO>> compare(@RequestBody Map<String, Object> body) {
        Long targetPositionId = Long.valueOf(String.valueOf(body.get("targetPositionId")));
        @SuppressWarnings("unchecked")
        List<Integer> raw = (List<Integer>) body.get("employeeIds");
        List<Long> ids = raw.stream().map(v -> Long.valueOf(String.valueOf(v))).toList();
        return R.ok(promotionService.compare(targetPositionId, ids));
    }

    @GetMapping("/cases")
    @SaCheckPermission("promotion:case")
    public R<List<CaseVO>> cases(@RequestParam(required = false) Long targetPositionId,
                                 @RequestParam(required = false) String keyword) {
        return R.ok(promotionService.cases(targetPositionId, keyword));
    }

    @PostMapping("/cases")
    @SaCheckPermission("promotion:case")
    public R<Long> createCase(@Valid @RequestBody CaseSaveRequest req) {
        return R.ok(promotionService.saveCase(null, req));
    }

    @PutMapping("/cases/{id}")
    @SaCheckPermission("promotion:case")
    public R<Long> updateCase(@PathVariable Long id, @Valid @RequestBody CaseSaveRequest req) {
        return R.ok(promotionService.saveCase(id, req));
    }

    @DeleteMapping("/cases/{id}")
    @SaCheckPermission("promotion:case")
    public R<Void> deleteCase(@PathVariable Long id) {
        promotionService.deleteCase(id);
        return R.ok();
    }

    @PostMapping("/simulate")
    @SaCheckPermission("promotion:simulate")
    public R<SimulateVO> simulate(@Valid @RequestBody SimulateRequest req) {
        return R.ok(promotionService.simulate(req, currentUserService.current()));
    }

    @GetMapping("/sensitivity")
    @SaCheckPermission("promotion:simulate")
    public R<SensitivityVO> sensitivity(@RequestParam Long employeeId,
                                        @RequestParam Long targetPositionId) {
        return R.ok(promotionService.sensitivity(employeeId, targetPositionId, currentUserService.current()));
    }

    @GetMapping("/conversion")
    @SaCheckPermission("promotion:filter")
    public R<ConversionVO> conversion(@RequestParam(required = false) Long planId) {
        return R.ok(promotionService.conversion(planId));
    }
}

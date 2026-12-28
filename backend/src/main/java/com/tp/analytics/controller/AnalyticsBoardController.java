package com.tp.analytics.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.tp.analytics.dto.AnalyticsS2Dtos;
import com.tp.analytics.service.AnalyticsBoardService;
import com.tp.common.R;
import com.tp.system.CurrentUserService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/analytics/boards")
public class AnalyticsBoardController {

    private final AnalyticsBoardService boardService;
    private final CurrentUserService currentUserService;

    public AnalyticsBoardController(AnalyticsBoardService boardService,
                                    CurrentUserService currentUserService) {
        this.boardService = boardService;
        this.currentUserService = currentUserService;
    }

    @GetMapping("/capital")
    @SaCheckPermission("capital:view")
    public R<AnalyticsS2Dtos.CapitalVO> capital() {
        return R.ok(boardService.capital(currentUserService.current()));
    }

    @GetMapping("/flow")
    @SaCheckPermission("flow:view")
    public R<AnalyticsS2Dtos.FlowVO> flow() {
        return R.ok(boardService.flow(currentUserService.current()));
    }

    @GetMapping("/succession")
    @SaCheckPermission("succession:view")
    public R<AnalyticsS2Dtos.SuccessionVO> succession() {
        return R.ok(boardService.succession(currentUserService.current()));
    }

    @GetMapping("/training")
    @SaCheckPermission("training:view")
    public R<AnalyticsS2Dtos.TrainingVO> training(
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Long deptId) {
        return R.ok(boardService.training(currentUserService.current(), year, deptId));
    }

    @GetMapping("/promotion")
    @SaCheckPermission("promotion:view")
    public R<AnalyticsS2Dtos.PromotionVO> promotion(
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Long deptId) {
        return R.ok(boardService.promotion(currentUserService.current(), year, deptId));
    }
}

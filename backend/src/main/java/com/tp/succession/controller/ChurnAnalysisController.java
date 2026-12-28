package com.tp.succession.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import com.tp.common.R;
import com.tp.succession.dto.SuccessionS2Dtos;
import com.tp.succession.entity.ChurnModelFactor;
import com.tp.succession.service.ChurnAnalysisService;
import com.tp.system.CurrentUserService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/succession/churn/analysis")
public class ChurnAnalysisController {

    private final ChurnAnalysisService analysisService;
    private final CurrentUserService currentUserService;

    public ChurnAnalysisController(ChurnAnalysisService analysisService,
                                   CurrentUserService currentUserService) {
        this.analysisService = analysisService;
        this.currentUserService = currentUserService;
    }

    @GetMapping
    @SaCheckPermission(value = {"churn:list", "churn:manage"}, mode = SaMode.OR)
    public R<SuccessionS2Dtos.ChurnAnalysisVO> analysis() {
        return R.ok(analysisService.analysis(currentUserService.current()));
    }

    @GetMapping("/factors")
    @SaCheckPermission(value = {"churn:list", "churn:manage"}, mode = SaMode.OR)
    public R<List<ChurnModelFactor>> factors() {
        return R.ok(analysisService.factors());
    }

    @PutMapping("/factors/{id}")
    @SaCheckPermission("churn:rule:manage")
    public R<Long> saveFactor(@PathVariable Long id, @RequestBody ChurnModelFactor req) {
        return R.ok(analysisService.saveFactor(id, req));
    }
}

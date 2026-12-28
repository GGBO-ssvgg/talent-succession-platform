package com.tp.training.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.tp.common.R;
import com.tp.system.CurrentUserService;
import com.tp.training.dto.TrainingS2Dtos;
import com.tp.training.service.TrainingEffectService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/training")
public class TrainingEffectController {

    private final TrainingEffectService effectService;
    private final CurrentUserService currentUserService;

    public TrainingEffectController(TrainingEffectService effectService,
                                    CurrentUserService currentUserService) {
        this.effectService = effectService;
        this.currentUserService = currentUserService;
    }

    @GetMapping("/evaluations")
    @SaCheckPermission("effect:view")
    public R<List<TrainingS2Dtos.EvaluationVO>> evaluations(
            @RequestParam Long programId, TrainingS2Dtos.EvaluationQuery query) {
        query.setProgramId(programId);
        return R.ok(effectService.evaluations(programId, query, currentUserService.current()));
    }

    @GetMapping("/evaluations/summary")
    @SaCheckPermission("effect:view")
    public R<TrainingS2Dtos.EffectSummaryVO> summary(@RequestParam Long programId) {
        return R.ok(effectService.summary(programId, currentUserService.current()));
    }

    @PostMapping("/evaluations")
    @SaCheckPermission("training:program:manage")
    public R<Long> save(@Valid @RequestBody TrainingS2Dtos.EvaluationSaveRequest req) {
        return R.ok(effectService.saveEvaluation(req, currentUserService.current()));
    }
}

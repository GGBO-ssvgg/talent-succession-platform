package com.tp.training.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.tp.common.PageResult;
import com.tp.common.R;
import com.tp.system.CurrentUserService;
import com.tp.training.dto.TrainingS2Dtos;
import com.tp.training.service.MentorService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/training/mentors")
public class MentorController {

    private final MentorService mentorService;
    private final CurrentUserService currentUserService;

    public MentorController(MentorService mentorService, CurrentUserService currentUserService) {
        this.mentorService = mentorService;
        this.currentUserService = currentUserService;
    }

    @GetMapping("/relations")
    @SaCheckPermission("mentor:list")
    public R<PageResult<TrainingS2Dtos.MentorRelationVO>> relations(
            TrainingS2Dtos.MentorQuery query) {
        return R.ok(mentorService.relations(query, currentUserService.current()));
    }

    @PostMapping("/relations")
    @SaCheckPermission("mentor:manage")
    public R<Long> createRelation(@Valid @RequestBody TrainingS2Dtos.RelationSaveRequest req) {
        return R.ok(mentorService.createRelation(req, currentUserService.current()));
    }

    @PostMapping("/relations/{id}/close")
    @SaCheckPermission("mentor:manage")
    public R<Void> closeRelation(@PathVariable Long id) {
        mentorService.closeRelation(id, currentUserService.current());
        return R.ok();
    }

    @GetMapping("/relations/{id}/plans")
    @SaCheckPermission("mentor:list")
    public R<List<TrainingS2Dtos.MentorPlanVO>> plans(@PathVariable Long id) {
        return R.ok(mentorService.plans(id, currentUserService.current()));
    }

    @PostMapping("/relations/{id}/plans")
    @SaCheckPermission("mentor:manage")
    public R<Long> savePlan(@PathVariable Long id,
                            @Valid @RequestBody TrainingS2Dtos.MentorPlanSaveRequest req) {
        return R.ok(mentorService.savePlan(id, req, currentUserService.current()));
    }

    @GetMapping("/relations/{id}/evaluations")
    @SaCheckPermission("mentor:list")
    public R<List<TrainingS2Dtos.MentorEvaluationVO>> evaluations(@PathVariable Long id) {
        return R.ok(mentorService.evaluations(id, currentUserService.current()));
    }

    @PostMapping("/relations/{id}/evaluations")
    @SaCheckPermission("mentor:manage")
    public R<Long> saveEvaluation(@PathVariable Long id,
                                  @Valid @RequestBody TrainingS2Dtos.MentorEvaluationSaveRequest req) {
        return R.ok(mentorService.saveEvaluation(id, req, currentUserService.current()));
    }
}

package com.tp.training.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import com.tp.common.R;
import com.tp.system.CurrentUserService;
import com.tp.training.dto.TrainingDtos.EffectVO;
import com.tp.training.dto.TrainingDtos.GenerateRequest;
import com.tp.training.dto.TrainingDtos.GenerateResult;
import com.tp.training.dto.TrainingDtos.InstanceVO;
import com.tp.training.dto.TrainingDtos.SimulateRequest;
import com.tp.training.dto.TrainingDtos.TemplateSaveRequest;
import com.tp.training.dto.TrainingDtos.TemplateVO;
import com.tp.training.service.LearningPathService;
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

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/training")
public class LearningPathController {

    private final LearningPathService learningPathService;
    private final CurrentUserService currentUserService;

    public LearningPathController(LearningPathService learningPathService,
                                  CurrentUserService currentUserService) {
        this.learningPathService = learningPathService;
        this.currentUserService = currentUserService;
    }

    @GetMapping("/templates")
    @SaCheckPermission("path:list")
    public R<List<TemplateVO>> templates() {
        return R.ok(learningPathService.templates());
    }

    @PostMapping("/templates")
    @SaCheckPermission("path:manage")
    public R<Long> createTemplate(@Valid @RequestBody TemplateSaveRequest req) {
        return R.ok(learningPathService.saveTemplate(null, req));
    }

    @PutMapping("/templates/{id}")
    @SaCheckPermission("path:manage")
    public R<Long> updateTemplate(@PathVariable Long id, @Valid @RequestBody TemplateSaveRequest req) {
        return R.ok(learningPathService.saveTemplate(id, req));
    }

    @DeleteMapping("/templates/{id}")
    @SaCheckPermission("path:manage")
    public R<Void> deleteTemplate(@PathVariable Long id) {
        learningPathService.deleteTemplate(id);
        return R.ok();
    }

    @PostMapping("/paths/generate")
    @SaCheckPermission("path:generate")
    public R<GenerateResult> generate(@Valid @RequestBody GenerateRequest req) {
        return R.ok(learningPathService.generate(req, currentUserService.current()));
    }

    @GetMapping("/paths")
    @SaCheckPermission(value = {"path:list", "path:self"}, mode = SaMode.OR)
    public R<List<InstanceVO>> instances(@RequestParam(required = false) Long employeeId) {
        return R.ok(learningPathService.instances(employeeId, currentUserService.current()));
    }

    @GetMapping("/paths/{id}")
    @SaCheckPermission(value = {"path:list", "path:self"}, mode = SaMode.OR)
    public R<InstanceVO> detail(@PathVariable Long id) {
        return R.ok(learningPathService.detail(id, currentUserService.current()));
    }

    @DeleteMapping("/paths/{id}")
    @SaCheckPermission("path:generate")
    public R<Void> deleteInstance(@PathVariable Long id) {
        learningPathService.deleteInstance(id);
        return R.ok();
    }

    @PostMapping("/paths/{id}/tasks/{taskId}/complete")
    @SaCheckPermission("path:generate")
    public R<Void> completeTask(@PathVariable Long id, @PathVariable Long taskId,
                                @RequestBody Map<String, BigDecimal> body) {
        learningPathService.completeTask(id, taskId, body.get("score"));
        return R.ok();
    }

    @PostMapping("/paths/{id}/simulate")
    @SaCheckPermission("effect:simulate")
    public R<EffectVO> simulate(@PathVariable Long id, @Valid @RequestBody SimulateRequest req) {
        return R.ok(learningPathService.simulate(id, req.joinRate(), req.passRate(), currentUserService.current()));
    }

    @GetMapping("/paths/{id}/effects")
    @SaCheckPermission(value = {"path:list", "path:self"}, mode = SaMode.OR)
    public R<List<EffectVO>> effects(@PathVariable Long id) {
        return R.ok(learningPathService.effects(id));
    }
}

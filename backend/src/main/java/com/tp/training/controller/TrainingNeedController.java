package com.tp.training.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import com.tp.common.PageResult;
import com.tp.common.R;
import com.tp.system.CurrentUserService;
import com.tp.training.dto.TrainingNeedDtos;
import com.tp.training.service.TrainingNeedService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/training")
public class TrainingNeedController {

    private final TrainingNeedService needService;
    private final CurrentUserService currentUserService;

    public TrainingNeedController(TrainingNeedService needService,
                                  CurrentUserService currentUserService) {
        this.needService = needService;
        this.currentUserService = currentUserService;
    }

    @GetMapping("/needs")
    @SaCheckPermission(value = {"training:need:list", "training:need:manage"}, mode = SaMode.OR)
    public R<PageResult<TrainingNeedDtos.NeedVO>> page(@RequestParam(defaultValue = "1") long pageNo,
                                                       @RequestParam(defaultValue = "10") long pageSize,
                                                       @RequestParam(required = false) String keyword,
                                                       @RequestParam(required = false) Integer status,
                                                       @RequestParam(required = false) Long deptId,
                                                       @RequestParam(required = false) String needType) {
        return R.ok(needService.page(pageNo, pageSize, keyword, status, deptId, needType,
                currentUserService.current()));
    }

    @GetMapping("/needs/summary")
    @SaCheckPermission(value = {"training:need:list", "training:need:manage"}, mode = SaMode.OR)
    public R<TrainingNeedDtos.NeedSummary> summary() {
        return R.ok(needService.summary(currentUserService.current()));
    }

    @PostMapping("/needs")
    @SaCheckPermission("training:need:manage")
    public R<Long> create(@Valid @RequestBody TrainingNeedDtos.NeedSaveRequest req) {
        return R.ok(needService.save(null, req, currentUserService.current()));
    }

    @PutMapping("/needs/{id}")
    @SaCheckPermission("training:need:manage")
    public R<Long> update(@PathVariable Long id, @Valid @RequestBody TrainingNeedDtos.NeedSaveRequest req) {
        return R.ok(needService.save(id, req, currentUserService.current()));
    }

    @PostMapping("/needs/{id}/approve")
    @SaCheckPermission("training:need:manage")
    public R<Void> approve(@PathVariable Long id) {
        needService.approve(id, currentUserService.current());
        return R.ok();
    }

    @PostMapping("/needs/{id}/reject")
    @SaCheckPermission("training:need:manage")
    public R<Void> reject(@PathVariable Long id) {
        needService.reject(id, currentUserService.current());
        return R.ok();
    }

    @PostMapping("/needs/{id}/to-program")
    @SaCheckPermission("training:need:manage")
    public R<Void> toProgram(@PathVariable Long id) {
        needService.toProgram(id, currentUserService.current());
        return R.ok();
    }
}

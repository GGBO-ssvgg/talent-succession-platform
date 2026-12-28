package com.tp.archive.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import com.tp.archive.dto.ArchiveS2Dtos;
import com.tp.archive.entity.PerformanceCycle;
import com.tp.archive.service.PerformanceCenterService;
import com.tp.common.PageResult;
import com.tp.common.R;
import com.tp.system.CurrentUserService;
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

@RestController
@RequestMapping("/api/v1/archive/performance")
public class PerformanceCenterController {

    private final PerformanceCenterService performanceCenterService;
    private final CurrentUserService currentUserService;

    public PerformanceCenterController(PerformanceCenterService performanceCenterService,
                                       CurrentUserService currentUserService) {
        this.performanceCenterService = performanceCenterService;
        this.currentUserService = currentUserService;
    }

    @GetMapping("/cycles")
    @SaCheckPermission(value = {"performance:list", "performance:cycle:manage"}, mode = SaMode.OR)
    public R<List<PerformanceCycle>> cycles() {
        return R.ok(performanceCenterService.cycles());
    }

    @PostMapping("/cycles")
    @SaCheckPermission("performance:cycle:manage")
    public R<Long> createCycle(@Valid @RequestBody ArchiveS2Dtos.CycleSaveRequest req) {
        return R.ok(performanceCenterService.saveCycle(null, req));
    }

    @PutMapping("/cycles/{id}")
    @SaCheckPermission("performance:cycle:manage")
    public R<Long> updateCycle(@PathVariable Long id,
                               @Valid @RequestBody ArchiveS2Dtos.CycleSaveRequest req) {
        return R.ok(performanceCenterService.saveCycle(id, req));
    }

    @PostMapping("/cycles/{id}/close")
    @SaCheckPermission("performance:cycle:manage")
    public R<Void> closeCycle(@PathVariable Long id) {
        performanceCenterService.closeCycle(id);
        return R.ok();
    }

    @GetMapping("/goals")
    @SaCheckPermission("performance:list")
    public R<PageResult<ArchiveS2Dtos.GoalVO>> goals(ArchiveS2Dtos.GoalQuery query) {
        return R.ok(performanceCenterService.goals(query, currentUserService.current()));
    }

    @PostMapping("/goals")
    @SaCheckPermission("performance:manage")
    public R<Long> createGoal(@Valid @RequestBody ArchiveS2Dtos.GoalSaveRequest req) {
        return R.ok(performanceCenterService.saveGoal(null, req, currentUserService.current()));
    }

    @PutMapping("/goals/{id}")
    @SaCheckPermission("performance:manage")
    public R<Long> updateGoal(@PathVariable Long id,
                              @Valid @RequestBody ArchiveS2Dtos.GoalSaveRequest req) {
        return R.ok(performanceCenterService.saveGoal(id, req, currentUserService.current()));
    }

    @DeleteMapping("/goals/{id}")
    @SaCheckPermission("performance:manage")
    public R<Void> deleteGoal(@PathVariable Long id) {
        performanceCenterService.deleteGoal(id, currentUserService.current());
        return R.ok();
    }

    @GetMapping("/calibrations")
    @SaCheckPermission("performance:list")
    public R<List<ArchiveS2Dtos.CalibrationVO>> calibrations(
            @RequestParam(required = false) Long cycleId,
            @RequestParam(required = false) Long deptId) {
        return R.ok(performanceCenterService.calibrations(cycleId, deptId, currentUserService.current()));
    }

    @PostMapping("/calibrations")
    @SaCheckPermission("performance:manage")
    public R<Long> calibrate(@Valid @RequestBody ArchiveS2Dtos.CalibrationSaveRequest req) {
        return R.ok(performanceCenterService.createCalibration(req, currentUserService.current()));
    }
}

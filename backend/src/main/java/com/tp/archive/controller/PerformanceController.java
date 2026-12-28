package com.tp.archive.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import com.tp.archive.dto.PerformanceDtos.DimensionVO;
import com.tp.archive.dto.PerformanceDtos.RecordVO;
import com.tp.archive.dto.PerformanceDtos.SaveRequest;
import com.tp.archive.service.PerformanceService;
import com.tp.common.R;
import com.tp.system.CurrentUserService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/archive")
public class PerformanceController {

    private final PerformanceService performanceService;
    private final CurrentUserService currentUserService;

    public PerformanceController(PerformanceService performanceService,
                                 CurrentUserService currentUserService) {
        this.performanceService = performanceService;
        this.currentUserService = currentUserService;
    }

    @GetMapping("/performance/dimensions")
    @SaCheckPermission("performance:list")
    public R<List<DimensionVO>> dimensions() {
        return R.ok(performanceService.dimensions());
    }

    @GetMapping("/employees/{employeeId}/performance")
    @SaCheckPermission(value = {"performance:list", "employee:self"}, mode = SaMode.OR)
    public R<List<RecordVO>> list(@PathVariable Long employeeId) {
        return R.ok(performanceService.listByEmployee(employeeId, currentUserService.current()));
    }

    @PostMapping("/employees/{employeeId}/performance")
    @SaCheckPermission("performance:manage")
    public R<Long> save(@PathVariable Long employeeId, @Valid @RequestBody SaveRequest req) {
        return R.ok(performanceService.save(employeeId, req, currentUserService.current()));
    }

    @DeleteMapping("/performance-records/{recordId}")
    @SaCheckPermission("performance:manage")
    public R<Void> delete(@PathVariable Long recordId) {
        performanceService.delete(recordId, currentUserService.current());
        return R.ok();
    }
}

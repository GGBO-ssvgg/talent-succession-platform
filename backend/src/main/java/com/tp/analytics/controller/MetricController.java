package com.tp.analytics.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import com.tp.analytics.dto.MetricDtos.CalcRequest;
import com.tp.analytics.dto.MetricDtos.LineageBatchRequest;
import com.tp.analytics.dto.MetricDtos.LineageVO;
import com.tp.analytics.dto.MetricDtos.MetricSaveRequest;
import com.tp.analytics.dto.MetricDtos.MetricSummary;
import com.tp.analytics.dto.MetricDtos.MetricVO;
import com.tp.analytics.dto.MetricDtos.SnapshotVO;
import com.tp.analytics.service.MetricService;
import com.tp.common.R;
import com.tp.system.CurrentUserService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 指标管理：定义、快照、血缘。所有口径与 AnalyticsService 共用。
 */
@RestController
@RequestMapping("/api/v1/analytics")
public class MetricController {

    private final MetricService metricService;
    private final CurrentUserService currentUserService;

    public MetricController(MetricService metricService, CurrentUserService currentUserService) {
        this.metricService = metricService;
        this.currentUserService = currentUserService;
    }

    @GetMapping("/metrics")
    @SaCheckPermission(value = {"metric:list", "metric:manage"}, mode = SaMode.OR)
    public R<List<MetricVO>> list(@RequestParam(required = false) String keyword,
                                  @RequestParam(required = false) String group) {
        return R.ok(metricService.list(keyword, group));
    }

    @GetMapping("/metrics/summary")
    @SaCheckPermission(value = {"metric:list", "metric:manage"}, mode = SaMode.OR)
    public R<MetricSummary> summary() {
        return R.ok(metricService.summary());
    }

    @PostMapping("/metrics")
    @SaCheckPermission("metric:manage")
    public R<Long> create(@Valid @RequestBody MetricSaveRequest req) {
        return R.ok(metricService.save(null, req));
    }

    @PutMapping("/metrics/{id}")
    @SaCheckPermission("metric:manage")
    public R<Long> update(@PathVariable Long id, @Valid @RequestBody MetricSaveRequest req) {
        return R.ok(metricService.save(id, req));
    }

    @GetMapping("/metrics/{id}/snapshots")
    @SaCheckPermission(value = {"metric:list", "metric:manage"}, mode = SaMode.OR)
    public R<List<SnapshotVO>> snapshots(@PathVariable Long id) {
        return R.ok(metricService.snapshots(id));
    }

    @PostMapping("/metrics/{id}/snapshots")
    @SaCheckPermission("metric:manage")
    public R<SnapshotVO> calculate(@PathVariable Long id, @Valid @RequestBody CalcRequest req) {
        return R.ok(metricService.calculate(id, req, currentUserService.current()));
    }

    @GetMapping("/metrics/{id}/lineage")
    @SaCheckPermission(value = {"metric:list", "metric:manage"}, mode = SaMode.OR)
    public R<List<LineageVO>> lineage(@PathVariable Long id) {
        return R.ok(metricService.lineage(id));
    }

    @PutMapping("/metrics/{id}/lineage")
    @SaCheckPermission("metric:manage")
    public R<Void> saveLineage(@PathVariable Long id, @RequestBody LineageBatchRequest req) {
        metricService.saveLineage(id, req);
        return R.ok();
    }
}

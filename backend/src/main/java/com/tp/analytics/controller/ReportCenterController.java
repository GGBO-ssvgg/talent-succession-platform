package com.tp.analytics.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.tp.analytics.dto.AnalyticsDtos.ReportTemplateVO;
import com.tp.analytics.dto.AnalyticsS2Dtos.ReportScheduleRequest;
import com.tp.analytics.dto.AnalyticsS2Dtos.ReportScheduleVO;
import com.tp.analytics.entity.ReportInstance;
import com.tp.analytics.service.AnalyticsService;
import com.tp.analytics.service.ReportCenterService;
import com.tp.common.R;
import com.tp.system.CurrentUserService;
import jakarta.validation.Valid;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.File;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/analytics/report-schedules")
public class ReportCenterController {

    private final ReportCenterService reportCenterService;
    private final AnalyticsService analyticsService;
    private final CurrentUserService currentUserService;

    public ReportCenterController(ReportCenterService reportCenterService,
                                  AnalyticsService analyticsService,
                                  CurrentUserService currentUserService) {
        this.reportCenterService = reportCenterService;
        this.analyticsService = analyticsService;
        this.currentUserService = currentUserService;
    }

    @GetMapping
    @SaCheckPermission("report:schedule")
    public R<List<ReportScheduleVO>> schedules() {
        return R.ok(reportCenterService.schedules(currentUserService.current()));
    }

    @GetMapping("/templates")
    @SaCheckPermission("report:schedule")
    public R<List<ReportTemplateVO>> templates() {
        return R.ok(reportCenterService.templates());
    }

    @GetMapping("/instances")
    @SaCheckPermission("report:schedule")
    public R<List<com.tp.analytics.dto.AnalyticsDtos.ReportInstanceVO>> instances() {
        return R.ok(analyticsService.instances(currentUserService.current()));
    }

    @PostMapping
    @SaCheckPermission("report:schedule")
    public R<Long> create(@Valid @RequestBody ReportScheduleRequest req) {
        return R.ok(reportCenterService.save(null, req, currentUserService.current()));
    }

    @PutMapping("/{id}")
    @SaCheckPermission("report:schedule")
    public R<Long> update(@PathVariable Long id, @Valid @RequestBody ReportScheduleRequest req) {
        return R.ok(reportCenterService.save(id, req, currentUserService.current()));
    }

    @DeleteMapping("/{id}")
    @SaCheckPermission("report:schedule")
    public R<Void> delete(@PathVariable Long id) {
        reportCenterService.delete(id, currentUserService.current());
        return R.ok();
    }

    @PostMapping("/{id}/run")
    @SaCheckPermission("report:schedule")
    public R<Long> run(@PathVariable Long id) {
        return R.ok(reportCenterService.run(id, currentUserService.current()));
    }

    @PostMapping("/generate")
    @SaCheckPermission("report:schedule")
    public R<Long> generate(@RequestBody Map<String, Long> body) {
        return R.ok(analyticsService.generateReport(body.get("templateId"), currentUserService.current()));
    }

    @GetMapping("/instances/{id}/download")
    @SaCheckPermission("report:schedule")
    public ResponseEntity<Resource> download(@PathVariable Long id) {
        ReportInstance instance = analyticsService.instance(id);
        File file = new File(instance.getFilePath());
        if (!file.exists()) {
            return ResponseEntity.notFound().build();
        }
        String name = URLEncoder.encode(instance.getTemplateName() + ".xlsx", StandardCharsets.UTF_8)
                .replace("+", "%20");
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment;filename*=utf-8''" + name)
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(new FileSystemResource(file));
    }
}

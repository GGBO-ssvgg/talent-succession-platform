package com.tp.analytics.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.tp.analytics.dto.AnalyticsDtos.ForecastPoint;
import com.tp.analytics.dto.AnalyticsDtos.ForecastRequest;
import com.tp.analytics.dto.AnalyticsDtos.ModelLogSaveRequest;
import com.tp.analytics.dto.AnalyticsDtos.ModelLogVO;
import com.tp.analytics.dto.AnalyticsDtos.OverviewVO;
import com.tp.analytics.dto.AnalyticsDtos.ReportGenerateRequest;
import com.tp.analytics.dto.AnalyticsDtos.ReportInstanceVO;
import com.tp.analytics.dto.AnalyticsDtos.ReportTemplateSaveRequest;
import com.tp.analytics.dto.AnalyticsDtos.ReportTemplateVO;
import com.tp.analytics.entity.ReportInstance;
import com.tp.analytics.service.AnalyticsService;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.File;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/api/v1/analytics")
public class AnalyticsController {

    private final AnalyticsService analyticsService;
    private final CurrentUserService currentUserService;

    public AnalyticsController(AnalyticsService analyticsService, CurrentUserService currentUserService) {
        this.analyticsService = analyticsService;
        this.currentUserService = currentUserService;
    }

    @GetMapping("/overview")
    @SaCheckPermission("dashboard:view")
    public R<OverviewVO> overview() {
        return R.ok(analyticsService.overview(currentUserService.current()));
    }

    /**
     * 趋势预测。deptId 同时接受 JSON body 与查询参数两种传法，
     * 避免前端用 axios.post(url, {deptId}) 时参数静默丢失、退化成全公司口径。
     */
    @PostMapping("/forecast")
    @SaCheckPermission("forecast:view")
    public R<List<ForecastPoint>> forecast(
            @RequestBody(required = false) ForecastRequest body,
            @RequestParam(required = false) Long deptId) {
        Long scope = body != null && body.deptId() != null ? body.deptId() : deptId;
        return R.ok(analyticsService.forecast(scope));
    }

    @GetMapping("/model-logs")
    @SaCheckPermission("modellog:view")
    public R<List<ModelLogVO>> modelLogs() {
        return R.ok(analyticsService.modelLogs());
    }

    @PostMapping("/model-logs")
    @SaCheckPermission("system:manage")
    public R<Long> saveModelLog(@Valid @RequestBody ModelLogSaveRequest req) {
        return R.ok(analyticsService.saveModelLog(req));
    }

    @GetMapping("/report-templates")
    @SaCheckPermission("report:manage")
    public R<List<ReportTemplateVO>> templates() {
        return R.ok(analyticsService.templates());
    }

    @PostMapping("/report-templates")
    @SaCheckPermission("report:manage")
    public R<Long> createTemplate(@Valid @RequestBody ReportTemplateSaveRequest req) {
        return R.ok(analyticsService.saveTemplate(null, req));
    }

    @PutMapping("/report-templates/{id}")
    @SaCheckPermission("report:manage")
    public R<Long> updateTemplate(@PathVariable Long id, @Valid @RequestBody ReportTemplateSaveRequest req) {
        return R.ok(analyticsService.saveTemplate(id, req));
    }

    @DeleteMapping("/report-templates/{id}")
    @SaCheckPermission("report:manage")
    public R<Void> deleteTemplate(@PathVariable Long id) {
        analyticsService.deleteTemplate(id);
        return R.ok();
    }

    @PostMapping("/reports/generate")
    @SaCheckPermission("report:manage")
    public R<Long> generate(@Valid @RequestBody ReportGenerateRequest req) {
        return R.ok(analyticsService.generateReport(req.templateId(), currentUserService.current()));
    }

    @GetMapping("/reports")
    @SaCheckPermission("report:manage")
    public R<List<ReportInstanceVO>> reports() {
        return R.ok(analyticsService.instances(currentUserService.current()));
    }

    @GetMapping("/reports/{id}/download")
    @SaCheckPermission("report:manage")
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

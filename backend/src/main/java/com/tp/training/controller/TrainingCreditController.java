package com.tp.training.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.tp.common.PageResult;
import com.tp.common.R;
import com.tp.system.CurrentUserService;
import com.tp.training.dto.TrainingS2Dtos;
import com.tp.training.entity.Certification;
import com.tp.training.service.TrainingCreditService;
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

@RestController
@RequestMapping("/api/v1/training")
public class TrainingCreditController {

    private final TrainingCreditService creditService;
    private final CurrentUserService currentUserService;

    public TrainingCreditController(TrainingCreditService creditService,
                                    CurrentUserService currentUserService) {
        this.creditService = creditService;
        this.currentUserService = currentUserService;
    }

    @GetMapping("/certifications")
    @SaCheckPermission(value = {"cert:list", "cert:manage"}, mode = cn.dev33.satoken.annotation.SaMode.OR)
    public R<List<TrainingS2Dtos.CertificationVO>> certifications() {
        return R.ok(creditService.certifications());
    }

    @PostMapping("/certifications")
    @SaCheckPermission("cert:manage")
    public R<Long> createCertification(@RequestBody Certification req) {
        return R.ok(creditService.saveCertification(null, req));
    }

    @PutMapping("/certifications/{id}")
    @SaCheckPermission("cert:manage")
    public R<Long> updateCertification(@PathVariable Long id, @RequestBody Certification req) {
        return R.ok(creditService.saveCertification(id, req));
    }

    @GetMapping("/employee-certifications")
    @SaCheckPermission(value = {"cert:list", "cert:manage"}, mode = cn.dev33.satoken.annotation.SaMode.OR)
    public R<PageResult<TrainingS2Dtos.EmployeeCertVO>> employeeCertifications(
            TrainingS2Dtos.EmployeeCertQuery query) {
        return R.ok(creditService.employeeCertifications(query, currentUserService.current()));
    }

    @PostMapping("/employee-certifications")
    @SaCheckPermission("cert:manage")
    public R<Long> grant(@Valid @RequestBody TrainingS2Dtos.GrantCertRequest req) {
        return R.ok(creditService.grantCertification(req, currentUserService.current()));
    }

    @GetMapping("/credits")
    @SaCheckPermission(value = {"cert:list", "cert:manage"}, mode = cn.dev33.satoken.annotation.SaMode.OR)
    public R<PageResult<TrainingS2Dtos.CreditRecordVO>> credits(TrainingS2Dtos.CreditQuery query) {
        return R.ok(creditService.credits(query, currentUserService.current()));
    }

    @GetMapping("/credits/summary")
    @SaCheckPermission(value = {"cert:list", "cert:manage"}, mode = cn.dev33.satoken.annotation.SaMode.OR)
    public R<List<TrainingS2Dtos.CreditSummaryVO>> creditSummary(
            @RequestParam(required = false) Integer year) {
        return R.ok(creditService.creditSummaries(year, currentUserService.current()));
    }
}

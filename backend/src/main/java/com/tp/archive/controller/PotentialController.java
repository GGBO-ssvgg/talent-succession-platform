package com.tp.archive.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import com.tp.archive.dto.PotentialDtos.AssessRequest;
import com.tp.archive.dto.PotentialDtos.AssessmentVO;
import com.tp.archive.dto.PotentialDtos.IndicatorVO;
import com.tp.archive.service.PotentialService;
import com.tp.common.R;
import com.tp.system.CurrentUserService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/archive")
public class PotentialController {

    private final PotentialService potentialService;
    private final CurrentUserService currentUserService;

    public PotentialController(PotentialService potentialService, CurrentUserService currentUserService) {
        this.potentialService = potentialService;
        this.currentUserService = currentUserService;
    }

    @GetMapping("/potential/indicators")
    @SaCheckPermission("potential:list")
    public R<List<IndicatorVO>> indicators() {
        return R.ok(potentialService.indicators());
    }

    @GetMapping("/employees/{employeeId}/potential")
    @SaCheckPermission(value = {"potential:list", "employee:self"}, mode = SaMode.OR)
    public R<AssessmentVO> get(@PathVariable Long employeeId,
                               @RequestParam(required = false) Integer year) {
        return R.ok(potentialService.get(employeeId, year, currentUserService.current()));
    }

    @PostMapping("/employees/{employeeId}/potential")
    @SaCheckPermission("potential:manage")
    public R<AssessmentVO> assess(@PathVariable Long employeeId,
                                  @Valid @RequestBody AssessRequest req) {
        return R.ok(potentialService.assess(employeeId, req, currentUserService.current()));
    }
}

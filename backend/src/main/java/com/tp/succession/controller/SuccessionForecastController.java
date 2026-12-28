package com.tp.succession.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import com.tp.common.R;
import com.tp.succession.dto.SuccessionS2Dtos;
import com.tp.succession.service.SuccessionForecastService;
import com.tp.system.CurrentUserService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/succession/forecast")
public class SuccessionForecastController {

    private final SuccessionForecastService forecastService;
    private final CurrentUserService currentUserService;

    public SuccessionForecastController(SuccessionForecastService forecastService,
                                        CurrentUserService currentUserService) {
        this.forecastService = forecastService;
        this.currentUserService = currentUserService;
    }

    @GetMapping("/supply")
    @SaCheckPermission(value = {"succession:list", "succession:view"}, mode = SaMode.OR)
    public R<List<SuccessionS2Dtos.SupplyRow>> supply() {
        return R.ok(forecastService.supply(currentUserService.current()));
    }

    @PostMapping("/vacancy")
    @SaCheckPermission("succession:manage")
    public R<List<SuccessionS2Dtos.VacancyVO>> simulate(
            @RequestBody(required = false) SuccessionS2Dtos.VacancyRequest req) {
        return R.ok(forecastService.simulate(req, currentUserService.current()));
    }

    @GetMapping("/vacancies")
    @SaCheckPermission(value = {"succession:list", "succession:view"}, mode = SaMode.OR)
    public R<List<SuccessionS2Dtos.VacancyVO>> vacancies() {
        return R.ok(forecastService.vacancies(currentUserService.current()));
    }
}

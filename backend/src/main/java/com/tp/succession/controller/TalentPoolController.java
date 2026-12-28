package com.tp.succession.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.tp.common.R;
import com.tp.succession.dto.PoolChurnDtos.PoolCalcResult;
import com.tp.succession.dto.PoolChurnDtos.PoolCalcVO;
import com.tp.succession.dto.PoolChurnDtos.PoolConfigSaveRequest;
import com.tp.succession.dto.PoolChurnDtos.PoolConfigVO;
import com.tp.succession.dto.PoolChurnDtos.PoolMemberVO;
import com.tp.succession.service.TalentPoolService;
import com.tp.system.CurrentUserService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/succession/talent-pool")
public class TalentPoolController {

    private final TalentPoolService talentPoolService;
    private final CurrentUserService currentUserService;

    public TalentPoolController(TalentPoolService talentPoolService,
                                CurrentUserService currentUserService) {
        this.talentPoolService = talentPoolService;
        this.currentUserService = currentUserService;
    }

    @GetMapping("/configs")
    @SaCheckPermission("talentpool:manage")
    public R<List<PoolConfigVO>> configs() {
        return R.ok(talentPoolService.configs(currentUserService.current()));
    }

    @PostMapping("/configs")
    @SaCheckPermission("talentpool:manage")
    public R<Long> saveConfig(@Valid @RequestBody PoolConfigSaveRequest req) {
        return R.ok(talentPoolService.saveConfig(req, currentUserService.current()));
    }

    @PostMapping("/calc")
    @SaCheckPermission("talentpool:manage")
    public R<PoolCalcResult> calc() {
        return R.ok(talentPoolService.calc(currentUserService.current()));
    }

    @GetMapping("/results")
    @SaCheckPermission("talentpool:manage")
    public R<List<PoolCalcVO>> results() {
        return R.ok(talentPoolService.results(currentUserService.current()));
    }

    @GetMapping("/members")
    @SaCheckPermission("talentpool:manage")
    public R<List<PoolMemberVO>> members() {
        return R.ok(talentPoolService.members(currentUserService.current()));
    }

    @GetMapping("/export")
    @SaCheckPermission("talentpool:manage")
    public void export(HttpServletResponse response) {
        talentPoolService.exportResults(currentUserService.current(), response);
    }
}

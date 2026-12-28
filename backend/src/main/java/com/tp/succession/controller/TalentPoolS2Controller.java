package com.tp.succession.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import com.tp.common.PageResult;
import com.tp.common.R;
import com.tp.succession.dto.SuccessionS2Dtos;
import com.tp.succession.service.TalentPoolS2Service;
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
@RequestMapping("/api/v1/succession/pools")
public class TalentPoolS2Controller {

    private final TalentPoolS2Service poolService;
    private final CurrentUserService currentUserService;

    public TalentPoolS2Controller(TalentPoolS2Service poolService,
                                  CurrentUserService currentUserService) {
        this.poolService = poolService;
        this.currentUserService = currentUserService;
    }

    @GetMapping
    @SaCheckPermission(value = {"pool:list", "talentpool:manage", "succession:list"}, mode = SaMode.OR)
    public R<List<SuccessionS2Dtos.PoolVO>> pools() {
        return R.ok(poolService.pools(currentUserService.current()));
    }

    @PostMapping
    @SaCheckPermission(value = {"pool:manage", "talentpool:manage"}, mode = SaMode.OR)
    public R<Long> create(@Valid @RequestBody SuccessionS2Dtos.PoolSaveRequest req) {
        return R.ok(poolService.savePool(null, req));
    }

    @PostMapping("/{id}")
    @SaCheckPermission(value = {"pool:manage", "talentpool:manage"}, mode = SaMode.OR)
    public R<Long> update(@PathVariable Long id,
                          @Valid @RequestBody SuccessionS2Dtos.PoolSaveRequest req) {
        return R.ok(poolService.savePool(id, req));
    }

    @GetMapping("/{id}")
    @SaCheckPermission(value = {"pool:list", "talentpool:manage", "succession:list"}, mode = SaMode.OR)
    public R<SuccessionS2Dtos.PoolDetailVO> detail(@PathVariable Long id) {
        return R.ok(poolService.detail(id, currentUserService.current()));
    }

    @GetMapping("/{id}/members")
    @SaCheckPermission(value = {"pool:list", "talentpool:manage", "succession:list"}, mode = SaMode.OR)
    public R<PageResult<SuccessionS2Dtos.PoolMemberVO>> members(
            @PathVariable Long id, SuccessionS2Dtos.PoolMemberQuery query) {
        return R.ok(poolService.members(id, query, currentUserService.current()));
    }

    @PostMapping("/{id}/members")
    @SaCheckPermission(value = {"pool:manage", "talentpool:manage"}, mode = SaMode.OR)
    public R<Long> addMember(@PathVariable Long id,
                             @Valid @RequestBody SuccessionS2Dtos.MemberAddRequest req) {
        return R.ok(poolService.addMember(id, req, currentUserService.current()));
    }

    @DeleteMapping("/{id}/members/{memberId}")
    @SaCheckPermission(value = {"pool:manage", "talentpool:manage"}, mode = SaMode.OR)
    public R<Void> removeMember(@PathVariable Long id, @PathVariable Long memberId) {
        poolService.removeMember(id, memberId, currentUserService.current());
        return R.ok();
    }

    @PostMapping("/{id}/calc")
    @SaCheckPermission(value = {"pool:manage", "talentpool:manage"}, mode = SaMode.OR)
    public R<SuccessionS2Dtos.PoolCalcResult> calc(@PathVariable Long id) {
        return R.ok(poolService.calc(id, currentUserService.current()));
    }
}

package com.tp.archive.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import com.tp.archive.dto.ArchiveS2Dtos;
import com.tp.archive.service.TalentReviewService;
import com.tp.common.PageResult;
import com.tp.common.R;
import com.tp.system.CurrentUserService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/archive/talent-reviews")
public class TalentReviewController {

    private final TalentReviewService talentReviewService;
    private final CurrentUserService currentUserService;

    public TalentReviewController(TalentReviewService talentReviewService,
                                  CurrentUserService currentUserService) {
        this.talentReviewService = talentReviewService;
        this.currentUserService = currentUserService;
    }

    @GetMapping
    @SaCheckPermission("talentreview:list")
    public R<PageResult<ArchiveS2Dtos.ReviewVO>> page(ArchiveS2Dtos.ReviewQuery query) {
        return R.ok(talentReviewService.page(query));
    }

    @PostMapping
    @SaCheckPermission("talentreview:manage")
    public R<Long> create(@Valid @RequestBody ArchiveS2Dtos.ReviewSaveRequest req) {
        return R.ok(talentReviewService.create(req));
    }

    @GetMapping("/{id}")
    @SaCheckPermission(value = {"talentreview:list", "talentreview:manage"}, mode = SaMode.OR)
    public R<ArchiveS2Dtos.ReviewDetailVO> detail(@PathVariable Long id) {
        return R.ok(talentReviewService.detail(id, currentUserService.current()));
    }

    @GetMapping("/{id}/items")
    @SaCheckPermission("talentreview:list")
    public R<PageResult<ArchiveS2Dtos.ReviewItemVO>> items(
            @PathVariable Long id, ArchiveS2Dtos.ReviewItemQuery query) {
        return R.ok(talentReviewService.items(id, query, currentUserService.current()));
    }

    @PostMapping("/{id}/calc")
    @SaCheckPermission("talentreview:manage")
    public R<Integer> calculate(@PathVariable Long id) {
        return R.ok(talentReviewService.calculate(id, currentUserService.current()));
    }

    @PutMapping("/{id}/items/{itemId}")
    @SaCheckPermission("talentreview:manage")
    public R<Void> updateItem(@PathVariable Long id,
                              @PathVariable Long itemId,
                              @RequestBody ArchiveS2Dtos.ReviewItemUpdateRequest req) {
        talentReviewService.updateItem(id, itemId, req, currentUserService.current());
        return R.ok();
    }

    @PostMapping("/{id}/close")
    @SaCheckPermission("talentreview:manage")
    public R<Void> close(@PathVariable Long id) {
        talentReviewService.close(id);
        return R.ok();
    }
}

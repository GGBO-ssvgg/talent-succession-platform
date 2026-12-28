package com.tp.promotion.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import com.tp.common.PageResult;
import com.tp.common.R;
import com.tp.promotion.dto.PromotionReviewDtos;
import com.tp.promotion.service.PromotionReviewService;
import com.tp.system.CurrentUserService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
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
@RequestMapping("/api/v1/promotion")
public class PromotionReviewController {

    private final PromotionReviewService reviewService;
    private final CurrentUserService currentUserService;

    public PromotionReviewController(PromotionReviewService reviewService,
                                     CurrentUserService currentUserService) {
        this.reviewService = reviewService;
        this.currentUserService = currentUserService;
    }

    @GetMapping("/reviews")
    @SaCheckPermission(value = {"promotion:review:list", "promotion:review:manage"}, mode = SaMode.OR)
    public R<PageResult<PromotionReviewDtos.ReviewVO>> page(@RequestParam(defaultValue = "1") long pageNo,
                                                            @RequestParam(defaultValue = "10") long pageSize,
                                                            @RequestParam(required = false) String keyword,
                                                            @RequestParam(required = false) Integer status,
                                                            @RequestParam(required = false) Long deptId,
                                                            @RequestParam(required = false) Integer year) {
        return R.ok(reviewService.page(pageNo, pageSize, keyword, status, deptId, year,
                currentUserService.current()));
    }

    @PostMapping("/reviews")
    @SaCheckPermission("promotion:review:manage")
    public R<Long> create(@Valid @RequestBody PromotionReviewDtos.ReviewSaveRequest req) {
        return R.ok(reviewService.save(null, req, currentUserService.current()));
    }

    @GetMapping("/reviews/{id}")
    @SaCheckPermission(value = {"promotion:review:list", "promotion:review:manage"}, mode = SaMode.OR)
    public R<PromotionReviewDtos.ReviewAccordion> detail(@PathVariable Long id) {
        return R.ok(reviewService.detail(id));
    }

    @PutMapping("/reviews/{id}")
    @SaCheckPermission("promotion:review:manage")
    public R<Long> update(@PathVariable Long id,
                        @Valid @RequestBody PromotionReviewDtos.ReviewSaveRequest req) {
        return R.ok(reviewService.save(id, req, currentUserService.current()));
    }

    @GetMapping("/reviews/{id}/members")
    @SaCheckPermission(value = {"promotion:review:list", "promotion:review:manage"}, mode = SaMode.OR)
    public R<List<PromotionReviewDtos.MemberVO>> members(@PathVariable Long id) {
        return R.ok(reviewService.members(id));
    }

    @PostMapping("/reviews/{id}/members")
    @SaCheckPermission("promotion:review:manage")
    public R<Long> addMember(@PathVariable Long id,
                             @Valid @RequestBody PromotionReviewDtos.MemberSaveRequest req) {
        return R.ok(reviewService.addMember(id, req));
    }

    @DeleteMapping("/reviews/{id}/members/{memberId}")
    @SaCheckPermission("promotion:review:manage")
    public R<Void> removeMember(@PathVariable Long id, @PathVariable Long memberId) {
        reviewService.removeMember(id, memberId);
        return R.ok();
    }

    @GetMapping("/reviews/{id}/candidates")
    @SaCheckPermission(value = {"promotion:review:list", "promotion:review:manage"}, mode = SaMode.OR)
    public R<List<PromotionReviewDtos.CandidateVO>> candidates(@PathVariable Long id) {
        return R.ok(reviewService.candidates(id));
    }

    @PostMapping("/reviews/{id}/scores")
    @SaCheckPermission("promotion:review:manage")
    public R<Void> saveScores(@PathVariable Long id,
                              @RequestBody PromotionReviewDtos.ScoreBatchRequest req) {
        reviewService.saveScores(id, req, currentUserService.current());
        return R.ok();
    }

    @GetMapping("/reviews/{id}/votes")
    @SaCheckPermission(value = {"promotion:review:list", "promotion:review:manage"}, mode = SaMode.OR)
    public R<List<PromotionReviewDtos.VoteVO>> votes(@PathVariable Long id) {
        return R.ok(reviewService.votes(id));
    }

    @PostMapping("/reviews/{id}/votes")
    @SaCheckPermission("promotion:review:manage")
    public R<Void> castVote(@PathVariable Long id,
                            @Valid @RequestBody PromotionReviewDtos.VoteRequest req) {
        reviewService.castVote(id, req);
        return R.ok();
    }

    @PostMapping("/reviews/{id}/close")
    @SaCheckPermission("promotion:review:manage")
    public R<PromotionReviewDtos.CloseResult> close(@PathVariable Long id) {
        return R.ok(reviewService.close(id, currentUserService.current()));
    }
}

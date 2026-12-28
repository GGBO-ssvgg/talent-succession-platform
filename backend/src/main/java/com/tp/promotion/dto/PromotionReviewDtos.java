package com.tp.promotion.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class PromotionReviewDtos {

    private PromotionReviewDtos() {
    }

    public record ReviewVO(
            Long id,
            String reviewNo,
            String reviewName,
            Integer year,
            Long deptId,
            String deptName,
            Long planId,
            String planName,
            Long targetPositionId,
            String targetPositionName,
            String targetLevel,
            LocalDate reviewDate,
            BigDecimal passLine,
            BigDecimal voteRatio,
            Integer status,
            Long chairmanId,
            String chairmanName,
            long memberCount,
            long candidateCount,
            String remark,
            LocalDateTime createTime
    ) {
    }

    public record ReviewSaveRequest(
            @NotBlank(message = "评审会名称不能为空") String reviewName,
            @NotNull(message = "年度不能为空") Integer year,
            @NotNull(message = "部门不能为空") Long deptId,
            Long planId,
            Long targetPositionId,
            String targetLevel,
            LocalDate reviewDate,
            BigDecimal passLine,
            BigDecimal voteRatio,
            Long chairmanId,
            String remark,
            Integer status
    ) {
    }

    public record MemberVO(
            Long id,
            Long reviewId,
            Long employeeId,
            String employeeName,
            String employeeNo,
            Long deptId,
            String deptName,
            String roleType,
            BigDecimal scoreWeight
    ) {
    }

    public record MemberSaveRequest(
            @NotNull(message = "评委不能为空") Long employeeId,
            String roleType,
            BigDecimal scoreWeight
    ) {
    }

    public record CandidateVO(
            Long id,
            Long employeeId,
            String employeeName,
            String employeeNo,
            String deptName,
            String positionName,
            BigDecimal comprehensiveScore,
            Integer qualified,
            String failReasons,
            Integer status,
            BigDecimal finalScore,
            String result,
            long votePass,
            long voteReject,
            long voteAbstain,
            long scoredCount
    ) {
    }

    public record ScoreItem(
            @NotNull(message = "评委不能为空") Long memberId,
            @NotNull(message = "评分不能为空") BigDecimal score,
            String comment
    ) {
    }

    public record ScoreBatchRequest(
            @NotNull(message = "候选人不能为空") Long candidateId,
            List<ScoreItem> items
    ) {
    }

    public record VoteRequest(
            @NotNull(message = "候选人不能为空") Long candidateId,
            @NotNull(message = "评委不能为空") Long memberId,
            @NotBlank(message = "投票结果不能为空") String vote,
            String remark
    ) {
    }

    public record VoteVO(
            Long id,
            Long candidateId,
            Long candidateEmployeeId,
            String candidateName,
            Long memberId,
            String memberName,
            String vote,
            LocalDateTime voteTime,
            String remark
    ) {
    }

    public record CloseResult(long candidateTotal, long passed, long failed, String message) {
    }

    public record ReviewAccordion(
            ReviewVO review,
            List<MemberVO> members,
            List<CandidateVO> candidates,
            List<VoteVO> votes
    ) {
    }
}

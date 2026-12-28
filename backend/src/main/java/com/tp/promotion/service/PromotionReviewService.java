package com.tp.promotion.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.tp.archive.entity.Department;
import com.tp.archive.entity.Employee;
import com.tp.archive.entity.EmployeeSkill;
import com.tp.archive.entity.Position;
import com.tp.archive.entity.Skill;
import com.tp.archive.mapper.DepartmentMapper;
import com.tp.archive.mapper.EmployeeMapper;
import com.tp.archive.mapper.EmployeeSkillMapper;
import com.tp.archive.mapper.PositionMapper;
import com.tp.archive.mapper.SkillMapper;
import com.tp.common.BizException;
import com.tp.common.PageResult;
import com.tp.common.ScopeHelper;
import com.tp.promotion.dto.PromotionReviewDtos;
import com.tp.promotion.entity.PromotionCandidate;
import com.tp.promotion.entity.PromotionPlan;
import com.tp.promotion.entity.PromotionReview;
import com.tp.promotion.entity.PromotionReviewMember;
import com.tp.promotion.entity.PromotionReviewScore;
import com.tp.promotion.entity.PromotionReviewVote;
import com.tp.promotion.mapper.PromotionCandidateMapper;
import com.tp.promotion.mapper.PromotionPlanMapper;
import com.tp.promotion.mapper.PromotionReviewMapper;
import com.tp.promotion.mapper.PromotionReviewMemberMapper;
import com.tp.promotion.mapper.PromotionReviewScoreMapper;
import com.tp.promotion.mapper.PromotionReviewVoteMapper;
import com.tp.succession.entity.PositionCompetency;
import com.tp.succession.mapper.PositionCompetencyMapper;
import com.tp.system.CurrentUser;
import com.tp.training.entity.LearningPathInstance;
import com.tp.training.mapper.LearningPathInstanceMapper;
import com.tp.training.mapper.LearningPathTemplateMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

/** 晋升评审会：评委 → 评分（去极值加权）→ 票决 → 结论回写候选人。 */
@Service
public class PromotionReviewService {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final BigDecimal DEFAULT_PASS_LINE = BigDecimal.valueOf(75);
    private static final BigDecimal DEFAULT_VOTE_RATIO = new BigDecimal("66.67");

    private final PromotionReviewMapper reviewMapper;
    private final PromotionReviewMemberMapper memberMapper;
    private final PromotionReviewScoreMapper scoreMapper;
    private final PromotionReviewVoteMapper voteMapper;
    private final PromotionPlanMapper planMapper;
    private final PromotionCandidateMapper candidateMapper;
    private final DepartmentMapper departmentMapper;
    private final EmployeeMapper employeeMapper;
    private final PositionMapper positionMapper;
    private final EmployeeSkillMapper employeeSkillMapper;
    private final SkillMapper skillMapper;
    private final PositionCompetencyMapper competencyMapper;
    private final LearningPathTemplateMapper pathTemplateMapper;
    private final LearningPathInstanceMapper pathInstanceMapper;

    public PromotionReviewService(PromotionReviewMapper reviewMapper,
                                  PromotionReviewMemberMapper memberMapper,
                                  PromotionReviewScoreMapper scoreMapper,
                                  PromotionReviewVoteMapper voteMapper,
                                  PromotionPlanMapper planMapper,
                                  PromotionCandidateMapper candidateMapper,
                                  DepartmentMapper departmentMapper,
                                  EmployeeMapper employeeMapper,
                                  PositionMapper positionMapper,
                                  EmployeeSkillMapper employeeSkillMapper,
                                  SkillMapper skillMapper,
                                  PositionCompetencyMapper competencyMapper,
                                  LearningPathTemplateMapper pathTemplateMapper,
                                  LearningPathInstanceMapper pathInstanceMapper) {
        this.reviewMapper = reviewMapper;
        this.memberMapper = memberMapper;
        this.scoreMapper = scoreMapper;
        this.voteMapper = voteMapper;
        this.planMapper = planMapper;
        this.candidateMapper = candidateMapper;
        this.departmentMapper = departmentMapper;
        this.employeeMapper = employeeMapper;
        this.positionMapper = positionMapper;
        this.employeeSkillMapper = employeeSkillMapper;
        this.skillMapper = skillMapper;
        this.competencyMapper = competencyMapper;
        this.pathTemplateMapper = pathTemplateMapper;
        this.pathInstanceMapper = pathInstanceMapper;
    }

    public PageResult<PromotionReviewDtos.ReviewVO> page(long pageNo, long pageSize, String keyword,
                                                         Integer status, Long deptId, Integer year,
                                                         CurrentUser user) {
        var wrapper = Wrappers.<PromotionReview>lambdaQuery()
                .like(StringUtils.hasText(keyword), PromotionReview::getReviewName, keyword)
                .eq(status != null, PromotionReview::getStatus, status)
                .eq(deptId != null, PromotionReview::getDeptId, deptId)
                .eq(year != null, PromotionReview::getYear, year)
                .orderByDesc(PromotionReview::getId);
        ScopeHelper.apply(wrapper, PromotionReview::getDeptId, PromotionReview::getChairmanId, user);
        Page<PromotionReview> page = reviewMapper.selectPage(
                new Page<>(Math.max(pageNo, 1), Math.min(Math.max(pageSize, 1), 100)), wrapper);
        return PageResult.of(page, toVOs(page.getRecords()));
    }

    public PromotionReviewDtos.ReviewAccordion detail(Long id) {
        PromotionReview review = requireReview(id);
        return new PromotionReviewDtos.ReviewAccordion(
                toVOs(List.of(review)).get(0), members(id), candidates(id), votes(id));
    }

    @Transactional
    public Long save(Long id, PromotionReviewDtos.ReviewSaveRequest req, CurrentUser user) {
        PromotionReview review = id == null ? new PromotionReview() : requireReview(id);
        if (review.getStatus() != null && review.getStatus() >= 2) {
            throw new BizException(400, "评审已票决或关闭，不能再编辑");
        }
        Department dept = departmentMapper.selectById(req.deptId());
        if (dept == null) {
            throw new BizException(404, "部门不存在");
        }
        if (id == null) {
            review.setReviewNo("PS" + LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"))
                    + String.format("%03d", ThreadLocalRandom.current().nextInt(1000)));
            review.setStatus(0);
        }
        review.setReviewName(req.reviewName());
        review.setYear(req.year());
        review.setDeptId(req.deptId());
        review.setPlanId(req.planId());
        review.setTargetPositionId(req.targetPositionId());
        review.setTargetLevel(req.targetLevel());
        review.setReviewDate(req.reviewDate());
        review.setPassLine(req.passLine() == null ? DEFAULT_PASS_LINE : req.passLine());
        review.setVoteRatio(req.voteRatio() == null ? DEFAULT_VOTE_RATIO : req.voteRatio());
        review.setChairmanId(req.chairmanId() == null ? user.id() : req.chairmanId());
        review.setRemark(req.remark());
        if (req.status() != null) {
            review.setStatus(req.status());
        }
        if (id == null) {
            reviewMapper.insert(review);
        } else {
            reviewMapper.updateById(review);
        }
        return review.getId();
    }

    public List<PromotionReviewDtos.MemberVO> members(Long reviewId) {
        requireReview(reviewId);
        List<PromotionReviewMember> rows = memberMapper.selectList(Wrappers.<PromotionReviewMember>lambdaQuery()
                .eq(PromotionReviewMember::getReviewId, reviewId)
                .orderByAsc(PromotionReviewMember::getId));
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<Long, Employee> employees = employeeMapper.selectBatchIds(
                        rows.stream().map(PromotionReviewMember::getEmployeeId).distinct().toList())
                .stream().collect(Collectors.toMap(Employee::getId, e -> e, (a, b) -> a));
        Map<Long, String> deptNames = departmentMapper.selectList(null).stream()
                .collect(Collectors.toMap(Department::getId, Department::getDeptName, (a, b) -> a));
        return rows.stream().map(m -> {
            Employee e = employees.get(m.getEmployeeId());
            return new PromotionReviewDtos.MemberVO(m.getId(), m.getReviewId(), m.getEmployeeId(),
                    e == null ? "" : e.getName(), e == null ? "" : e.getEmployeeNo(), m.getDeptId(),
                    deptNames.getOrDefault(m.getDeptId(), ""), m.getRoleType(), m.getScoreWeight());
        }).toList();
    }

    @Transactional
    public Long addMember(Long reviewId, PromotionReviewDtos.MemberSaveRequest req) {
        PromotionReview review = requireReview(reviewId);
        if (review.getStatus() != null && review.getStatus() >= 2) {
            throw new BizException(400, "评审已票决或关闭，不能再增加评委");
        }
        Employee employee = employeeMapper.selectById(req.employeeId());
        if (employee == null) {
            throw new BizException(404, "评委员工不存在");
        }
        long exists = memberMapper.selectCount(Wrappers.<PromotionReviewMember>lambdaQuery()
                .eq(PromotionReviewMember::getReviewId, reviewId)
                .eq(PromotionReviewMember::getEmployeeId, req.employeeId()));
        if (exists > 0) {
            throw new BizException(400, "该员工已在评委名单中");
        }
        PromotionReviewMember member = new PromotionReviewMember();
        member.setReviewId(reviewId);
        member.setDeptId(employee.getDeptId());
        member.setEmployeeId(employee.getId());
        member.setRoleType(StringUtils.hasText(req.roleType()) ? req.roleType() : "MEMBER");
        member.setScoreWeight(req.scoreWeight() == null ? BigDecimal.ONE : req.scoreWeight());
        memberMapper.insert(member);
        return member.getId();
    }

    @Transactional
    public void removeMember(Long reviewId, Long memberId) {
        PromotionReview review = requireReview(reviewId);
        if (review.getStatus() != null && review.getStatus() >= 2) {
            throw new BizException(400, "评审已票决或关闭，不能再移除评委");
        }
        PromotionReviewMember member = memberMapper.selectById(memberId);
        if (member == null || !reviewId.equals(member.getReviewId())) {
            throw new BizException(404, "评委不存在");
        }
        scoreMapper.delete(Wrappers.<PromotionReviewScore>lambdaQuery()
                .eq(PromotionReviewScore::getReviewId, reviewId)
                .eq(PromotionReviewScore::getMemberId, memberId));
        memberMapper.deleteById(memberId);
    }

    public List<PromotionReviewDtos.CandidateVO> candidates(Long reviewId) {
        PromotionReview review = requireReview(reviewId);
        List<PromotionCandidate> rows = candidatesOf(review);
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<Long, Employee> employees = employeeMapper.selectBatchIds(
                        rows.stream().map(PromotionCandidate::getEmployeeId).distinct().toList())
                .stream().collect(Collectors.toMap(Employee::getId, e -> e, (a, b) -> a));
        Map<Long, String> deptNames = departmentMapper.selectList(null).stream()
                .collect(Collectors.toMap(Department::getId, Department::getDeptName, (a, b) -> a));
        List<Long> positionIds = employees.values().stream().map(Employee::getPositionId)
                .filter(Objects::nonNull).distinct().toList();
        Map<Long, Position> positions = positionIds.isEmpty() ? Map.of()
                : positionMapper.selectBatchIds(positionIds).stream()
                .collect(Collectors.toMap(Position::getId, p -> p, (a, b) -> a));
        Map<Long, List<PromotionReviewScore>> scores = scoreMapper.selectList(
                        Wrappers.<PromotionReviewScore>lambdaQuery()
                                .eq(PromotionReviewScore::getReviewId, reviewId))
                .stream().collect(Collectors.groupingBy(PromotionReviewScore::getCandidateId));
        Map<Long, List<PromotionReviewVote>> votes = voteMapper.selectList(
                        Wrappers.<PromotionReviewVote>lambdaQuery()
                                .eq(PromotionReviewVote::getReviewId, reviewId))
                .stream().collect(Collectors.groupingBy(PromotionReviewVote::getCandidateId));
        return rows.stream().map(c -> {
            Employee e = employees.get(c.getEmployeeId());
            Position p = e == null ? null : positions.get(e.getPositionId());
            List<PromotionReviewScore> cs = scores.getOrDefault(c.getId(), List.of());
            List<PromotionReviewVote> cv = votes.getOrDefault(c.getId(), List.of());
            BigDecimal finalScore = cs.stream().map(PromotionReviewScore::getFinalScore)
                    .filter(Objects::nonNull).findFirst().orElse(null);
            String result = cs.stream().map(PromotionReviewScore::getResult)
                    .filter(Objects::nonNull).findFirst().orElse(null);
            long pass = cv.stream().filter(v -> "PASS".equals(v.getVote())).count();
            long reject = cv.stream().filter(v -> "REJECT".equals(v.getVote())).count();
            long abstain = cv.stream().filter(v -> "ABSTAIN".equals(v.getVote())).count();
            return new PromotionReviewDtos.CandidateVO(
                    c.getId(), c.getEmployeeId(), e == null ? "" : e.getName(),
                    e == null ? "" : e.getEmployeeNo(), deptNames.getOrDefault(c.getDeptId(), ""),
                    p == null ? "" : p.getPositionName(), c.getComprehensiveScore(),
                    c.getQualified(), c.getFailReasons(), c.getStatus(), finalScore, result,
                    pass, reject, abstain,
                    cs.stream().map(PromotionReviewScore::getMemberId).distinct().count());
        }).toList();
    }

    @Transactional
    public void saveScores(Long reviewId, PromotionReviewDtos.ScoreBatchRequest req, CurrentUser user) {
        PromotionReview review = requireReview(reviewId);
        if (review.getStatus() != null && review.getStatus() >= 2) {
            throw new BizException(400, "评审已票决或关闭，不能再评分");
        }
        PromotionCandidate candidate = requireCandidateInReview(review, req.candidateId());
        if (req.items() == null || req.items().isEmpty()) {
            return;
        }
        Set<Long> memberIds = memberMapper.selectList(Wrappers.<PromotionReviewMember>lambdaQuery()
                        .eq(PromotionReviewMember::getReviewId, reviewId))
                .stream().map(PromotionReviewMember::getId).collect(Collectors.toSet());
        for (PromotionReviewDtos.ScoreItem item : req.items()) {
            if (!memberIds.contains(item.memberId())) {
                throw new BizException(400, "评委不属于该评审会");
            }
            if (item.score() == null || item.score().compareTo(BigDecimal.ZERO) < 0
                    || item.score().compareTo(HUNDRED) > 0) {
                throw new BizException(400, "评分需在 0~100 之间");
            }
            PromotionReviewMember member = memberMapper.selectById(item.memberId());
            PromotionReviewScore row = scoreMapper.selectOne(Wrappers.<PromotionReviewScore>lambdaQuery()
                    .eq(PromotionReviewScore::getReviewId, reviewId)
                    .eq(PromotionReviewScore::getMemberId, item.memberId())
                    .eq(PromotionReviewScore::getCandidateId, candidate.getId())
                    .last("LIMIT 1"));
            if (row == null) {
                row = new PromotionReviewScore();
                row.setReviewId(reviewId);
                row.setMemberId(member.getId());
                row.setMemberEmployeeId(member.getEmployeeId());
                row.setCandidateId(candidate.getId());
                row.setCandidateEmployeeId(candidate.getEmployeeId());
                row.setDeptId(candidate.getDeptId());
            }
            row.setScore(item.score());
            row.setComment(item.comment());
            if (row.getId() == null) {
                scoreMapper.insert(row);
            } else {
                scoreMapper.updateById(row);
            }
        }
        if (review.getStatus() != null && review.getStatus() == 0) {
            review.setStatus(1);
            reviewMapper.updateById(review);
        }
    }

    public List<PromotionReviewDtos.VoteVO> votes(Long reviewId) {
        requireReview(reviewId);
        List<PromotionReviewVote> rows = voteMapper.selectList(Wrappers.<PromotionReviewVote>lambdaQuery()
                .eq(PromotionReviewVote::getReviewId, reviewId)
                .orderByDesc(PromotionReviewVote::getId));
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<Long, Employee> employees = employeeMapper.selectBatchIds(rows.stream()
                        .flatMap(v -> java.util.stream.Stream.of(v.getCandidateEmployeeId(), v.getMemberEmployeeId()))
                        .distinct().toList())
                .stream().collect(Collectors.toMap(Employee::getId, e -> e, (a, b) -> a));
        return rows.stream().map(v -> new PromotionReviewDtos.VoteVO(
                v.getId(), v.getCandidateId(), v.getCandidateEmployeeId(),
                employees.containsKey(v.getCandidateEmployeeId()) ? employees.get(v.getCandidateEmployeeId()).getName() : "",
                v.getMemberId(),
                employees.containsKey(v.getMemberEmployeeId()) ? employees.get(v.getMemberEmployeeId()).getName() : "",
                v.getVote(), v.getVoteTime(), v.getRemark())).toList();
    }

    @Transactional
    public void castVote(Long reviewId, PromotionReviewDtos.VoteRequest req) {
        PromotionReview review = requireReview(reviewId);
        if (review.getStatus() != null && review.getStatus() >= 2) {
            throw new BizException(400, "评审已票决或关闭，不能再投票");
        }
        String vote = req.vote() == null ? "" : req.vote().toUpperCase();
        if (!Set.of("PASS", "REJECT", "ABSTAIN").contains(vote)) {
            throw new BizException(400, "投票结果只能为 PASS/REJECT/ABSTAIN");
        }
        PromotionCandidate candidate = requireCandidateInReview(review, req.candidateId());
        PromotionReviewMember member = memberMapper.selectById(req.memberId());
        if (member == null || !reviewId.equals(member.getReviewId())) {
            throw new BizException(400, "评委不属于该评审会");
        }
        PromotionReviewVote row = voteMapper.selectOne(Wrappers.<PromotionReviewVote>lambdaQuery()
                .eq(PromotionReviewVote::getReviewId, reviewId)
                .eq(PromotionReviewVote::getCandidateId, candidate.getId())
                .eq(PromotionReviewVote::getMemberId, member.getId())
                .last("LIMIT 1"));
        if (row == null) {
            row = new PromotionReviewVote();
            row.setReviewId(reviewId);
            row.setCandidateId(candidate.getId());
            row.setCandidateEmployeeId(candidate.getEmployeeId());
            row.setDeptId(candidate.getDeptId());
            row.setMemberId(member.getId());
            row.setMemberEmployeeId(member.getEmployeeId());
        }
        row.setVote(vote);
        row.setVoteTime(LocalDateTime.now());
        row.setRemark(req.remark());
        if (row.getId() == null) {
            voteMapper.insert(row);
        } else {
            voteMapper.updateById(row);
        }
    }

    @Transactional
    public PromotionReviewDtos.CloseResult close(Long reviewId, CurrentUser user) {
        PromotionReview review = requireReview(reviewId);
        if (review.getStatus() != null && review.getStatus() == 3) {
            throw new BizException(400, "评审已关闭");
        }
        List<PromotionCandidate> candidates = candidatesOf(review);
        if (candidates.isEmpty()) {
            throw new BizException(400, "该评审会没有候选人，无法关闭");
        }
        List<PromotionReviewMember> members = memberMapper.selectList(Wrappers.<PromotionReviewMember>lambdaQuery()
                .eq(PromotionReviewMember::getReviewId, reviewId));
        Map<Long, BigDecimal> weights = members.stream().collect(Collectors.toMap(
                PromotionReviewMember::getId,
                m -> m.getScoreWeight() == null ? BigDecimal.ONE : m.getScoreWeight(),
                (a, b) -> a));
        BigDecimal passLine = review.getPassLine() == null ? DEFAULT_PASS_LINE : review.getPassLine();
        BigDecimal voteRatio = review.getVoteRatio() == null ? DEFAULT_VOTE_RATIO : review.getVoteRatio();
        List<PromotionReviewScore> allScores = scoreMapper.selectList(
                Wrappers.<PromotionReviewScore>lambdaQuery()
                        .eq(PromotionReviewScore::getReviewId, reviewId));
        Map<Long, List<PromotionReviewScore>> scoreGroups = allScores.stream()
                .collect(Collectors.groupingBy(PromotionReviewScore::getCandidateId));
        List<PromotionReviewVote> allVotes = voteMapper.selectList(
                Wrappers.<PromotionReviewVote>lambdaQuery()
                        .eq(PromotionReviewVote::getReviewId, reviewId));
        Map<Long, List<PromotionReviewVote>> voteGroups = allVotes.stream()
                .collect(Collectors.groupingBy(PromotionReviewVote::getCandidateId));
        long passed = 0;
        List<Employee> employees = employeeMapper.selectBatchIds(candidates.stream()
                .map(PromotionCandidate::getEmployeeId).distinct().toList());
        Map<Long, Employee> empMap = employees.stream()
                .collect(Collectors.toMap(Employee::getId, e -> e, (a, b) -> a));
        Map<Long, Map<Long, Integer>> empSkillLevels = employeeSkillMapper.selectList(
                        Wrappers.<EmployeeSkill>lambdaQuery()
                                .in(EmployeeSkill::getEmployeeId, employees.stream().map(Employee::getId).toList()))
                .stream()
                .collect(Collectors.groupingBy(EmployeeSkill::getEmployeeId,
                        Collectors.toMap(EmployeeSkill::getSkillId, EmployeeSkill::getSkillLevel, (a, b) -> a)));
        Map<Long, String> skillNames = skillMapper.selectList(null).stream()
                .collect(Collectors.toMap(Skill::getId, Skill::getSkillName));
        List<PositionCompetency> allCompetencies = competencyMapper.selectList(
                Wrappers.<PositionCompetency>lambdaQuery()
                        .eq(PositionCompetency::getPositionId, review.getTargetPositionId()));
        Map<Long, Integer> targetCompetencies = allCompetencies.stream()
                .collect(Collectors.toMap(PositionCompetency::getSkillId,
                        c -> c.getRequiredLevel() == null ? 3 : c.getRequiredLevel(),
                        (a, b) -> b));

        for (PromotionCandidate candidate : candidates) {
            List<PromotionReviewScore> rows = scoreGroups.getOrDefault(candidate.getId(), List.of());
            BigDecimal finalScore = weightedFinalScore(rows, weights);
            List<PromotionReviewVote> cv = voteGroups.getOrDefault(candidate.getId(), List.of());
            long totalVotes = cv.size();
            long passVotes = cv.stream().filter(v -> "PASS".equals(v.getVote())).count();
            BigDecimal passRate = totalVotes == 0 ? null
                    : BigDecimal.valueOf(passVotes).multiply(HUNDRED)
                    .divide(BigDecimal.valueOf(totalVotes), 2, RoundingMode.HALF_UP);
            boolean scorePass = finalScore != null && finalScore.compareTo(passLine) >= 0;
            boolean votePass = passRate == null || passRate.compareTo(voteRatio) >= 0;
            boolean pass = scorePass && votePass;
            String result = pass ? "PASS" : "FAIL";
            for (PromotionReviewScore row : rows) {
                row.setFinalScore(finalScore);
                row.setResult(result);
                scoreMapper.updateById(row);
            }
            candidate.setStatus(pass ? 3 : 4);
            candidateMapper.updateById(candidate);
            if (pass) {
                passed++;
            } else {
                // 驳回：自动生成培育引导草稿
                createTrainingDraftForReject(candidate, review, empMap.get(candidate.getEmployeeId()),
                        empSkillLevels, skillNames, targetCompetencies);
            }
        }
        review.setStatus(3);
        reviewMapper.updateById(review);
        long failed = candidates.size() - passed;
        return new PromotionReviewDtos.CloseResult(candidates.size(), passed, failed,
                "评审已关闭：通过 " + passed + " 人，未通过 " + failed + " 人");
    }

    private BigDecimal weightedFinalScore(List<PromotionReviewScore> rows, Map<Long, BigDecimal> weights) {
        if (rows.isEmpty()) {
            return null;
        }
        List<PromotionReviewScore> sorted = new ArrayList<>(rows);
        sorted.sort(Comparator.comparing(PromotionReviewScore::getScore));
        List<PromotionReviewScore> used = new ArrayList<>(sorted);
        if (used.size() >= 3) {
            used.remove(0);
            used.remove(used.size() - 1);
        }
        BigDecimal weightedSum = BigDecimal.ZERO;
        BigDecimal weightSum = BigDecimal.ZERO;
        for (PromotionReviewScore row : used) {
            BigDecimal weight = weights.getOrDefault(row.getMemberId(), BigDecimal.ONE);
            weightedSum = weightedSum.add(row.getScore().multiply(weight));
            weightSum = weightSum.add(weight);
        }
        if (weightSum.compareTo(BigDecimal.ZERO) <= 0) {
            return null;
        }
        return weightedSum.divide(weightSum, 2, RoundingMode.HALF_UP);
    }

    private List<PromotionCandidate> candidatesOf(PromotionReview review) {
        if (review.getPlanId() != null) {
            return candidateMapper.selectList(Wrappers.<PromotionCandidate>lambdaQuery()
                    .eq(PromotionCandidate::getPlanId, review.getPlanId())
                    .orderByDesc(PromotionCandidate::getComprehensiveScore));
        }
        Set<Long> ids = new HashSet<>();
        scoreMapper.selectList(Wrappers.<PromotionReviewScore>lambdaQuery()
                        .eq(PromotionReviewScore::getReviewId, review.getId()))
                .forEach(s -> ids.add(s.getCandidateId()));
        voteMapper.selectList(Wrappers.<PromotionReviewVote>lambdaQuery()
                        .eq(PromotionReviewVote::getReviewId, review.getId()))
                .forEach(v -> ids.add(v.getCandidateId()));
        if (ids.isEmpty()) {
            return List.of();
        }
        return candidateMapper.selectBatchIds(ids);
    }

    private PromotionCandidate requireCandidateInReview(PromotionReview review, Long candidateId) {
        PromotionCandidate candidate = candidateMapper.selectById(candidateId);
        if (candidate == null) {
            throw new BizException(404, "候选人不存在");
        }
        boolean inReview = review.getPlanId() != null
                ? review.getPlanId().equals(candidate.getPlanId())
                : candidatesOf(review).stream().anyMatch(c -> c.getId().equals(candidateId));
        if (!inReview) {
            throw new BizException(400, "候选人不在该评审会名单中");
        }
        return candidate;
    }

    private PromotionReview requireReview(Long id) {
        PromotionReview review = reviewMapper.selectById(id);
        if (review == null) {
            throw new BizException(404, "评审会不存在");
        }
        return review;
    }

    /**
     * 评审驳回 → 自动创建学习路径草稿：
     * - 匹配目标岗位的培育模板
     * - 计算候选人的技能缺口（目标等级 - 当前等级 > 0 的 Top3）
     * - 生成一条 LearningPathInstance（status=0 草稿），generatedBy=PROMOTION_REJECT
     */
    private void createTrainingDraftForReject(
            PromotionCandidate candidate, PromotionReview review, Employee employee,
            Map<Long, Map<Long, Integer>> empSkillLevels,
            Map<Long, String> skillNames,
            Map<Long, Integer> targetCompetencies) {

        if (employee == null || review.getTargetPositionId() == null || targetCompetencies.isEmpty()) {
            return;
        }

        // 1. 找匹配的培育模板（同 targetPositionId）
        Long templateId = pathTemplateMapper.selectOne(Wrappers.<com.tp.training.entity.LearningPathTemplate>lambdaQuery()
                        .eq(com.tp.training.entity.LearningPathTemplate::getTargetPositionId, review.getTargetPositionId())
                        .eq(com.tp.training.entity.LearningPathTemplate::getStatus, 1)
                        .last("LIMIT 1"))
                != null ? review.getTargetPositionId() : null;

        // 2. 算技能缺口
        Map<Long, Integer> ownSkills = empSkillLevels.getOrDefault(employee.getId(), Map.of());
        List<String> gapDesc = new ArrayList<>();
        targetCompetencies.entrySet().stream()
                .filter(e -> ownSkills.getOrDefault(e.getKey(), 0) < e.getValue())
                .sorted((a, b) -> Integer.compare(
                        b.getValue() - ownSkills.getOrDefault(b.getKey(), 0),
                        a.getValue() - ownSkills.getOrDefault(a.getKey(), 0)))
                .limit(3)
                .forEach(e -> {
                    int actual = ownSkills.getOrDefault(e.getKey(), 0);
                    gapDesc.add(skillNames.getOrDefault(e.getKey(), "技能")
                            + "(需" + e.getValue() + "/现" + actual + ")");
                });

        // 3. 不重复创建：同一驳回不重复生成草稿
        long exists = pathInstanceMapper.selectCount(Wrappers.<LearningPathInstance>lambdaQuery()
                .eq(LearningPathInstance::getEmployeeId, employee.getId())
                .eq(LearningPathInstance::getTargetPosition, review.getTargetPositionId())
                .eq(LearningPathInstance::getStatus, 0)
                .eq(LearningPathInstance::getGeneratedBy, "PROMOTION_REJECT"));
        if (exists > 0) return;

        LearningPathInstance instance = new LearningPathInstance();
        instance.setTemplateId(templateId);
        instance.setEmployeeId(employee.getId());
        instance.setDeptId(employee.getDeptId());
        instance.setTargetPosition(review.getTargetPositionId());
        instance.setGapSkills(gapDesc.isEmpty() ? null : String.join("；", gapDesc));
        instance.setStartDate(java.time.LocalDate.now());
        instance.setProgress(java.math.BigDecimal.ZERO);
        instance.setStatus(0); // 草稿
        instance.setGeneratedBy("PROMOTION_REJECT");
        pathInstanceMapper.insert(instance);
    }

    private List<PromotionReviewDtos.ReviewVO> toVOs(List<PromotionReview> rows) {
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<Long, String> deptNames = departmentMapper.selectList(null).stream()
                .collect(Collectors.toMap(Department::getId, Department::getDeptName, (a, b) -> a));
        List<Long> planIds = rows.stream().map(PromotionReview::getPlanId)
                .filter(Objects::nonNull).distinct().toList();
        Map<Long, PromotionPlan> plans = planIds.isEmpty() ? Map.of()
                : planMapper.selectBatchIds(planIds).stream()
                .collect(Collectors.toMap(PromotionPlan::getId, p -> p, (a, b) -> a));
        List<Long> positionIds = rows.stream().map(PromotionReview::getTargetPositionId)
                .filter(Objects::nonNull).distinct().toList();
        Map<Long, Position> positions = positionIds.isEmpty() ? Map.of()
                : positionMapper.selectBatchIds(positionIds).stream()
                .collect(Collectors.toMap(Position::getId, p -> p, (a, b) -> a));
        List<Long> chairmanIds = rows.stream().map(PromotionReview::getChairmanId)
                .filter(Objects::nonNull).distinct().toList();
        Map<Long, Employee> employees = chairmanIds.isEmpty() ? Map.of()
                : employeeMapper.selectBatchIds(chairmanIds).stream()
                .collect(Collectors.toMap(Employee::getId, e -> e, (a, b) -> a));
        Map<Long, Long> memberCounts = new HashMap<>();
        memberMapper.selectList(Wrappers.<PromotionReviewMember>lambdaQuery()
                        .in(PromotionReviewMember::getReviewId, rows.stream().map(PromotionReview::getId).toList()))
                .forEach(m -> memberCounts.merge(m.getReviewId(), 1L, Long::sum));
        Map<Long, Long> candidateCounts = new HashMap<>();
        rows.forEach(r -> candidateCounts.put(r.getId(), (long) candidatesOf(r).size()));
        return rows.stream().map(r -> {
            PromotionPlan plan = r.getPlanId() == null ? null : plans.get(r.getPlanId());
            Position position = r.getTargetPositionId() == null ? null : positions.get(r.getTargetPositionId());
            Employee chairman = r.getChairmanId() == null ? null : employees.get(r.getChairmanId());
            return new PromotionReviewDtos.ReviewVO(
                    r.getId(), r.getReviewNo(), r.getReviewName(), r.getYear(), r.getDeptId(),
                    deptNames.getOrDefault(r.getDeptId(), ""), r.getPlanId(),
                    plan == null ? "" : plan.getPlanName(), r.getTargetPositionId(),
                    position == null ? "" : position.getPositionName(), r.getTargetLevel(),
                    r.getReviewDate(), r.getPassLine(), r.getVoteRatio(), r.getStatus(),
                    r.getChairmanId(), chairman == null ? "" : chairman.getName(),
                    memberCounts.getOrDefault(r.getId(), 0L), candidateCounts.getOrDefault(r.getId(), 0L),
                    r.getRemark(), r.getCreateTime());
        }).toList();
    }
}

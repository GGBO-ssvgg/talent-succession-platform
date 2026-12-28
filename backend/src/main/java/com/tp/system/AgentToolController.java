package com.tp.system;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import com.tp.analytics.dto.AnalyticsDtos.ForecastPoint;
import com.tp.analytics.dto.AnalyticsDtos.OverviewVO;
import com.tp.analytics.service.AnalyticsService;
import com.tp.archive.dto.AgentEmployeeQuery;
import com.tp.archive.dto.EmployeeVO;
import com.tp.archive.dto.SkillDtos.CategoryNode;
import com.tp.archive.entity.Position;
import com.tp.archive.service.EmployeeService;
import com.tp.archive.service.OrgService;
import com.tp.archive.service.PerformanceService;
import com.tp.archive.service.PotentialService;
import com.tp.archive.service.SkillService;
import com.tp.common.R;
import com.tp.promotion.dto.PromotionDtos;
import com.tp.promotion.dto.PromotionDtos.CaseVO;
import com.tp.promotion.service.PromotionService;
import com.tp.succession.dto.PoolChurnDtos.ChurnWarningVO;
import com.tp.succession.dto.SuccessionDtos.CandidateVO;
import com.tp.succession.dto.SuccessionDtos.KeyPositionVO;
import com.tp.succession.service.ChurnService;
import com.tp.succession.service.SuccessionService;
import com.tp.succession.service.TalentPoolService;
import com.tp.training.dto.TrainingDtos.CourseVO;
import com.tp.training.dto.TrainingDtos.EffectVO;
import com.tp.training.dto.TrainingDtos.InstanceVO;
import com.tp.training.service.CourseService;
import com.tp.training.service.LearningPathService;
import com.tp.system.dto.ToolCallLogDtos.ToolCallLogRequest;
import com.tp.system.service.AgentToolLogService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.Period;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Agent 工具接口：供 Python Agent 服务以"当前用户身份"调用。
 *
 * 安全约定：
 * 1. Agent 转发用户自己的 satoken，因此数据权限与功能权限和前端完全一致；
 * 2. 不提供任何免权限的内部端点；
 * 3. 返回值裁剪为工具所需字段，避免把整页数据塞进上下文。
 */
@RestController
@RequestMapping("/api/v1/agent/tools")
public class AgentToolController {

    private final EmployeeService employeeService;
    private final OrgService orgService;
    private final SkillService skillService;
    private final PerformanceService performanceService;
    private final PotentialService potentialService;
    private final SuccessionService successionService;
    private final ChurnService churnService;
    private final AnalyticsService analyticsService;
    private final PromotionService promotionService;
    private final LearningPathService learningPathService;
    private final CourseService courseService;
    private final TalentPoolService talentPoolService;
    private final CurrentUserService currentUserService;
    private final AgentToolLogService toolLogService;

    public AgentToolController(EmployeeService employeeService,
                               OrgService orgService,
                               SkillService skillService,
                               PerformanceService performanceService,
                               PotentialService potentialService,
                               SuccessionService successionService,
                               ChurnService churnService,
                               AnalyticsService analyticsService,
                               PromotionService promotionService,
                               LearningPathService learningPathService,
                               CourseService courseService,
                               TalentPoolService talentPoolService,
                               CurrentUserService currentUserService,
                               AgentToolLogService toolLogService) {
        this.employeeService = employeeService;
        this.orgService = orgService;
        this.skillService = skillService;
        this.performanceService = performanceService;
        this.potentialService = potentialService;
        this.successionService = successionService;
        this.churnService = churnService;
        this.analyticsService = analyticsService;
        this.promotionService = promotionService;
        this.learningPathService = learningPathService;
        this.courseService = courseService;
        this.talentPoolService = talentPoolService;
        this.currentUserService = currentUserService;
        this.toolLogService = toolLogService;
    }

    @GetMapping("/employees")
    @SaCheckPermission(value = {"employee:list", "employee:self"}, mode = SaMode.OR)
    public R<Map<String, Object>> employees(AgentEmployeeQuery query) {
        return R.ok(employeeService.agentSummary(query, currentUserService.current()));
    }

    @GetMapping("/employees/{id}/profile")
    @SaCheckPermission(value = {"employee:list", "employee:self"}, mode = SaMode.OR)
    public R<Map<String, Object>> profile(@PathVariable Long id) {
        CurrentUser user = currentUserService.current();
        EmployeeVO employee = employeeService.get(id, user);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("employee", employee);
        data.put("age", employee.birthDate() == null
                ? null : Period.between(employee.birthDate(), LocalDate.now()).getYears());
        data.put("skills", skillService.employeeSkills(id, user));
        var perf = performanceService.listByEmployee(id, user);
        data.put("performance", perf.isEmpty() ? null : perf.get(0));
        data.put("potential", potentialService.get(id, null, user));
        return R.ok(data);
    }

    @GetMapping("/departments")
    @SaCheckPermission(value = {"employee:list", "employee:self"}, mode = SaMode.OR)
    public R<List<?>> departments() {
        return R.ok(orgService.departments(currentUserService.current()));
    }

    @GetMapping("/key-positions")
    @SaCheckPermission("succession:list")
    public R<List<KeyPositionVO>> keyPositions() {
        return R.ok(successionService.list(currentUserService.current()));
    }

    @GetMapping("/key-positions/{id}/candidates")
    @SaCheckPermission("succession:list")
    public R<List<CandidateVO>> candidates(@PathVariable Long id) {
        return R.ok(successionService.candidates(id, currentUserService.current()));
    }

    @GetMapping("/churn-warnings")
    @SaCheckPermission("churn:list")
    public R<List<ChurnWarningVO>> churnWarnings(@RequestParam(required = false) Integer level) {
        return R.ok(churnService.warnings(currentUserService.current(), null, level));
    }

    @GetMapping("/metrics")
    @SaCheckPermission("dashboard:view")
    public R<OverviewVO> metrics() {
        return R.ok(analyticsService.overview(currentUserService.current()));
    }

    @GetMapping("/forecast")
    @SaCheckPermission("forecast:view")
    public R<List<ForecastPoint>> forecast(@RequestParam(required = false) Long deptId) {
        return R.ok(analyticsService.forecast(deptId));
    }

    @GetMapping("/positions")
    @SaCheckPermission("position:list")
    public R<List<Position>> positions(@RequestParam(required = false) Long deptId) {
        return R.ok(orgService.positions(deptId, currentUserService.current()));
    }

    @GetMapping("/skills")
    @SaCheckPermission("skill:list")
    public R<List<CategoryNode>> skills() {
        return R.ok(skillService.tree());
    }

    @GetMapping("/learning-paths")
    @SaCheckPermission(value = {"path:list", "path:self"}, mode = SaMode.OR)
    public R<List<InstanceVO>> learningPaths(@RequestParam(required = false) Long employeeId) {
        return R.ok(learningPathService.instances(employeeId, currentUserService.current()));
    }

    @GetMapping("/learning-paths/{id}")
    @SaCheckPermission(value = {"path:list", "path:self"}, mode = SaMode.OR)
    public R<InstanceVO> learningPath(@PathVariable Long id) {
        return R.ok(learningPathService.detail(id, currentUserService.current()));
    }

    @GetMapping("/learning-paths/{id}/effects")
    @SaCheckPermission(value = {"path:list", "path:self"}, mode = SaMode.OR)
    public R<List<EffectVO>> learningPathEffects(@PathVariable Long id) {
        // 先用 detail 做一次数据权限校验，避免本人权限直接按 ID 查到他人路径效果
        learningPathService.detail(id, currentUserService.current());
        return R.ok(learningPathService.effects(id));
    }

    @GetMapping("/talent-pool")
    @SaCheckPermission("talentpool:manage")
    public R<Map<String, Object>> talentPool() {
        CurrentUser user = currentUserService.current();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("configs", talentPoolService.configs(user));
        data.put("results", talentPoolService.results(user));
        return R.ok(data);
    }

    @GetMapping("/courses")
    @SaCheckPermission("course:list")
    public R<List<CourseVO>> courses(@RequestParam(required = false) String keyword,
                                     @RequestParam(required = false) Long categoryId) {
        return R.ok(courseService.courses(keyword, categoryId));
    }

    @GetMapping("/promotion-plans")
    @SaCheckPermission("promotion:filter")
    public R<List<PromotionDtos.PlanVO>> promotionPlans() {
        return R.ok(promotionService.plans());
    }

    @GetMapping("/promotion-plans/{id}/candidates")
    @SaCheckPermission("promotion:filter")
    public R<List<PromotionDtos.CandidateVO>> promotionCandidates(@PathVariable Long id) {
        return R.ok(promotionService.candidates(id));
    }

    @GetMapping("/promotion-compare")
    @SaCheckPermission("promotion:compare")
    public R<List<PromotionDtos.CandidateVO>> promotionCompare(
            @RequestParam Long targetPositionId, @RequestParam List<Long> employeeIds) {
        return R.ok(promotionService.compare(targetPositionId, employeeIds));
    }

    @GetMapping("/promotion-simulate")
    @SaCheckPermission("promotion:simulate")
    public R<PromotionDtos.SimulateVO> promotionSimulate(@RequestParam Long employeeId,
                                                         @RequestParam Long targetPositionId,
                                                         @RequestParam(required = false) Long planId) {
        return R.ok(promotionService.simulate(
                new PromotionDtos.SimulateRequest(employeeId, targetPositionId, planId),
                currentUserService.current()));
    }

    @GetMapping("/promotion-cases")
    @SaCheckPermission("promotion:case")
    public R<List<CaseVO>> promotionCases(@RequestParam(required = false) String keyword) {
        return R.ok(promotionService.cases(null, keyword));
    }

    /**
     * 工具调用审计上报：Agent 每执行一次工具回调一次。
     * 只要求登录，不校验功能权限——无权限的调用本身就是需要留痕的失败事件；
     * 归属人由 token 解析，body 里的 sessionId / toolName 仅用于溯源。
     */
    @PostMapping("/call-log")
    public R<Void> callLog(@RequestBody ToolCallLogRequest req) {
        toolLogService.save(currentUserService.current(), req);
        return R.ok();
    }
}

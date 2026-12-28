package com.tp.training.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.tp.archive.dto.EmployeeVO;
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
import com.tp.archive.service.EmployeeService;
import com.tp.common.BizException;
import com.tp.succession.entity.PositionCompetency;
import com.tp.succession.mapper.PositionCompetencyMapper;
import com.tp.system.CurrentUser;
import com.tp.training.dto.TrainingDtos.EffectVO;
import com.tp.training.dto.TrainingDtos.GenerateRequest;
import com.tp.training.dto.TrainingDtos.GenerateResult;
import com.tp.training.dto.TrainingDtos.InstanceVO;
import com.tp.training.dto.TrainingDtos.NodeItem;
import com.tp.training.dto.TrainingDtos.NodeVO;
import com.tp.training.dto.TrainingDtos.TaskVO;
import com.tp.training.dto.TrainingDtos.TemplateSaveRequest;
import com.tp.training.dto.TrainingDtos.TemplateVO;
import com.tp.training.entity.Course;
import com.tp.training.entity.LearningPathInstance;
import com.tp.training.entity.LearningPathNode;
import com.tp.training.entity.LearningPathTemplate;
import com.tp.training.entity.LearningTask;
import com.tp.training.entity.TrainingEffect;
import com.tp.training.entity.CreditRecord;
import com.tp.training.mapper.CourseMapper;
import com.tp.training.mapper.CreditRecordMapper;
import com.tp.training.mapper.LearningPathInstanceMapper;
import com.tp.training.mapper.LearningPathNodeMapper;
import com.tp.training.mapper.LearningPathTemplateMapper;
import com.tp.training.mapper.LearningTaskMapper;
import com.tp.training.mapper.TrainingEffectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 学习路径：模板管理 + 基于短板诊断的自动生成 + 效果模拟。
 *
 * 生成逻辑：
 *   1. 取目标岗位的胜任力要求（未配置时用该岗位在职员工的高频技能推断）
 *   2. 与员工现有技能比对得到短板
 *   3. 从课程库挑选覆盖短板的课程（贪心，优先覆盖多、难度低、时长短）
 *   4. 按难度分阶段生成任务，估算周期
 */
@Service
public class LearningPathService {

    private static final int MAX_COURSES = 6;
    private static final BigDecimal MAX_HOURS = BigDecimal.valueOf(60);
    private static final BigDecimal HOURS_PER_WEEK = BigDecimal.valueOf(8);

    private final LearningPathTemplateMapper templateMapper;
    private final LearningPathNodeMapper nodeMapper;
    private final LearningPathInstanceMapper instanceMapper;
    private final LearningTaskMapper taskMapper;
    private final TrainingEffectMapper effectMapper;
    private final CourseMapper courseMapper;
    private final CreditRecordMapper creditRecordMapper;

    private final EmployeeService employeeService;
    private final EmployeeMapper employeeMapper;
    private final EmployeeSkillMapper employeeSkillMapper;
    private final PositionMapper positionMapper;
    private final SkillMapper skillMapper;
    private final DepartmentMapper departmentMapper;
    private final PositionCompetencyMapper competencyMapper;

    public LearningPathService(LearningPathTemplateMapper templateMapper,
                               LearningPathNodeMapper nodeMapper,
                               LearningPathInstanceMapper instanceMapper,
                               LearningTaskMapper taskMapper,
                               TrainingEffectMapper effectMapper,
                               CourseMapper courseMapper,
                               CreditRecordMapper creditRecordMapper,
                               EmployeeService employeeService,
                               EmployeeMapper employeeMapper,
                               EmployeeSkillMapper employeeSkillMapper,
                               PositionMapper positionMapper,
                               SkillMapper skillMapper,
                               DepartmentMapper departmentMapper,
                               PositionCompetencyMapper competencyMapper) {
        this.templateMapper = templateMapper;
        this.nodeMapper = nodeMapper;
        this.instanceMapper = instanceMapper;
        this.taskMapper = taskMapper;
        this.effectMapper = effectMapper;
        this.courseMapper = courseMapper;
        this.creditRecordMapper = creditRecordMapper;
        this.employeeService = employeeService;
        this.employeeMapper = employeeMapper;
        this.employeeSkillMapper = employeeSkillMapper;
        this.positionMapper = positionMapper;
        this.skillMapper = skillMapper;
        this.departmentMapper = departmentMapper;
        this.competencyMapper = competencyMapper;
    }

    // ---------- 模板 ----------

    public List<TemplateVO> templates() {
        List<LearningPathTemplate> templates = templateMapper.selectList(
                Wrappers.<LearningPathTemplate>lambdaQuery().orderByAsc(LearningPathTemplate::getId));
        if (templates.isEmpty()) {
            return List.of();
        }
        Map<Long, String> positionNames = positionMapper.selectList(null).stream()
                .collect(Collectors.toMap(Position::getId, Position::getPositionName));
        Map<Long, List<LearningPathNode>> nodes = nodeMapper.selectList(
                        Wrappers.<LearningPathNode>lambdaQuery().orderByAsc(LearningPathNode::getStageNo))
                .stream().collect(Collectors.groupingBy(LearningPathNode::getTemplateId));
        Map<Long, Course> courses = courseMapper.selectList(null).stream()
                .collect(Collectors.toMap(Course::getId, c -> c));

        return templates.stream().map(t -> new TemplateVO(
                t.getId(), t.getTemplateName(), t.getTargetPositionId(),
                positionNames.getOrDefault(t.getTargetPositionId(), ""),
                t.getApplicableLevel(), t.getTotalHours(), t.getDescription(), t.getStatus(),
                nodes.getOrDefault(t.getId(), List.of()).stream()
                        .map(n -> toNodeVO(n, courses.get(n.getCourseId())))
                        .toList()
        )).toList();
    }

    @Transactional
    public Long saveTemplate(Long id, TemplateSaveRequest req) {
        LearningPathTemplate template = id == null ? new LearningPathTemplate() : templateMapper.selectById(id);
        if (template == null) {
            throw new BizException(2701, "模板不存在");
        }
        template.setTemplateName(req.templateName().trim());
        template.setTargetPositionId(req.targetPositionId());
        template.setApplicableLevel(req.applicableLevel());
        template.setDescription(req.description());
        template.setStatus(1);

        Map<Long, Course> courses = courseMapper.selectList(null).stream()
                .collect(Collectors.toMap(Course::getId, c -> c));
        BigDecimal total = BigDecimal.ZERO;
        if (req.nodes() != null) {
            for (NodeItem node : req.nodes()) {
                Course course = courses.get(node.courseId());
                if (course != null && course.getDurationHours() != null) {
                    total = total.add(course.getDurationHours());
                }
            }
        }
        template.setTotalHours(total.setScale(1, RoundingMode.HALF_UP));
        if (id == null) {
            templateMapper.insert(template);
        } else {
            templateMapper.updateById(template);
        }

        nodeMapper.delete(Wrappers.<LearningPathNode>lambdaQuery().eq(LearningPathNode::getTemplateId, template.getId()));
        if (req.nodes() != null) {
            for (NodeItem node : req.nodes()) {
                LearningPathNode entity = new LearningPathNode();
                entity.setTemplateId(template.getId());
                entity.setStageNo(node.stageNo() == null ? 1 : node.stageNo());
                entity.setStageName(node.stageName());
                entity.setCourseId(node.courseId());
                entity.setSeqNo(node.seqNo() == null ? 1 : node.seqNo());
                entity.setPreNodeIds(node.preNodeIds());
                entity.setRequiredFlag(node.requiredFlag() == null ? 1 : node.requiredFlag());
                entity.setTargetSkills(node.targetSkills());
                nodeMapper.insert(entity);
            }
        }
        return template.getId();
    }

    @Transactional
    public void deleteTemplate(Long id) {
        templateMapper.deleteById(id);
        nodeMapper.delete(Wrappers.<LearningPathNode>lambdaQuery().eq(LearningPathNode::getTemplateId, id));
    }

    @Transactional
    public void deleteInstance(Long id) {
        instanceMapper.deleteById(id);
        taskMapper.delete(Wrappers.<LearningTask>lambdaQuery().eq(LearningTask::getInstanceId, id));
    }

    // ---------- 生成 ----------

    @Transactional
    public GenerateResult generate(GenerateRequest req, CurrentUser user) {
        EmployeeVO employee = employeeService.get(req.employeeId(), user);
        Position target = positionMapper.selectById(req.targetPositionId());
        if (target == null) {
            throw new BizException(2702, "目标岗位不存在");
        }

        // 防重复：同员工同目标岗位已有进行中/草稿的路径 → 拒绝生成
        LearningPathInstance existing = instanceMapper.selectOne(
                Wrappers.<LearningPathInstance>lambdaQuery()
                        .eq(LearningPathInstance::getEmployeeId, req.employeeId())
                        .eq(LearningPathInstance::getTargetPosition, req.targetPositionId())
                        .in(LearningPathInstance::getStatus, 0, 1)
                        .last("LIMIT 1"));
        if (existing != null) {
            throw new BizException(2705, "该员工已有针对此岗位的学习路径，请先删除旧路径");
        }

        Map<Long, Integer> currentLevels = employeeSkillMapper.selectList(
                        Wrappers.<EmployeeSkill>lambdaQuery().eq(EmployeeSkill::getEmployeeId, req.employeeId()))
                .stream().collect(Collectors.toMap(EmployeeSkill::getSkillId, EmployeeSkill::getSkillLevel, (a, b) -> a));
        Map<Long, String> skillNames = skillMapper.selectList(null).stream()
                .collect(Collectors.toMap(Skill::getId, Skill::getSkillName));

        Map<Long, Integer> targets = competencyTargets(target.getId());
        List<Gap> gaps = new ArrayList<>();
        for (var entry : targets.entrySet()) {
            int actual = currentLevels.getOrDefault(entry.getKey(), 0);
            if (actual < entry.getValue()) {
                gaps.add(new Gap(entry.getKey(), actual, entry.getValue()));
            }
        }
        if (gaps.isEmpty()) {
            throw new BizException(2703, "该员工已满足目标岗位的技能要求，无需生成路径");
        }

        Set<Long> gapSkillIds = gaps.stream().map(Gap::skillId).collect(Collectors.toSet());
        List<Course> candidates = courseMapper.selectList(Wrappers.<Course>lambdaQuery().eq(Course::getStatus, 1))
                .stream()
                .filter(c -> {
                    Long skillId = firstId(c.getSkillIds());
                    return skillId != null && gapSkillIds.contains(skillId);
                })
                .toList();

        List<Course> chosen = new ArrayList<>();
        Set<Long> covered = new LinkedHashSet<>();
        BigDecimal hours = BigDecimal.ZERO;
        List<Course> sorted = candidates.stream()
                .sorted(Comparator.comparingInt((Course c) -> c.getDifficulty() == null ? 2 : c.getDifficulty())
                        .thenComparing(c -> c.getDurationHours() == null ? BigDecimal.ZERO : c.getDurationHours()))
                .toList();
        for (Course course : sorted) {
            if (chosen.size() >= MAX_COURSES) {
                break;
            }
            Long skillId = firstId(course.getSkillIds());
            if (skillId == null || covered.contains(skillId)) {
                continue;
            }
            BigDecimal duration = course.getDurationHours() == null ? BigDecimal.ZERO : course.getDurationHours();
            if (hours.add(duration).compareTo(MAX_HOURS) > 0) {
                continue;
            }
            chosen.add(course);
            covered.add(skillId);
            hours = hours.add(duration);
        }
        if (chosen.isEmpty()) {
            throw new BizException(2704, "课程库中没有覆盖这些短板的课程，请先补充课程");
        }

        String gapText = gaps.stream()
                .map(g -> skillNames.getOrDefault(g.skillId(), "技能") + "(需" + g.required() + "/现" + g.current() + ")")
                .collect(Collectors.joining("、"));

        LocalDate start = req.startDate() == null ? LocalDate.now() : req.startDate();
        int weeks = Math.max(1, hours.divide(HOURS_PER_WEEK, 0, RoundingMode.CEILING).intValue());

        LearningPathInstance instance = new LearningPathInstance();
        instance.setTemplateId(req.templateId());
        instance.setEmployeeId(req.employeeId());
        instance.setDeptId(employee.deptId());
        instance.setTargetPosition(target.getId());
        instance.setGapSkills(gapText);
        instance.setStartDate(start);
        instance.setEndDate(start.plusDays(weeks * 7L));
        instance.setProgress(BigDecimal.ZERO);
        instance.setStatus(1);
        instance.setGeneratedBy("AI");
        instanceMapper.insert(instance);

        int seq = 0;
        for (Course course : chosen) {
            seq++;
            LearningTask task = new LearningTask();
            task.setInstanceId(instance.getId());
            task.setCourseId(course.getId());
            task.setStageNo(course.getDifficulty() == null ? 1 : course.getDifficulty());
            task.setSeqNo(seq);
            task.setTaskStatus(0);
            taskMapper.insert(task);
        }

        return new GenerateResult(instance.getId(), chosen.size(),
                hours.setScale(1, RoundingMode.HALF_UP), gapText,
                "已生成 " + chosen.size() + " 门课程的学习路径，预计 " + weeks + " 周完成");
    }

    public List<InstanceVO> instances(Long employeeId, CurrentUser user) {
        // 只展示有目标岗位的有效路径；培育组占位记录（target_position 为空）仅用于转化率统计
        var wrapper = Wrappers.<LearningPathInstance>lambdaQuery()
                .isNotNull(LearningPathInstance::getTargetPosition)
                .orderByDesc(LearningPathInstance::getId);
        if (employeeId != null) {
            employeeService.get(employeeId, user);
            wrapper.eq(LearningPathInstance::getEmployeeId, employeeId);
        } else if (user.dataScope() != null && user.dataScope() == 3) {
            wrapper.eq(LearningPathInstance::getEmployeeId, user.employeeId());
        } else if (user.dataScope() != null && user.dataScope() != 1) {
            wrapper.eq(LearningPathInstance::getDeptId, user.deptId());
        }
        wrapper.last("LIMIT 50");
        List<LearningPathInstance> list = instanceMapper.selectList(wrapper);
        return list.stream().map(i -> toInstanceVO(i, false)).toList();
    }

    public InstanceVO detail(Long instanceId, CurrentUser user) {
        LearningPathInstance instance = requireInstance(instanceId);
        employeeService.get(instance.getEmployeeId(), user);
        return toInstanceVO(instance, true);
    }

    @Transactional
    public void completeTask(Long instanceId, Long taskId, BigDecimal score) {
        LearningTask task = taskMapper.selectById(taskId);
        if (task == null || !Objects.equals(task.getInstanceId(), instanceId)) {
            throw new BizException(2705, "任务不存在");
        }
        task.setTaskStatus(2);
        task.setScore(score);
        task.setFinishTime(LocalDateTime.now());
        taskMapper.updateById(task);

        List<LearningTask> tasks = taskMapper.selectList(
                Wrappers.<LearningTask>lambdaQuery().eq(LearningTask::getInstanceId, instanceId));
        long done = tasks.stream().filter(t -> t.getTaskStatus() != null && t.getTaskStatus() == 2).count();
        BigDecimal progress = BigDecimal.valueOf(done * 100.0 / tasks.size()).setScale(2, RoundingMode.HALF_UP);

        LearningPathInstance instance = new LearningPathInstance();
        instance.setId(instanceId);
        instance.setProgress(progress);
        instance.setStatus(done == tasks.size() ? 2 : 1);
        instanceMapper.updateById(instance);

        // 自动加课程学分（每 8 课时 = 1 学分），防重复插入
        if (task.getCourseId() != null) {
            long existing = creditRecordMapper.selectCount(Wrappers.<CreditRecord>lambdaQuery()
                    .eq(CreditRecord::getSourceType, "COURSE")
                    .eq(CreditRecord::getSourceId, taskId));
            if (existing == 0) {
                Course course = courseMapper.selectById(task.getCourseId());
                LearningPathInstance fullInstance = instanceMapper.selectById(instanceId);
                if (course != null && fullInstance != null) {
                    BigDecimal hours = course.getDurationHours() != null ? course.getDurationHours() : BigDecimal.ZERO;
                    BigDecimal earned = hours.divide(BigDecimal.valueOf(8), 1, RoundingMode.HALF_UP);
                    if (earned.compareTo(BigDecimal.ZERO) > 0) {
                        CreditRecord cr = new CreditRecord();
                        cr.setEmployeeId(fullInstance.getEmployeeId());
                        cr.setDeptId(fullInstance.getDeptId());
                        cr.setSourceType("COURSE");
                        cr.setSourceId(taskId);
                        cr.setCredit(earned);
                        cr.setYear(LocalDate.now().getYear());
                        cr.setReason("学习路径完成：" + course.getCourseName());
                        cr.setRecordDate(LocalDate.now());
                        creditRecordMapper.insert(cr);
                    }
                }
            }
        }
    }

    // ---------- 效果模拟 ----------

    @Transactional
    public EffectVO simulate(Long instanceId, BigDecimal joinRate, BigDecimal passRate, CurrentUser user) {
        LearningPathInstance instance = requireInstance(instanceId);
        EmployeeVO employee = employeeService.get(instance.getEmployeeId(), user);

        BigDecimal before = matchScore(employee.id(), instance.getTargetPosition());
        BigDecimal gain = joinRate.multiply(passRate)
                .divide(BigDecimal.valueOf(10000), 4, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(20));
        BigDecimal after = before.add(gain).min(BigDecimal.valueOf(100)).setScale(2, RoundingMode.HALF_UP);
        BigDecimal improve = after.subtract(before).setScale(2, RoundingMode.HALF_UP);

        TrainingEffect effect = new TrainingEffect();
        effect.setInstanceId(instanceId);
        effect.setEmployeeId(employee.id());
        effect.setDeptId(employee.deptId());
        effect.setJoinRate(joinRate);
        effect.setPassRate(passRate);
        effect.setScoreBefore(before);
        effect.setScoreAfter(after);
        effect.setImproveValue(improve);
        effect.setSimulateFlag(1);
        effectMapper.insert(effect);

        return new EffectVO(effect.getId(), instanceId, joinRate, passRate, before, after, improve, 1, effect.getCreateTime());
    }

    public List<EffectVO> effects(Long instanceId) {
        return effectMapper.selectList(Wrappers.<TrainingEffect>lambdaQuery()
                        .eq(TrainingEffect::getInstanceId, instanceId)
                        .orderByDesc(TrainingEffect::getId))
                .stream()
                .map(e -> new EffectVO(e.getId(), e.getInstanceId(), e.getJoinRate(), e.getPassRate(),
                        e.getScoreBefore(), e.getScoreAfter(), e.getImproveValue(), e.getSimulateFlag(), e.getCreateTime()))
                .toList();
    }

    // ---------- 内部 ----------

    private BigDecimal matchScore(Long employeeId, Long positionId) {
        Map<Long, Integer> targets = competencyTargets(positionId);
        if (targets.isEmpty()) {
            return BigDecimal.ZERO;
        }
        Map<Long, Integer> levels = employeeSkillMapper.selectList(
                        Wrappers.<EmployeeSkill>lambdaQuery().eq(EmployeeSkill::getEmployeeId, employeeId))
                .stream().collect(Collectors.toMap(EmployeeSkill::getSkillId, EmployeeSkill::getSkillLevel, (a, b) -> a));
        double sum = 0;
        for (var entry : targets.entrySet()) {
            int actual = levels.getOrDefault(entry.getKey(), 0);
            sum += Math.min(1.0, actual * 1.0 / entry.getValue());
        }
        return BigDecimal.valueOf(sum / targets.size() * 100).setScale(2, RoundingMode.HALF_UP);
    }

    /** 岗位胜任力；未配置时用同岗位员工高频技能推断（取前 5 个，要求等级 3）。 */
    private Map<Long, Integer> competencyTargets(Long positionId) {
        List<PositionCompetency> configured = competencyMapper.selectList(
                Wrappers.<PositionCompetency>lambdaQuery().eq(PositionCompetency::getPositionId, positionId));
        Map<Long, Integer> targets = new HashMap<>();
        if (!configured.isEmpty()) {
            for (PositionCompetency competency : configured) {
                targets.put(competency.getSkillId(),
                        competency.getRequiredLevel() == null ? 3 : competency.getRequiredLevel());
            }
            return targets;
        }
        List<Employee> peers = employeeMapper.selectList(Wrappers.<Employee>lambdaQuery()
                .eq(Employee::getPositionId, positionId)
                .eq(Employee::getStatus, 1));
        if (peers.isEmpty()) {
            return targets;
        }
        List<EmployeeSkill> skills = employeeSkillMapper.selectList(Wrappers.<EmployeeSkill>lambdaQuery()
                .in(EmployeeSkill::getEmployeeId, peers.stream().map(Employee::getId).toList()));
        Map<Long, Long> freq = skills.stream()
                .filter(s -> s.getSkillLevel() != null && s.getSkillLevel() >= 3)
                .collect(Collectors.groupingBy(EmployeeSkill::getSkillId, Collectors.counting()));
        freq.entrySet().stream()
                .sorted(Map.Entry.<Long, Long>comparingByValue().reversed())
                .limit(5)
                .forEach(e -> targets.put(e.getKey(), 3));
        return targets;
    }

    private LearningPathInstance requireInstance(Long id) {
        LearningPathInstance instance = instanceMapper.selectById(id);
        if (instance == null) {
            throw new BizException(2706, "学习路径不存在");
        }
        return instance;
    }

    private InstanceVO toInstanceVO(LearningPathInstance instance, boolean withTasks) {
        Map<Long, String> positionNames = positionMapper.selectList(null).stream()
                .collect(Collectors.toMap(Position::getId, Position::getPositionName));
        Map<Long, String> deptNames = departmentMapper.selectList(null).stream()
                .collect(Collectors.toMap(Department::getId, Department::getDeptName));
        Employee employee = employeeMapper.selectById(instance.getEmployeeId());

        List<TaskVO> tasks = List.of();
        if (withTasks) {
            Map<Long, Course> courses = courseMapper.selectList(null).stream()
                    .collect(Collectors.toMap(Course::getId, c -> c));
            tasks = taskMapper.selectList(Wrappers.<LearningTask>lambdaQuery()
                            .eq(LearningTask::getInstanceId, instance.getId())
                            .orderByAsc(LearningTask::getSeqNo))
                    .stream()
                    .map(t -> {
                        Course course = courses.get(t.getCourseId());
                        return new TaskVO(t.getId(), t.getStageNo(), t.getSeqNo(), t.getCourseId(),
                                course == null ? "已删除课程" : course.getCourseName(),
                                course == null ? null : course.getDifficulty(),
                                course == null ? null : course.getDurationHours(),
                                t.getTaskStatus(), t.getScore());
                    }).toList();
        }

        return new InstanceVO(instance.getId(), instance.getEmployeeId(),
                employee == null ? "已离职" : employee.getName(),
                deptNames.getOrDefault(instance.getDeptId(), ""),
                instance.getTargetPosition(),
                positionNames.getOrDefault(instance.getTargetPosition(), ""),
                instance.getGapSkills(), instance.getStartDate(), instance.getEndDate(),
                instance.getProgress(), instance.getStatus(), instance.getGeneratedBy(), tasks);
    }

    private NodeVO toNodeVO(LearningPathNode node, Course course) {
        return new NodeVO(node.getId(), node.getStageNo(), node.getStageName(), node.getCourseId(),
                course == null ? "已删除课程" : course.getCourseName(), node.getSeqNo(),
                course == null ? null : course.getDifficulty(),
                course == null ? null : course.getDurationHours(),
                node.getPreNodeIds(), node.getRequiredFlag(), node.getTargetSkills());
    }

    private Long firstId(String csv) {
        if (!StringUtils.hasText(csv)) {
            return null;
        }
        try {
            return Long.valueOf(csv.split(",")[0].trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private record Gap(Long skillId, int current, int required) {
    }
}

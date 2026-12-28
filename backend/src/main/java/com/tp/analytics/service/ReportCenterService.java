package com.tp.analytics.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.tp.analytics.dto.AnalyticsDtos.ReportTemplateVO;
import com.tp.analytics.dto.AnalyticsS2Dtos.ReportScheduleRequest;
import com.tp.analytics.dto.AnalyticsS2Dtos.ReportScheduleVO;
import com.tp.analytics.entity.ReportSchedule;
import com.tp.analytics.entity.ReportTemplate;
import com.tp.analytics.entity.SysOperationLog;
import com.tp.analytics.mapper.ReportScheduleMapper;
import com.tp.analytics.mapper.ReportTemplateMapper;
import com.tp.analytics.mapper.SysOperationLogMapper;
import com.tp.archive.entity.Department;
import com.tp.archive.mapper.DepartmentMapper;
import com.tp.common.BizException;
import com.tp.system.CurrentUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/** 报表中心：模板、生成实例、定时订阅与手动运行。 */
@Service
public class ReportCenterService {

    private final ReportScheduleMapper scheduleMapper;
    private final ReportTemplateMapper templateMapper;
    private final DepartmentMapper departmentMapper;
    private final SysOperationLogMapper operationLogMapper;
    private final AnalyticsService analyticsService;

    public ReportCenterService(ReportScheduleMapper scheduleMapper,
                               ReportTemplateMapper templateMapper,
                               DepartmentMapper departmentMapper,
                               SysOperationLogMapper operationLogMapper,
                               AnalyticsService analyticsService) {
        this.scheduleMapper = scheduleMapper;
        this.templateMapper = templateMapper;
        this.departmentMapper = departmentMapper;
        this.operationLogMapper = operationLogMapper;
        this.analyticsService = analyticsService;
    }

    public List<ReportTemplateVO> templates() {
        return analyticsService.templates();
    }

    public List<ReportScheduleVO> schedules(CurrentUser user) {
        var wrapper = Wrappers.<ReportSchedule>lambdaQuery().orderByDesc(ReportSchedule::getId);
        if (user.dataScope() != null && user.dataScope() != 1) {
            wrapper.eq(ReportSchedule::getDeptId, user.deptId());
        }
        List<ReportSchedule> rows = scheduleMapper.selectList(wrapper);
        Map<Long, String> templateNames = templateMapper.selectList(null).stream()
                .collect(Collectors.toMap(ReportTemplate::getId, ReportTemplate::getTemplateName, (a, b) -> a));
        Map<Long, String> deptNames = departmentMapper.selectList(null).stream()
                .collect(Collectors.toMap(Department::getId, Department::getDeptName, (a, b) -> a));
        return rows.stream().map(s -> new ReportScheduleVO(
                s.getId(), s.getScheduleName(), s.getTemplateId(),
                templateNames.getOrDefault(s.getTemplateId(), ""), s.getDeptId(),
                s.getDeptId() == null ? "全公司" : deptNames.getOrDefault(s.getDeptId(), ""),
                s.getCronExpr(), s.getRecipients(), s.getFileFormat(), s.getEnabled(),
                s.getLastRunTime(), s.getNextRunTime())).toList();
    }

    @Transactional
    public Long save(Long id, ReportScheduleRequest req, CurrentUser user) {
        ReportTemplate template = templateMapper.selectById(req.templateId());
        if (template == null) {
            throw new BizException(404, "报表模板不存在");
        }
        if (user.dataScope() != null && user.dataScope() != 1
                && req.deptId() != null && !Objects.equals(req.deptId(), user.deptId())) {
            throw new BizException(403, "只能订阅本部门报表");
        }
        ReportSchedule schedule = id == null ? new ReportSchedule() : requireSchedule(id, user);
        schedule.setScheduleName(req.scheduleName().trim());
        schedule.setTemplateId(req.templateId());
        schedule.setDeptId(req.deptId());
        schedule.setCronExpr(req.cronExpr().trim());
        schedule.setRecipients(req.recipients());
        schedule.setFileFormat(StringUtils.hasText(req.fileFormat()) ? req.fileFormat() : "EXCEL");
        schedule.setEnabled(req.enabled() == null ? 1 : req.enabled());
        schedule.setNextRunTime(LocalDateTime.now().plusDays(7));
        if (id == null) {
            schedule.setCreatorId(user.id());
            scheduleMapper.insert(schedule);
        } else {
            scheduleMapper.updateById(schedule);
        }
        return schedule.getId();
    }

    @Transactional
    public Long run(Long id, CurrentUser user) {
        ReportSchedule schedule = requireSchedule(id, user);
        String started = LocalDateTime.now().toString();
        try {
            Long instanceId = analyticsService.generateReport(schedule.getTemplateId(), user);
            schedule.setLastRunTime(LocalDateTime.now());
            schedule.setNextRunTime(LocalDateTime.now().plusDays(7));
            scheduleMapper.updateById(schedule);
            log(user, "RUN", "报表订阅", id, "POST", "/api/v1/analytics/report-schedules/" + id + "/run",
                    "templateId=" + schedule.getTemplateId(), "OK", 0);
            return instanceId;
        } catch (RuntimeException e) {
            log(user, "RUN", "报表订阅", id, "POST", "/api/v1/analytics/report-schedules/" + id + "/run",
                    started, "FAIL", 0);
            throw e;
        }
    }

    @Transactional
    public void delete(Long id, CurrentUser user) {
        requireSchedule(id, user);
        scheduleMapper.deleteById(id);
    }

    private ReportSchedule requireSchedule(Long id, CurrentUser user) {
        ReportSchedule schedule = scheduleMapper.selectById(id);
        if (schedule == null) {
            throw new BizException(404, "报表订阅不存在");
        }
        if (user.dataScope() != null && user.dataScope() != 1
                && !Objects.equals(user.deptId(), schedule.getDeptId())) {
            throw new BizException(403, "无权操作其他部门报表订阅");
        }
        return schedule;
    }

    private void log(CurrentUser user, String operation, String targetType, Long targetId,
                     String method, String path, String params, String result, int costMs) {
        SysOperationLog log = new SysOperationLog();
        log.setUserId(user.id());
        log.setDeptId(user.deptId());
        log.setModule("analytics");
        log.setOperation(operation);
        log.setTargetType(targetType);
        log.setTargetId(targetId);
        log.setMethod(method);
        log.setPath(path);
        log.setParams(params);
        log.setResult(result);
        log.setCostMs(costMs);
        log.setIp("127.0.0.1");
        log.setCreateTime(LocalDateTime.now());
        operationLogMapper.insert(log);
    }
}

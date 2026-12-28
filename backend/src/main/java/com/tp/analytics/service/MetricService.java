package com.tp.analytics.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.tp.analytics.dto.AnalyticsDtos.OverviewVO;
import com.tp.analytics.dto.MetricDtos.CalcRequest;
import com.tp.analytics.dto.MetricDtos.LineageBatchRequest;
import com.tp.analytics.dto.MetricDtos.LineageSaveRequest;
import com.tp.analytics.dto.MetricDtos.LineageVO;
import com.tp.analytics.dto.MetricDtos.MetricSaveRequest;
import com.tp.analytics.dto.MetricDtos.MetricSummary;
import com.tp.analytics.dto.MetricDtos.MetricVO;
import com.tp.analytics.dto.MetricDtos.SnapshotVO;
import com.tp.analytics.entity.MetricDef;
import com.tp.analytics.entity.MetricLineage;
import com.tp.analytics.entity.MetricSnapshot;
import com.tp.analytics.mapper.MetricDefMapper;
import com.tp.analytics.mapper.MetricLineageMapper;
import com.tp.analytics.mapper.MetricSnapshotMapper;
import com.tp.archive.entity.PerformanceRecord;
import com.tp.archive.entity.PotentialAssessment;
import com.tp.archive.mapper.PerformanceRecordMapper;
import com.tp.archive.mapper.PotentialAssessmentMapper;
import com.tp.common.BizException;
import com.tp.common.ScopeHelper;
import com.tp.promotion.entity.PromotionCase;
import com.tp.promotion.mapper.PromotionCaseMapper;
import com.tp.system.CurrentUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import static com.tp.common.CalcUtil.average;
import static com.tp.common.CalcUtil.percent;

/**
 * 指标中台：定义、快照、血缘。
 *
 * 快照口径复用 AnalyticsService.overview 的同一套算法，保证看板、报表、
 * Agent 与历史快照不会出现"同一个指标三个数"。
 */
@Service
public class MetricService {

    private final MetricDefMapper metricDefMapper;
    private final MetricSnapshotMapper snapshotMapper;
    private final MetricLineageMapper lineageMapper;
    private final AnalyticsService analyticsService;
    private final PerformanceRecordMapper performanceRecordMapper;
    private final PotentialAssessmentMapper potentialMapper;
    private final PromotionCaseMapper promotionCaseMapper;

    public MetricService(MetricDefMapper metricDefMapper,
                         MetricSnapshotMapper snapshotMapper,
                         MetricLineageMapper lineageMapper,
                         AnalyticsService analyticsService,
                         PerformanceRecordMapper performanceRecordMapper,
                         PotentialAssessmentMapper potentialMapper,
                         PromotionCaseMapper promotionCaseMapper) {
        this.metricDefMapper = metricDefMapper;
        this.snapshotMapper = snapshotMapper;
        this.lineageMapper = lineageMapper;
        this.analyticsService = analyticsService;
        this.performanceRecordMapper = performanceRecordMapper;
        this.potentialMapper = potentialMapper;
        this.promotionCaseMapper = promotionCaseMapper;
    }

    // ---------- 指标定义 ----------

    public List<MetricVO> list(String keyword, String group) {
        LambdaQueryWrapper<MetricDef> qw = Wrappers.lambdaQuery();
        if (StringUtils.hasText(keyword)) {
            qw.and(w -> w.like(MetricDef::getMetricCode, keyword).or()
                    .like(MetricDef::getMetricName, keyword));
        }
        if (StringUtils.hasText(group)) {
            qw.eq(MetricDef::getMetricGroup, group);
        }
        qw.orderByAsc(MetricDef::getSortNo).orderByAsc(MetricDef::getId);
        List<MetricDef> defs = metricDefMapper.selectList(qw);

        List<MetricSnapshot> snapshots = snapshotMapper.selectList(
                Wrappers.<MetricSnapshot>lambdaQuery().orderByDesc(MetricSnapshot::getCalcTime));
        Map<Long, MetricSnapshot> latest = new HashMap<>();
        Map<Long, Integer> countByMetric = new HashMap<>();
        for (MetricSnapshot snapshot : snapshots) {
            latest.putIfAbsent(snapshot.getMetricId(), snapshot);
            countByMetric.merge(snapshot.getMetricId(), 1, Integer::sum);
        }

        List<MetricLineage> lineages = lineageMapper.selectList(null);
        Map<Long, Integer> lineageCount = lineages.stream()
                .collect(Collectors.toMap(MetricLineage::getMetricId, l -> 1, Integer::sum));

        return defs.stream().map(def -> {
            MetricSnapshot snap = latest.get(def.getId());
            return new MetricVO(def.getId(), def.getMetricCode(), def.getMetricName(),
                    def.getMetricGroup(), def.getUnit(), def.getFormulaDesc(), def.getSourceTables(),
                    def.getScopeType(), def.getSortNo(), def.getEnabled(),
                    snap == null ? null : snap.getMetricValue(),
                    snap == null ? null : snap.getPeriod(),
                    snap == null ? null : snap.getCalcTime(),
                    countByMetric.getOrDefault(def.getId(), 0),
                    lineageCount.getOrDefault(def.getId(), 0));
        }).toList();
    }

    public MetricSummary summary() {
        List<MetricDef> defs = metricDefMapper.selectList(null);
        List<MetricSnapshot> snapshots = snapshotMapper.selectList(null);
        Set<Long> withSnapshot = snapshots.stream().map(MetricSnapshot::getMetricId).collect(Collectors.toSet());
        LocalDateTime lastCalc = snapshots.stream().map(MetricSnapshot::getCalcTime)
                .filter(Objects::nonNull).max(LocalDateTime::compareTo).orElse(null);
        int lineageCount = Math.toIntExact(lineageMapper.selectCount(null));
        return new MetricSummary(defs.size(),
                (int) defs.stream().filter(d -> d.getEnabled() != null && d.getEnabled() == 1).count(),
                withSnapshot.size(), lineageCount, lastCalc);
    }

    @Transactional
    public Long save(Long id, MetricSaveRequest req) {
        String code = req.metricCode().trim();
        LambdaQueryWrapper<MetricDef> dup = Wrappers.<MetricDef>lambdaQuery()
                .eq(MetricDef::getMetricCode, code);
        if (id != null) {
            dup.ne(MetricDef::getId, id);
        }
        if (metricDefMapper.selectCount(dup) > 0) {
            throw new BizException(1203, "指标编码已存在：" + code);
        }

        MetricDef def = new MetricDef();
        def.setMetricCode(code);
        def.setMetricName(req.metricName().trim());
        def.setMetricGroup(req.metricGroup().trim());
        def.setUnit(req.unit());
        def.setFormulaDesc(req.formulaDesc());
        def.setSourceTables(req.sourceTables());
        def.setScopeType(req.scopeType() == null ? 2 : req.scopeType());
        def.setSortNo(req.sortNo() == null ? 0 : req.sortNo());
        def.setEnabled(req.enabled() == null ? 1 : req.enabled());

        if (id == null) {
            metricDefMapper.insert(def);
            return def.getId();
        }
        MetricDef exist = require(id);
        def.setId(exist.getId());
        metricDefMapper.updateById(def);
        return id;
    }

    // ---------- 快照 ----------

    public List<SnapshotVO> snapshots(Long metricId) {
        require(metricId);
        return snapshotMapper.selectList(Wrappers.<MetricSnapshot>lambdaQuery()
                        .eq(MetricSnapshot::getMetricId, metricId)
                        .orderByDesc(MetricSnapshot::getCalcTime))
                .stream()
                .map(s -> new SnapshotVO(s.getId(), s.getPeriod(), s.getDeptId(), s.getMetricValue(),
                        s.getCalcTime(), s.getSourceDesc()))
                .toList();
    }

    @Transactional
    public SnapshotVO calculate(Long metricId, CalcRequest req, CurrentUser user) {
        MetricDef def = require(metricId);
        String period = req.period().trim();
        if (!period.matches("\\d{4}-(0[1-9]|1[0-2])")) {
            throw new BizException(1204, "周期格式应为 yyyy-MM");
        }
        BigDecimal value = calcValue(def, period, user);

        MetricSnapshot snapshot = snapshotMapper.selectOne(Wrappers.<MetricSnapshot>lambdaQuery()
                .eq(MetricSnapshot::getMetricId, metricId)
                .eq(MetricSnapshot::getDeptId, 0L)
                .eq(MetricSnapshot::getPeriod, period));
        boolean insert = snapshot == null;
        if (insert) {
            snapshot = new MetricSnapshot();
            snapshot.setMetricId(metricId);
            snapshot.setMetricCode(def.getMetricCode());
            snapshot.setDeptId(0L);
            snapshot.setPeriod(period);
        }
        snapshot.setMetricValue(value);
        snapshot.setCalcTime(LocalDateTime.now());
        snapshot.setCalcBy(user.id());
        snapshot.setSourceDesc("按指标口径实时计算");
        if (insert) {
            snapshotMapper.insert(snapshot);
        } else {
            snapshotMapper.updateById(snapshot);
        }
        return new SnapshotVO(snapshot.getId(), snapshot.getPeriod(), snapshot.getDeptId(),
                snapshot.getMetricValue(), snapshot.getCalcTime(), snapshot.getSourceDesc());
    }

    private BigDecimal calcValue(MetricDef def, String period, CurrentUser user) {
        OverviewVO overview = analyticsService.overview(user);
        Map<String, Object> metrics = overview.metrics();
        return switch (def.getMetricCode()) {
            case "churn_rate" -> number(metrics.get("churnRate"));
            case "hire_rate" -> number(metrics.get("hireRate"));
            case "team_integrity" -> number(metrics.get("teamIntegrity"));
            case "reserve_adequacy" -> number(metrics.get("reserveAdequacy"));
            case "high_risk_ratio" -> number(metrics.get("highRiskRatio"));
            case "promotion_rate" -> promotionRate(period, metrics, user);
            case "avg_perf" -> avgPerformance(user);
            case "avg_potential" -> avgPotential(user);
            default -> throw new BizException(1205,
                    "指标 " + def.getMetricCode() + " 暂未配置快照口径，请先维护公式与来源");
        };
    }

    /** 晋升率：当年晋升通过案例数 / 在职人数。 */
    private BigDecimal promotionRate(String period, Map<String, Object> metrics, CurrentUser user) {
        Integer scope = user.dataScope();
        if (scope != null && scope == 3) {
            return BigDecimal.ZERO;
        }
        int year = Integer.parseInt(period.substring(0, 4));
        LambdaQueryWrapper<PromotionCase> qw = Wrappers.<PromotionCase>lambdaQuery()
                .eq(PromotionCase::getDecisionYear, year)
                .eq(PromotionCase::getDecisionResult, "PROMOTED");
        if (scope != null && scope == 2) {
            qw.eq(PromotionCase::getDeptId, user.deptId());
        }
        long promoted = promotionCaseMapper.selectCount(qw);
        long active = ((Number) metrics.getOrDefault("activeCount", 0)).longValue();
        return percent(promoted, active);
    }

    /** 平均绩效：取该范围内最新绩效年度的平均分。 */
    private BigDecimal avgPerformance(CurrentUser user) {
        Integer year = latestYear(true, user);
        if (year == null) {
            return BigDecimal.ZERO;
        }
        LambdaQueryWrapper<PerformanceRecord> qw = Wrappers.<PerformanceRecord>lambdaQuery()
                .eq(PerformanceRecord::getPerfYear, year);
        ScopeHelper.apply(qw, PerformanceRecord::getDeptId, PerformanceRecord::getEmployeeId, user);
        List<PerformanceRecord> rows = performanceRecordMapper.selectList(qw);
        return average(rows.stream().map(PerformanceRecord::getScore).filter(Objects::nonNull).toList());
    }

    /** 平均潜力：取该范围内最新评估年度的平均分。 */
    private BigDecimal avgPotential(CurrentUser user) {
        Integer year = latestYear(false, user);
        if (year == null) {
            return BigDecimal.ZERO;
        }
        LambdaQueryWrapper<PotentialAssessment> qw = Wrappers.<PotentialAssessment>lambdaQuery()
                .eq(PotentialAssessment::getAssessYear, year);
        ScopeHelper.apply(qw, PotentialAssessment::getDeptId, PotentialAssessment::getEmployeeId, user);
        List<PotentialAssessment> rows = potentialMapper.selectList(qw);
        return average(rows.stream().map(PotentialAssessment::getTotalScore).filter(Objects::nonNull).toList());
    }

    private Integer latestYear(boolean performance, CurrentUser user) {
        if (performance) {
            LambdaQueryWrapper<PerformanceRecord> qw = Wrappers.lambdaQuery();
            ScopeHelper.apply(qw, PerformanceRecord::getDeptId, PerformanceRecord::getEmployeeId, user);
            qw.orderByDesc(PerformanceRecord::getPerfYear).last("LIMIT 1");
            PerformanceRecord row = performanceRecordMapper.selectOne(qw);
            return row == null ? null : row.getPerfYear();
        }
        LambdaQueryWrapper<PotentialAssessment> qw = Wrappers.lambdaQuery();
        ScopeHelper.apply(qw, PotentialAssessment::getDeptId, PotentialAssessment::getEmployeeId, user);
        qw.orderByDesc(PotentialAssessment::getAssessYear).last("LIMIT 1");
        PotentialAssessment row = potentialMapper.selectOne(qw);
        return row == null ? null : row.getAssessYear();
    }

    // ---------- 血缘 ----------

    public List<LineageVO> lineage(Long metricId) {
        require(metricId);
        return lineageMapper.selectList(Wrappers.<MetricLineage>lambdaQuery()
                        .eq(MetricLineage::getMetricId, metricId)
                        .orderByAsc(MetricLineage::getSeqNo))
                .stream()
                .map(l -> new LineageVO(l.getId(), l.getSeqNo(), l.getSourceTable(),
                        l.getSourceField(), l.getTransformDesc()))
                .toList();
    }

    @Transactional
    public void saveLineage(Long metricId, LineageBatchRequest req) {
        MetricDef def = require(metricId);
        lineageMapper.deleteByMetricId(metricId);
        if (req == null || req.items() == null) {
            return;
        }
        int seq = 1;
        for (LineageSaveRequest item : req.items()) {
            if (item == null || !StringUtils.hasText(item.sourceTable())) {
                continue;
            }
            MetricLineage row = new MetricLineage();
            row.setMetricId(metricId);
            row.setMetricCode(def.getMetricCode());
            row.setSeqNo(item.seqNo() == null ? seq : item.seqNo());
            row.setSourceTable(item.sourceTable().trim());
            row.setSourceField(item.sourceField());
            row.setTransformDesc(item.transformDesc());
            lineageMapper.insert(row);
            seq++;
        }
    }

    // ---------- 工具 ----------

    private MetricDef require(Long id) {
        MetricDef def = metricDefMapper.selectById(id);
        if (def == null) {
            throw new BizException(1201, "指标不存在");
        }
        return def;
    }

    private BigDecimal number(Object value) {
        if (value == null) {
            return BigDecimal.ZERO;
        }
        if (value instanceof BigDecimal decimal) {
            return decimal.setScale(2, RoundingMode.HALF_UP);
        }
        return new BigDecimal(value.toString()).setScale(2, RoundingMode.HALF_UP);
    }
}

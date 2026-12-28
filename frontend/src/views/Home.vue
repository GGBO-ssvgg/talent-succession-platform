<script setup lang="ts">
import { computed, nextTick, onMounted, ref } from 'vue'
import * as echarts from 'echarts'
import { ElMessage } from 'element-plus'
import { getEmployee, type EmployeeVO } from '@/api/archive'
import {
  downloadReport,
  generateReport,
  getOverview,
  listModelLogs,
  listReportTemplates,
  listReports,
  runForecast,
  type ForecastPoint,
  type ModelLogVO,
  type OverviewVO,
  type ReportInstanceVO,
  type ReportTemplateVO,
} from '@/api/analytics'
import { listWarnings, type ChurnWarningVO } from '@/api/churn'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()

// 员工自助视角：没有员工列表权限时，总览改为个人视图
const isSelfService = computed(() => !auth.can('employee:list'))
const canDashboard = computed(() => auth.can('dashboard:view'))
const canChurn = computed(() => auth.can('churn:list'))
const canReports = computed(() => auth.can('report:manage') || auth.can('modellog:view'))

const profile = ref<EmployeeVO | null>(null)
const overview = ref<OverviewVO | null>(null)
const forecast = ref<ForecastPoint[]>([])
const warnings = ref<ChurnWarningVO[]>([])
const loading = ref(false)

const roleLabel = computed(() => {
  const roles = auth.user?.roles || []
  if (roles.includes('ADMIN')) return '系统管理员'
  if (roles.includes('DEPT_MANAGER')) return '部门主管'
  return '普通员工'
})

const statusLabel: Record<number, string> = { 1: '在职', 2: '试用', 3: '离职' }
const warnStatus: Record<number, { text: string; type: 'danger' | 'warning' | 'success' | 'info' }> = {
  0: { text: '待处理', type: 'danger' },
  1: { text: '跟进中', type: 'warning' },
  2: { text: '已解除', type: 'success' },
  3: { text: '误报', type: 'info' },
}

const selfStats = computed(() => {
  if (!profile.value) return []
  return [
    { label: '所属部门', value: profile.value.deptName || '—', unit: '' },
    { label: '当前岗位', value: profile.value.positionName || '—', unit: '' },
    { label: '司龄', value: String(profile.value.workYears ?? '—'), unit: '年' },
    { label: '在职状态', value: statusLabel[profile.value.status] || '—', unit: '' },
  ]
})

const cards = computed(() => {
  const m = overview.value?.metrics || {}
  return [
    { label: '在职员工', value: String(m.activeCount ?? '—'), unit: '人' },
    { label: '关键岗位', value: String(m.keyPositionCount ?? '—'), unit: '个' },
    { label: '梯队完整度', value: String(m.teamIntegrity ?? '—'), unit: '%' },
    { label: '储备充足率', value: String(m.reserveAdequacy ?? '—'), unit: '%' },
    { label: '高危流失预警', value: String(m.highWarningCount ?? '—'), unit: '条' },
    { label: '流失率', value: String(m.churnRate ?? '—'), unit: '%' },
  ]
})

const reserve = computed(() => {
  const m = overview.value?.metrics || {}
  return {
    keyPositions: m.keyPositionCount ?? 0,
    integrity: m.teamIntegrity ?? 0,
    adequacy: m.reserveAdequacy ?? 0,
    highRisk: m.highRiskRatio ?? 0,
    highWarning: m.highWarningCount ?? 0,
  }
})

// ---------- 图表 ----------
const deptChart = ref<HTMLDivElement>()
const riskChart = ref<HTMLDivElement>()
const trendChart = ref<HTMLDivElement>()
let charts: echarts.ECharts[] = []

function renderCharts() {
  charts.forEach((c) => c.dispose())
  charts = []

  if (deptChart.value && overview.value) {
    const chart = echarts.init(deptChart.value)
    const rows = overview.value.deptCompare
    chart.setOption({
      tooltip: { trigger: 'axis' },
      legend: { data: ['在职人数', '平均绩效'], bottom: 0 },
      grid: { left: 40, right: 40, top: 20, bottom: 48 },
      xAxis: {
        type: 'category',
        data: rows.map((r) => r.deptName),
        axisLabel: { interval: 0, rotate: 0, color: '#6b7280', fontSize: 11, margin: 8, hideOverlap: true },
      },
      yAxis: [
        { type: 'value', name: '人', splitLine: { lineStyle: { color: '#f0f2f7' } } },
        { type: 'value', name: '分', max: 100, splitLine: { show: false } },
      ],
      series: [
        { name: '在职人数', type: 'bar', data: rows.map((r) => r.headcount), itemStyle: { color: '#3b6ef5' }, barWidth: 18 },
        { name: '平均绩效', type: 'line', yAxisIndex: 1, data: rows.map((r) => r.avgPerf), itemStyle: { color: '#f59e0b' }, smooth: true },
      ],
    })
    charts.push(chart)
  }

  if (riskChart.value && overview.value) {
    const chart = echarts.init(riskChart.value)
    chart.setOption({
      tooltip: { trigger: 'item', formatter: '{b}: {c} 个（{d}%）' },
      legend: { bottom: 0 },
      series: [
        {
          type: 'pie',
          radius: ['32%', '48%'],
          center: ['50%', '45%'],
          data: overview.value.riskDist.map((r) => ({ name: r.label, value: r.count })),
          label: { position: 'inside', formatter: '{c}', fontSize: 12, color: '#fff' },
        },
      ],
      color: ['#dc2626', '#f59e0b', '#16a34a'],
    })
    charts.push(chart)
  }

  if (trendChart.value) {
    const chart = echarts.init(trendChart.value)
    const periods = Array.from(new Set(forecast.value.map((p) => p.period))).sort()
    const pick = (code: string, isForecast: boolean) =>
      periods.map((p) => {
        const hit = forecast.value.find((x) => x.period === p && x.metricCode === code && x.forecast === isForecast)
        return hit ? hit.value : null
      })
    const inflow = pick('INFLOW', false)
    const outflowActual = pick('OUTFLOW', false)
    const outflowForecast = pick('OUTFLOW', true)
    // 让预测虚线与最后一个实际点连起来，避免出现断层
    const lastActual = outflowActual.reduce<number>((acc, v, i) => (v == null ? acc : i), -1)
    if (lastActual >= 0) {
      for (let i = 0; i <= lastActual; i++) {
        outflowForecast[i] = outflowActual[i]
      }
    }
    chart.setOption({
      tooltip: { trigger: 'axis' },
      legend: { data: ['入职（实际）', '流出（实际）', '流出（预测）'], bottom: 0 },
      grid: { left: 40, right: 20, top: 20, bottom: 45 },
      xAxis: { type: 'category', data: periods, axisLabel: { color: '#6b7280', hideOverlap: true } },
      yAxis: { type: 'value', splitLine: { lineStyle: { color: '#f0f2f7' } } },
      series: [
        {
          name: '入职（实际）',
          type: 'line',
          data: inflow,
          smooth: true,
          itemStyle: { color: '#3b6ef5' },
          areaStyle: { color: 'rgba(59,110,245,0.12)' },
        },
        {
          name: '流出（实际）',
          type: 'line',
          data: outflowActual,
          smooth: true,
          itemStyle: { color: '#f97316' },
        },
        {
          name: '流出（预测）',
          type: 'line',
          data: outflowForecast,
          smooth: true,
          lineStyle: { type: 'dashed' },
          itemStyle: { color: '#f97316' },
        },
      ],
    })
    charts.push(chart)
  }
}

async function loadDashboard() {
  loading.value = true
  try {
    const [data, points] = await Promise.all([getOverview(), runForecast()])
    overview.value = data
    forecast.value = points
    if (canChurn.value) {
      const all = await listWarnings({ level: 3 })
      warnings.value = all
        .filter((w) => w.handleStatus === 0 || w.handleStatus === 1)
        .sort((a, b) => b.riskScore - a.riskScore)
        .slice(0, 8)
    }
    await nextTick()
    renderCharts()
  } finally {
    loading.value = false
  }
}

// ---------- 报表与模型日志 ----------
const templates = ref<ReportTemplateVO[]>([])
const logs = ref<ModelLogVO[]>([])
const reports = ref<ReportInstanceVO[]>([])

async function loadReports() {
  if (auth.can('report:manage')) {
    templates.value = await listReportTemplates()
    reports.value = await listReports()
  }
  if (auth.can('modellog:view')) {
    logs.value = await listModelLogs()
  }
}

async function generate(id: number) {
  const instanceId = await generateReport(id)
  ElMessage.success('报表已生成，开始下载')
  await downloadReport(instanceId)
  reports.value = await listReports()
}

async function downloadHistory(row: ReportInstanceVO) {
  await downloadReport(row.id, `${row.templateName}.xlsx`)
}

onMounted(async () => {
  if (isSelfService.value) {
    const id = auth.user?.employeeId
    if (!id) return
    try {
      profile.value = await getEmployee(id)
    } catch {
      profile.value = null
    }
    return
  }
  if (canDashboard.value) {
    await loadDashboard()
  }
  if (canReports.value) {
    await loadReports()
  }
})
</script>

<template>
  <div class="page">
    <div class="page-eyebrow">{{ isSelfService ? 'My Overview' : 'Talent Overview' }}</div>
    <h2 class="page-title">{{ isSelfService ? '我的概览' : '人才梯队总览' }}</h2>
    <p class="page-sub">{{ auth.user?.realName }}（{{ roleLabel }}）· {{ auth.scopeLabel }}</p>

    <!-- 员工自助：个人视图 -->
    <div v-if="isSelfService" class="card-grid">
      <div v-for="s in selfStats" :key="s.label" class="stat compact">
        <div class="label">{{ s.label }}</div>
        <div class="value">{{ s.value }}<span class="unit">{{ s.unit }}</span></div>
      </div>
    </div>

    <!-- 管理视图：梯队健康度 + 流失预警 -->
    <div v-else-if="canDashboard" v-loading="loading">
      <div class="top-grid">
        <div class="card-grid">
          <div v-for="c in cards" :key="c.label" class="stat">
            <div class="label">{{ c.label }}</div>
            <div class="value">{{ c.value }}<span class="unit">{{ c.unit }}</span></div>
          </div>
        </div>

        <div class="chart-box pie-box">
          <div class="chart-title">关键岗位风险分布</div>
          <div ref="riskChart" class="chart pie"></div>
        </div>
      </div>

      <div class="chart-box">
        <div class="chart-title">部门人数与平均绩效</div>
        <div ref="deptChart" class="chart tall"></div>
      </div>

      <div class="grid-2">
        <div class="tp-card block">
          <div class="block-head">
            <span class="chart-title">梯队储备情况</span>
            <router-link class="more" to="/succession">查看关键岗位 →</router-link>
          </div>
          <div class="reserve-row">
            <span>关键岗位</span>
            <b>{{ reserve.keyPositions }} 个</b>
          </div>
          <div class="bar-row">
            <div class="bar-label"><span>梯队完整度</span><b>{{ reserve.integrity }}%</b></div>
            <el-progress :percentage="Number(reserve.integrity)" :stroke-width="8" color="#3b6ef5" />
            <div class="hint">已有继任候选池的关键岗位占比</div>
          </div>
          <div class="bar-row">
            <div class="bar-label"><span>储备充足率</span><b>{{ reserve.adequacy }}%</b></div>
            <el-progress :percentage="Number(reserve.adequacy)" :stroke-width="8" color="#16a34a" />
            <div class="hint">一年内可接班人数达到储备要求的岗位占比</div>
          </div>
          <div class="bar-row">
            <div class="bar-label"><span>高危岗位占比</span><b>{{ reserve.highRisk }}%</b></div>
            <el-progress :percentage="Number(reserve.highRisk)" :stroke-width="8" color="#dc2626" />
            <div class="hint">最新风险评估为高风险的岗位占比</div>
          </div>
        </div>

        <div class="tp-card block">
          <div class="block-head">
            <span class="chart-title">高危流失预警（未闭环 {{ reserve.highWarning }} 条）</span>
            <router-link v-if="canChurn" class="more" to="/succession/churn">查看全部 →</router-link>
          </div>
          <el-table v-if="warnings.length" :data="warnings" size="small" class="warn-table">
            <el-table-column prop="employeeName" label="员工" width="82" />
            <el-table-column prop="deptName" label="部门" width="96" show-overflow-tooltip />
            <el-table-column prop="riskScore" label="风险分" width="70" align="center" />
            <el-table-column prop="triggerDesc" label="命中依据" min-width="150" show-overflow-tooltip />
            <el-table-column label="状态" width="82" align="center">
              <template #default="{ row }">
                <el-tag size="small" :type="warnStatus[row.handleStatus]?.type">
                  {{ warnStatus[row.handleStatus]?.text || '—' }}
                </el-tag>
              </template>
            </el-table-column>
          </el-table>
          <div v-else class="hint" style="margin-top: 16px">当前没有未闭环的高危预警</div>
        </div>
      </div>

      <div class="chart-box">
        <div class="chart-title">人才流动趋势（虚线为预测）</div>
        <div ref="trendChart" class="chart"></div>
      </div>
    </div>

    <div v-else class="hint" style="margin-top: 12px">
      当前账号无可查看的仪表盘权限，可直接从左侧菜单进入业务模块。
    </div>

    <!-- 报表与模型日志 -->
    <template v-if="!isSelfService && canReports">
      <div v-if="templates.length" class="tp-card" style="margin-top: 16px">
        <div class="chart-title">报表模板</div>
        <el-table :data="templates" size="small">
          <el-table-column prop="templateName" label="模板" width="180" />
          <el-table-column prop="bizModule" label="模块" width="120" />
          <el-table-column prop="description" label="说明" min-width="280" />
          <el-table-column label="操作" width="140">
            <template #default="{ row }">
              <el-button v-if="auth.can('report:manage')" link type="primary" @click="generate(row.id)">
                生成并下载
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>

      <div v-if="reports.length" class="tp-card" style="margin-top: 16px">
        <div class="chart-title">报表历史</div>
        <el-table :data="reports" size="small">
          <el-table-column prop="templateName" label="报表" width="180" />
          <el-table-column prop="fileFormat" label="格式" width="90" />
          <el-table-column prop="generateTime" label="生成时间" width="180" />
          <el-table-column label="耗时" width="90">
            <template #default="{ row }">{{ row.costMs ? `${row.costMs} ms` : '-' }}</template>
          </el-table-column>
          <el-table-column label="状态" width="90">
            <template #default="{ row }">
              <el-tag size="small" :type="row.status === 1 ? 'success' : 'danger'">
                {{ row.status === 1 ? '成功' : '失败' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="100">
            <template #default="{ row }">
              <el-button v-if="row.status === 1" link type="primary" @click="downloadHistory(row)">
                下载
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>

      <div v-if="logs.length" class="tp-card" style="margin-top: 16px">
        <div class="chart-title">模型训练与迭代日志</div>
        <el-table :data="logs" size="small">
          <el-table-column prop="modelName" label="模型" width="150" />
          <el-table-column prop="trainType" label="类型" width="100" />
          <el-table-column prop="version" label="版本" width="80" />
          <el-table-column prop="accuracy" label="指标" width="90" />
          <el-table-column prop="datasetSize" label="样本" width="90" />
          <el-table-column prop="trainTime" label="训练时间" width="180" />
          <el-table-column prop="remark" label="说明" min-width="260" show-overflow-tooltip />
        </el-table>
      </div>
    </template>
  </div>
</template>

<style scoped>
.card-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  grid-auto-rows: 1fr;
  gap: 12px;
}

.stat {
  background: #fff;
  border: 1px solid var(--tp-line);
  border-radius: 10px;
  padding: 12px 16px;
}

.stat .label {
  font-size: 13px;
  color: var(--tp-sub);
  white-space: nowrap;
}

.stat .value {
  font-size: 24px;
  font-weight: 700;
  margin-top: 4px;
}

.stat .unit {
  font-size: 12px;
  color: var(--tp-sub);
  font-weight: 400;
  margin-left: 4px;
}

.stat.compact .value {
  font-size: 18px;
  letter-spacing: -0.2px;
}

.top-grid {
  display: grid;
  grid-template-columns: 2fr 1fr;
  gap: 16px;
  align-items: stretch;
}

.chart-box {
  border: 1px solid var(--tp-line);
  border-radius: 10px;
  padding: 12px 14px;
  background: #fff;
  margin-top: 16px;
}

.pie-box {
  margin-top: 0;
  display: flex;
  flex-direction: column;
}

.pie-box .chart.pie {
  flex: 1;
  height: auto;
  min-height: 200px;
}

.chart-title {
  font-size: 13px;
  font-weight: 600;
}

.chart {
  height: 240px;
  margin-top: 8px;
}

.chart.tall {
  height: 280px;
}

.block {
  margin-top: 16px;
}

.block-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 10px;
}

.more {
  font-size: 12px;
  color: var(--tp-primary);
  text-decoration: none;
}

.reserve-row {
  display: flex;
  justify-content: space-between;
  font-size: 13px;
  padding: 8px 0 10px;
  border-bottom: 1px dashed var(--tp-line);
}

.bar-row {
  margin-top: 14px;
}

.bar-label {
  display: flex;
  justify-content: space-between;
  font-size: 13px;
  margin-bottom: 6px;
}

.hint {
  font-size: 12px;
  color: var(--tp-sub);
  line-height: 1.7;
}

.grid-2 {
  display: grid;
  grid-template-columns: 1fr 1.25fr;
  gap: 14px;
}

.warn-table :deep(.el-tag) {
  border-radius: 4px;
}

@media (max-width: 1100px) {
  .top-grid,
  .grid-2 {
    grid-template-columns: 1fr;
  }
}
</style>

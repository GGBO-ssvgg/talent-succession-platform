<script setup lang="ts">
import { computed, nextTick, onMounted, ref } from 'vue'
import * as echarts from 'echarts'
import {
  getTrainingBoard,
  type CreditSource,
  type TrainingProgramRow,
  type TrainingVO,
} from '@/api/analyticsS2'

const loading = ref(false)
const data = ref<TrainingVO | null>(null)
const creditYear = ref<number>()
const deptId = ref<number>()
const creditChart = ref<HTMLDivElement>()
const roiChart = ref<HTMLDivElement>()
const trendChart = ref<HTMLDivElement>()
let charts: echarts.ECharts[] = []

const statusMap: Record<number, string> = { 0: '策划', 1: '报名中', 2: '进行中', 3: '已结项', 4: '已取消' }

const roiRows = computed(() => (data.value?.programs || []).filter((p) => p.avgRoi > 0))
const hasCredit = computed(() => (data.value?.creditDist || []).length > 0)
const hasTrend = computed(() => (data.value?.monthlyTrend || []).length > 0)

type SortKey = 'enrolled' | 'attendanceRate' | 'avgRoi' | 'actualCostPerPerson'
const page = ref(1)
const pageSize = 20
const sortKey = ref<SortKey | null>(null)
const sortOrder = ref<'asc' | 'desc' | null>(null)
const detailVisible = ref(false)
const detailRow = ref<TrainingProgramRow | null>(null)

const sortedPrograms = computed(() => {
  const rows = [...(data.value?.programs || [])]
  if (!sortKey.value || !sortOrder.value) return rows
  const key = sortKey.value
  rows.sort((a, b) => {
    const diff = Number(a[key]) - Number(b[key])
    return sortOrder.value === 'asc' ? diff : -diff
  })
  return rows
})
const pagedPrograms = computed(() => {
  const start = (page.value - 1) * pageSize
  return sortedPrograms.value.slice(start, start + pageSize)
})

function handleSort({ prop, order }: { prop: string; order: 'ascending' | 'descending' | null }) {
  sortKey.value = order ? (prop as SortKey) : null
  sortOrder.value = order === 'ascending' ? 'asc' : order === 'descending' ? 'desc' : null
}

function openDetail(row: TrainingProgramRow) {
  detailRow.value = row
  detailVisible.value = true
}

async function load() {
  loading.value = true
  try {
    const d = await getTrainingBoard({
      year: creditYear.value,
      deptId: deptId.value || undefined,
    })
    data.value = d
    if (creditYear.value === undefined) creditYear.value = d.creditYear
    page.value = 1
    await nextTick()
    render()
  } finally {
    loading.value = false
  }
}

function render() {
  charts.forEach((c) => c.dispose())
  charts = []
  const d = data.value
  if (!d) return

  if (creditChart.value) {
    const chart = echarts.init(creditChart.value)
    chart.setOption({
      tooltip: { trigger: 'item', formatter: '{b}: {c} 分（{d}%）' },
      legend: { bottom: 0 },
      series: [{
        type: 'pie',
        radius: ['34%', '52%'],
        center: ['50%', '44%'],
        data: d.creditDist.map((i: CreditSource) => ({ name: i.name, value: i.credit })),
        label: { position: 'inside', formatter: '{c}', fontSize: 11, color: '#fff' },
      }],
      color: ['#3b6ef5', '#0891b2', '#16a34a', '#f59e0b'],
    })
    charts.push(chart)
  }

  if (roiChart.value) {
    const rows = roiRows.value
    const chart = echarts.init(roiChart.value)
    chart.setOption({
      tooltip: {
        trigger: 'axis',
        formatter: (params: unknown) => {
          const list = Array.isArray(params) ? params : [params]
          const item = list[0] as { name?: string; value?: number } | undefined
          return item ? `${item.name}<br/>项目平均 ROI：${item.value}%` : ''
        },
      },
      grid: { left: 40, right: 20, top: 20, bottom: 45 },
      xAxis: {
        type: 'category',
        data: rows.map((p) => p.programName),
        axisLabel: { fontSize: 11, interval: 0, width: 64, overflow: 'truncate' },
      },
      yAxis: { type: 'value', name: '%', splitLine: { lineStyle: { color: '#f0f2f7' } } },
      series: [{ type: 'bar', data: rows.map((p) => p.avgRoi), itemStyle: { color: '#16a34a' }, barWidth: 18 }],
    })
    charts.push(chart)
  }

  if (trendChart.value) {
    const chart = echarts.init(trendChart.value)
    chart.setOption({
      tooltip: { trigger: 'axis', formatter: '{b} 完成：{c} 人次' },
      grid: { left: 44, right: 20, top: 20, bottom: 28 },
      xAxis: { type: 'category', data: d.monthlyTrend.map((p) => p.month), axisLabel: { fontSize: 11 } },
      yAxis: {
        type: 'value',
        splitLine: { lineStyle: { color: '#f0f2f7' } },
        axisLabel: { fontSize: 10 },
      },
      series: [{ type: 'bar', data: d.monthlyTrend.map((p) => p.completed), itemStyle: { color: '#3b6ef5' }, barWidth: 26 }],
    })
    charts.push(chart)
  }
}

onMounted(load)
</script>

<template>
  <div class="page" v-loading="loading">
    <div class="page-eyebrow">Training Efficiency</div>
    <h2 class="page-title">培训效能</h2>
    <p class="page-sub">项目运营、完成率、出勤率、柯氏四级与 ROI；学分结构反映年度学习投入。</p>

    <div class="filter-bar">
      <el-select
        v-if="(data?.deptOptions?.length || 0) > 1"
        v-model="deptId"
        placeholder="全部部门"
        clearable
        size="small"
        style="width: 160px"
        @change="load"
      >
        <el-option v-for="d in data?.deptOptions || []" :key="d.id" :label="d.name" :value="d.id" />
      </el-select>
      <span class="filter-label">学分年度</span>
      <el-select v-model="creditYear" size="small" style="width: 112px" @change="load">
        <el-option v-for="y in data?.creditYears || []" :key="y" :label="`${y} 年`" :value="y" />
      </el-select>
      <span class="as-of">数据截至 {{ data?.asOf || '—' }}</span>
      <div class="filter-spacer" />
      <el-button size="small" @click="load">刷新</el-button>
    </div>

    <div class="stat-grid">
      <div v-for="k in data?.kpis || []" :key="k.code" class="stat-card">
        <div class="stat-label">{{ k.label }}</div>
        <div class="stat-value">{{ k.value }}<span class="unit">{{ k.unit }}</span></div>
        <div class="stat-hint">{{ k.hint }}</div>
      </div>
    </div>

    <div class="chart-grid">
      <div class="chart-box wide">
        <div class="chart-title">项目 ROI（{{ roiRows.length }} 个有评估项目）</div>
        <div v-if="roiRows.length" ref="roiChart" class="chart-canvas" />
        <div v-else class="chart-empty">暂无已结项项目的评估记录</div>
      </div>
      <div class="chart-box">
        <div class="chart-title">年度学分来源（{{ data?.creditYear }} 年）</div>
        <div v-if="hasCredit" ref="creditChart" class="chart-canvas" />
        <div v-else class="chart-empty">暂无学分记录</div>
      </div>
    </div>

    <div class="chart-box trend-box">
      <div class="chart-title">月度培训完成人次</div>
      <div v-if="hasTrend" ref="trendChart" class="chart-canvas trend-canvas" />
      <div v-else class="chart-empty">暂无完成记录</div>
    </div>

    <div class="section-head">
      <div class="section-title">项目效能明细</div>
      <span class="cell-sub">默认按开始日期倒序，可点列头排序</span>
    </div>
    <el-table
      :data="pagedPrograms"
      class="flat-table"
      style="width: 100%"
      @sort-change="handleSort"
    >
      <el-table-column label="项目" min-width="190">
        <template #default="{ row }">
          <div class="cell-main">{{ row.programName }}</div>
          <div class="cell-sub">{{ row.deptName }}</div>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="90">
        <template #default="{ row }">{{ statusMap[row.status] || '未知' }}</template>
      </el-table-column>
      <el-table-column label="报名 / 完成" prop="enrolled" width="120" sortable="custom">
        <template #default="{ row }">{{ row.enrolled }} / {{ row.completed }}</template>
      </el-table-column>
      <el-table-column label="出勤率" prop="attendanceRate" width="100" sortable="custom">
        <template #default="{ row }">
          {{ row.attendanceRate > 0 ? row.attendanceRate + '%' : '—' }}
        </template>
      </el-table-column>
      <el-table-column label="L1 / L2" width="100">
        <template #default="{ row }">
          {{ row.avgL1 > 0 ? `${row.avgL1} / ${row.avgL2}` : '—' }}
        </template>
      </el-table-column>
      <el-table-column label="L3 / L4" width="100">
        <template #default="{ row }">
          {{ row.avgL3 > 0 ? `${row.avgL3} / ${row.avgL4}` : '—' }}
        </template>
      </el-table-column>
      <el-table-column label="ROI" prop="avgRoi" width="95" sortable="custom">
        <template #default="{ row }">
          {{ row.avgRoi > 0 ? row.avgRoi + '%' : '—' }}
        </template>
      </el-table-column>
      <el-table-column label="实际成本/人" prop="actualCostPerPerson" width="118" sortable="custom">
        <template #default="{ row }">
          {{ row.actualCostPerPerson > 0 ? Number(row.actualCostPerPerson).toLocaleString() : '—' }}
        </template>
      </el-table-column>
      <el-table-column label="预算成本/人" width="112">
        <template #default="{ row }">
          {{ row.budgetCostPerPerson > 0 ? Number(row.budgetCostPerPerson).toLocaleString() : '—' }}
        </template>
      </el-table-column>
      <el-table-column label="操作" width="70">
        <template #default="{ row }">
          <el-button link type="primary" size="small" @click="openDetail(row)">详情</el-button>
        </template>
      </el-table-column>
      <template #empty>
        <div style="padding: 28px 0; color: var(--tp-sub)">暂无培训项目</div>
      </template>
    </el-table>

    <div v-if="sortedPrograms.length > pageSize" class="table-pager">
      <el-pagination
        v-model:current-page="page"
        :page-size="pageSize"
        :total="sortedPrograms.length"
        layout="total, prev, pager, next"
        small
        background
      />
    </div>

    <el-drawer v-model="detailVisible" title="项目效能明细" size="380px">
      <el-descriptions v-if="detailRow" :column="1" border size="small">
        <el-descriptions-item label="项目">{{ detailRow.programName }}</el-descriptions-item>
        <el-descriptions-item label="部门">{{ detailRow.deptName }}</el-descriptions-item>
        <el-descriptions-item label="状态">{{ statusMap[detailRow.status] || '未知' }}</el-descriptions-item>
        <el-descriptions-item label="周期">{{ detailRow.startDate }} ~ {{ detailRow.endDate }}</el-descriptions-item>
        <el-descriptions-item label="报名 / 完成">{{ detailRow.enrolled }} / {{ detailRow.completed }}</el-descriptions-item>
        <el-descriptions-item label="出勤率">
          {{ detailRow.attendanceRate > 0 ? detailRow.attendanceRate + '%' : '—' }}
        </el-descriptions-item>
        <el-descriptions-item label="柯氏 L1 / L2 / L3 / L4">
          {{ detailRow.avgL1 > 0 ? `${detailRow.avgL1} / ${detailRow.avgL2} / ${detailRow.avgL3} / ${detailRow.avgL4}` : '—' }}
        </el-descriptions-item>
        <el-descriptions-item label="ROI">
          {{ detailRow.avgRoi > 0 ? `${detailRow.avgRoi}%（${detailRow.evalCount} 条评估）` : '—' }}
        </el-descriptions-item>
        <el-descriptions-item label="计划人数">{{ detailRow.targetNum }}</el-descriptions-item>
        <el-descriptions-item label="预算 / 实际">
          {{ Number(detailRow.budget).toLocaleString() }} / {{ Number(detailRow.actualCost).toLocaleString() }}
        </el-descriptions-item>
        <el-descriptions-item label="成本/人">
          实际 {{ detailRow.actualCostPerPerson > 0 ? Number(detailRow.actualCostPerPerson).toLocaleString() : '—' }}；
          预算 {{ detailRow.budgetCostPerPerson > 0 ? Number(detailRow.budgetCostPerPerson).toLocaleString() : '—' }}
        </el-descriptions-item>
      </el-descriptions>
    </el-drawer>
  </div>
</template>

<style scoped>
.filter-bar {
  display: flex;
  align-items: center;
  gap: 10px;
  margin: 4px 0 14px;
}
.filter-label {
  font-size: 12px;
  color: var(--tp-sub);
}
.filter-spacer {
  flex: 1;
}
.as-of {
  font-size: 11.5px;
  color: var(--tp-sub);
}
.chart-grid {
  display: grid;
  grid-template-columns: 1.7fr 1fr;
  gap: 16px;
  margin-bottom: 18px;
}
.chart-box {
  border: 1px solid var(--tp-border);
  border-radius: 10px;
  padding: 12px 14px 8px;
  background: #fff;
}
.chart-title {
  font-size: 13px;
  font-weight: 600;
}
.chart-canvas {
  height: 250px;
  width: 100%;
}
.trend-box {
  margin-bottom: 18px;
}
.trend-canvas {
  height: 200px;
}
.chart-empty {
  height: 250px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 12px;
  color: var(--tp-sub);
}
.trend-box .chart-empty {
  height: 200px;
}
.table-pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 10px;
}
.stat-hint {
  font-size: 11px;
  color: var(--tp-sub);
  margin-top: 4px;
}
.section-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  margin: 20px 0 8px;
}
.section-title {
  font-size: 13px;
  font-weight: 600;
}
.cell-main {
  font-size: 13px;
  font-weight: 500;
  line-height: 1.4;
}
.cell-sub {
  font-size: 11.5px;
  color: var(--tp-sub);
  line-height: 1.4;
  margin-top: 2px;
}
</style>

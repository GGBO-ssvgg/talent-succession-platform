<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import * as echarts from 'echarts'
import { useRouter } from 'vue-router'
import { getPromotionBoard, type PromotionVO } from '@/api/analyticsS2'

const router = useRouter()
const loading = ref(false)
const error = ref(false)
const data = ref<PromotionVO | null>(null)
const deptId = ref<number>()
const caseYear = ref<number>()
const reviewStatus = ref<number>()
const caseChart = ref<HTMLDivElement>()
const isCompact = ref(window.innerWidth < 1100)
const isNarrow = ref(window.innerWidth < 820)
let charts: echarts.ECharts[] = []

function cssVar(name: string, fallback: string) {
  const value = getComputedStyle(document.documentElement).getPropertyValue(name).trim()
  return value || fallback
}
const colors = {
  success: cssVar('--tp-success', '#16a34a'),
  warn: cssVar('--tp-warn', '#f59e0b'),
  danger: cssVar('--tp-danger', '#e5484d'),
  primary: cssVar('--tp-primary', '#3b8bf5'),
  line: cssVar('--tp-line', '#f0f2f7'),
  neutral: '#c0c4cc',
}

const reviewStatusMap: Record<number, string> = { 0: '草稿', 1: '评分中', 2: '已票决', 3: '已关闭' }

const hasCaseTrend = computed(() => (data.value?.caseTrend || []).length > 0)
const filteredReviews = computed(() => (data.value?.reviews || [])
  .filter((r) => reviewStatus.value === undefined || r.status === reviewStatus.value))

function rateColor(rate: number) {
  if (rate <= 0) return colors.neutral
  return rate >= 30 ? colors.success : colors.warn
}

function formatRate(rate: number) {
  return `${Number(rate).toFixed(1)}%`
}

function formatScore(score: number) {
  return `${Number(score).toFixed(2)} 分`
}

async function load() {
  loading.value = true
  error.value = false
  try {
    const d = await getPromotionBoard({
      year: caseYear.value || undefined,
      deptId: deptId.value || undefined,
    })
    data.value = d
    await nextTick()
    render()
  } catch {
    error.value = true
  } finally {
    loading.value = false
  }
}

function render() {
  charts.forEach((c) => c.dispose())
  charts = []
  const d = data.value
  if (!d || !caseChart.value) return
  const chart = echarts.init(caseChart.value)
  chart.setOption({
    tooltip: { trigger: 'axis' },
    legend: { data: ['通过', '未通过'], bottom: 0 },
    grid: { left: 40, right: 20, top: 28, bottom: 45 },
    xAxis: { type: 'category', data: d.caseTrend.map((p) => String(p.year)) },
    yAxis: { type: 'value', name: '人', splitLine: { lineStyle: { color: colors.line } } },
    series: [
      {
        name: '通过',
        type: 'bar',
        data: d.caseTrend.map((p) => p.promoted),
        itemStyle: { color: colors.success },
        barWidth: 24,
        label: { show: true, position: 'top', fontSize: 10, color: colors.success },
      },
      {
        name: '未通过',
        type: 'bar',
        data: d.caseTrend.map((p) => p.rejected),
        itemStyle: { color: colors.danger },
        barWidth: 24,
        label: { show: true, position: 'top', fontSize: 10, color: colors.danger },
      },
    ],
  })
  charts.push(chart)
}

function openPlan(planId: number) {
  router.push({ path: '/promotion/plans', query: { planId } })
}

function openReview(reviewId: number) {
  router.push({ path: '/promotion/reviews', query: { reviewId } })
}

function onResize() {
  isCompact.value = window.innerWidth < 1100
  isNarrow.value = window.innerWidth < 820
}

onMounted(() => {
  onResize()
  window.addEventListener('resize', onResize)
  load()
})

onBeforeUnmount(() => window.removeEventListener('resize', onResize))
</script>

<template>
  <div class="page" v-loading="loading">
    <div class="page-eyebrow">Promotion Efficiency</div>
    <h2 class="page-title">晋升效能</h2>
    <p class="page-sub">方案达标率、评审通过率与历史案例趋势；用数据回答"晋升是否有效"。</p>

    <div class="filter-bar">
      <el-select
        v-if="(data?.deptOptions?.length || 0) > 1"
        v-model="deptId"
        placeholder="全部部门"
        clearable
        size="small"
        style="width: 150px"
        @change="load"
      >
        <el-option v-for="d in data?.deptOptions || []" :key="d.id" :label="d.name" :value="d.id" />
      </el-select>
      <span class="filter-label">案例年度</span>
      <el-select
        v-model="caseYear"
        placeholder="全部年度"
        clearable
        size="small"
        style="width: 120px"
        @change="load"
      >
        <el-option v-for="y in data?.caseYears || []" :key="y" :label="`${y} 年`" :value="y" />
      </el-select>
      <span class="filter-label">评审状态</span>
      <el-select v-model="reviewStatus" placeholder="全部状态" clearable size="small" style="width: 120px">
        <el-option
          v-for="(label, value) in reviewStatusMap"
          :key="value"
          :label="label"
          :value="Number(value)"
        />
      </el-select>
      <span class="as-of">数据截至 {{ data?.asOf || '—' }}</span>
      <div class="filter-spacer" />
      <el-button size="small" @click="load">刷新</el-button>
    </div>

    <div v-if="error" class="state-box">
      数据加载失败，请稍后重试
      <el-button link type="primary" size="small" @click="load">重试</el-button>
    </div>

    <div class="stat-grid">
      <div v-for="k in data?.kpis || []" :key="k.code" class="stat-card">
        <div class="stat-label">{{ k.label }}</div>
        <div class="stat-value">
          {{ k.unit === '%' ? Number(k.value).toFixed(1) : k.value }}<span class="unit">{{ k.unit }}</span>
        </div>
        <div class="stat-hint">{{ k.hint }}</div>
      </div>
      <template v-if="loading && !data">
        <div v-for="n in 6" :key="`sk-${n}`" class="stat-card skeleton-card" />
      </template>
    </div>

    <div class="chart-box chart-box-block">
      <div class="chart-title">历史案例结果（人数）</div>
      <div v-if="hasCaseTrend" ref="caseChart" class="chart-canvas" />
      <div v-else class="chart-empty">暂无历史案例</div>
    </div>

    <div class="section-head">
      <div class="section-title">方案达标情况</div>
      <span class="cell-sub">按候选人数排序</span>
    </div>
    <el-table :data="data?.plans || []" class="flat-table" style="width: 100%">
      <el-table-column label="方案 / 目标岗位" min-width="220">
        <template #default="{ row }">
          <div class="cell-main">{{ row.planName }}</div>
          <div class="cell-sub">{{ row.positionName }}</div>
        </template>
      </el-table-column>
      <el-table-column v-if="!isNarrow" prop="candidateCount" label="候选数" width="90" align="right" sortable />
      <el-table-column v-if="!isNarrow" prop="qualifiedCount" label="达标数" width="90" align="right" sortable />
      <el-table-column prop="qualifiedRate" label="达标率" width="190" sortable>
        <template #default="{ row }">
          <el-progress
            :percentage="Math.min(100, row.qualifiedRate)"
            :stroke-width="8"
            :show-text="false"
            :color="rateColor(row.qualifiedRate)"
          />
          <div class="cell-sub">{{ formatRate(row.qualifiedRate) }}（{{ row.qualifiedCount }}/{{ row.candidateCount }}）</div>
        </template>
      </el-table-column>
      <el-table-column v-if="!isCompact" prop="avgScore" label="平均综合分" width="110" align="right" sortable>
        <template #default="{ row }">{{ formatScore(row.avgScore) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="70">
        <template #default="{ row }">
          <el-button link type="primary" size="small" @click="openPlan(row.planId)">查看</el-button>
        </template>
      </el-table-column>
      <template #empty>
        <div style="padding: 28px 0; color: var(--tp-sub)">暂无晋升方案</div>
      </template>
    </el-table>

    <div class="section-head">
      <div class="section-title">评审会</div>
      <span class="cell-sub">通过率 = 已通过 / 已评审；未完成评审显示待评审</span>
    </div>
    <el-table :data="filteredReviews" class="flat-table" style="width: 100%">
      <el-table-column label="评审会" min-width="200">
        <template #default="{ row }">
          <div class="cell-main">{{ row.reviewName }}</div>
          <div class="cell-sub">{{ row.deptName }}</div>
        </template>
      </el-table-column>
      <el-table-column v-if="!isNarrow" label="状态" width="90">
        <template #default="{ row }">{{ reviewStatusMap[row.status] || '未知' }}</template>
      </el-table-column>
      <el-table-column v-if="!isNarrow" prop="candidateCount" label="候选人" width="90" align="right" sortable />
      <el-table-column v-if="!isCompact" prop="decidedCount" label="已评审" width="90" align="right" sortable />
      <el-table-column v-if="!isCompact" prop="passedCount" label="已通过" width="90" align="right" sortable />
      <el-table-column label="通过率" width="190">
        <template #default="{ row }">
          <template v-if="row.passRate !== null">
            <el-progress
              :percentage="Math.min(100, row.passRate)"
              :stroke-width="8"
              :show-text="false"
              :color="colors.primary"
            />
            <div class="cell-sub">{{ formatRate(row.passRate) }}（{{ row.passedCount }}/{{ row.decidedCount }}）</div>
          </template>
          <div v-else class="cell-sub">待评审</div>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="70">
        <template #default="{ row }">
          <el-button link type="primary" size="small" @click="openReview(row.reviewId)">查看</el-button>
        </template>
      </el-table-column>
      <template #empty>
        <div style="padding: 24px 0; color: var(--tp-sub)">暂无符合条件的评审会</div>
      </template>
    </el-table>
  </div>
</template>

<style scoped>
.filter-bar {
  display: flex;
  flex-wrap: wrap;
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
  font-size: 12px;
  color: var(--tp-sub);
}
.state-box {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 10px 14px;
  margin-bottom: 14px;
  border: 1px solid var(--tp-border);
  border-radius: 8px;
  background: #fff;
  font-size: 12px;
  color: var(--tp-sub);
}
.skeleton-card {
  height: 84px;
  background: #f4f5f8;
  border-color: transparent;
}
.chart-empty {
  height: 250px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 12px;
  color: var(--tp-sub);
}
.chart-box {
  border: 1px solid var(--tp-border);
  border-radius: 10px;
  padding: 12px 14px 8px;
  background: #fff;
  margin-bottom: 18px;
}
.chart-title {
  font-size: 13px;
  font-weight: 600;
}
.chart-canvas {
  height: 250px;
  width: 100%;
}
.stat-hint {
  font-size: 12px;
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
  font-size: 12px;
  color: var(--tp-sub);
  line-height: 1.4;
  margin-top: 2px;
}
@media (max-width: 1100px) {
  .page {
    padding: 20px 20px 32px;
  }
  .chart-canvas {
    height: 220px;
  }
  .chart-empty {
    height: 220px;
  }
}
@media (max-width: 768px) {
  .page {
    padding: 16px 16px 28px;
  }
  .chart-canvas {
    height: 200px;
  }
  .chart-empty {
    height: 200px;
  }
}
</style>

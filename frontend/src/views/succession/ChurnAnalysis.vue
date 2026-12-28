<script setup lang="ts">
import { computed, nextTick, onMounted, ref } from 'vue'
import * as echarts from 'echarts'
import {
  getChurnAnalysis,
  type ChurnAnalysis,
  type DistributionItem,
} from '@/api/successionS2'

const loading = ref(false)
const data = ref<ChurnAnalysis | null>(null)
const trendChart = ref<HTMLDivElement>()
const tenureChart = ref<HTMLDivElement>()
let charts: echarts.ECharts[] = []

const stats = computed(() => {
  const d = data.value
  return [
    { label: '预警人数', value: d?.warningCount ?? 0, unit: '人' },
    { label: '高危预警', value: d?.highCount ?? 0, unit: '人', danger: (d?.highCount ?? 0) > 0 },
    { label: '平均风险分', value: d?.avgRisk ?? 0, unit: '分' },
    { label: '模型高风险', value: d?.modelHighCount ?? 0, unit: '人', danger: (d?.modelHighCount ?? 0) > 0 },
  ]
})

const levelMap: Record<number, { label: string; type: 'info' | 'warning' | 'danger' }> = {
  1: { label: '低风险', type: 'info' },
  2: { label: '中风险', type: 'warning' },
  3: { label: '高风险', type: 'danger' },
}

function maxCount(items: DistributionItem[]) {
  return Math.max(1, ...items.map((i) => i.count))
}

async function load() {
  loading.value = true
  try {
    data.value = await getChurnAnalysis()
    await nextTick()
    renderCharts()
  } finally {
    loading.value = false
  }
}

function renderCharts() {
  charts.forEach((c) => c.dispose())
  charts = []
  const d = data.value
  if (!d) return

  if (trendChart.value) {
    const chart = echarts.init(trendChart.value)
    chart.setOption({
      tooltip: { trigger: 'axis' },
      legend: { data: ['预警数', '风险指数'], bottom: 0 },
      grid: { left: 44, right: 48, top: 20, bottom: 48 },
      xAxis: {
        type: 'category',
        data: d.trend.map((p) => p.period),
        axisLabel: { color: '#6b7280', fontSize: 11, hideOverlap: true },
      },
      yAxis: [
        { type: 'value', name: '个', splitLine: { lineStyle: { color: '#f0f2f7' } } },
        { type: 'value', name: '指数', max: 100, splitLine: { show: false } },
      ],
      series: [
        {
          name: '预警数',
          type: 'bar',
          data: d.trend.map((p) => p.warningCount),
          itemStyle: { color: '#f97316' },
          barWidth: 16,
        },
        {
          name: '风险指数',
          type: 'line',
          yAxisIndex: 1,
          data: d.trend.map((p) => p.riskIndex),
          smooth: true,
          itemStyle: { color: '#3b6ef5' },
          areaStyle: { color: 'rgba(59,110,245,0.10)' },
        },
      ],
    })
    charts.push(chart)
  }

  if (tenureChart.value) {
    const chart = echarts.init(tenureChart.value)
    chart.setOption({
      tooltip: { trigger: 'item', formatter: '{b}: {c} 人（{d}%）' },
      legend: { bottom: 0 },
      series: [
        {
          type: 'pie',
          radius: ['34%', '52%'],
          center: ['50%', '44%'],
          data: d.tenureDist.map((i) => ({ name: i.name, value: i.count })),
          label: { position: 'inside', formatter: '{c}', fontSize: 12, color: '#fff' },
        },
      ],
      color: ['#dc2626', '#f59e0b', '#3b6ef5', '#16a34a', '#64748b'],
    })
    charts.push(chart)
  }
}

onMounted(load)
</script>

<template>
  <div class="page" v-loading="loading">
    <div class="page-eyebrow">Churn Analysis</div>
    <h2 class="page-title">流失风险分析</h2>
    <p class="page-sub">
      预警规则分与评分卡模型分双口径；因子贡献可解释，部门与月度趋势用于定位高流失区域。
    </p>

    <div class="stat-grid">
      <div v-for="s in stats" :key="s.label" class="stat-card">
        <div class="stat-label">{{ s.label }}</div>
        <div :class="['stat-value', { danger: s.danger }]">
          {{ s.value }}<span class="unit">{{ s.unit }}</span>
        </div>
      </div>
    </div>

    <div v-if="data" class="chart-grid">
      <div class="chart-box wide">
        <div class="chart-title">近 12 个月预警与风险指数</div>
        <div ref="trendChart" class="chart-canvas" />
      </div>
      <div class="chart-box">
        <div class="chart-title">预警人员工龄分布</div>
        <div ref="tenureChart" class="chart-canvas" />
      </div>
    </div>

    <div v-if="data" class="factor-grid">
      <div class="mini-panel">
        <div class="section-title">绩效分布</div>
        <div v-for="item in data.performanceDist" :key="item.name" class="dist-row">
          <span class="dist-label">{{ item.name }}</span>
          <div class="dist-bar"><i :style="{ width: `${(item.count / maxCount(data.performanceDist)) * 100}%` }" /></div>
          <span class="dist-count">{{ item.count }} 人 · {{ item.ratio }}%</span>
        </div>
      </div>
      <div class="mini-panel">
        <div class="section-title">岗位层级分布</div>
        <div v-for="item in data.positionDist" :key="item.name" class="dist-row">
          <span class="dist-label">{{ item.name }}</span>
          <div class="dist-bar"><i :style="{ width: `${(item.count / maxCount(data.positionDist)) * 100}%` }" /></div>
          <span class="dist-count">{{ item.count }} 人 · {{ item.avgRisk }} 分</span>
        </div>
      </div>
    </div>

    <div class="section-head">
      <div class="section-title">流失评分卡因子</div>
      <span class="cell-sub">权重合计 100；贡献 = 平均因子分 × 权重</span>
    </div>
    <el-table :data="data?.factors || []" class="flat-table" style="width: 100%">
      <el-table-column label="因子" min-width="160">
        <template #default="{ row }">
          <div class="cell-main">{{ row.factorName }}</div>
          <div class="cell-sub">{{ row.factorCode }}</div>
        </template>
      </el-table-column>
      <el-table-column label="权重" width="90">
        <template #default="{ row }">{{ row.weight }}%</template>
      </el-table-column>
      <el-table-column label="平均因子分" width="180">
        <template #default="{ row }">
          <el-progress
            :percentage="Math.min(100, row.avgScore)"
            :stroke-width="8"
            :color="row.avgScore >= 60 ? '#dc2626' : row.avgScore >= 40 ? '#f59e0b' : '#16a34a'"
          />
        </template>
      </el-table-column>
      <el-table-column prop="contribution" label="贡献" width="86" />
      <el-table-column prop="calcRule" label="计算口径" min-width="330" />
      <template #empty>
        <div style="padding: 24px 0; color: var(--tp-sub)">暂无评分卡因子</div>
      </template>
    </el-table>

    <div class="section-head">
      <div class="section-title">部门风险</div>
      <span class="cell-sub">取最近一个月快照</span>
    </div>
    <el-table :data="data?.deptRisks || []" class="flat-table" style="width: 100%">
      <el-table-column prop="deptName" label="部门" min-width="150" />
      <el-table-column prop="employeeCount" label="在职" width="80" />
      <el-table-column prop="avgRisk" label="平均风险" width="92" />
      <el-table-column prop="highCount" label="高危" width="80" />
      <el-table-column prop="warningCount" label="预警数" width="86" />
      <el-table-column prop="churnCount" label="离职数" width="86" />
      <el-table-column label="风险指数" width="190">
        <template #default="{ row }">
          <el-progress
            :percentage="Math.min(100, row.riskIndex)"
            :stroke-width="8"
            :color="row.riskIndex >= 75 ? '#dc2626' : row.riskIndex >= 55 ? '#f59e0b' : '#16a34a'"
          />
          <div class="cell-sub">{{ row.riskIndex }} / 100</div>
        </template>
      </el-table-column>
    </el-table>

    <div class="section-head">
      <div class="section-title">双口径对比（Top 15 模型高风险）</div>
      <span class="cell-sub">规则分来自预警，模型分来自评分卡</span>
    </div>
    <el-table :data="data?.modelRows || []" class="flat-table" style="width: 100%">
      <el-table-column label="员工" min-width="150">
        <template #default="{ row }">
          <div class="cell-main">{{ row.employeeName }}</div>
          <div class="cell-sub">{{ row.deptName }} · {{ row.positionName }}</div>
        </template>
      </el-table-column>
      <el-table-column prop="ruleScore" label="规则分" width="90" />
      <el-table-column prop="modelScore" label="模型分" width="90" />
      <el-table-column label="模型等级" width="96">
        <template #default="{ row }">
          <el-tag size="small" :type="levelMap[row.riskLevel]?.type || 'info'">
            {{ levelMap[row.riskLevel]?.label }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="topFactor" label="主导因子" min-width="160" />
      <template #empty>
        <div style="padding: 24px 0; color: var(--tp-sub)">暂无可分析人员</div>
      </template>
    </el-table>
  </div>
</template>

<style scoped>
.chart-grid {
  display: grid;
  grid-template-columns: 1.6fr 1fr;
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
  margin-bottom: 4px;
}

.chart-canvas {
  height: 270px;
  width: 100%;
}

.factor-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
  margin-bottom: 6px;
}

.mini-panel {
  border: 1px solid var(--tp-border);
  border-radius: 10px;
  padding: 12px 14px;
  background: #fff;
}

.section-title {
  font-size: 13px;
  font-weight: 600;
}

.dist-row {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-top: 9px;
}

.dist-label {
  width: 96px;
  font-size: 12px;
  color: var(--tp-sub);
  flex-shrink: 0;
}

.dist-bar {
  flex: 1;
  height: 8px;
  border-radius: 4px;
  background: #eef2f7;
  overflow: hidden;
}

.dist-bar i {
  display: block;
  height: 100%;
  border-radius: 4px;
  background: #3b6ef5;
}

.dist-count {
  width: 96px;
  text-align: right;
  font-size: 11.5px;
  color: var(--tp-sub);
  flex-shrink: 0;
}

.section-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  margin: 24px 0 8px;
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

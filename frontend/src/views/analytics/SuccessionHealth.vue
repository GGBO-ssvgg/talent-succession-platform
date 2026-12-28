<script setup lang="ts">
import { nextTick, onMounted, ref } from 'vue'
import * as echarts from 'echarts'
import { getSuccessionBoard, type SuccessionVO } from '@/api/analyticsS2'

const loading = ref(false)
const data = ref<SuccessionVO | null>(null)
const readinessChart = ref<HTMLDivElement>()
let charts: echarts.ECharts[] = []

const riskMap: Record<number, { label: string; type: 'danger' | 'warning' | 'info' }> = {
  1: { label: '低', type: 'info' },
  2: { label: '中', type: 'warning' },
  3: { label: '高', type: 'danger' },
}

async function load() {
  loading.value = true
  try {
    data.value = await getSuccessionBoard()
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
  if (!d || !readinessChart.value) return
  const rows = d.positionReadiness || []
  const chart = echarts.init(readinessChart.value)
  chart.setOption({
    tooltip: {
      trigger: 'axis',
      axisPointer: { type: 'shadow' },
      formatter: (params: unknown) => {
        const list = (Array.isArray(params) ? params : [params]) as Array<{ dataIndex: number }>
        const row = rows[list[0]?.dataIndex]
        if (!row) return ''
        const total = row.immediate + row.oneYear + row.twoYear
        return `<strong>${row.positionName}</strong>（${row.deptName}）<br/>`
          + `立即可用：${row.immediate} 人<br/>1 年内：${row.oneYear} 人<br/>`
          + `2 年内：${row.twoYear} 人<br/>合计：${total} 人`
      },
    },
    legend: { top: 0, itemWidth: 10, itemHeight: 10, textStyle: { fontSize: 11 } },
    grid: { left: 132, right: 24, top: 36, bottom: 8 },
    xAxis: {
      type: 'value',
      minInterval: 1,
      axisLabel: { fontSize: 11 },
      splitLine: { lineStyle: { color: '#f0f2f7' } },
    },
    yAxis: {
      type: 'category',
      inverse: true,
      data: rows.map((r) => r.positionName),
      axisTick: { show: false },
      axisLabel: { fontSize: 11, width: 118, overflow: 'truncate' },
    },
    series: [
      {
        name: '立即可用',
        type: 'bar',
        stack: 'total',
        barWidth: 14,
        data: rows.map((r) => r.immediate),
        itemStyle: { color: '#16a34a' },
      },
      {
        name: '1 年内',
        type: 'bar',
        stack: 'total',
        barWidth: 14,
        data: rows.map((r) => r.oneYear),
        itemStyle: { color: '#f59e0b' },
      },
      {
        name: '2 年内',
        type: 'bar',
        stack: 'total',
        barWidth: 14,
        data: rows.map((r) => r.twoYear),
        itemStyle: { color: '#94a3b8' },
      },
    ],
  })
  charts.push(chart)
}

onMounted(load)
</script>

<template>
  <div class="page" v-loading="loading">
    <div class="page-eyebrow">Succession Health</div>
    <h2 class="page-title">梯队健康度</h2>
    <p class="page-sub">关键岗位覆盖、储备充足率、就绪度结构与缺口清单；范围按数据权限收敛。</p>

    <div class="stat-grid">
      <div v-for="k in data?.kpis || []" :key="k.code" class="stat-card">
        <div class="stat-label">{{ k.label }}</div>
        <div class="stat-value">{{ k.value }}<span class="unit">{{ k.unit }}</span></div>
        <div class="stat-hint">{{ k.hint }}</div>
      </div>
    </div>

    <div class="chart-grid">
      <div class="chart-box">
        <div class="chart-title">各关键岗位继任候选就绪度</div>
        <div ref="readinessChart" class="chart-canvas" />
      </div>
      <div class="chart-box panel">
        <div class="chart-title">口径说明</div>
        <div class="tip-list">
          <div>就绪度图：每个关键岗位的候选记录，按就绪度堆叠</div>
          <div>候选记录排除已淘汰，同一人可同时是多个岗位的候选</div>
          <div>梯队完整度：至少 1 名候选的关键岗位占比</div>
          <div>储备充足率：即时 + 1 年内候选 ≥ 最低储备要求</div>
          <div>供给期望：即时×1 + 1 年×0.6 + 2 年×0.3</div>
          <div>缺口清单只列覆盖率低于 100% 的岗位</div>
        </div>
      </div>
    </div>

    <div class="section-head">
      <div class="section-title">缺口清单</div>
      <span class="cell-sub">覆盖率低于 100% 的关键岗位</span>
    </div>
    <el-table :data="data?.gaps || []" class="flat-table" style="width: 100%">
      <el-table-column label="岗位 / 部门" min-width="200">
        <template #default="{ row }">
          <div class="cell-main">{{ row.positionName }}</div>
          <div class="cell-sub">{{ row.deptName }}</div>
        </template>
      </el-table-column>
      <el-table-column prop="minReserve" label="储备要求" width="90" />
      <el-table-column label="即时 / 1年 / 2年" width="150">
        <template #default="{ row }">{{ row.immediate }} / {{ row.oneYear }} / {{ row.twoYear }}</template>
      </el-table-column>
      <el-table-column prop="expected" label="供给期望" width="100" />
      <el-table-column label="覆盖率" width="90">
        <template #default="{ row }">{{ row.coverage }}%</template>
      </el-table-column>
      <el-table-column label="风险" width="86">
        <template #default="{ row }">
          <el-tag size="small" :type="riskMap[row.riskLevel]?.type || 'info'">{{ riskMap[row.riskLevel]?.label }}</el-tag>
        </template>
      </el-table-column>
      <template #empty>
        <div style="padding: 24px 0; color: var(--tp-sub)">当前无缺口，梯队储备充足</div>
      </template>
    </el-table>
  </div>
</template>

<style scoped>
.chart-grid {
  display: grid;
  grid-template-columns: 1.4fr 1fr;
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
  height: 440px;
  width: 100%;
}
.chart-box.panel {
  align-self: start;
}
.panel .tip-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
  margin-top: 12px;
  font-size: 12.5px;
  color: var(--tp-sub);
  line-height: 1.6;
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

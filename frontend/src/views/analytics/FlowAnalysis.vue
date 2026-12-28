<script setup lang="ts">
import { nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import * as echarts from 'echarts'
import { getFlowBoard, type FlowVO } from '@/api/analyticsS2'

type DeptMetric = 'inflow' | 'outflow' | 'net' | 'internalMove' | 'churnRate'

const deptMetrics: Array<{ value: DeptMetric; label: string }> = [
  { value: 'inflow', label: '入职' },
  { value: 'outflow', label: '离职' },
  { value: 'net', label: '净增' },
  { value: 'internalMove', label: '内部异动' },
  { value: 'churnRate', label: '离职率' },
]

const loading = ref(false)
const data = ref<FlowVO | null>(null)
const deptMetric = ref<DeptMetric>('inflow')
const inflowChart = ref<HTMLDivElement>()
const outflowChart = ref<HTMLDivElement>()
const positionChart = ref<HTMLDivElement>()
const monthlyChart = ref<HTMLDivElement>()
const typeChart = ref<HTMLDivElement>()
const deptChart = ref<HTMLDivElement>()
let charts: echarts.ECharts[] = []
let deptInstance: echarts.ECharts | null = null

async function load() {
  loading.value = true
  try {
    data.value = await getFlowBoard()
    await nextTick()
    render()
  } finally {
    loading.value = false
  }
}

function disposeAll() {
  charts.forEach((c) => c.dispose())
  charts = []
  deptInstance?.dispose()
  deptInstance = null
}

function render() {
  disposeAll()
  const d = data.value
  if (!d) return
  renderTrends(d)
  renderPositions(d)
  renderMonthly(d)
  renderTypes(d)
  renderDept()
}

function renderTrends(d: FlowVO) {
  const years = d.trend.map((p) => String(p.year))

  if (inflowChart.value) {
    const chart = echarts.init(inflowChart.value)
    chart.setOption({
      tooltip: { trigger: 'axis', formatter: '{b} 年入职：{c} 人' },
      grid: { left: 40, right: 20, top: 24, bottom: 24 },
      xAxis: { type: 'category', data: years, axisLabel: { fontSize: 11 } },
      yAxis: { type: 'value', splitLine: { lineStyle: { color: '#f0f2f7' } }, axisLabel: { fontSize: 10 } },
      series: [
        {
          name: '入职',
          type: 'line',
          smooth: true,
          data: d.trend.map((p) => p.inflow),
          itemStyle: { color: '#3b6ef5' },
          areaStyle: { color: 'rgba(59, 110, 245, 0.16)' },
          symbol: 'circle',
          symbolSize: 6,
          label: { show: true, position: 'top', fontSize: 10, color: '#3b6ef5' },
        },
      ],
    })
    charts.push(chart)
  }

  if (outflowChart.value) {
    const chart = echarts.init(outflowChart.value)
    chart.setOption({
      tooltip: { trigger: 'axis', formatter: '{b} 年离职：{c} 人' },
      grid: { left: 40, right: 20, top: 24, bottom: 24 },
      xAxis: { type: 'category', data: years, axisLabel: { fontSize: 11 } },
      yAxis: { type: 'value', splitLine: { lineStyle: { color: '#f0f2f7' } }, axisLabel: { fontSize: 10 } },
      series: [
        {
          name: '离职',
          type: 'line',
          smooth: true,
          data: d.trend.map((p) => p.outflow),
          itemStyle: { color: '#f97316' },
          lineStyle: { width: 2 },
          symbol: 'diamond',
          symbolSize: 7,
          label: { show: true, position: 'top', fontSize: 10, color: '#f97316' },
        },
      ],
    })
    charts.push(chart)
  }
}

function renderPositions(d: FlowVO) {
  if (!positionChart.value) return
  const rows = d.positionFlow
  const total = (index: number) => rows[index].inflow + rows[index].outflow
  const chart = echarts.init(positionChart.value)
  chart.setOption({
    tooltip: {
      trigger: 'axis',
      axisPointer: { type: 'shadow' },
      formatter: (params: unknown) => {
        const list = (Array.isArray(params) ? params : [params]) as Array<{ dataIndex: number }>
        const row = rows[list[0]?.dataIndex]
        if (!row) return ''
        return `<strong>${row.positionName}</strong><br/>入职：${row.inflow} 人<br/>`
          + `离职：${row.outflow} 人<br/>合计：${row.inflow + row.outflow} 人`
      },
    },
    legend: { top: 0, itemWidth: 10, itemHeight: 10, textStyle: { fontSize: 11 } },
    grid: { left: 96, right: 42, top: 34, bottom: 12 },
    xAxis: {
      type: 'value',
      minInterval: 1,
      axisLabel: { fontSize: 10 },
      splitLine: { lineStyle: { color: '#f0f2f7' } },
    },
    yAxis: {
      type: 'category',
      inverse: true,
      data: rows.map((r) => r.positionName),
      axisTick: { show: false },
      axisLabel: { fontSize: 11, width: 86, overflow: 'truncate' },
    },
    series: [
      {
        name: '入职',
        type: 'bar',
        stack: 'flow',
        barWidth: 13,
        data: rows.map((r) => r.inflow),
        itemStyle: { color: '#3b6ef5' },
      },
      {
        name: '离职',
        type: 'bar',
        stack: 'flow',
        barWidth: 13,
        data: rows.map((r) => r.outflow),
        itemStyle: { color: '#f97316' },
        label: {
          show: true,
          position: 'right',
          fontSize: 10,
          color: '#565b64',
          formatter: (p: { dataIndex: number }) => String(total(p.dataIndex)),
        },
      },
    ],
  })
  charts.push(chart)
}

function renderMonthly(d: FlowVO) {
  if (!monthlyChart.value) return
  const rows = d.monthlyFlow
  const chart = echarts.init(monthlyChart.value)
  chart.setOption({
    tooltip: {
      trigger: 'axis',
      axisPointer: { type: 'shadow' },
      formatter: (params: unknown) => {
        const list = (Array.isArray(params) ? params : [params]) as Array<{ dataIndex: number }>
        const row = rows[list[0]?.dataIndex]
        if (!row) return ''
        return `${row.month} 月<br/>入职：${row.inflow} 人<br/>离职：${row.outflow} 人`
      },
    },
    legend: { top: 0, itemWidth: 10, itemHeight: 10, textStyle: { fontSize: 11 } },
    grid: { left: 36, right: 16, top: 34, bottom: 24 },
    xAxis: {
      type: 'category',
      data: rows.map((r) => `${r.month}月`),
      axisLabel: { fontSize: 10, interval: 1 },
    },
    yAxis: { type: 'value', splitLine: { lineStyle: { color: '#f0f2f7' } }, axisLabel: { fontSize: 10 } },
    series: [
      {
        name: '入职',
        type: 'bar',
        barWidth: 9,
        data: rows.map((r) => r.inflow),
        itemStyle: { color: '#3b6ef5' },
        label: {
          show: true,
          position: 'top',
          fontSize: 9,
          formatter: (p: { value: number }) => (p.value > 0 ? String(p.value) : ''),
        },
      },
      {
        name: '离职',
        type: 'bar',
        barWidth: 9,
        data: rows.map((r) => r.outflow),
        itemStyle: { color: '#f97316' },
        label: {
          show: true,
          position: 'top',
          fontSize: 9,
          formatter: (p: { value: number }) => (p.value > 0 ? String(p.value) : ''),
        },
      },
    ],
  })
  charts.push(chart)
}

function renderTypes(d: FlowVO) {
  if (!typeChart.value) return
  const chart = echarts.init(typeChart.value)
  chart.setOption({
    tooltip: { trigger: 'item', formatter: '{b}: {c} 条（{d}%）' },
    legend: { bottom: 0, itemWidth: 10, itemHeight: 10, textStyle: { fontSize: 11 } },
    series: [
      {
        type: 'pie',
        radius: ['32%', '52%'],
        center: ['50%', '42%'],
        data: d.movementTypes.map((i) => ({ name: i.name, value: i.count })),
        label: { position: 'inside', formatter: '{c}', fontSize: 10, color: '#fff' },
      },
    ],
    color: ['#3b6ef5', '#0891b2', '#16a34a', '#f59e0b', '#7c3aed', '#94a3b8'],
  })
  charts.push(chart)
}

function metricColor(metric: DeptMetric, value: number) {
  if (metric === 'net') {
    return value < 0 ? '#dc2626' : '#16a34a'
  }
  if (metric === 'churnRate' && value >= 10) {
    return '#dc2626'
  }
  return '#3b6ef5'
}

function renderDept() {
  if (!deptChart.value || !data.value) return
  deptInstance?.dispose()
  const rows = data.value.deptRows
  const metric = deptMetric.value
  const unit = metric === 'churnRate' ? '%' : metric === 'internalMove' ? '人次' : '人'
  const values = rows.map((r) => r[metric])
  const chart = echarts.init(deptChart.value)
  chart.setOption({
    tooltip: {
      trigger: 'axis',
      axisPointer: { type: 'shadow' },
      formatter: (params: unknown) => {
        const list = (Array.isArray(params) ? params : [params]) as Array<{ dataIndex: number }>
        const row = rows[list[0]?.dataIndex]
        if (!row) return ''
        return `<strong>${row.deptName}</strong><br/>在职人数：${row.headcount} 人<br/>`
          + `入职：${row.inflow} 人<br/>离职：${row.outflow} 人<br/>净增：${row.net} 人<br/>`
          + `内部异动：${row.internalMove} 人次<br/>离职率：${row.churnRate}%`
      },
    },
    grid: { left: 96, right: 44, top: 16, bottom: 28 },
    xAxis: {
      type: 'value',
      name: unit,
      axisLabel: { fontSize: 10 },
      splitLine: { lineStyle: { color: '#f0f2f7' } },
    },
    yAxis: {
      type: 'category',
      inverse: true,
      data: rows.map((r) => r.deptName),
      axisTick: { show: false },
      axisLabel: { fontSize: 11 },
    },
    series: [
      {
        type: 'bar',
        barWidth: 14,
        data: values,
        itemStyle: { color: (p: { dataIndex: number }) => metricColor(metric, values[p.dataIndex]) },
        label: {
          show: true,
          position: 'right',
          fontSize: 10,
          color: '#565b64',
          formatter: `{c}${unit === '%' ? '%' : ''}`,
        },
      },
    ],
  })
  deptInstance = chart
}

function pickDeptMetric(metric: DeptMetric) {
  deptMetric.value = metric
  renderDept()
}

onMounted(load)

onBeforeUnmount(disposeAll)
</script>

<template>
  <div class="page" v-loading="loading">
    <div class="page-eyebrow">Talent Flow</div>
    <h2 class="page-title">人才流动分析</h2>
    <p class="page-sub">入职、离职、岗位流动与部门对比；净增与离职率按自然年统计。</p>

    <div class="stat-grid">
      <div v-for="k in data?.kpis || []" :key="k.code" class="stat-card">
        <div class="stat-label">{{ k.label }}</div>
        <div class="stat-value">{{ k.value }}<span class="unit">{{ k.unit }}</span></div>
        <div class="stat-hint">{{ k.hint }}</div>
      </div>
    </div>

    <div class="chart-grid">
      <div class="chart-box">
        <div class="chart-title">人员流入趋势</div>
        <div ref="inflowChart" class="chart-canvas" />
      </div>
      <div class="chart-box">
        <div class="chart-title">人员流出趋势</div>
        <div ref="outflowChart" class="chart-canvas" />
      </div>
      <div class="chart-box">
        <div class="chart-title">各岗位流动占比</div>
        <div class="chart-hint">当年入职 / 离职人数，Top 8 岗位 + 其他</div>
        <div ref="positionChart" class="chart-canvas tall" />
      </div>
      <div class="chart-box">
        <div class="chart-title">流动周期分布</div>
        <div class="chart-hint">当前自然年逐月入职与离职</div>
        <div ref="monthlyChart" class="chart-canvas" />
      </div>
      <div class="chart-box">
        <div class="chart-title">异动类型分布</div>
        <div ref="typeChart" class="chart-canvas" />
      </div>
      <div class="chart-box">
        <div class="chart-head">
          <div class="chart-title">部门流动对比</div>
          <div class="metric-switch">
            <button
              v-for="m in deptMetrics"
              :key="m.value"
              :class="{ active: deptMetric === m.value }"
              @click="pickDeptMetric(m.value)"
            >
              {{ m.label }}
            </button>
          </div>
        </div>
        <div class="chart-hint">切换维度查看各部门当年入职 / 离职 / 净增 / 异动 / 离职率</div>
        <div ref="deptChart" class="chart-canvas tall" />
      </div>
    </div>
  </div>
</template>

<style scoped>
.chart-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
}
.chart-box {
  border: 1px solid var(--tp-line);
  border-radius: 10px;
  padding: 12px 14px 8px;
  background: #fff;
}
.chart-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}
.chart-title {
  font-size: 13px;
  font-weight: 600;
}
.chart-hint {
  font-size: 11px;
  color: var(--tp-sub);
  margin-top: 4px;
}
.chart-canvas {
  height: 240px;
  width: 100%;
}
.chart-canvas.tall {
  height: 320px;
}
.metric-switch {
  display: inline-flex;
  gap: 2px;
  padding: 2px;
  border-radius: 8px;
  background: #f4f6fa;
}
.metric-switch button {
  border: none;
  background: transparent;
  padding: 4px 10px;
  border-radius: 6px;
  font-size: 11.5px;
  color: #565b64;
  cursor: pointer;
  transition: background 0.15s ease, color 0.15s ease;
}
.metric-switch button:hover {
  color: var(--tp-primary);
}
.metric-switch button.active {
  background: #fff;
  color: var(--tp-primary);
  font-weight: 600;
  box-shadow: 0 1px 2px rgba(16, 24, 40, 0.08);
}
@media (max-width: 960px) {
  .chart-grid {
    grid-template-columns: 1fr;
  }
  .chart-canvas.tall {
    height: 300px;
  }
}
</style>

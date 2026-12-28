<script setup lang="ts">
import { nextTick, onMounted, ref } from 'vue'
import * as echarts from 'echarts'
import { getCapitalBoard, type CapitalVO, type Distribution } from '@/api/analyticsS2'

const loading = ref(false)
const data = ref<CapitalVO | null>(null)
const eduChart = ref<HTMLDivElement>()
const tenureChart = ref<HTMLDivElement>()
const flowChart = ref<HTMLDivElement>()
const deptChart = ref<HTMLDivElement>()
let charts: echarts.ECharts[] = []

async function load() {
  loading.value = true
  try {
    data.value = await getCapitalBoard()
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

  if (eduChart.value) {
    const chart = echarts.init(eduChart.value)
    chart.setOption({
      tooltip: { trigger: 'item', formatter: '{b}: {c} 人（{d}%）' },
      legend: { bottom: 0 },
      series: [
        {
          type: 'pie',
          radius: ['34%', '52%'],
          center: ['50%', '44%'],
          data: d.education.map((i: Distribution) => ({ name: i.name, value: i.count })),
          label: { position: 'inside', formatter: '{c}', fontSize: 11, color: '#fff' },
        },
      ],
      color: ['#3b6ef5', '#0891b2', '#16a34a', '#f59e0b', '#7c3aed', '#94a3b8'],
    })
    charts.push(chart)
  }

  if (tenureChart.value) {
    const chart = echarts.init(tenureChart.value)
    chart.setOption({
      tooltip: { trigger: 'axis' },
      grid: { left: 40, right: 20, top: 20, bottom: 30 },
      xAxis: { type: 'category', data: d.tenure.map((i) => i.name), axisLabel: { fontSize: 11 } },
      yAxis: { type: 'value', splitLine: { lineStyle: { color: '#f0f2f7' } } },
      series: [{ type: 'bar', data: d.tenure.map((i) => i.count), itemStyle: { color: '#3b6ef5' }, barWidth: 22 }],
    })
    charts.push(chart)
  }

  if (flowChart.value) {
    const chart = echarts.init(flowChart.value)
    chart.setOption({
      tooltip: { trigger: 'axis' },
      legend: { data: ['入职', '离职'], bottom: 0 },
      grid: { left: 40, right: 20, top: 20, bottom: 45 },
      xAxis: { type: 'category', data: d.flowTrend.map((p) => String(p.year)) },
      yAxis: { type: 'value', splitLine: { lineStyle: { color: '#f0f2f7' } } },
      series: [
        { name: '入职', type: 'line', data: d.flowTrend.map((p) => p.inflow), smooth: true, itemStyle: { color: '#3b6ef5' } },
        { name: '离职', type: 'line', data: d.flowTrend.map((p) => p.outflow), smooth: true, itemStyle: { color: '#f97316' } },
      ],
    })
    charts.push(chart)
  }

  if (deptChart.value) {
    const rows = d.deptRows
    const chart = echarts.init(deptChart.value)
    chart.setOption({
      tooltip: {
        trigger: 'axis',
        axisPointer: { type: 'shadow' },
        formatter: (params: unknown) => {
          const list = (Array.isArray(params) ? params : [params]) as Array<{ dataIndex: number }>
          const row = rows[list[0]?.dataIndex]
          if (!row) return ''
          return `<strong>${row.deptName}</strong><br/>`
            + `在职人数：${row.headcount} 人<br/>平均绩效：${row.avgPerf}<br/>`
            + `平均潜力：${row.avgPotential}<br/>关键岗位：${row.keyPositions} 个<br/>`
            + `岗位覆盖：${row.keyCoverage}%<br/>开放预警：${row.warningCount} 条`
        },
      },
      legend: { top: 0, itemWidth: 10, itemHeight: 10, textStyle: { fontSize: 11 } },
      grid: { left: 96, right: 56, top: 40, bottom: 20 },
      yAxis: {
        type: 'category',
        inverse: true,
        data: rows.map((r) => r.deptName),
        axisTick: { show: false },
        axisLabel: { fontSize: 11 },
      },
      xAxis: [
        {
          type: 'value',
          name: '人数',
          position: 'bottom',
          axisLabel: { fontSize: 10 },
          splitLine: { lineStyle: { color: '#f0f2f7' } },
        },
        {
          type: 'value',
          name: '分',
          min: 0,
          max: 100,
          position: 'top',
          axisLabel: { fontSize: 10 },
          axisLine: { show: false },
          splitLine: { show: false },
        },
      ],
      series: [
        {
          name: '在职人数',
          type: 'bar',
          xAxisIndex: 0,
          barWidth: 14,
          data: rows.map((r) => r.headcount),
          itemStyle: { color: '#3b6ef5' },
          label: { show: true, position: 'right', fontSize: 10, color: '#565b64' },
        },
        {
          name: '平均绩效',
          type: 'line',
          xAxisIndex: 1,
          data: rows.map((r) => r.avgPerf),
          symbol: 'circle',
          symbolSize: 7,
          lineStyle: { width: 1.5 },
          itemStyle: { color: '#16a34a' },
        },
        {
          name: '平均潜力',
          type: 'line',
          xAxisIndex: 1,
          data: rows.map((r) => r.avgPotential),
          symbol: 'diamond',
          symbolSize: 7,
          lineStyle: { width: 1.5 },
          itemStyle: { color: '#f59e0b' },
        },
      ],
    })
    charts.push(chart)
  }
}

onMounted(load)
</script>

<template>
  <div class="page" v-loading="loading">
    <div class="page-eyebrow">Human Capital</div>
    <h2 class="page-title">人力资本看板</h2>
    <p class="page-sub">人才结构、学历/年龄/司龄、关键岗位覆盖与部门对比；口径与员工档案一致。</p>

    <div class="stat-grid">
      <div v-for="k in data?.kpis || []" :key="k.code" class="stat-card">
        <div class="stat-label">{{ k.label }}</div>
        <div class="stat-value">{{ k.value }}<span class="unit">{{ k.unit }}</span></div>
        <div class="stat-hint">{{ k.hint }}</div>
      </div>
    </div>

    <div class="chart-grid">
      <div class="chart-box">
        <div class="chart-title">学历结构</div>
        <div ref="eduChart" class="chart-canvas" />
      </div>
      <div class="chart-box">
        <div class="chart-title">司龄分布</div>
        <div ref="tenureChart" class="chart-canvas" />
      </div>
      <div class="chart-box wide">
        <div class="chart-title">近 5 年入离职趋势</div>
        <div ref="flowChart" class="chart-canvas" />
      </div>
    </div>

    <div class="chart-box dept-box">
      <div class="chart-title">部门人才资本</div>
      <div class="dept-hint">柱 = 在职人数；折线 = 平均绩效 / 平均潜力（0–100 分）；岗位覆盖与预警见悬浮提示</div>
      <div ref="deptChart" class="dept-canvas" />
    </div>
  </div>
</template>

<style scoped>
.chart-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
  margin-bottom: 18px;
}
.chart-box {
  border: 1px solid var(--tp-border);
  border-radius: 10px;
  padding: 12px 14px 8px;
  background: #fff;
}
.chart-box.wide {
  grid-column: span 2;
}
.chart-title {
  font-size: 13px;
  font-weight: 600;
}
.chart-canvas {
  height: 260px;
  width: 100%;
}
.dept-box {
  margin-top: 18px;
}
.dept-hint {
  font-size: 11px;
  color: var(--tp-sub);
  margin-top: 4px;
}
.dept-canvas {
  height: 420px;
  width: 100%;
}
.stat-hint {
  font-size: 11px;
  color: var(--tp-sub);
  margin-top: 4px;
}
</style>

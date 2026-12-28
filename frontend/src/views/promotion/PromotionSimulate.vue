<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, reactive, ref, watch } from 'vue'
import * as echarts from 'echarts'
import { ElMessage } from 'element-plus'
import { listPositions, type Position } from '@/api/archive'
import { useEmployeePicker } from '@/composables/useEmployeePicker'
import {
  getSensitivity,
  listPlans,
  simulatePromotion,
  type PlanVO,
  type SensitivityVO,
  type SimulateVO,
} from '@/api/promotion'

const loading = ref(false)
const { employees, employeeLoading, searchEmployees } = useEmployeePicker()
const positions = ref<Position[]>([])
const plans = ref<PlanVO[]>([])
const results = ref<SimulateVO[]>([])

// 敏感性热力图
const sensitivity = ref<SensitivityVO | null>(null)
const heatmapLoading = ref(false)
const heatmapEl = ref<HTMLDivElement>()
let heatChart: echarts.ECharts | null = null

const form = reactive({
  employeeId: 0,
  targetPositionId: 0,
  planId: null as number | null,
})

const stats = computed(() => {
  const avgFit = results.value.length
    ? (results.value.reduce((s, r) => s + Number(r.fitScore || 0), 0) / results.value.length).toFixed(1)
    : '0.0'
  const avgMatch = results.value.length
    ? (results.value.reduce((s, r) => s + Number(r.positionMatch || 0), 0) / results.value.length).toFixed(1)
    : '0.0'
  const risky = results.value.filter((r) => r.riskDesc && r.riskDesc !== '—').length
  return [
    { label: '本次模拟', value: results.value.length, unit: '次' },
    { label: '平均适配度', value: avgFit, unit: '分' },
    { label: '平均岗位匹配', value: avgMatch, unit: '分' },
    { label: '存在风险项', value: risky, unit: '次', danger: risky > 0 },
  ]
})

async function doSimulate() {
  if (!form.employeeId || !form.targetPositionId) {
    ElMessage.warning('请选择员工与目标岗位')
    return
  }
  loading.value = true
  heatmapLoading.value = true
  try {
    const res = await simulatePromotion(form.employeeId, form.targetPositionId, form.planId)
    results.value.unshift(res)
    ElMessage.success('晋升适配模拟已完成')
    // 热力图是增强功能，失败不影响主功能
    try {
      sensitivity.value = await getSensitivity(form.employeeId, form.targetPositionId)
      await nextTick()
      renderHeatmap()
    } catch {
      sensitivity.value = null
    }
  } finally {
    loading.value = false
    heatmapLoading.value = false
  }
}

function renderHeatmap() {
  if (!heatmapEl.value || !sensitivity.value) return
  if (!heatChart) heatChart = echarts.init(heatmapEl.value)
  const vo = sensitivity.value
  // 组装 data: [[j, i, value]] 格式，i=参与率索引, j=通过率索引
  const data: [number, number, number][] = []
  for (let i = 0; i < vo.rateLabels.length; i++) {
    for (let j = 0; j < vo.passLabels.length; j++) {
      data.push([j, i, vo.heatmap[i][j]])
    }
  }
  heatChart.setOption({
    tooltip: {
      position: 'top',
      formatter: (p: any) =>
        `${vo.rateLabels[p.value[1]]} 参与率 × ${vo.passLabels[p.value[0]]} 通过率<br/>提升值：${p.value[2]}分`,
    },
    grid: { left: 80, right: 20, top: 40, bottom: 90 },
    xAxis: {
      type: 'category',
      data: vo.passLabels,
      name: '通过率',
      nameLocation: 'middle',
      nameGap: 28,
      splitArea: { show: true },
      axisLabel: { fontSize: 11 },
      nameTextStyle: { fontSize: 12 },
    },
    yAxis: {
      type: 'category',
      data: vo.rateLabels,
      name: '参与率',
      nameLocation: 'middle',
      nameGap: 55,
      splitArea: { show: true },
      axisLabel: { fontSize: 11 },
      nameTextStyle: { fontSize: 12 },
    },
    visualMap: {
      min: Math.min(...data.map((d) => d[2])),
      max: Math.max(...data.map((d) => d[2])),
      calculable: true,
      orient: 'horizontal',
      left: 'center',
      bottom: 10,
      height: 16,
      inRange: { color: ['#eef3ff', '#2b8bf5', '#1d4ed8', '#0f2c8f'] },
      textStyle: { fontSize: 11 },
    },
    series: [
      {
        name: '提升值',
        type: 'heatmap',
        data,
        label: { show: true, fontSize: 10, color: '#fff' },
        emphasis: {
          itemStyle: { shadowBlur: 10, shadowColor: 'rgba(0,0,0,0.25)' },
        },
      },
    ],
  })
  heatChart.resize()
}

// 响应式
const ro = new ResizeObserver(() => heatChart?.resize())

onMounted(async () => {
  ro.observe(document.body)
  positions.value = await listPositions()
  plans.value = await listPlans()
  await searchEmployees('')
})

watch(sensitivity, () => sensitivity.value && nextTick(renderHeatmap))

onUnmounted(() => {
  ro.disconnect()
  heatChart?.dispose()
})
</script>

<template>
  <div class="page" v-loading="loading">
    <div class="page-eyebrow">Promotion Simulate</div>
    <h2 class="page-title">晋升模拟</h2>
    <p class="page-sub">输入员工与目标岗位，输出适配度、岗位匹配、风险与结论；结果落库可复盘。</p>

    <div class="stat-grid">
      <div v-for="s in stats" :key="s.label" class="stat-card">
        <div class="stat-label">{{ s.label }}</div>
        <div :class="['stat-value', { danger: s.danger }]">{{ s.value }}<span class="unit">{{ s.unit }}</span></div>
      </div>
    </div>

    <div class="sim-panel">
      <div class="sim-form">
        <div class="sim-title">模拟参数</div>
        <el-form label-position="top">
          <el-form-item label="员工">
            <el-select v-model="form.employeeId" filterable remote :remote-method="searchEmployees" :loading="employeeLoading" placeholder="输入姓名搜索" style="width: 100%">
              <el-option v-for="e in employees" :key="e.id" :label="`${e.name}（${e.employeeNo}）`" :value="e.id" />
            </el-select>
          </el-form-item>
          <el-form-item label="目标岗位">
            <el-select v-model="form.targetPositionId" filterable style="width: 100%">
              <el-option v-for="p in positions" :key="p.id" :label="p.positionName" :value="p.id" />
            </el-select>
          </el-form-item>
          <el-form-item label="参考晋升方案（可选）">
            <el-select v-model="form.planId" clearable style="width: 100%">
              <el-option v-for="p in plans" :key="p.id" :label="p.planName" :value="p.id" />
            </el-select>
          </el-form-item>
          <el-button type="primary" style="width: 100%" @click="doSimulate">开始模拟</el-button>
        </el-form>
      </div>

      <div class="sim-result">
        <div v-if="!results.length" class="empty-result">选择员工与目标岗位后开始模拟</div>
        <template v-else>
          <div class="result-head">
            <div>
              <div class="result-name">{{ results[0].name }} → {{ results[0].positionName }}</div>
              <div class="cell-sub">{{ results[0].generateTime }}</div>
            </div>
            <el-tag :type="results[0].fitScore >= 80 ? 'success' : results[0].fitScore >= 60 ? 'warning' : 'danger'">
              适配度 {{ results[0].fitScore }}
            </el-tag>
          </div>
          <div class="result-metrics">
            <div class="metric">
              <div class="metric-label">晋升适配度</div>
              <div class="metric-value">{{ results[0].fitScore }}</div>
            </div>
            <div class="metric">
              <div class="metric-label">岗位匹配度</div>
              <div class="metric-value">{{ results[0].positionMatch }}</div>
            </div>
          </div>
          <div class="result-block">
            <div class="block-title">风险提示</div>
            <div class="block-text">{{ results[0].riskDesc || '—' }}</div>
          </div>
          <div class="result-block">
            <div class="block-title">评估结论</div>
            <div class="block-text">{{ results[0].conclusion || '—' }}</div>
          </div>
        </template>
      </div>
    </div>

    <!-- 敏感性热力图 -->
    <div v-if="sensitivity" class="heat-block">
      <div class="heat-head">
        <div>
          <div class="section-title">培育投入敏感性分析</div>
          <div class="heat-subtitle">在当前适配度下，不同参与率 × 通过率组合能带来的预期晋升提升值</div>
        </div>
        <div class="heat-insights">
          <div class="insight-item">
            <div class="insight-label">默认提升</div>
            <div class="insight-value">{{ sensitivity.baseValue }}分</div>
          </div>
          <div class="insight-arrow">→</div>
          <div class="insight-item best">
            <div class="insight-label">最高可达</div>
            <div class="insight-value">{{ sensitivity.bestValue }}分</div>
          </div>
          <div class="insight-item combo">
            <div class="insight-label">最佳组合</div>
            <div class="insight-value small">{{ sensitivity.bestCombo }}</div>
          </div>
        </div>
      </div>
      <div ref="heatmapEl" class="chart-heatmap"></div>
      <div class="heat-caption">
        提升值 = 基础增益(20) × 参与率 × 通过率 × 技能适配系数；颜色越深表示该组合下培育 ROI 越高
      </div>
    </div>

    <div v-if="results.length > 1" class="history-block">
      <div class="section-title">本次模拟记录</div>
      <el-table :data="results.slice(1)" class="flat-table" style="width: 100%">
        <el-table-column prop="name" label="员工" width="120" />
        <el-table-column prop="positionName" label="目标岗位" width="160" />
        <el-table-column prop="fitScore" label="适配度" width="90" />
        <el-table-column prop="positionMatch" label="岗位匹配" width="100" />
        <el-table-column prop="riskDesc" label="风险" min-width="260" />
        <el-table-column prop="generateTime" label="时间" width="160" />
      </el-table>
    </div>
  </div>
</template>

<style scoped>
.sim-panel {
  display: grid;
  grid-template-columns: 340px 1fr;
  gap: 18px;
  margin-bottom: 18px;
}
.sim-form,
.sim-result {
  border: 1px solid var(--tp-border);
  border-radius: 10px;
  padding: 16px;
  background: #fff;
}
.sim-title {
  font-size: 13px;
  font-weight: 600;
  margin-bottom: 10px;
}
.empty-result {
  height: 260px;
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--tp-sub);
  font-size: 13px;
}
.result-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 14px;
}
.result-name {
  font-size: 15px;
  font-weight: 600;
}
.result-metrics {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
  margin-bottom: 14px;
}
.metric {
  border-radius: 8px;
  background: #f8fafc;
  padding: 10px 12px;
}
.metric-label {
  font-size: 11.5px;
  color: var(--tp-sub);
}
.metric-value {
  font-size: 24px;
  font-weight: 700;
  margin-top: 2px;
}
.result-block {
  margin-top: 10px;
}
.block-title {
  font-size: 12.5px;
  font-weight: 600;
  margin-bottom: 4px;
}
.block-text {
  font-size: 12.5px;
  color: var(--tp-sub);
  line-height: 1.6;
}
.cell-sub {
  font-size: 11.5px;
  color: var(--tp-sub);
  line-height: 1.4;
  margin-top: 2px;
}

/* 热力图样式 */
.heat-block {
  border: 1px solid var(--tp-border);
  border-radius: 10px;
  padding: 14px 18px 10px;
  margin-bottom: 18px;
  background: #fff;
}
.heat-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 6px;
}
.section-title {
  font-size: 13px;
  font-weight: 600;
  margin-bottom: 2px;
}
.heat-subtitle {
  font-size: 11.5px;
  color: var(--tp-sub);
}
.heat-insights {
  display: flex;
  align-items: center;
  gap: 12px;
}
.insight-item {
  text-align: center;
  padding: 6px 12px;
  border-radius: 8px;
  background: #f4f7fb;
}
.insight-item.best {
  background: linear-gradient(135deg, #e6f4ff, #dbeaff);
}
.insight-label {
  font-size: 11px;
  color: var(--tp-sub);
}
.insight-value {
  font-size: 20px;
  font-weight: 700;
  color: #1d4ed8;
  line-height: 1.1;
}
.insight-value.small {
  font-size: 13px;
  font-weight: 600;
}
.insight-arrow {
  color: var(--tp-sub);
  font-size: 16px;
}
.chart-heatmap {
  height: 340px;
  width: 100%;
}
.heat-caption {
  font-size: 11px;
  color: var(--tp-sub);
  text-align: center;
  padding-top: 4px;
}

.history-block {
  margin-top: 8px;
}
</style>

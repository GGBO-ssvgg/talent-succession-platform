<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, ref, watch } from 'vue'
import * as echarts from 'echarts'
import { ElMessage } from 'element-plus'
import {
  compareCandidates,
  exportCandidates,
  getConversion,
  listCandidates,
  listPlans,
  runFilter,
  type CandidateVO,
  type ConversionVO,
  type PlanVO,
} from '@/api/promotion'

const loading = ref(false)
const plans = ref<PlanVO[]>([])
const selectedPlanId = ref<number | null>(null)
const candidates = ref<CandidateVO[]>([])
const selectedRows = ref<CandidateVO[]>([])
const compareRows = ref<CandidateVO[]>([])
const compareVisible = ref(false)

// 雷达图
const radarChartEl = ref<HTMLDivElement>()
let radarChart: echarts.ECharts | null = null

// 培育转化率
const conversionData = ref<ConversionVO | null>(null)

const selectedPlan = computed(() => plans.value.find((p) => p.id === selectedPlanId.value) || null)

const stats = computed(() => {
  const qualified = candidates.value.filter((c) => c.qualified === 1).length
  const avg = candidates.value.length
    ? (candidates.value.reduce((s, c) => s + Number(c.comprehensiveScore || 0), 0) / candidates.value.length).toFixed(1)
    : '0.0'
  return [
    { label: '候选人数', value: candidates.value.length, unit: '人' },
    { label: '达标人数', value: qualified, unit: '人' },
    { label: '未达标', value: candidates.value.length - qualified, unit: '人', danger: candidates.value.length - qualified > 0 },
    { label: '平均综合分', value: avg, unit: '分' },
  ]
})

async function fetchPlans() {
  plans.value = await listPlans()
  if (!selectedPlanId.value && plans.value.length) {
    selectedPlanId.value = plans.value[0].id
  }
}

async function fetchCandidates() {
  if (!selectedPlanId.value) {
    candidates.value = []
    return
  }
  loading.value = true
  try {
    candidates.value = await listCandidates(selectedPlanId.value)
  } finally {
    loading.value = false
  }
}

async function onPlanChange() {
  await fetchCandidates()
}

async function doRun() {
  if (!selectedPlanId.value) return
  loading.value = true
  try {
    const res = await runFilter(selectedPlanId.value)
    ElMessage.success(res.message)
    conversionData.value = null
    await Promise.all([fetchCandidates(), fetchPlans(), fetchConversion()])
  } finally {
    loading.value = false
  }
  await nextTick()
  await nextTick()
}

function onSelectionChange(rows: CandidateVO[]) {
  selectedRows.value = rows
}

async function doCompare() {
  if (!selectedPlan.value || !selectedRows.value.length) {
    ElMessage.warning('请先勾选 2~5 名候选人')
    return
  }
  if (selectedRows.value.length > 5) {
    ElMessage.warning('最多对比 5 名候选人')
    return
  }
  compareRows.value = await compareCandidates(
    selectedPlan.value.targetPositionId,
    selectedRows.value.map((r) => r.employeeId),
  )
  compareVisible.value = true
  await nextTick()
  renderRadar()
}

function doExport() {
  if (!selectedPlanId.value) return
  exportCandidates(selectedPlanId.value)
  ElMessage.success('已开始导出候选名单')
}

// ---------- 雷达图 ----------
function renderRadar() {
  if (!radarChartEl.value || !compareRows.value.length) return
  if (!radarChart) radarChart = echarts.init(radarChartEl.value)
  radarChart.setOption({
    legend: { data: compareRows.value.map((r) => r.name), bottom: 0, icon: 'circle', itemWidth: 8 },
    radar: {
      indicator: [
        { name: '绩效', max: 100 },
        { name: '潜力', max: 100 },
        { name: '技能匹配', max: 100 },
        { name: '工龄折算', max: 100 },
      ],
      radius: '65%',
      center: ['50%', '48%'],
      axisName: { color: '#6b7280', fontSize: 11 },
      splitLine: { lineStyle: { color: '#eef1f7' } },
      splitArea: { areaStyle: { color: ['#fbfcff', '#f6f8fd'] } },
    },
    series: [
      {
        type: 'radar',
        emphasis: { lineStyle: { width: 3 } },
        data: compareRows.value.map((r, i) => ({
          name: r.name,
          value: [r.perfScore, r.potentialScore, r.skillMatch, r.workYears],
          symbol: 'circle',
          symbolSize: 6,
          areaStyle: { opacity: 0.15 },
        })),
      },
    ],
  })
  radarChart.resize()
}

// ---------- 培育→晋升转化率 ----------
async function fetchConversion() {
  try {
    conversionData.value = await getConversion(selectedPlanId.value)
  } catch {
    conversionData.value = null
  }
}

// 响应容器变化
const ro = new ResizeObserver(() => {
  radarChart?.resize()
})

watch(compareVisible, (v) => {
  if (v) nextTick(renderRadar)
})

onMounted(async () => {
  ro.observe(document.body)
  await fetchPlans()
  // 进页面自动跑一次筛选，漏斗 + 候选人 + 培育效率分析全部出
  if (selectedPlanId.value) {
    await doRun()
  }
})

onUnmounted(() => {
  ro.disconnect()
  radarChart?.dispose()
})
</script>

<template>
  <div class="page" v-loading="loading">
    <div class="page-eyebrow">Promotion Candidates</div>
    <h2 class="page-title">晋升候选</h2>
    <p class="page-sub">按方案运行筛选，硬条件全部达标才进入名单；支持多候选人对比与名单导出。</p>

    <div class="stat-grid">
      <div v-for="s in stats" :key="s.label" class="stat-card">
        <div class="stat-label">{{ s.label }}</div>
        <div :class="['stat-value', { danger: s.danger }]">{{ s.value }}<span class="unit">{{ s.unit }}</span></div>
      </div>
    </div>

    <!-- 培育→晋升 转化率 -->
    <div v-if="conversionData" class="chart-block">
      <div class="chart-title-row">
        <span class="chart-title">培育效率分析</span>
        <span class="chart-subtitle">培育组 vs 对照组 的晋升达标率差异</span>
      </div>
      <!-- 文字说明 -->
      <div class="conv-narrative">
        <template v-if="conversionData.gain >= 0">
          在 <b>本部门 {{ conversionData.trainedTotal + conversionData.controlTotal }} 名在职员工</b> 中，
          参加培育的 <b>{{ conversionData.trainedTotal }} 人</b> 晋升达标率为
          <b class="positive">{{ conversionData.trainedRate }}%</b>，
          未参加培育的 <b>{{ conversionData.controlTotal }} 人</b> 达标率为
          <b class="muted">{{ conversionData.controlRate }}%</b>，
          <b class="positive">培育效果 +{{ conversionData.gain }}%</b>。
        </template>
        <template v-else>
          在 <b>本部门 {{ conversionData.trainedTotal + conversionData.controlTotal }} 名在职员工</b> 中，
          参加培育的 <b>{{ conversionData.trainedTotal }} 人</b> 晋升达标率为
          <b class="negative">{{ conversionData.trainedRate }}%</b>，
          未参加培育的 <b>{{ conversionData.controlTotal }} 人</b> 达标率为
          <b class="muted">{{ conversionData.controlRate }}%</b>，
          <b class="negative">培育效果 {{ conversionData.gain }}%</b>。
          建议检查该部门培育方案——可能课程内容与晋升要求不匹配。
        </template>
        <br><b>指标含义：</b>
        培育组 = 有学习路径记录的员工；对照组 = 本部门同期未参加培育的员工。
        <b>培育效果 = 培育组达标率 − 对照组达标率</b>，数值越高说明该部门的培训对晋升越有帮助。
      </div>
      <div class="conv-summary">
        <div class="conv-item">
          <div class="conv-label">培育组达标率</div>
          <div class="conv-value primary">{{ conversionData.trainedRate }}%</div>
          <div class="conv-sub">{{ conversionData.trainedQualified }}/{{ conversionData.trainedTotal }} 人</div>
        </div>
        <div class="conv-arrow">
          <span :class="['conv-gain', conversionData.gain >= 0 ? 'positive' : 'negative']">
            {{ conversionData.gain >= 0 ? '+' : '' }}{{ conversionData.gain }}%
          </span>
          <span class="conv-gain-label">培育效果</span>
        </div>
        <div class="conv-item">
          <div class="conv-label">对照组达标率</div>
          <div class="conv-value">{{ conversionData.controlRate }}%</div>
          <div class="conv-sub">{{ conversionData.controlQualified }}/{{ conversionData.controlTotal }} 人</div>
        </div>
      </div>
    </div>

    <div class="toolbar">
      <div class="filters">
        <el-select v-model="selectedPlanId" placeholder="选择晋升方案" style="width: 260px" @change="onPlanChange">
          <el-option v-for="p in plans" :key="p.id" :label="`${p.planName}（${p.positionName}）`" :value="p.id" />
        </el-select>
        <el-button type="primary" :loading="loading" @click="doRun">运行筛选</el-button>
      </div>
      <div class="actions">
        <el-button :disabled="!selectedRows.length" @click="doCompare">对比选中（{{ selectedRows.length }}）</el-button>
        <el-button :disabled="!selectedPlanId" @click="doExport">导出名单</el-button>
      </div>
    </div>

    <el-table :data="candidates" class="flat-table" style="width: 100%" @selection-change="onSelectionChange">
      <el-table-column type="selection" width="46" />
      <el-table-column label="员工" min-width="150">
        <template #default="{ row }">
          <div class="cell-main">{{ row.name }}</div>
          <div class="cell-sub">{{ row.deptName }} · {{ row.positionName }}</div>
        </template>
      </el-table-column>
      <el-table-column label="达标" width="80">
        <template #default="{ row }">
          <el-tag size="small" :type="row.qualified === 1 ? 'success' : 'danger'">
            {{ row.qualified === 1 ? '达标' : '未达标' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="comprehensiveScore" label="综合分" width="90" />
      <el-table-column prop="perfScore" label="绩效" width="80" />
      <el-table-column prop="potentialScore" label="潜力" width="80" />
      <el-table-column prop="skillMatch" label="技能匹配" width="100" />
      <el-table-column prop="workYears" label="工龄" width="80" />
      <el-table-column label="未达标原因" min-width="240">
        <template #default="{ row }">
          <el-tooltip :content="row.failReasons || '全部硬条件达标'" placement="top" :show-after="300">
            <div class="desc-line">{{ row.failReasons || '全部硬条件达标' }}</div>
          </el-tooltip>
        </template>
      </el-table-column>
      <template #empty>
        <div style="padding: 32px 0; color: var(--tp-sub)">该方案暂无候选，请先点击「运行筛选」</div>
      </template>
    </el-table>

    <el-dialog v-model="compareVisible" title="候选人多维对比" width="960px">
      <!-- 雷达图 -->
      <div class="chart-block chart-block-in-dialog">
        <div ref="radarChartEl" class="chart-radar"></div>
      </div>
      <!-- 对比表格 -->
      <el-table :data="compareRows" class="flat-table" style="width: 100%; margin-top: 10px">
        <el-table-column prop="name" label="候选人" width="120" />
        <el-table-column prop="deptName" label="部门" width="120" />
        <el-table-column prop="comprehensiveScore" label="综合分" width="90" />
        <el-table-column prop="perfScore" label="绩效" width="80" />
        <el-table-column prop="potentialScore" label="潜力" width="80" />
        <el-table-column prop="skillMatch" label="技能匹配" width="100" />
        <el-table-column prop="workYears" label="工龄" width="80" />
        <el-table-column label="达标" width="80">
          <template #default="{ row }">
            <el-tag size="small" :type="row.qualified === 1 ? 'success' : 'danger'">
              {{ row.qualified === 1 ? '达标' : '未达标' }}
            </el-tag>
          </template>
        </el-table-column>
      </el-table>
      <template #footer>
        <el-button @click="compareVisible = false">关闭</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  margin-bottom: 14px;
}
.filters,
.actions {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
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
.desc-line {
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  font-size: 12.5px;
  color: var(--tp-sub);
  line-height: 1.5;
}

.chart-block {
  border: 1px solid var(--tp-line, #e5e7eb);
  border-radius: 10px;
  padding: 12px 18px 4px;
  margin-bottom: 14px;
  background: #fff;
}
.chart-block-in-dialog {
  padding: 6px;
  border: 1px solid var(--tp-line, #e5e7eb);
  border-radius: 8px;
}
.chart-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--tp-text, #111);
  margin-bottom: 2px;
}
/* 培育效率文字说明 */
.conv-narrative {
  font-size: 12.5px;
  color: #4b5563;
  line-height: 1.7;
  padding: 10px 14px;
  background: #f8fafc;
  border-left: 3px solid #2b8bf5;
  border-radius: 4px;
  margin-bottom: 14px;
}
.conv-narrative .positive { color: #10b981; }
.conv-narrative .negative { color: #ef4444; }
.conv-narrative .muted { color: #9ca3af; font-weight: 400; }
.chart-radar {
  height: 280px;
}
.chart-title-row {
  display: flex;
  align-items: baseline;
  gap: 10px;
  margin-bottom: 12px;
}
.chart-subtitle {
  font-size: 11.5px;
  color: var(--tp-sub);
}
.conv-summary {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 24px;
  padding: 14px 0 12px;
  margin-bottom: 6px;
}
.conv-item {
  text-align: center;
  min-width: 140px;
}
.conv-label {
  font-size: 11.5px;
  color: var(--tp-sub);
  margin-bottom: 4px;
}
.conv-value {
  font-size: 26px;
  font-weight: 700;
  color: #8c8c8c;
  line-height: 1.1;
}
.conv-value.primary {
  color: var(--tp-primary, #2b8bf5);
}
.conv-sub {
  font-size: 11px;
  color: var(--tp-sub);
  margin-top: 2px;
}
.conv-arrow {
  text-align: center;
  padding: 8px 20px;
  border-radius: 10px;
  background: linear-gradient(135deg, #f0f7ff, #fff);
  min-width: 120px;
}
.conv-gain {
  display: block;
  font-size: 22px;
  font-weight: 700;
  line-height: 1.1;
}
.conv-gain.positive {
  color: #10b981;
}
.conv-gain.negative {
  color: #ef4444;
}
.conv-gain-label {
  font-size: 11px;
  color: var(--tp-sub);
  margin-top: 2px;
}
</style>

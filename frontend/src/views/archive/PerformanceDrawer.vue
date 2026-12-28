<script setup lang="ts">
import { nextTick, reactive, ref, watch } from 'vue'
import * as echarts from 'echarts'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  deletePerformance,
  getDimensions,
  getEmployeePerformance,
  savePerformance,
  type DimensionVO,
  type PerformanceRecordVO,
} from '@/api/performance'
import type { EmployeeVO } from '@/api/archive'
import { useAuthStore } from '@/stores/auth'
import AppIcon from '@/components/AppIcon.vue'

const props = defineProps<{ modelValue: boolean; employee: EmployeeVO | null }>()
const emit = defineEmits<{ (e: 'update:modelValue', v: boolean): void }>()

const auth = useAuthStore()
const loading = ref(false)
const records = ref<PerformanceRecordVO[]>([])
const dimensions = ref<DimensionVO[]>([])
const chartRef = ref<HTMLDivElement>()
let chart: echarts.ECharts | null = null

const dialogVisible = ref(false)
const saving = ref(false)
const form = reactive({
  perfYear: new Date().getFullYear(),
  perfPeriod: 'YEAR',
  score: 80,
  rating: 'B',
  comment: '',
  dims: {} as Record<number, number>,
})

const ratingType: Record<string, 'success' | 'primary' | 'warning' | 'info' | 'danger'> = {
  S: 'success',
  A: 'primary',
  B: 'warning',
  C: 'info',
  D: 'danger',
}

function close() {
  emit('update:modelValue', false)
}

async function load() {
  if (!props.employee) return
  loading.value = true
  try {
    const [list, dims] = await Promise.all([
      getEmployeePerformance(props.employee.id),
      getDimensions(),
    ])
    records.value = list
    dimensions.value = dims
    await nextTick()
    renderChart()
  } finally {
    loading.value = false
  }
}

function renderChart() {
  if (!chartRef.value) return
  if (!chart) {
    chart = echarts.init(chartRef.value)
  }
  const sorted = [...records.value].sort((a, b) => a.perfYear - b.perfYear)
  chart.setOption({
    grid: { left: 40, right: 20, top: 30, bottom: 30 },
    tooltip: { trigger: 'axis' },
    xAxis: {
      type: 'category',
      data: sorted.map((r) => String(r.perfYear)),
      axisLine: { lineStyle: { color: '#e6e9f0' } },
      axisLabel: { color: '#6b7280' },
    },
    yAxis: {
      type: 'value',
      min: 0,
      max: 100,
      splitLine: { lineStyle: { color: '#f0f2f7' } },
      axisLabel: { color: '#6b7280' },
    },
    series: [
      {
        name: '绩效总分',
        type: 'line',
        smooth: true,
        symbolSize: 8,
        data: sorted.map((r) => Number(r.score)),
        itemStyle: { color: '#3b6ef5' },
        areaStyle: { color: 'rgba(59,110,245,0.12)' },
        markLine: {
          silent: true,
          symbol: 'none',
          lineStyle: { color: '#c7cddb', type: 'dashed' },
          data: [{ yAxis: 80, label: { formatter: 'A 线', color: '#6b7280' } }],
        },
      },
    ],
  })
  chart.resize()
}

function openCreate() {
  form.perfYear = new Date().getFullYear()
  form.perfPeriod = 'YEAR'
  form.score = 80
  form.rating = 'B'
  form.comment = ''
  form.dims = {}
  dimensions.value.forEach((d) => (form.dims[d.id] = 80))
  dialogVisible.value = true
}

function openEdit(row: PerformanceRecordVO) {
  form.perfYear = row.perfYear
  form.perfPeriod = row.perfPeriod
  form.score = Number(row.score)
  form.rating = row.rating
  form.comment = row.comment || ''
  form.dims = {}
  dimensions.value.forEach((d) => {
    const hit = row.dims.find((x) => x.dimensionId === d.id)
    form.dims[d.id] = hit ? Number(hit.score) : 80
  })
  dialogVisible.value = true
}

function recalcScore() {
  let total = 0
  let weight = 0
  dimensions.value.forEach((d) => {
    const score = Number(form.dims[d.id] ?? 0)
    total += score * Number(d.weight)
    weight += Number(d.weight)
  })
  form.score = weight ? Number((total / weight).toFixed(2)) : 0
}

async function submit() {
  if (!props.employee) return
  saving.value = true
  try {
    await savePerformance(props.employee.id, {
      perfYear: form.perfYear,
      perfPeriod: form.perfPeriod,
      score: Number(form.score),
      rating: form.rating,
      comment: form.comment,
      dims: dimensions.value.map((d) => ({ dimensionId: d.id, score: Number(form.dims[d.id] ?? 0) })),
    })
    ElMessage.success('已保存')
    dialogVisible.value = false
    await load()
  } finally {
    saving.value = false
  }
}

async function remove(row: PerformanceRecordVO) {
  try {
    await ElMessageBox.confirm(`删除 ${row.perfYear} 年绩效记录？`, '提示', { type: 'warning' })
  } catch {
    return
  }
  await deletePerformance(row.recordId)
  ElMessage.success('已删除')
  load()
}

watch(
  () => props.modelValue,
  (visible) => {
    if (visible) {
      nextTick(load)
    } else {
      chart?.dispose()
      chart = null
    }
  },
)
</script>

<template>
  <el-drawer :model-value="modelValue" size="720px" @update:model-value="close">
    <template #header>
      <div class="head">
        <span>{{ employee?.name || '' }} · 绩效档案</span>
        <el-tag size="small" type="info">{{ employee?.deptName }}</el-tag>
      </div>
    </template>

    <div v-loading="loading">
      <div class="chart-box">
        <div class="chart-title">历年绩效趋势</div>
        <div ref="chartRef" class="chart"></div>
      </div>

      <div class="table-head">
        <span>绩效明细</span>
        <el-button
          v-if="auth.can('performance:manage')"
          type="primary"
          plain
          size="small"
          @click="openCreate"
        >
          录入绩效
        </el-button>
      </div>

      <el-table :data="records" size="small" stripe>
        <el-table-column prop="perfYear" label="年份" width="80" />
        <el-table-column prop="perfPeriod" label="周期" width="80" />
        <el-table-column prop="score" label="总分" width="90" />
        <el-table-column label="评级" width="80">
          <template #default="{ row }">
            <el-tag size="small" :type="ratingType[row.rating] || 'info'">{{ row.rating }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="维度得分" min-width="220">
          <template #default="{ row }">
            <span class="dims">
              {{ row.dims.map((d: any) => `${d.dimensionName} ${d.score}`).join(' / ') || '—' }}
            </span>
          </template>
        </el-table-column>
        <el-table-column prop="comment" label="评语" min-width="120" show-overflow-tooltip />
        <el-table-column v-if="auth.can('performance:manage')" label="操作" width="110">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button link type="danger" @click="remove(row)">删除</el-button>
          </template>
        </el-table-column>
        <template #empty>
          <div style="padding: 30px 0; color: var(--tp-sub)">暂无绩效记录</div>
        </template>
      </el-table>
    </div>

    <el-dialog v-model="dialogVisible" :title="`${form.perfYear} 年绩效录入`" width="580px" append-to-body>
      <el-form label-position="top">
        <el-form-item label="年份">
          <el-input-number
            v-model="form.perfYear"
            :min="2000"
            :max="2100"
            :controls="false"
            style="width: 120px"
          />
        </el-form-item>
        <el-row :gutter="16">
          <el-col v-for="d in dimensions" :key="d.id" :span="12">
            <el-form-item :label="d.name">
              <el-input-number
                v-model="form.dims[d.id]"
                :min="0"
                :max="100"
                :controls="false"
                placeholder="百分制"
                style="width: 120px"
                @change="recalcScore"
              />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="总分">
              <div class="score-line">
                <el-input
                  :model-value="Number(form.score).toFixed(2)"
                  readonly
                  class="score-readonly"
                  style="width: 120px"
                />
                <el-tooltip placement="top" effect="light">
                  <template #content>
                    <div class="weight-tip">
                      <div class="weight-tip-title">评分权重构成</div>
                      <div v-for="d in dimensions" :key="d.id" class="weight-tip-row">
                        <span>{{ d.name }}</span>
                        <span>{{ d.weight }}%</span>
                      </div>
                    </div>
                  </template>
                  <span class="weight-icon"><AppIcon name="info" :size="14" /></span>
                </el-tooltip>
              </div>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="评级">
              <el-select v-model="form.rating" style="width: 100%">
                <el-option v-for="r in ['S', 'A', 'B', 'C', 'D']" :key="r" :label="r" :value="r" />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="评语">
          <el-input v-model="form.comment" type="textarea" :rows="2" maxlength="200" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submit">保存</el-button>
      </template>
    </el-dialog>
  </el-drawer>
</template>

<style scoped>
.head {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 15px;
  font-weight: 600;
}

.chart-box {
  border: 1px solid var(--tp-line);
  border-radius: 10px;
  padding: 12px 14px;
  margin-bottom: 18px;
}

.chart-title {
  font-size: 13px;
  font-weight: 600;
  margin-bottom: 6px;
}

.chart {
  height: 220px;
}

.table-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 10px;
  font-size: 13px;
  font-weight: 600;
}

.dims {
  color: var(--tp-sub);
  font-size: 12px;
}

.score-line {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 100%;
}

.score-readonly :deep(.el-input__wrapper) {
  background: var(--tp-bg, #f6f7fb);
  box-shadow: 0 0 0 1px var(--tp-line, #e6e9f0) inset;
}

.score-readonly :deep(.el-input__inner) {
  color: var(--tp-ink);
  font-weight: 600;
  cursor: default;
}

.weight-icon {
  display: inline-flex;
  align-items: center;
  color: var(--tp-sub);
  cursor: help;
  transition: color 0.15s;
}

.weight-icon:hover {
  color: #3b6ef5;
}

.weight-tip {
  min-width: 140px;
  font-size: 12px;
  line-height: 1.7;
}

.weight-tip-title {
  font-weight: 600;
  margin-bottom: 4px;
}

.weight-tip-row {
  display: flex;
  justify-content: space-between;
  gap: 24px;
}
</style>

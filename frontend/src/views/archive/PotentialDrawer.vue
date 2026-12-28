<script setup lang="ts">
import { nextTick, reactive, ref, watch } from 'vue'
import * as echarts from 'echarts'
import { ElMessage } from 'element-plus'
import {
  assessPotential,
  getIndicators,
  getPotential,
  type AssessmentVO,
  type IndicatorVO,
} from '@/api/potential'
import type { EmployeeVO } from '@/api/archive'
import { useAuthStore } from '@/stores/auth'
import AppIcon from '@/components/AppIcon.vue'

const props = defineProps<{ modelValue: boolean; employee: EmployeeVO | null }>()
const emit = defineEmits<{ (e: 'update:modelValue', v: boolean): void }>()

const auth = useAuthStore()
const loading = ref(false)
const assessment = ref<AssessmentVO | null>(null)
const indicators = ref<IndicatorVO[]>([])
const chartRef = ref<HTMLDivElement>()
let chart: echarts.ECharts | null = null

const dialogVisible = ref(false)
const saving = ref(false)
const form = reactive({ assessYear: new Date().getFullYear(), values: {} as Record<string, number> })

const levelType: Record<string, 'success' | 'warning' | 'info'> = {
  高潜: 'success',
  中潜: 'warning',
  一般: 'info',
}

async function load() {
  if (!props.employee) return
  loading.value = true
  try {
    const [result, dims] = await Promise.all([getPotential(props.employee.id), getIndicators()])
    assessment.value = result
    indicators.value = dims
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
  const list = assessment.value?.indicators || []
  chart.setOption({
    tooltip: {},
    radar: {
      indicator: list.map((i) => ({ name: i.name, max: 100 })),
      radius: '66%',
      axisName: { color: '#6b7280', fontSize: 11 },
      splitLine: { lineStyle: { color: '#eef1f7' } },
      splitArea: { areaStyle: { color: ['#fbfcff', '#f6f8fd'] } },
    },
    series: [
      {
        type: 'radar',
        data: [
          {
            value: list.map((i) => Number(i.value)),
            name: '指标分值',
            areaStyle: { color: 'rgba(59,110,245,0.18)' },
            lineStyle: { color: '#3b6ef5', width: 2 },
            itemStyle: { color: '#3b6ef5' },
          },
        ],
      },
    ],
  })
  chart.resize()
}

function openAssess() {
  form.assessYear = assessment.value?.assessYear || new Date().getFullYear()
  form.values = {}
  indicators.value.forEach((i) => {
    const hit = assessment.value?.indicators.find((x) => x.code === i.code)
    form.values[i.code] = hit ? Number(hit.value) : 70
  })
  dialogVisible.value = true
}

function isAuto(code: string) {
  return assessment.value?.indicators.find((i) => i.code === code)?.auto ?? false
}

async function submit() {
  if (!props.employee) return
  saving.value = true
  try {
    const values: Record<string, number> = {}
    indicators.value.forEach((i) => {
      if (!isAuto(i.code)) {
        values[i.code] = Number(form.values[i.code] ?? 0)
      }
    })
    assessment.value = await assessPotential(props.employee.id, {
      assessYear: form.assessYear,
      values,
    })
    ElMessage.success('评估已生成')
    dialogVisible.value = false
    await nextTick()
    renderChart()
  } finally {
    saving.value = false
  }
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
  <el-drawer :model-value="modelValue" size="700px" @update:model-value="emit('update:modelValue', $event)">
    <template #header>
      <div class="head">
        <span>{{ employee?.name || '' }} · 潜力评估</span>
        <el-tag size="small" type="info">{{ employee?.deptName }}</el-tag>
      </div>
    </template>

    <div v-loading="loading">
      <div v-if="assessment" class="score-card">
        <div>
          <div class="label">潜力综合得分</div>
          <div class="score">
            {{ assessment.totalScore }}
            <span class="unit">/ 100</span>
          </div>
        </div>
        <div class="right">
          <el-tag :type="levelType[assessment.level] || 'info'" size="large">
            {{ assessment.level }}
          </el-tag>
          <div class="meta">{{ assessment.assessYear }} 年度 · 模型 {{ assessment.modelVersion }}</div>
        </div>
      </div>
      <el-empty v-else description="该员工尚未评估" :image-size="80" />

      <div class="chart-box">
        <div class="chart" ref="chartRef"></div>
      </div>

      <el-table v-if="assessment" :data="assessment.indicators" size="small" stripe>
        <el-table-column prop="name" label="指标" min-width="120" />
        <el-table-column prop="weight" label="权重" width="80">
          <template #default="{ row }">{{ row.weight }}%</template>
        </el-table-column>
        <el-table-column prop="value" label="分值" width="90" />
        <el-table-column prop="contribution" label="贡献" width="90" />
        <el-table-column label="来源" width="90">
          <template #default="{ row }">
            <el-tag size="small" :type="row.auto ? 'success' : 'info'">
              {{ row.auto ? '自动' : '人工' }}
            </el-tag>
          </template>
        </el-table-column>
      </el-table>

      <div class="actions">
        <el-button v-if="auth.can('potential:manage')" type="primary" @click="openAssess">
          {{ assessment ? '重新评估' : '发起评估' }}
        </el-button>
      </div>
    </div>

    <el-dialog v-model="dialogVisible" title="潜力评估" width="520px" append-to-body>
      <el-alert
        type="info"
        :closable="false"
        title="绩效趋势与技能广度由系统按数据自动计算，无需手工填写"
        style="margin-bottom: 14px"
      />
      <el-form label-position="top">
        <el-form-item label="评估年份">
          <div class="inline-line">
            <el-input-number
              v-model="form.assessYear"
              :min="2000"
              :max="2100"
              :controls="false"
              style="width: 120px"
            />
            <el-tooltip placement="top" effect="light">
              <template #content>
                <div class="weight-tip">
                  <div class="weight-tip-title">指标权重构成</div>
                  <div v-for="i in indicators" :key="i.code" class="weight-tip-row">
                    <span>{{ i.name }}</span>
                    <span>{{ i.weight }}%</span>
                  </div>
                </div>
              </template>
              <span class="weight-icon"><AppIcon name="info" :size="14" /></span>
            </el-tooltip>
          </div>
        </el-form-item>
        <el-row :gutter="16">
          <el-col v-for="i in indicators" :key="i.code" :span="12">
            <el-form-item :label="i.name">
              <el-input-number
                v-if="!isAuto(i.code)"
                v-model="form.values[i.code]"
                :min="0"
                :max="100"
                :controls="false"
                placeholder="百分制"
                style="width: 120px"
              />
              <span v-else class="auto-hint">由系统计算</span>
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submit">生成评估</el-button>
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

.score-card {
  display: flex;
  justify-content: space-between;
  align-items: center;
  border: 1px solid var(--tp-line);
  border-radius: 10px;
  padding: 16px 20px;
  background: linear-gradient(120deg, #f7faff, #ffffff);
}

.score-card .label {
  font-size: 12px;
  color: var(--tp-sub);
}

.score-card .score {
  font-size: 34px;
  font-weight: 700;
  color: var(--tp-primary);
  line-height: 1.2;
}

.score-card .unit {
  font-size: 13px;
  color: var(--tp-sub);
  font-weight: 400;
}

.score-card .right {
  text-align: right;
}

.score-card .meta {
  font-size: 12px;
  color: var(--tp-sub);
  margin-top: 6px;
}

.chart-box {
  margin: 10px 0 4px;
}

.chart {
  height: 240px;
}

.auto-hint {
  font-size: 12px;
  color: #16a34a;
}

.inline-line {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 100%;
}

.weight-icon {
  display: inline-flex;
  align-items: center;
  color: var(--tp-sub);
  cursor: help;
  transition: color 0.15s;
}

.weight-icon:hover {
  color: var(--tp-primary);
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

.actions {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}
</style>

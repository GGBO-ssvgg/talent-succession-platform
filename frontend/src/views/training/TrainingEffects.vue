<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { useEmployeePicker } from '@/composables/useEmployeePicker'
import {
  getEffectSummary,
  listEvaluations,
  listPrograms,
  saveEvaluation,
  type EffectSummary,
  type EvaluationForm,
  type EvaluationVO,
  type ProgramVO,
} from '@/api/trainingS2'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const loading = ref(false)
const programs = ref<ProgramVO[]>([])
const selectedProgramId = ref<number | null>(null)
const summary = ref<EffectSummary | null>(null)
const evaluations = ref<EvaluationVO[]>([])
const keyword = ref('')
const { employees, employeeLoading, searchEmployees } = useEmployeePicker()

const canEdit = computed(() => auth.can('training:program:manage'))
const selectedProgram = computed(() => programs.value.find((p) => p.id === selectedProgramId.value) || null)

const stats = computed(() => [
  { label: '参评人数', value: summary.value?.evaluatedCount ?? 0, unit: '人' },
  { label: 'L1 满意度', value: summary.value?.avgL1 ?? 0, unit: '分' },
  { label: 'L2 学习', value: summary.value?.avgL2 ?? 0, unit: '分' },
  { label: '平均 ROI', value: summary.value?.avgRoi ?? 0, unit: '%' },
])

async function fetchPrograms() {
  const res = await listPrograms({ pageNo: 1, pageSize: 100 })
  programs.value = res.records
  if (!selectedProgramId.value && programs.value.length) {
    selectedProgramId.value = programs.value[0].id
  }
}

async function fetchData() {
  if (!selectedProgramId.value) {
    summary.value = null
    evaluations.value = []
    return
  }
  loading.value = true
  try {
    const [s, list] = await Promise.all([
      getEffectSummary(selectedProgramId.value),
      listEvaluations(selectedProgramId.value, keyword.value || undefined),
    ])
    summary.value = s
    evaluations.value = list
  } finally {
    loading.value = false
  }
}

async function onProgramChange() {
  keyword.value = ''
  await fetchData()
}

const dialogVisible = ref(false)
const form = reactive<EvaluationForm & { id: number | null }>({
  id: null,
  programId: 0,
  employeeId: 0,
  l1Score: 85,
  l2Score: 80,
  l3Score: 75,
  l4Value: 60,
  roi: null,
  evaluatedAt: '',
  comment: '',
})

function openEval(row?: EvaluationVO) {
  if (!selectedProgramId.value) {
    ElMessage.warning('请先选择培训项目')
    return
  }
  Object.assign(form, {
    id: row?.id ?? null,
    programId: row?.programId ?? selectedProgramId.value,
    employeeId: row?.employeeId ?? 0,
    l1Score: row?.l1Score ?? 85,
    l2Score: row?.l2Score ?? 80,
    l3Score: row?.l3Score ?? 75,
    l4Value: row?.l4Value ?? 60,
    roi: row?.roi ?? null,
    evaluatedAt: row?.evaluatedAt ?? '',
    comment: row?.comment ?? '',
  })
  dialogVisible.value = true
  searchEmployees('')
}

async function saveForm() {
  if (!form.employeeId) {
    ElMessage.warning('请选择员工')
    return
  }
  await saveEvaluation({
    programId: form.programId,
    employeeId: form.employeeId,
    l1Score: form.l1Score,
    l2Score: form.l2Score,
    l3Score: form.l3Score,
    l4Value: form.l4Value,
    roi: form.roi,
    evaluatedAt: form.evaluatedAt || undefined,
    comment: form.comment,
  })
  ElMessage.success('评估已保存')
  dialogVisible.value = false
  await Promise.all([fetchData(), fetchPrograms()])
}

onMounted(async () => {
  await fetchPrograms()
  await fetchData()
})
</script>

<template>
  <div class="page" v-loading="loading">
    <div class="page-eyebrow">Training Effect</div>
    <h2 class="page-title">培训效果</h2>
    <p class="page-sub">柯氏四级：反应、学习、行为、结果；用 ROI 与成本/人判断项目是否值得继续投入。</p>

    <div class="stat-grid">
      <div v-for="s in stats" :key="s.label" class="stat-card">
        <div class="stat-label">{{ s.label }}</div>
        <div class="stat-value">{{ s.value }}<span class="unit">{{ s.unit }}</span></div>
      </div>
    </div>

    <div class="toolbar">
      <div class="filters">
        <el-select v-model="selectedProgramId" placeholder="选择培训项目" style="width: 260px" @change="onProgramChange">
          <el-option v-for="p in programs" :key="p.id" :label="`${p.programName}（${p.programNo}）`" :value="p.id" />
        </el-select>
        <el-input v-model="keyword" placeholder="员工姓名" clearable style="width: 150px" @keyup.enter="fetchData" />
        <el-button type="primary" @click="fetchData">查询</el-button>
      </div>
      <div class="actions">
        <el-button v-if="canEdit" type="primary" @click="openEval()">新增评估</el-button>
      </div>
    </div>

    <div v-if="summary && selectedProgram" class="level-panel">
      <div class="level-head">
        <div>
          <div class="level-title">{{ summary.programName }} · 柯氏四级</div>
          <div class="cell-sub">
            总成本 {{ Number(summary.totalCost).toLocaleString() }} 元 · 人均
            {{ Number(summary.costPerPerson).toLocaleString() }} 元
          </div>
        </div>
        <div class="level-roi">ROI {{ summary.avgRoi }}%</div>
      </div>
      <div class="level-grid">
        <div class="level-item">
          <div class="level-name">L1 反应</div>
          <el-progress :percentage="Math.min(100, summary.avgL1)" :stroke-width="8" color="#3b6ef5" />
          <div class="cell-sub">满意度均值 {{ summary.avgL1 }}</div>
        </div>
        <div class="level-item">
          <div class="level-name">L2 学习</div>
          <el-progress :percentage="Math.min(100, summary.avgL2)" :stroke-width="8" color="#0891b2" />
          <div class="cell-sub">测验/通过率 {{ summary.avgL2 }}</div>
        </div>
        <div class="level-item">
          <div class="level-name">L3 行为</div>
          <el-progress :percentage="Math.min(100, summary.avgL3)" :stroke-width="8" color="#f59e0b" />
          <div class="cell-sub">上级评价 {{ summary.avgL3 }}</div>
        </div>
        <div class="level-item">
          <div class="level-name">L4 结果</div>
          <el-progress :percentage="Math.min(100, summary.avgL4)" :stroke-width="8" color="#16a34a" />
          <div class="cell-sub">绩效提升值 {{ summary.avgL4 }}</div>
        </div>
      </div>
    </div>

    <el-table :data="evaluations" class="flat-table" style="width: 100%">
      <el-table-column label="员工" min-width="150">
        <template #default="{ row }">
          <div class="cell-main">{{ row.employeeName }}</div>
          <div class="cell-sub">{{ row.deptName }}</div>
        </template>
      </el-table-column>
      <el-table-column label="L1 / L2 / L3" width="150">
        <template #default="{ row }">{{ row.l1Score }} / {{ row.l2Score }} / {{ row.l3Score }}</template>
      </el-table-column>
      <el-table-column label="L4 结果" width="100">
        <template #default="{ row }">{{ row.l4Value }}</template>
      </el-table-column>
      <el-table-column label="ROI" width="90">
        <template #default="{ row }">{{ row.roi }}%</template>
      </el-table-column>
      <el-table-column prop="comment" label="评估备注" min-width="260" />
      <el-table-column prop="evaluatedAt" label="评估日期" width="110" />
      <el-table-column v-if="canEdit" label="操作" width="80" align="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openEval(row)">编辑</el-button>
        </template>
      </el-table-column>
      <template #empty>
        <div style="padding: 32px 0; color: var(--tp-sub)">该项目暂无评估数据</div>
      </template>
    </el-table>

    <el-dialog v-model="dialogVisible" :title="form.id ? '编辑评估' : '新增评估'" width="620px">
      <el-form label-position="top">
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="员工">
              <el-select v-model="form.employeeId" filterable remote :remote-method="searchEmployees" :loading="employeeLoading" placeholder="输入姓名搜索" style="width: 100%">
                <el-option v-for="e in employees" :key="e.id" :label="`${e.name}（${e.employeeNo}）`" :value="e.id" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12"><el-form-item label="评估日期"><el-date-picker v-model="form.evaluatedAt" type="date" value-format="YYYY-MM-DD" style="width: 100%" /></el-form-item></el-col>
          <el-col :span="8"><el-form-item label="L1 反应"><el-input-number v-model="form.l1Score" :min="0" :max="100" style="width: 100%" /></el-form-item></el-col>
          <el-col :span="8"><el-form-item label="L2 学习"><el-input-number v-model="form.l2Score" :min="0" :max="100" style="width: 100%" /></el-form-item></el-col>
          <el-col :span="8"><el-form-item label="L3 行为"><el-input-number v-model="form.l3Score" :min="0" :max="100" style="width: 100%" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="L4 绩效提升值"><el-input-number v-model="form.l4Value" :min="0" style="width: 100%" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="ROI（留空自动计算）"><el-input-number v-model="form.roi" :min="0" style="width: 100%" /></el-form-item></el-col>
          <el-col :span="24"><el-form-item label="评估备注"><el-input v-model="form.comment" type="textarea" :rows="2" /></el-form-item></el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" @click="saveForm">保存</el-button>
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
.level-panel {
  border: 1px solid var(--tp-border);
  border-radius: 10px;
  padding: 14px 16px;
  margin-bottom: 16px;
  background: #fff;
}
.level-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}
.level-title {
  font-size: 13.5px;
  font-weight: 600;
}
.level-roi {
  font-size: 20px;
  font-weight: 700;
  color: #16a34a;
}
.level-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 16px;
}
.level-name {
  font-size: 12.5px;
  font-weight: 500;
  margin-bottom: 6px;
}
</style>

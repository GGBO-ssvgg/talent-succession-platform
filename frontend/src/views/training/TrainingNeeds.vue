<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  approveTrainingNeed,
  createTrainingNeed,
  getTrainingNeedSummary,
  listTrainingNeeds,
  rejectTrainingNeed,
  toTrainingProgram,
  updateTrainingNeed,
  type TrainingNeedForm,
  type TrainingNeedSummary,
  type TrainingNeedVO,
} from '@/api/trainingExt'
import {
  listDepartments,
  listPositions,
  type Department,
  type Position,
} from '@/api/archive'
import { useEmployeePicker } from '@/composables/useEmployeePicker'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const loading = ref(false)
const rows = ref<TrainingNeedVO[]>([])
const total = ref(0)
const summary = ref<TrainingNeedSummary>({
  total: 0,
  pending: 0,
  approved: 0,
  toProgram: 0,
  rejected: 0,
  avgScore: 0,
})
const departments = ref<Department[]>([])
const positions = ref<Position[]>([])
const { employees, employeeLoading, searchEmployees } = useEmployeePicker()

const query = reactive({
  pageNo: 1,
  pageSize: 10,
  keyword: '',
  status: null as number | null,
  needType: null as string | null,
})

const needTypeMap: Record<string, string> = {
  ORG: '组织需求',
  DEPT: '部门需求',
  INDIVIDUAL: '个人需求',
}

const sourceMap: Record<string, string> = {
  PERF: '绩效驱动',
  SKILL: '技能缺口',
  COMPETENCE: '胜任力差距',
}

const statusMap: Record<number, { label: string; type: 'info' | 'success' | 'warning' | 'danger' | 'primary' }> = {
  0: { label: '待评审', type: 'warning' },
  1: { label: '已批准', type: 'success' },
  2: { label: '已转项目', type: 'primary' },
  3: { label: '已驳回', type: 'danger' },
}

const canManage = computed(() => auth.can('training:need:manage'))

const statCards = computed(() => [
  { label: '需求总数', value: summary.value.total, unit: '条' },
  { label: '待评审', value: summary.value.pending, unit: '条' },
  { label: '已批准', value: summary.value.approved, unit: '条' },
  { label: '平均优先级', value: summary.value.avgScore, unit: '分' },
])

async function fetchData() {
  loading.value = true
  try {
    const [res, sum] = await Promise.all([
      listTrainingNeeds({
        pageNo: query.pageNo,
        pageSize: query.pageSize,
        keyword: query.keyword || undefined,
        status: query.status,
        needType: query.needType,
      }),
      getTrainingNeedSummary(),
    ])
    rows.value = res.records
    total.value = res.total
    summary.value = sum
  } finally {
    loading.value = false
  }
}

function search() {
  query.pageNo = 1
  fetchData()
}

function resetQuery() {
  query.keyword = ''
  query.status = null
  query.needType = null
  query.pageNo = 1
  fetchData()
}

// ---------- 新建 / 编辑 ----------
const dialogVisible = ref(false)
const saving = ref(false)
const editingId = ref<number | null>(null)

const form = reactive<TrainingNeedForm>({
  needTitle: '',
  needType: 'INDIVIDUAL',
  deptId: 0,
  positionId: null,
  employeeId: null,
  source: 'PERF',
  businessImpact: 3,
  coverageNum: 10,
  urgency: 3,
  costControl: 3,
  description: '',
})

const previewScore = computed(() => {
  const score =
    (form.businessImpact / 5) * 40 +
    (Math.min(form.coverageNum || 0, 50) / 50) * 30 +
    (form.urgency / 5) * 20 +
    (form.costControl / 5) * 10
  return Math.min(100, score).toFixed(2)
})

const previewLevel = computed(() => {
  const score = Number(previewScore.value)
  return score >= 80 ? 'P1 高' : score >= 60 ? 'P2 中' : 'P3 低'
})

function openCreate() {
  editingId.value = null
  Object.assign(form, {
    needTitle: '',
    needType: 'INDIVIDUAL',
    deptId: departments.value[0]?.id ?? 0,
    positionId: null,
    employeeId: null,
    source: 'PERF',
    businessImpact: 3,
    coverageNum: 10,
    urgency: 3,
    costControl: 3,
    description: '',
  })
  dialogVisible.value = true
  searchEmployees('')
}

function openEdit(row: TrainingNeedVO) {
  editingId.value = row.id
  Object.assign(form, {
    needTitle: row.needTitle,
    needType: row.needType,
    deptId: row.deptId,
    positionId: row.positionId,
    employeeId: row.employeeId,
    source: row.source,
    businessImpact: row.businessImpact,
    coverageNum: row.coverageNum,
    urgency: row.urgency,
    costControl: row.costControl,
    description: row.description,
  })
  dialogVisible.value = true
  searchEmployees(row.employeeName || '')
}

async function saveNeed() {
  if (!form.needTitle || !form.deptId) {
    ElMessage.warning('请填写需求标题与部门')
    return
  }
  saving.value = true
  try {
    if (editingId.value) {
      await updateTrainingNeed(editingId.value, { ...form })
      ElMessage.success('需求已更新')
    } else {
      await createTrainingNeed({ ...form })
      ElMessage.success('需求已创建')
    }
    dialogVisible.value = false
    await fetchData()
  } finally {
    saving.value = false
  }
}

async function doApprove(row: TrainingNeedVO) {
  await approveTrainingNeed(row.id)
  ElMessage.success('已批准')
  await fetchData()
}

async function doReject(row: TrainingNeedVO) {
  await ElMessageBox.confirm(`确认驳回「${row.needTitle}」？`, '驳回需求', { type: 'warning' })
  await rejectTrainingNeed(row.id)
  ElMessage.success('已驳回')
  await fetchData()
}

async function doToProgram(row: TrainingNeedVO) {
  await toTrainingProgram(row.id)
  ElMessage.success('已转为培训项目')
  await fetchData()
}

onMounted(async () => {
  const [deptList, positionList] = await Promise.all([listDepartments(), listPositions()])
  departments.value = deptList
  positions.value = positionList
  await fetchData()
})
</script>

<template>
  <div class="page">
    <div class="page-eyebrow">Training Demand</div>
    <h2 class="page-title">培训需求</h2>
    <p class="page-sub">
      组织 / 部门 / 个人三层需求来源，按业务影响、覆盖人数、紧迫度、成本可控度自动计算优先级，审批后可转培训项目。
    </p>

    <div class="stat-grid">
      <div v-for="s in statCards" :key="s.label" class="stat-card">
        <div class="stat-label">{{ s.label }}</div>
        <div class="stat-value">{{ s.value }}<span class="unit">{{ s.unit }}</span></div>
      </div>
    </div>

    <div class="toolbar">
      <div class="filters">
        <el-input
          v-model="query.keyword"
          placeholder="需求标题"
          clearable
          style="width: 170px"
          @keyup.enter="search"
        />
        <el-select v-model="query.needType" placeholder="全部层级" clearable style="width: 120px">
          <el-option v-for="(label, key) in needTypeMap" :key="key" :label="label" :value="key" />
        </el-select>
        <el-select v-model="query.status" placeholder="全部状态" clearable style="width: 120px">
          <el-option v-for="(s, key) in statusMap" :key="key" :label="s.label" :value="Number(key)" />
        </el-select>
        <el-button type="primary" @click="search">查询</el-button>
        <el-button @click="resetQuery">重置</el-button>
      </div>
      <div class="actions">
        <el-button v-if="canManage" type="primary" @click="openCreate">新建需求</el-button>
      </div>
    </div>

    <el-table v-loading="loading" :data="rows" class="flat-table" style="width: 100%">
      <el-table-column label="需求" min-width="210">
        <template #default="{ row }">
          <div class="cell-main">{{ row.needTitle }}</div>
          <div class="cell-sub">{{ row.needNo }} · {{ row.deptName }}</div>
        </template>
      </el-table-column>
      <el-table-column label="层级" width="96">
        <template #default="{ row }">{{ needTypeMap[row.needType] || row.needType }}</template>
      </el-table-column>
      <el-table-column label="来源" width="106">
        <template #default="{ row }">{{ sourceMap[row.source] || row.source }}</template>
      </el-table-column>
      <el-table-column label="覆盖 / 影响" width="108">
        <template #default="{ row }">{{ row.coverageNum }} 人 · {{ row.businessImpact }} 级</template>
      </el-table-column>
      <el-table-column label="优先级" width="106">
        <template #default="{ row }">
          <div :class="['priority', row.priorityLevel === 'P1' ? 'high' : row.priorityLevel === 'P2' ? 'mid' : '']">
            {{ row.priorityScore }} · {{ row.priorityLevel }}
          </div>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="96">
        <template #default="{ row }">
          <el-tag size="small" :type="statusMap[row.status]?.type || 'info'">
            {{ statusMap[row.status]?.label || '未知' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="createTime" label="提出时间" width="110">
        <template #default="{ row }">{{ (row.createTime || '').slice(0, 10) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="196" align="right">
        <template #default="{ row }">
          <div class="row-ops">
            <el-button v-if="canManage && row.status === 0" link type="primary" @click="openEdit(row)">
              编辑
            </el-button>
            <el-button v-if="canManage && row.status === 0" link type="success" @click="doApprove(row)">
              批准
            </el-button>
            <el-button v-if="canManage && row.status === 0" link type="danger" @click="doReject(row)">
              驳回
            </el-button>
            <el-button v-if="canManage && row.status === 1" link type="primary" @click="doToProgram(row)">
              转项目
            </el-button>
            <span v-if="!canManage" class="cell-sub">只读</span>
          </div>
        </template>
      </el-table-column>
      <template #empty>
        <div style="padding: 32px 0; color: var(--tp-sub)">暂无培训需求</div>
      </template>
    </el-table>

    <div class="pager">
      <el-pagination
        v-model:current-page="query.pageNo"
        v-model:page-size="query.pageSize"
        :total="total"
        :page-sizes="[10, 20, 50]"
        layout="total, sizes, prev, pager, next"
        background
        @size-change="search"
        @current-change="fetchData"
      />
    </div>

    <el-dialog
      v-model="dialogVisible"
      :title="editingId ? '编辑培训需求' : '新建培训需求'"
      width="620px"
      destroy-on-close
    >
      <el-form label-position="top">
        <el-row :gutter="16">
          <el-col :span="16">
            <el-form-item label="需求标题">
              <el-input v-model="form.needTitle" placeholder="如 新任主管管理能力提升" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="需求层级">
              <el-select v-model="form.needType" style="width: 100%">
                <el-option label="组织需求" value="ORG" />
                <el-option label="部门需求" value="DEPT" />
                <el-option label="个人需求" value="INDIVIDUAL" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="所属部门">
              <el-select v-model="form.deptId" style="width: 100%">
                <el-option v-for="d in departments" :key="d.id" :label="d.deptName" :value="d.id" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="关联岗位（可选）">
              <el-select v-model="form.positionId" clearable filterable style="width: 100%">
                <el-option v-for="p in positions" :key="p.id" :label="p.positionName" :value="p.id" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="关联员工（可选）">
              <el-select
                v-model="form.employeeId"
                clearable
                filterable
                remote
                :remote-method="searchEmployees"
                :loading="employeeLoading"
                style="width: 100%"
              >
                <el-option
                  v-for="e in employees"
                  :key="e.id"
                  :label="`${e.name}（${e.employeeNo}）`"
                  :value="e.id"
                />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="需求来源">
              <el-select v-model="form.source" style="width: 100%">
                <el-option label="绩效驱动" value="PERF" />
                <el-option label="技能缺口" value="SKILL" />
                <el-option label="胜任力差距" value="COMPETENCE" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="预计覆盖人数">
              <el-input-number v-model="form.coverageNum" :min="0" :max="500" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="业务影响（1~5）">
              <el-slider v-model="form.businessImpact" :min="1" :max="5" :step="1" show-stops />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="紧迫度（1~5）">
              <el-slider v-model="form.urgency" :min="1" :max="5" :step="1" show-stops />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="成本可控度（1~5）">
              <el-slider v-model="form.costControl" :min="1" :max="5" :step="1" show-stops />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="需求说明">
              <el-input v-model="form.description" type="textarea" :rows="2" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <div class="priority-preview">
              优先级预估：<strong>{{ previewScore }}</strong> 分 · <strong>{{ previewLevel }}</strong>
              <span class="cell-sub">（业务影响 40% + 覆盖 30% + 紧迫度 20% + 成本可控 10%）</span>
            </div>
          </el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveNeed">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.stat-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 12px;
  margin-bottom: 14px;
}

.stat-card {
  background: #fff;
  border: 1px solid var(--tp-line);
  border-radius: 8px;
  padding: 14px 16px;
}

.stat-label {
  font-size: 11.5px;
  color: var(--tp-sub);
}

.stat-value {
  font-size: 24px;
  font-weight: 650;
  margin-top: 6px;
  letter-spacing: -0.03em;
}

.unit {
  font-size: 11px;
  font-weight: 400;
  color: var(--tp-sub);
  margin-left: 4px;
}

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

.row-ops {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 10px;
}

.row-ops :deep(.el-button + .el-button) {
  margin-left: 0;
}

.priority {
  font-size: 12.5px;
  font-weight: 600;
}

.priority.high {
  color: #d9534f;
}

.priority.mid {
  color: #c58b21;
}

.priority-preview {
  padding: 8px 12px;
  background: #f6f8fb;
  border-radius: 6px;
  font-size: 12.5px;
}

.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}
</style>

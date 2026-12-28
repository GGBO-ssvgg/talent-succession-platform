<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  createSuccessionPlan,
  generatePlanCandidates,
  getPlanCandidates,
  getPlanReadiness,
  listSuccessionPlans,
  publishSuccessionPlan,
  snapshotPlanReadiness,
  updatePlanCandidate,
  updateSuccessionPlan,
  type PlanCandidateVO,
  type ReadinessVO,
  type SuccessionPlanForm,
  type SuccessionPlanVO,
} from '@/api/successionExt'
import { listKeyPositions, type KeyPositionVO } from '@/api/succession'
import { listDepartments, type Department } from '@/api/archive'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const loading = ref(false)
const rows = ref<SuccessionPlanVO[]>([])
const total = ref(0)
const depts = ref<Department[]>([])
const keyPositions = ref<KeyPositionVO[]>([])

const query = reactive({
  pageNo: 1,
  pageSize: 10,
  keyword: '',
  year: new Date().getFullYear(),
  status: null as number | null,
})

const statusMap: Record<number, { label: string; type: 'info' | 'success' | 'warning' | 'danger' }> = {
  0: { label: '草稿', type: 'info' },
  1: { label: '执行中', type: 'success' },
  2: { label: '已完成', type: 'warning' },
  3: { label: '已关闭', type: 'danger' },
}

const readinessMap: Record<string, string> = {
  IMMEDIATE: '即时就绪',
  ONE_YEAR: '1 年就绪',
  TWO_YEAR: '2 年就绪',
}

const candidateStatusMap: Record<number, { label: string; type: 'info' | 'success' | 'warning' | 'danger' }> = {
  1: { label: '候选', type: 'info' },
  2: { label: '培养中', type: 'warning' },
  3: { label: '已就绪', type: 'success' },
  4: { label: '淘汰', type: 'danger' },
}

const canManage = computed(() => auth.can('succession:plan:manage'))

const stats = computed(() => {
  const list = rows.value
  const avg = list.length
    ? Math.round(list.reduce((s, p) => s + Number(p.achievementRate || 0), 0) / list.length)
    : 0
  return [
    { label: '本年计划', value: total.value, unit: '个' },
    { label: '执行中', value: list.filter((p) => p.status === 1).length, unit: '个' },
    { label: '平均达成率', value: avg, unit: '%', warn: avg < 60 },
    { label: '候选总数', value: list.reduce((s, p) => s + p.candidateCount, 0), unit: '人' },
  ]
})

async function fetchData() {
  loading.value = true
  try {
    const res = await listSuccessionPlans({
      pageNo: query.pageNo,
      pageSize: query.pageSize,
      keyword: query.keyword || undefined,
      year: query.year || undefined,
      status: query.status,
    })
    rows.value = res.records
    total.value = res.total
  } finally {
    loading.value = false
  }
}

async function fetchRefs() {
  const [d, kp] = await Promise.all([listDepartments(), listKeyPositions()])
  depts.value = d
  keyPositions.value = kp
}

function search() {
  query.pageNo = 1
  fetchData()
}

function resetQuery() {
  query.keyword = ''
  query.year = new Date().getFullYear()
  query.status = null
  query.pageNo = 1
  fetchData()
}

// ---------- 新建 / 编辑 ----------
const dialogVisible = ref(false)
const saving = ref(false)
const editingId = ref<number | null>(null)
const form = reactive<SuccessionPlanForm>({
  planName: '',
  year: new Date().getFullYear(),
  deptId: 0,
  keyPositionId: null,
  targetNum: 2,
  remark: '',
})

function openCreate() {
  editingId.value = null
  Object.assign(form, {
    planName: `${new Date().getFullYear()} 年继任计划`,
    year: new Date().getFullYear(),
    deptId: depts.value[0]?.id ?? 0,
    keyPositionId: null,
    targetNum: 2,
    remark: '',
  })
  dialogVisible.value = true
}

function openEdit(row: SuccessionPlanVO) {
  editingId.value = row.id
  Object.assign(form, {
    planName: row.planName,
    year: row.year,
    deptId: row.deptId,
    keyPositionId: row.keyPositionId,
    targetNum: row.targetNum,
    remark: row.remark || '',
  })
  dialogVisible.value = true
}

async function savePlan() {
  if (!form.planName || !form.deptId) {
    ElMessage.warning('请填写计划名称与归属部门')
    return
  }
  saving.value = true
  try {
    if (editingId.value) {
      await updateSuccessionPlan(editingId.value, { ...form })
      ElMessage.success('计划已更新')
    } else {
      await createSuccessionPlan({ ...form })
      ElMessage.success('计划已创建')
    }
    dialogVisible.value = false
    await fetchData()
  } finally {
    saving.value = false
  }
}

async function doGenerate(row: SuccessionPlanVO) {
  if (!row.keyPositionId) {
    ElMessage.warning('请先编辑计划并关联关键岗位')
    return
  }
  await generatePlanCandidates(row.id)
  ElMessage.success('已从岗位继任候选池生成计划候选')
  await fetchData()
}

async function doPublish(row: SuccessionPlanVO) {
  try {
    await ElMessageBox.confirm(`发布后计划进入执行状态，确定发布「${row.planName}」？`, '发布确认', {
      type: 'warning',
      confirmButtonText: '发布',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  await publishSuccessionPlan(row.id)
  ElMessage.success('计划已发布')
  fetchData()
}

// ---------- 详情抽屉 ----------
const drawer = ref(false)
const current = ref<SuccessionPlanVO | null>(null)
const candidates = ref<PlanCandidateVO[]>([])
const readiness = ref<ReadinessVO | null>(null)
const detailLoading = ref(false)

async function openDetail(row: SuccessionPlanVO) {
  current.value = row
  drawer.value = true
  detailLoading.value = true
  try {
    const [list, ready] = await Promise.all([getPlanCandidates(row.id), getPlanReadiness(row.id)])
    candidates.value = list
    readiness.value = ready
  } finally {
    detailLoading.value = false
  }
}

async function doSnapshot() {
  if (!current.value) return
  readiness.value = await snapshotPlanReadiness(current.value.id)
  ElMessage.success('已记录就绪度快照')
  fetchData()
}

// 候选培养动作编辑
const candidateDialog = ref(false)
const candidateSaving = ref(false)
const editingCandidate = ref<PlanCandidateVO | null>(null)
const candidateForm = reactive({
  readiness: 'ONE_YEAR',
  readinessScore: 60,
  actionPlan: '',
  targetDate: '',
  status: 1,
  remark: '',
})

function openCandidate(row: PlanCandidateVO) {
  editingCandidate.value = row
  Object.assign(candidateForm, {
    readiness: row.readiness,
    readinessScore: Number(row.readinessScore || 0),
    actionPlan: row.actionPlan || '',
    targetDate: row.targetDate || '',
    status: row.status,
    remark: row.remark || '',
  })
  candidateDialog.value = true
}

async function saveCandidate() {
  if (!current.value || !editingCandidate.value) return
  candidateSaving.value = true
  try {
    await updatePlanCandidate(current.value.id, editingCandidate.value.id, {
      readiness: candidateForm.readiness,
      readinessScore: candidateForm.readinessScore,
      actionPlan: candidateForm.actionPlan,
      targetDate: candidateForm.targetDate || null,
      status: candidateForm.status,
      remark: candidateForm.remark,
    })
    ElMessage.success('候选已更新')
    candidateDialog.value = false
    const [list, ready] = await Promise.all([
      getPlanCandidates(current.value.id),
      getPlanReadiness(current.value.id),
    ])
    candidates.value = list
    readiness.value = ready
    fetchData()
  } finally {
    candidateSaving.value = false
  }
}

onMounted(async () => {
  await fetchRefs()
  await fetchData()
})
</script>

<template>
  <div class="page">
    <div class="page-eyebrow">Succession Plan</div>
    <h2 class="page-title">继任计划</h2>
    <p class="page-sub">年度计划 → 候选生成 → 培养动作 → 就绪度快照，达成率 = 按期就绪人数 / 计划人数。</p>

    <div class="stat-grid">
      <div v-for="s in stats" :key="s.label" class="stat-card">
        <div class="stat-label">{{ s.label }}</div>
        <div :class="['stat-value', { warn: s.warn }]">
          {{ s.value }}<span class="unit">{{ s.unit }}</span>
        </div>
      </div>
    </div>

    <div class="toolbar">
      <div class="filters">
        <el-input
          v-model="query.keyword"
          placeholder="计划名称"
          clearable
          style="width: 170px"
          @keyup.enter="search"
        />
        <el-select v-model="query.year" style="width: 110px" @change="search">
          <el-option
            v-for="y in [query.year - 1, query.year, query.year + 1]"
            :key="y"
            :label="`${y} 年`"
            :value="y"
          />
        </el-select>
        <el-select v-model="query.status" placeholder="全部状态" clearable style="width: 118px">
          <el-option v-for="(s, key) in statusMap" :key="key" :label="s.label" :value="Number(key)" />
        </el-select>
        <el-button type="primary" @click="search">查询</el-button>
        <el-button @click="resetQuery">重置</el-button>
      </div>
      <div class="actions">
        <el-button v-if="canManage" type="primary" @click="openCreate">新建计划</el-button>
      </div>
    </div>

    <el-table v-loading="loading" :data="rows" class="flat-table" style="width: 100%">
      <el-table-column label="计划" min-width="210">
        <template #default="{ row }">
          <div class="cell-main">{{ row.planName }}</div>
          <div class="cell-sub">{{ row.planNo }} · {{ row.positionName || '未关联岗位' }}</div>
        </template>
      </el-table-column>
      <el-table-column prop="deptName" label="部门" width="120" show-overflow-tooltip />
      <el-table-column label="目标 / 就绪" width="108" align="center">
        <template #default="{ row }">{{ row.readyNum }} / {{ row.targetNum }}</template>
      </el-table-column>
      <el-table-column label="达成率" width="150">
        <template #default="{ row }">
          <div class="rate-cell">
            <el-progress
              :percentage="Math.min(Number(row.achievementRate || 0), 100)"
              :stroke-width="6"
              :show-text="false"
              :status="Number(row.achievementRate) >= 80 ? 'success' : Number(row.achievementRate) >= 50 ? 'warning' : 'exception'"
            />
            <span class="rate-num">{{ row.achievementRate }}%</span>
          </div>
        </template>
      </el-table-column>
      <el-table-column label="候选" width="64" align="right">
        <template #default="{ row }">{{ row.candidateCount }}</template>
      </el-table-column>
      <el-table-column label="状态" width="84">
        <template #default="{ row }">
          <el-tag size="small" :type="statusMap[row.status]?.type || 'info'">
            {{ statusMap[row.status]?.label || '未知' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="220" align="right">
        <template #default="{ row }">
          <div class="row-ops">
            <el-button link type="primary" @click="openDetail(row)">详情</el-button>
            <el-button v-if="canManage" link type="primary" @click="doGenerate(row)">生成候选</el-button>
            <el-button v-if="canManage && row.status === 0" link type="success" @click="doPublish(row)">
              发布
            </el-button>
            <el-button v-if="canManage" link @click="openEdit(row)">编辑</el-button>
          </div>
        </template>
      </el-table-column>
      <template #empty>
        <div style="padding: 32px 0; color: var(--tp-sub)">暂无继任计划</div>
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
      :title="editingId ? '编辑继任计划' : '新建继任计划'"
      width="620px"
      destroy-on-close
    >
      <el-form label-position="top">
        <el-row :gutter="16">
          <el-col :span="16">
            <el-form-item label="计划名称">
              <el-input v-model="form.planName" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="年度">
              <el-input-number v-model="form.year" :min="2024" :max="2035" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="归属部门">
              <el-select v-model="form.deptId" style="width: 100%">
                <el-option v-for="d in depts" :key="d.id" :label="d.deptName" :value="d.id" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="目标关键岗位">
              <el-select v-model="form.keyPositionId" clearable style="width: 100%">
                <el-option
                  v-for="k in keyPositions"
                  :key="k.id"
                  :label="`${k.positionName}（${k.deptName}）`"
                  :value="k.id"
                />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="计划继任人数">
              <el-input-number v-model="form.targetNum" :min="1" :max="20" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="备注">
              <el-input v-model="form.remark" type="textarea" :rows="2" />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="savePlan">保存</el-button>
      </template>
    </el-dialog>

    <el-drawer v-model="drawer" :title="current?.planName || '继任计划详情'" size="780px">
      <div v-loading="detailLoading" class="drawer-body">
        <template v-if="readiness">
          <div class="quick-grid">
            <div class="quick-card">
              <div class="quick-label">达成率</div>
              <div class="quick-value">{{ readiness.achievementRate }}%</div>
              <div class="quick-sub">{{ readiness.readyNum }} / {{ readiness.targetNum }} 人就绪</div>
            </div>
            <div class="quick-card">
              <div class="quick-label">候选总数</div>
              <div class="quick-value">{{ readiness.candidateTotal }}</div>
              <div class="quick-sub">含已淘汰候选</div>
            </div>
            <div class="quick-card">
              <div class="quick-label">即时就绪</div>
              <div class="quick-value">{{ readiness.immediateTotal }}</div>
              <div class="quick-sub">1 年 {{ readiness.oneYearTotal }} · 2 年 {{ readiness.twoYearTotal }}</div>
            </div>
          </div>

          <div class="drawer-toolbar">
            <span class="cell-sub">
              最近快照 {{ readiness.snapshotDate }} · 共 {{ readiness.trend.length }} 次
            </span>
            <div class="row-ops">
              <el-button v-if="canManage" size="small" @click="doSnapshot">记录就绪度快照</el-button>
            </div>
          </div>

          <el-table :data="candidates" size="small" class="flat-table" style="width: 100%">
            <el-table-column label="候选" min-width="170">
              <template #default="{ row }">
                <div class="cell-main">{{ row.employeeName }}</div>
                <div class="cell-sub">{{ row.employeeNo }} · {{ row.positionName }}</div>
              </template>
            </el-table-column>
            <el-table-column label="就绪度" width="96">
              <template #default="{ row }">
                <el-tag size="small" type="info">{{ readinessMap[row.readiness] || row.readiness }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="得分" width="68" align="right">
              <template #default="{ row }">{{ row.readinessScore }}</template>
            </el-table-column>
            <el-table-column label="状态" width="88">
              <template #default="{ row }">
                <el-tag size="small" :type="candidateStatusMap[row.status]?.type || 'info'">
                  {{ candidateStatusMap[row.status]?.label || '未知' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="targetDate" label="目标日期" width="112" />
            <el-table-column prop="actionPlan" label="培养动作" min-width="200" show-overflow-tooltip />
            <el-table-column v-if="canManage" label="操作" width="64" align="right">
              <template #default="{ row }">
                <el-button link type="primary" @click="openCandidate(row)">更新</el-button>
              </template>
            </el-table-column>
            <template #empty>
              <div style="padding: 28px 0; color: var(--tp-sub)">尚无候选，点击「生成候选」从岗位继任池导入</div>
            </template>
          </el-table>
        </template>
        <div v-else-if="!detailLoading" class="empty-tip">暂无数据</div>
      </div>
    </el-drawer>

    <el-dialog v-model="candidateDialog" title="更新候选培养计划" width="540px" destroy-on-close>
      <el-form label-position="top">
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="就绪度">
              <el-select v-model="candidateForm.readiness" style="width: 100%">
                <el-option label="即时就绪" value="IMMEDIATE" />
                <el-option label="1 年就绪" value="ONE_YEAR" />
                <el-option label="2 年就绪" value="TWO_YEAR" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="就绪得分">
              <el-input-number
                v-model="candidateForm.readinessScore"
                :min="0"
                :max="100"
                :controls="false"
                style="width: 100%"
              />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="候选状态">
              <el-select v-model="candidateForm.status" style="width: 100%">
                <el-option label="候选" :value="1" />
                <el-option label="培养中" :value="2" />
                <el-option label="已就绪" :value="3" />
                <el-option label="淘汰" :value="4" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="目标日期">
              <el-date-picker
                v-model="candidateForm.targetDate"
                type="date"
                value-format="YYYY-MM-DD"
                style="width: 100%"
              />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="培养动作">
              <el-input v-model="candidateForm.actionPlan" type="textarea" :rows="2" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="备注">
              <el-input v-model="candidateForm.remark" />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="candidateDialog = false">取消</el-button>
        <el-button type="primary" :loading="candidateSaving" @click="saveCandidate">保存</el-button>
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

.stat-value.warn {
  color: #d08a24;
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

.rate-cell {
  display: flex;
  align-items: center;
  gap: 6px;
}

.rate-cell :deep(.el-progress) {
  flex: 1;
}

.rate-num {
  font-size: 11px;
  color: var(--tp-sub);
  min-width: 38px;
  text-align: right;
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

.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}

.drawer-body {
  min-height: 260px;
}

.quick-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 10px;
}

.quick-card {
  padding: 14px;
  border: 1px solid var(--tp-line);
  border-radius: 10px;
  background: #fafbfd;
}

.quick-label {
  font-size: 11.5px;
  color: var(--tp-sub);
}

.quick-value {
  margin-top: 6px;
  font-size: 22px;
  font-weight: 650;
}

.quick-sub {
  margin-top: 4px;
  font-size: 11px;
  color: var(--tp-sub);
}

.drawer-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin: 16px 0 8px;
}

.empty-tip {
  padding: 28px 0;
  text-align: center;
  font-size: 12px;
  color: var(--tp-sub);
}
</style>

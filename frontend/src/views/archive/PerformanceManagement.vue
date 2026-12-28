<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { listDepartments, type Department } from '@/api/archive'
import { useEmployeePicker } from '@/composables/useEmployeePicker'
import {
  closeCycle,
  createCalibration,
  createCycle,
  createGoal,
  deleteGoal,
  listCalibrations,
  listCycles,
  listGoals,
  updateCycle,
  updateGoal,
  type CalibrationForm,
  type CalibrationVO,
  type CycleForm,
  type GoalForm,
  type GoalVO,
  type PerformanceCycle,
} from '@/api/archiveS2'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const loading = ref(false)
const tab = ref('goals')
const cycles = ref<PerformanceCycle[]>([])
const depts = ref<Department[]>([])
const goals = ref<GoalVO[]>([])
const goalTotal = ref(0)
const calibrations = ref<CalibrationVO[]>([])
const { employees, employeeLoading, searchEmployees } = useEmployeePicker()

const canManageGoal = computed(() => auth.can('performance:manage'))
const canManageCycle = computed(() => auth.can('performance:cycle:manage'))

const query = reactive({
  pageNo: 1,
  pageSize: 10,
  cycleId: null as number | null,
  deptId: null as number | null,
  keyword: '',
  status: null as number | null,
})

const cycleStatusMap: Record<number, { label: string; type: 'info' | 'warning' | 'success' | 'danger' }> = {
  0: { label: '未开始', type: 'info' },
  1: { label: '目标制定', type: 'warning' },
  2: { label: '评估中', type: 'warning' },
  3: { label: '已校准', type: 'success' },
  4: { label: '已关闭', type: 'info' },
}

const goalStatusMap: Record<number, string> = {
  0: '草稿',
  1: '已确认',
  2: '自评完成',
  3: '已评定',
}

const currentCycle = computed(() => cycles.value.find((c) => c.id === query.cycleId) || null)

const stats = computed(() => [
  { label: '绩效周期', value: cycles.value.length, unit: '个' },
  { label: '目标条数', value: goalTotal.value, unit: '条' },
  { label: '校准记录', value: calibrations.value.length, unit: '条' },
  {
    label: '当前周期',
    value: currentCycle.value ? cycleStatusMap[currentCycle.value.status]?.label || '—' : '未选择',
    unit: '',
  },
])

async function fetchCycles() {
  cycles.value = await listCycles()
  if (!query.cycleId && cycles.value.length) {
    const active = cycles.value.find((c) => c.status !== 4) || cycles.value[0]
    query.cycleId = active.id
  }
}

async function fetchGoals() {
  const res = await listGoals({
    pageNo: query.pageNo,
    pageSize: query.pageSize,
    cycleId: query.cycleId ?? undefined,
    deptId: query.deptId ?? undefined,
    keyword: query.keyword || undefined,
    status: query.status,
  })
  goals.value = res.records
  goalTotal.value = res.total
}

async function fetchCalibrations() {
  calibrations.value = await listCalibrations({
    cycleId: query.cycleId ?? undefined,
    deptId: query.deptId ?? undefined,
  })
}

async function fetchAll() {
  loading.value = true
  try {
    await fetchCycles()
    await Promise.all([fetchGoals(), fetchCalibrations()])
  } finally {
    loading.value = false
  }
}

function search() {
  query.pageNo = 1
  Promise.all([fetchGoals(), fetchCalibrations()])
}

async function onCycleChange() {
  query.pageNo = 1
  await Promise.all([fetchGoals(), fetchCalibrations()])
}

// ---------- 周期 ----------
const cycleVisible = ref(false)
const cycleForm = reactive<CycleForm & { id: number | null }>({
  id: null,
  cycleCode: '',
  cycleName: '',
  cycleType: 'YEAR',
  year: new Date().getFullYear(),
  startDate: '',
  endDate: '',
  status: 0,
  remark: '',
})

function openCycle(row?: PerformanceCycle) {
  Object.assign(cycleForm, {
    id: row?.id ?? null,
    cycleCode: row?.cycleCode ?? '',
    cycleName: row?.cycleName ?? '',
    cycleType: row?.cycleType ?? 'YEAR',
    year: row?.year ?? new Date().getFullYear(),
    startDate: row?.startDate ?? '',
    endDate: row?.endDate ?? '',
    status: row?.status ?? 0,
    remark: row?.remark ?? '',
  })
  cycleVisible.value = true
}

async function saveCycle() {
  if (!cycleForm.cycleCode || !cycleForm.cycleName || !cycleForm.startDate || !cycleForm.endDate) {
    ElMessage.warning('请填写周期编码、名称与起止日期')
    return
  }
  const payload: CycleForm = {
    cycleCode: cycleForm.cycleCode,
    cycleName: cycleForm.cycleName,
    cycleType: cycleForm.cycleType,
    year: cycleForm.year,
    startDate: cycleForm.startDate,
    endDate: cycleForm.endDate,
    status: cycleForm.status,
    remark: cycleForm.remark,
  }
  if (cycleForm.id) await updateCycle(cycleForm.id, payload)
  else await createCycle(payload)
  ElMessage.success('绩效周期已保存')
  cycleVisible.value = false
  await fetchAll()
}

async function doCloseCycle() {
  if (!currentCycle.value) return
  try {
    await ElMessageBox.confirm(
      `关闭「${currentCycle.value.cycleName}」后不能再维护目标或校准，确定继续？`,
      '关闭周期',
      { type: 'warning' },
    )
  } catch {
    return
  }
  await closeCycle(currentCycle.value.id)
  ElMessage.success('绩效周期已关闭')
  await fetchAll()
}

// ---------- 目标 ----------
const goalVisible = ref(false)
const goalForm = reactive<GoalForm & { id: number | null }>({
  id: null,
  cycleId: 0,
  employeeId: 0,
  goalName: '',
  goalType: 'KPI',
  weight: 30,
  targetValue: '',
  unit: '',
  selfScore: null,
  leaderScore: null,
  finalScore: null,
  status: 0,
  remark: '',
})

function openGoal(row?: GoalVO) {
  if (!query.cycleId) {
    ElMessage.warning('请先选择绩效周期')
    return
  }
  Object.assign(goalForm, {
    id: row?.id ?? null,
    cycleId: row?.cycleId ?? query.cycleId,
    employeeId: row?.employeeId ?? 0,
    goalName: row?.goalName ?? '',
    goalType: row?.goalType ?? 'KPI',
    weight: row?.weight ?? 30,
    targetValue: row?.targetValue ?? '',
    unit: row?.unit ?? '',
    selfScore: row?.selfScore ?? null,
    leaderScore: row?.leaderScore ?? null,
    finalScore: row?.finalScore ?? null,
    status: row?.status ?? 0,
    remark: row?.remark ?? '',
  })
  goalVisible.value = true
  searchEmployees('')
}

async function saveGoal() {
  if (!goalForm.employeeId || !goalForm.goalName) {
    ElMessage.warning('请选择员工并填写目标名称')
    return
  }
  const payload: GoalForm = {
    cycleId: goalForm.cycleId,
    employeeId: goalForm.employeeId,
    goalName: goalForm.goalName,
    goalType: goalForm.goalType,
    weight: goalForm.weight,
    targetValue: goalForm.targetValue,
    unit: goalForm.unit,
    selfScore: goalForm.selfScore,
    leaderScore: goalForm.leaderScore,
    finalScore: goalForm.finalScore,
    status: goalForm.status,
    remark: goalForm.remark,
  }
  if (goalForm.id) await updateGoal(goalForm.id, payload)
  else await createGoal(payload)
  ElMessage.success('绩效目标已保存')
  goalVisible.value = false
  await Promise.all([fetchGoals(), fetchCycles()])
}

async function removeGoal(row: GoalVO) {
  try {
    await ElMessageBox.confirm(`确定删除「${row.employeeName}」的目标「${row.goalName}」？`, '提示', {
      type: 'warning',
    })
  } catch {
    return
  }
  await deleteGoal(row.id)
  ElMessage.success('已删除')
  await Promise.all([fetchGoals(), fetchCycles()])
}

// ---------- 校准 ----------
const calibrationVisible = ref(false)
const calibrationForm = reactive<CalibrationForm & { employeeName: string }>({
  cycleId: 0,
  employeeId: 0,
  afterScore: 80,
  adjustReason: '',
  employeeName: '',
})

function openCalibration() {
  if (!query.cycleId) {
    ElMessage.warning('请先选择绩效周期')
    return
  }
  Object.assign(calibrationForm, {
    cycleId: query.cycleId,
    employeeId: 0,
    afterScore: 80,
    adjustReason: '',
    employeeName: '',
  })
  calibrationVisible.value = true
  searchEmployees('')
}

async function saveCalibration() {
  if (!calibrationForm.employeeId) {
    ElMessage.warning('请选择员工')
    return
  }
  await createCalibration({
    cycleId: calibrationForm.cycleId,
    employeeId: calibrationForm.employeeId,
    afterScore: calibrationForm.afterScore,
    adjustReason: calibrationForm.adjustReason,
  })
  ElMessage.success('校准结果已保存并回写绩效记录')
  calibrationVisible.value = false
  await fetchCalibrations()
}

onMounted(async () => {
  depts.value = await listDepartments()
  await fetchAll()
})
</script>

<template>
  <div class="page" v-loading="loading">
    <div class="page-eyebrow">Performance</div>
    <h2 class="page-title">绩效管理</h2>
    <p class="page-sub">绩效周期、目标与校准；校准结果直接回写绩效记录，跨年趋势沿用员工档案口径。</p>

    <div class="stat-grid">
      <div v-for="s in stats" :key="s.label" class="stat-card">
        <div class="stat-label">{{ s.label }}</div>
        <div class="stat-value">{{ s.value }}<span v-if="s.unit" class="unit">{{ s.unit }}</span></div>
      </div>
    </div>

    <div class="toolbar">
      <div class="filters">
        <el-select v-model="query.cycleId" placeholder="选择绩效周期" style="width: 190px" @change="onCycleChange">
          <el-option v-for="c in cycles" :key="c.id" :label="`${c.cycleName}`" :value="c.id" />
        </el-select>
        <el-tag v-if="currentCycle" size="small" :type="cycleStatusMap[currentCycle.status]?.type || 'info'">
          {{ cycleStatusMap[currentCycle.status]?.label }}
        </el-tag>
        <el-select v-model="query.deptId" placeholder="全部部门" clearable style="width: 140px" @change="search">
          <el-option v-for="d in depts" :key="d.id" :label="d.deptName" :value="d.id" />
        </el-select>
        <el-input
          v-model="query.keyword"
          placeholder="目标名称"
          clearable
          style="width: 160px"
          @keyup.enter="search"
        />
        <el-button type="primary" @click="search">查询</el-button>
      </div>
      <div class="actions">
        <el-button v-if="canManageCycle" @click="openCycle()">新建周期</el-button>
        <el-button
          v-if="canManageCycle && currentCycle && currentCycle.status !== 4"
          @click="doCloseCycle"
        >
          关闭周期
        </el-button>
        <el-button v-if="canManageGoal" type="primary" @click="openGoal()">新增目标</el-button>
      </div>
    </div>

    <el-tabs v-model="tab" class="tab-block">
      <el-tab-pane label="绩效目标" name="goals">
        <el-table :data="goals" class="flat-table" style="width: 100%">
          <el-table-column label="员工" min-width="130">
            <template #default="{ row }">
              <div class="cell-main">{{ row.employeeName }}</div>
              <div class="cell-sub">{{ row.employeeNo }} · {{ row.deptName }}</div>
            </template>
          </el-table-column>
          <el-table-column label="目标" min-width="210">
            <template #default="{ row }">
              <div class="cell-main">{{ row.goalName }}</div>
              <div class="cell-sub">{{ row.targetValue || '—' }}</div>
            </template>
          </el-table-column>
          <el-table-column label="类型" width="76">
            <template #default="{ row }">
              <el-tag size="small" type="info">{{ row.goalType }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="weight" label="权重" width="76" />
          <el-table-column label="自评 / 上级 / 最终" width="150">
            <template #default="{ row }">{{ row.selfScore ?? '—' }} / {{ row.leaderScore ?? '—' }} / {{ row.finalScore ?? '—' }}</template>
          </el-table-column>
          <el-table-column label="状态" width="90">
            <template #default="{ row }">{{ goalStatusMap[row.status] || '未知' }}</template>
          </el-table-column>
          <el-table-column v-if="canManageGoal" label="操作" width="100" align="right">
            <template #default="{ row }">
              <el-button link type="primary" @click="openGoal(row)">编辑</el-button>
              <el-button link type="danger" @click="removeGoal(row)">删除</el-button>
            </template>
          </el-table-column>
          <template #empty>
            <div style="padding: 32px 0; color: var(--tp-sub)">该周期暂无绩效目标</div>
          </template>
        </el-table>
        <div class="pager">
          <el-pagination
            v-model:current-page="query.pageNo"
            v-model:page-size="query.pageSize"
            :total="goalTotal"
            :page-sizes="[10, 20, 50]"
            layout="total, sizes, prev, pager, next"
            background
            @size-change="search"
            @current-change="fetchGoals"
          />
        </div>
      </el-tab-pane>

      <el-tab-pane label="绩效校准" name="calibrations">
        <div class="tab-actions">
          <el-button v-if="canManageGoal" type="primary" @click="openCalibration">新增校准</el-button>
        </div>
        <el-table :data="calibrations" class="flat-table" style="width: 100%">
          <el-table-column label="员工" min-width="150">
            <template #default="{ row }">
              <div class="cell-main">{{ row.employeeName }}</div>
              <div class="cell-sub">{{ row.deptName }} · {{ row.cycleName }}</div>
            </template>
          </el-table-column>
          <el-table-column label="校准前 → 后" width="150">
            <template #default="{ row }">
              {{ row.beforeScore }} → <b>{{ row.afterScore }}</b>
            </template>
          </el-table-column>
          <el-table-column label="等级变化" width="130">
            <template #default="{ row }">{{ row.beforeRating || '—' }} → {{ row.afterRating || '—' }}</template>
          </el-table-column>
          <el-table-column prop="adjustReason" label="校准原因" min-width="260" />
          <el-table-column prop="calibrateTime" label="校准时间" width="160" />
          <template #empty>
            <div style="padding: 32px 0; color: var(--tp-sub)">暂无校准记录</div>
          </template>
        </el-table>
      </el-tab-pane>
    </el-tabs>

    <el-dialog v-model="cycleVisible" :title="cycleForm.id ? '编辑绩效周期' : '新建绩效周期'" width="580px">
      <el-form label-position="top">
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="周期编码"><el-input v-model="cycleForm.cycleCode" placeholder="如 2026-YEAR" /></el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="周期名称"><el-input v-model="cycleForm.cycleName" /></el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="周期类型">
              <el-select v-model="cycleForm.cycleType" style="width: 100%">
                <el-option label="年度" value="YEAR" />
                <el-option label="半年" value="HALF" />
                <el-option label="季度" value="QUARTER" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="年度">
              <el-input-number v-model="cycleForm.year" :min="2000" :max="2100" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="状态">
              <el-select v-model="cycleForm.status" style="width: 100%">
                <el-option v-for="(s, k) in cycleStatusMap" :key="k" :label="s.label" :value="Number(k)" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="开始日期">
              <el-date-picker v-model="cycleForm.startDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="结束日期">
              <el-date-picker v-model="cycleForm.endDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="备注"><el-input v-model="cycleForm.remark" type="textarea" :rows="2" /></el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="cycleVisible = false">取消</el-button>
        <el-button type="primary" @click="saveCycle">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="goalVisible" :title="goalForm.id ? '编辑绩效目标' : '新增绩效目标'" width="620px">
      <el-form label-position="top">
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="员工">
              <el-select
                v-model="goalForm.employeeId"
                filterable
                remote
                :remote-method="searchEmployees"
                :loading="employeeLoading"
                placeholder="输入姓名搜索"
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
          <el-col :span="12">
            <el-form-item label="目标名称"><el-input v-model="goalForm.goalName" /></el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="类型">
              <el-select v-model="goalForm.goalType" style="width: 100%">
                <el-option label="KPI" value="KPI" />
                <el-option label="OKR" value="OKR" />
                <el-option label="GS" value="GS" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="权重 %">
              <el-input-number v-model="goalForm.weight" :min="0" :max="100" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="状态">
              <el-select v-model="goalForm.status" style="width: 100%">
                <el-option v-for="(label, k) in goalStatusMap" :key="k" :label="label" :value="Number(k)" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="目标值"><el-input v-model="goalForm.targetValue" /></el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="单位"><el-input v-model="goalForm.unit" /></el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="自评分">
              <el-input-number v-model="goalForm.selfScore" :min="0" :max="100" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="上级评分">
              <el-input-number v-model="goalForm.leaderScore" :min="0" :max="100" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="最终得分">
              <el-input-number v-model="goalForm.finalScore" :min="0" :max="100" style="width: 100%" />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="goalVisible = false">取消</el-button>
        <el-button type="primary" @click="saveGoal">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="calibrationVisible" title="新增绩效校准" width="520px">
      <el-form label-position="top">
        <el-form-item label="员工">
          <el-select
            v-model="calibrationForm.employeeId"
            filterable
            remote
            :remote-method="searchEmployees"
            :loading="employeeLoading"
            placeholder="输入姓名搜索"
            style="width: 100%"
          >
            <el-option v-for="e in employees" :key="e.id" :label="`${e.name}（${e.employeeNo}）`" :value="e.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="校准后得分">
          <el-input-number v-model="calibrationForm.afterScore" :min="0" :max="100" style="width: 100%" />
        </el-form-item>
        <el-form-item label="校准原因">
          <el-input v-model="calibrationForm.adjustReason" type="textarea" :rows="2" placeholder="如：部门校准会统一口径" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="calibrationVisible = false">取消</el-button>
        <el-button type="primary" @click="saveCalibration">保存并回写</el-button>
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
.actions,
.tab-actions {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.tab-actions {
  justify-content: flex-end;
  margin-bottom: 10px;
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

.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}
</style>

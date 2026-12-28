<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { listDepartments, type Department } from '@/api/archive'
import { useEmployeePicker } from '@/composables/useEmployeePicker'
import {
  closeProgram,
  createProgram,
  createSession,
  enrollEmployee,
  listAttendance,
  listEnrollments,
  listPrograms,
  listSessions,
  saveAttendance,
  updateProgram,
  updateSession,
  type AttendanceVO,
  type EnrollmentVO,
  type ProgramForm,
  type ProgramVO,
  type SessionForm,
  type SessionVO,
} from '@/api/trainingS2'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const loading = ref(false)
const rows = ref<ProgramVO[]>([])
const total = ref(0)
const depts = ref<Department[]>([])
const { employees, employeeLoading, searchEmployees } = useEmployeePicker()

const query = reactive({
  pageNo: 1,
  pageSize: 10,
  keyword: '',
  status: null as number | null,
  deptId: null as number | null,
})

const canManage = computed(() => auth.can('training:program:manage'))

const statusMap: Record<number, { label: string; type: 'primary' | 'info' | 'warning' | 'success' | 'danger' }> = {
  0: { label: '策划', type: 'info' },
  1: { label: '报名中', type: 'primary' },
  2: { label: '进行中', type: 'warning' },
  3: { label: '已结项', type: 'success' },
  4: { label: '已取消', type: 'danger' },
}
const typeMap: Record<string, string> = { INNER: '内训', EXTERNAL: '外训', ONLINE: '线上' }
const sessionStatusMap: Record<number, string> = { 0: '待开始', 1: '进行中', 2: '已结束' }
const enrollStatusMap: Record<number, string> = { 1: '已报名', 2: '已录取', 3: '已退出', 4: '已完成' }
const attendanceStatusMap: Record<number, string> = { 1: '出勤', 2: '迟到', 3: '缺席', 4: '请假' }

const stats = computed(() => {
  const active = rows.value.filter((r) => r.status === 2).length
  const enrolled = rows.value.reduce((s, r) => s + (r.enrolledNum || 0), 0)
  const budget = rows.value.reduce((s, r) => s + Number(r.budget || 0), 0)
  return [
    { label: '培训项目', value: total.value, unit: '个' },
    { label: '进行中', value: active, unit: '个' },
    { label: '报名学员', value: enrolled, unit: '人' },
    { label: '预算总额', value: (budget / 10000).toFixed(1), unit: '万元' },
  ]
})

async function fetchData() {
  loading.value = true
  try {
    const res = await listPrograms({
      pageNo: query.pageNo,
      pageSize: query.pageSize,
      keyword: query.keyword || undefined,
      status: query.status,
      deptId: query.deptId ?? undefined,
    })
    rows.value = res.records
    total.value = res.total
  } finally {
    loading.value = false
  }
}

function search() {
  query.pageNo = 1
  fetchData()
}

// ---------- 项目弹窗 ----------
const programVisible = ref(false)
const programForm = reactive<ProgramForm & { id: number | null }>({
  id: null,
  programNo: '',
  programName: '',
  programType: 'INNER',
  deptId: 0,
  courseId: null,
  trainer: '',
  startDate: '',
  endDate: '',
  location: '',
  budget: 0,
  actualCost: 0,
  targetNum: 20,
  status: 0,
  description: '',
})

function openProgram(row?: ProgramVO) {
  Object.assign(programForm, {
    id: row?.id ?? null,
    programNo: row?.programNo ?? '',
    programName: row?.programName ?? '',
    programType: row?.programType ?? 'INNER',
    deptId: row?.deptId ?? depts.value[0]?.id ?? 0,
    courseId: row?.courseId ?? null,
    trainer: row?.trainer ?? '',
    startDate: row?.startDate ?? '',
    endDate: row?.endDate ?? '',
    location: row?.location ?? '',
    budget: row?.budget ?? 0,
    actualCost: row?.actualCost ?? 0,
    targetNum: row?.targetNum ?? 20,
    status: row?.status ?? 0,
    description: row?.description ?? '',
  })
  programVisible.value = true
}

async function saveProgramForm() {
  if (!programForm.programName || !programForm.deptId || !programForm.startDate || !programForm.endDate) {
    ElMessage.warning('请填写项目名称、部门与起止日期')
    return
  }
  const payload: ProgramForm = {
    programNo: programForm.programNo,
    programName: programForm.programName,
    programType: programForm.programType,
    deptId: programForm.deptId,
    courseId: programForm.courseId,
    trainer: programForm.trainer,
    startDate: programForm.startDate,
    endDate: programForm.endDate,
    location: programForm.location,
    budget: programForm.budget,
    actualCost: programForm.actualCost,
    targetNum: programForm.targetNum,
    status: programForm.status,
    description: programForm.description,
  }
  if (programForm.id) await updateProgram(programForm.id, payload)
  else await createProgram(payload)
  ElMessage.success('培训项目已保存')
  programVisible.value = false
  await fetchData()
}

async function doClose(row: ProgramVO) {
  try {
    await ElMessageBox.confirm(`结项「${row.programName}」后不能继续报名，确定继续？`, '结项', {
      type: 'warning',
    })
  } catch {
    return
  }
  await closeProgram(row.id)
  ElMessage.success('已结项')
  await fetchData()
}

// ---------- 详情抽屉 ----------
const detailVisible = ref(false)
const currentProgram = ref<ProgramVO | null>(null)
const activeTab = ref('sessions')
const sessions = ref<SessionVO[]>([])
const enrollments = ref<EnrollmentVO[]>([])
const enrollTotal = ref(0)
const enrollQuery = reactive({ pageNo: 1, pageSize: 10, keyword: '', status: null as number | null })

async function openDetail(row: ProgramVO) {
  currentProgram.value = row
  activeTab.value = 'sessions'
  enrollQuery.pageNo = 1
  enrollQuery.keyword = ''
  enrollQuery.status = null
  detailVisible.value = true
  await Promise.all([fetchSessions(), fetchEnrollments()])
}

async function fetchSessions() {
  if (!currentProgram.value) return
  sessions.value = await listSessions(currentProgram.value.id)
}

async function fetchEnrollments() {
  if (!currentProgram.value) return
  const res = await listEnrollments(currentProgram.value.id, {
    pageNo: enrollQuery.pageNo,
    pageSize: enrollQuery.pageSize,
    keyword: enrollQuery.keyword || undefined,
    status: enrollQuery.status,
  })
  enrollments.value = res.records
  enrollTotal.value = res.total
}

// ---------- 场次 ----------
const sessionVisible = ref(false)
const sessionForm = reactive<SessionForm & { id: number | null }>({
  id: null,
  sessionNo: '',
  sessionName: '',
  courseId: null,
  trainer: '',
  startTime: '',
  endTime: '',
  location: '',
  hours: 3,
  status: 0,
})

function openSession(row?: SessionVO) {
  Object.assign(sessionForm, {
    id: row?.id ?? null,
    sessionNo: row?.sessionNo ?? `S${(sessions.value.length + 1)}`,
    sessionName: row?.sessionName ?? '',
    courseId: row?.courseId ?? null,
    trainer: row?.trainer ?? '',
    startTime: row?.startTime ?? '',
    endTime: row?.endTime ?? '',
    location: row?.location ?? '',
    hours: row?.hours ?? 3,
    status: row?.status ?? 0,
  })
  sessionVisible.value = true
}

async function saveSessionForm() {
  if (!currentProgram.value || !sessionForm.sessionName || !sessionForm.startTime || !sessionForm.endTime) {
    ElMessage.warning('请填写场次名称与起止时间')
    return
  }
  const payload: SessionForm = {
    sessionNo: sessionForm.sessionNo,
    sessionName: sessionForm.sessionName,
    courseId: sessionForm.courseId,
    trainer: sessionForm.trainer,
    startTime: sessionForm.startTime,
    endTime: sessionForm.endTime,
    location: sessionForm.location,
    hours: sessionForm.hours,
    status: sessionForm.status,
  }
  if (sessionForm.id) await updateSession(currentProgram.value.id, sessionForm.id, payload)
  else await createSession(currentProgram.value.id, payload)
  ElMessage.success('场次已保存')
  sessionVisible.value = false
  await fetchSessions()
}

// ---------- 签到 ----------
const attendanceVisible = ref(false)
const currentSession = ref<SessionVO | null>(null)
const attendanceRows = ref<AttendanceVO[]>([])

async function openAttendance(row: SessionVO) {
  currentSession.value = row
  attendanceRows.value = await listAttendance(row.id)
  attendanceVisible.value = true
}

async function saveAttendanceForm() {
  if (!currentSession.value) return
  await saveAttendance(
    currentSession.value.id,
    attendanceRows.value.map((a) => ({ employeeId: a.employeeId, status: a.status, remark: a.remark || undefined })),
  )
  ElMessage.success('签到已保存')
  attendanceVisible.value = false
  await fetchSessions()
}

// ---------- 报名 ----------
const enrollVisible = ref(false)
const enrollForm = reactive({ employeeId: 0, remark: '' })

function openEnroll() {
  Object.assign(enrollForm, { employeeId: 0, remark: '' })
  enrollVisible.value = true
  searchEmployees('')
}

async function saveEnroll() {
  if (!currentProgram.value || !enrollForm.employeeId) {
    ElMessage.warning('请选择员工')
    return
  }
  await enrollEmployee(currentProgram.value.id, {
    employeeId: enrollForm.employeeId,
    source: 'ASSIGN',
    remark: enrollForm.remark,
  })
  ElMessage.success('已加入培训项目')
  enrollVisible.value = false
  await Promise.all([fetchEnrollments(), fetchData()])
}

onMounted(async () => {
  depts.value = await listDepartments()
  await fetchData()
})
</script>

<template>
  <div class="page" v-loading="loading">
    <div class="page-eyebrow">Training Programs</div>
    <h2 class="page-title">培训项目</h2>
    <p class="page-sub">项目—场次—报名—签到全流程；结项后只读，签到与出勤率可直接追溯。</p>

    <div class="stat-grid">
      <div v-for="s in stats" :key="s.label" class="stat-card">
        <div class="stat-label">{{ s.label }}</div>
        <div class="stat-value">{{ s.value }}<span class="unit">{{ s.unit }}</span></div>
      </div>
    </div>

    <div class="toolbar">
      <div class="filters">
        <el-input v-model="query.keyword" placeholder="项目名称 / 编号" clearable style="width: 190px" @keyup.enter="search" />
        <el-select v-model="query.deptId" placeholder="全部部门" clearable style="width: 140px" @change="search">
          <el-option v-for="d in depts" :key="d.id" :label="d.deptName" :value="d.id" />
        </el-select>
        <el-select v-model="query.status" placeholder="全部状态" clearable style="width: 120px" @change="search">
          <el-option v-for="(s, k) in statusMap" :key="k" :label="s.label" :value="Number(k)" />
        </el-select>
        <el-button type="primary" @click="search">查询</el-button>
      </div>
      <div class="actions">
        <el-button v-if="canManage" type="primary" @click="openProgram()">新建项目</el-button>
      </div>
    </div>

    <el-table :data="rows" class="flat-table" style="width: 100%">
      <el-table-column label="项目" min-width="200">
        <template #default="{ row }">
          <div class="cell-main">{{ row.programName }}</div>
          <div class="cell-sub">{{ row.programNo }} · {{ typeMap[row.programType] || row.programType }}</div>
        </template>
      </el-table-column>
      <el-table-column prop="deptName" label="主办部门" width="120" />
      <el-table-column label="周期" width="170">
        <template #default="{ row }">{{ row.startDate }} ~ {{ row.endDate }}</template>
      </el-table-column>
      <el-table-column label="报名 / 目标" width="110">
        <template #default="{ row }">{{ row.enrolledNum }} / {{ row.targetNum }}</template>
      </el-table-column>
      <el-table-column label="场次 / 评估" width="100">
        <template #default="{ row }">{{ row.sessionCount }} / {{ row.evaluationCount }}</template>
      </el-table-column>
      <el-table-column label="预算 / 实际" width="130">
        <template #default="{ row }">{{ Number(row.budget).toLocaleString() }} / {{ Number(row.actualCost).toLocaleString() }}</template>
      </el-table-column>
      <el-table-column label="状态" width="90">
        <template #default="{ row }">
          <el-tag size="small" :type="statusMap[row.status]?.type || 'info'">
            {{ statusMap[row.status]?.label || '未知' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="150" align="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openDetail(row)">详情</el-button>
          <el-button v-if="canManage" link type="primary" @click="openProgram(row)">编辑</el-button>
          <el-button v-if="canManage && row.status !== 3" link type="danger" @click="doClose(row)">结项</el-button>
        </template>
      </el-table-column>
      <template #empty>
        <div style="padding: 32px 0; color: var(--tp-sub)">暂无培训项目</div>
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

    <el-dialog v-model="programVisible" :title="programForm.id ? '编辑培训项目' : '新建培训项目'" width="660px">
      <el-form label-position="top">
        <el-row :gutter="16">
          <el-col :span="12"><el-form-item label="项目名称"><el-input v-model="programForm.programName" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="项目编号（可空自动生成）"><el-input v-model="programForm.programNo" /></el-form-item></el-col>
          <el-col :span="8">
            <el-form-item label="类型">
              <el-select v-model="programForm.programType" style="width: 100%">
                <el-option label="内训" value="INNER" />
                <el-option label="外训" value="EXTERNAL" />
                <el-option label="线上" value="ONLINE" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="主办部门">
              <el-select v-model="programForm.deptId" style="width: 100%">
                <el-option v-for="d in depts" :key="d.id" :label="d.deptName" :value="d.id" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="状态">
              <el-select v-model="programForm.status" style="width: 100%">
                <el-option v-for="(s, k) in statusMap" :key="k" :label="s.label" :value="Number(k)" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12"><el-form-item label="开始日期"><el-date-picker v-model="programForm.startDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="结束日期"><el-date-picker v-model="programForm.endDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="讲师"><el-input v-model="programForm.trainer" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="地点"><el-input v-model="programForm.location" /></el-form-item></el-col>
          <el-col :span="8"><el-form-item label="预算（元）"><el-input-number v-model="programForm.budget" :min="0" style="width: 100%" /></el-form-item></el-col>
          <el-col :span="8"><el-form-item label="实际成本（元）"><el-input-number v-model="programForm.actualCost" :min="0" style="width: 100%" /></el-form-item></el-col>
          <el-col :span="8"><el-form-item label="目标人数"><el-input-number v-model="programForm.targetNum" :min="1" style="width: 100%" /></el-form-item></el-col>
          <el-col :span="24"><el-form-item label="项目说明"><el-input v-model="programForm.description" type="textarea" :rows="2" /></el-form-item></el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="programVisible = false">取消</el-button>
        <el-button type="primary" @click="saveProgramForm">保存</el-button>
      </template>
    </el-dialog>

    <el-drawer v-model="detailVisible" :title="currentProgram?.programName || '项目详情'" size="72%">
      <div v-if="currentProgram" class="drawer-head">
        <div class="cell-sub">{{ currentProgram.programNo }} · {{ currentProgram.deptName }} · {{ currentProgram.startDate }} ~ {{ currentProgram.endDate }}</div>
        <el-tag size="small" :type="statusMap[currentProgram.status]?.type || 'info'">
          {{ statusMap[currentProgram.status]?.label }}
        </el-tag>
      </div>
      <el-tabs v-model="activeTab">
        <el-tab-pane label="场次与签到" name="sessions">
          <div class="tab-actions">
            <el-button v-if="canManage" type="primary" size="small" @click="openSession()">新增场次</el-button>
          </div>
          <el-table :data="sessions" class="flat-table" style="width: 100%">
            <el-table-column label="场次" min-width="180">
              <template #default="{ row }">
                <div class="cell-main">{{ row.sessionName }}</div>
                <div class="cell-sub">{{ row.sessionNo }} · {{ row.courseName }}</div>
              </template>
            </el-table-column>
            <el-table-column label="时间" width="220">
              <template #default="{ row }">{{ row.startTime }} ~ {{ row.endTime }}</template>
            </el-table-column>
            <el-table-column label="地点 / 学时" width="160">
              <template #default="{ row }">{{ row.location || '—' }} / {{ row.hours }}</template>
            </el-table-column>
            <el-table-column label="状态" width="90">
              <template #default="{ row }">{{ sessionStatusMap[row.status] || '未知' }}</template>
            </el-table-column>
            <el-table-column label="操作" width="130" align="right">
              <template #default="{ row }">
                <el-button link type="primary" @click="openAttendance(row)">签到</el-button>
                <el-button v-if="canManage" link type="primary" @click="openSession(row)">编辑</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
        <el-tab-pane label="报名学员" name="enrollments">
          <div class="tab-actions">
            <el-input v-model="enrollQuery.keyword" placeholder="姓名" clearable size="small" style="width: 150px" @keyup.enter="fetchEnrollments" />
            <el-select v-model="enrollQuery.status" placeholder="全部状态" clearable size="small" style="width: 120px" @change="fetchEnrollments">
              <el-option v-for="(label, k) in enrollStatusMap" :key="k" :label="label" :value="Number(k)" />
            </el-select>
            <el-button v-if="canManage" type="primary" size="small" @click="openEnroll">添加学员</el-button>
          </div>
          <el-table :data="enrollments" class="flat-table" style="width: 100%">
            <el-table-column label="员工" min-width="170">
              <template #default="{ row }">
                <div class="cell-main">{{ row.employeeName }}</div>
                <div class="cell-sub">{{ row.employeeNo }} · {{ row.deptName }} · {{ row.positionName }}</div>
              </template>
            </el-table-column>
            <el-table-column label="来源" width="80">
              <template #default="{ row }">{{ row.source === 'SELF' ? '自报' : '指派' }}</template>
            </el-table-column>
            <el-table-column label="状态" width="90">
              <template #default="{ row }">{{ enrollStatusMap[row.status] || '未知' }}</template>
            </el-table-column>
            <el-table-column prop="score" label="考核分" width="86" />
            <el-table-column prop="enrollTime" label="报名时间" width="160" />
          </el-table>
          <div class="pager">
            <el-pagination
              v-model:current-page="enrollQuery.pageNo"
              v-model:page-size="enrollQuery.pageSize"
              :total="enrollTotal"
              layout="total, prev, pager, next"
              background
              @current-change="fetchEnrollments"
            />
          </div>
        </el-tab-pane>
      </el-tabs>
    </el-drawer>

    <el-dialog v-model="sessionVisible" :title="sessionForm.id ? '编辑场次' : '新增场次'" width="600px">
      <el-form label-position="top">
        <el-row :gutter="16">
          <el-col :span="8"><el-form-item label="场次编号"><el-input v-model="sessionForm.sessionNo" /></el-form-item></el-col>
          <el-col :span="16"><el-form-item label="场次名称"><el-input v-model="sessionForm.sessionName" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="开始时间"><el-date-picker v-model="sessionForm.startTime" type="datetime" value-format="YYYY-MM-DD HH:mm:ss" style="width: 100%" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="结束时间"><el-date-picker v-model="sessionForm.endTime" type="datetime" value-format="YYYY-MM-DD HH:mm:ss" style="width: 100%" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="讲师"><el-input v-model="sessionForm.trainer" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="地点"><el-input v-model="sessionForm.location" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="学时"><el-input-number v-model="sessionForm.hours" :min="0" style="width: 100%" /></el-form-item></el-col>
          <el-col :span="12">
            <el-form-item label="状态">
              <el-select v-model="sessionForm.status" style="width: 100%">
                <el-option label="待开始" :value="0" />
                <el-option label="进行中" :value="1" />
                <el-option label="已结束" :value="2" />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="sessionVisible = false">取消</el-button>
        <el-button type="primary" @click="saveSessionForm">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="attendanceVisible" :title="`签到 · ${currentSession?.sessionName || ''}`" width="720px">
      <el-table :data="attendanceRows" class="flat-table" style="width: 100%" max-height="420">
        <el-table-column prop="employeeName" label="学员" width="140" />
        <el-table-column label="签到状态" width="160">
          <template #default="{ row }">
            <el-select v-model="row.status" size="small" style="width: 120px">
              <el-option v-for="(label, k) in attendanceStatusMap" :key="k" :label="label" :value="Number(k)" />
            </el-select>
          </template>
        </el-table-column>
        <el-table-column label="备注" min-width="200">
          <template #default="{ row }"><el-input v-model="row.remark" size="small" /></template>
        </el-table-column>
      </el-table>
      <template #footer>
        <el-button @click="attendanceVisible = false">取消</el-button>
        <el-button type="primary" @click="saveAttendanceForm">保存签到</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="enrollVisible" title="添加学员" width="500px">
      <el-form label-position="top">
        <el-form-item label="员工">
          <el-select v-model="enrollForm.employeeId" filterable remote :remote-method="searchEmployees" :loading="employeeLoading" placeholder="输入姓名搜索" style="width: 100%">
            <el-option v-for="e in employees" :key="e.id" :label="`${e.name}（${e.employeeNo}）`" :value="e.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="备注"><el-input v-model="enrollForm.remark" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="enrollVisible = false">取消</el-button>
        <el-button type="primary" @click="saveEnroll">加入</el-button>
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
.drawer-head {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 10px;
}
.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}
</style>

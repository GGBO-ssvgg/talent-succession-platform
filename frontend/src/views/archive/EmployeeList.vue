<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import {
  ElMessage,
  ElMessageBox,
  type FormInstance,
  type FormRules,
  type UploadRequestOptions,
} from 'element-plus'
import {
  createEmployee,
  deleteEmployee,
  downloadTemplate,
  exportEmployees,
  importEmployees,
  listDepartments,
  listEmployees,
  listPositions,
  updateEmployee,
  type Department,
  type EmployeeForm,
  type EmployeeVO,
  type ImportResult,
  type Position,
} from '@/api/archive'
import {
  getEmployeeSkills,
  listSkills,
  saveEmployeeSkills,
  type EmployeeSkillVO,
  type SkillItem,
} from '@/api/skill'
import PerformanceDrawer from './PerformanceDrawer.vue'
import PotentialDrawer from './PotentialDrawer.vue'
import Employee360Drawer from './Employee360Drawer.vue'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()

const loading = ref(false)
const rows = ref<EmployeeVO[]>([])
const total = ref(0)
const depts = ref<Department[]>([])
const positions = ref<Position[]>([])

const query = reactive({
  pageNo: 1,
  pageSize: 10,
  keyword: '',
  deptId: null as number | null,
  status: null as number | null,
})

const statusMap: Record<number, { label: string; type: 'success' | 'warning' | 'info' }> = {
  1: { label: '在职', type: 'success' },
  2: { label: '试用', type: 'warning' },
  3: { label: '离职', type: 'info' },
}

const dialogVisible = ref(false)
const editingId = ref<number | null>(null)
const submitting = ref(false)
const formRef = ref<FormInstance>()

const form = reactive<EmployeeForm>({
  employeeNo: '',
  name: '',
  gender: 1,
  deptId: 0,
  positionId: 0,
  hireDate: '',
  education: '本科',
  workYears: 0,
  phone: '',
  email: '',
  status: 1,
  remark: '',
})

const rules: FormRules = {
  employeeNo: [{ required: true, message: '请输入工号', trigger: 'blur' }],
  name: [{ required: true, message: '请输入姓名', trigger: 'blur' }],
  deptId: [{ required: true, message: '请选择部门', trigger: 'change' }],
  positionId: [{ required: true, message: '请选择岗位', trigger: 'change' }],
  hireDate: [{ required: true, message: '请选择入职日期', trigger: 'change' }],
}

async function fetchData() {
  loading.value = true
  try {
    const res = await listEmployees({
      pageNo: query.pageNo,
      pageSize: query.pageSize,
      keyword: query.keyword || undefined,
      deptId: query.deptId,
      status: query.status,
    })
    rows.value = res.records
    total.value = res.total
  } finally {
    loading.value = false
  }
}

async function fetchOrg() {
  depts.value = await listDepartments()
}

async function loadPositions(deptId: number) {
  positions.value = deptId ? await listPositions(deptId) : []
}

function search() {
  query.pageNo = 1
  fetchData()
}

function resetQuery() {
  query.keyword = ''
  query.deptId = null
  query.status = null
  query.pageNo = 1
  fetchData()
}

async function onDeptChange() {
  form.positionId = 0
  await loadPositions(form.deptId)
}

function openCreate() {
  editingId.value = null
  Object.assign(form, {
    employeeNo: '',
    name: '',
    gender: 1,
    deptId: depts.value[0]?.id ?? 0,
    positionId: 0,
    hireDate: '',
    education: '本科',
    workYears: 0,
    phone: '',
    email: '',
    status: 1,
    remark: '',
  })
  loadPositions(form.deptId)
  dialogVisible.value = true
}

async function openEdit(row: EmployeeVO) {
  editingId.value = row.id
  Object.assign(form, {
    employeeNo: row.employeeNo,
    name: row.name,
    gender: row.gender,
    deptId: row.deptId,
    positionId: row.positionId,
    hireDate: row.hireDate,
    education: row.education,
    workYears: Number(row.workYears ?? 0),
    phone: row.phone,
    email: row.email,
    status: row.status,
    remark: row.remark,
  })
  await loadPositions(row.deptId)
  dialogVisible.value = true
}

async function submit() {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return
  submitting.value = true
  try {
    if (editingId.value) {
      await updateEmployee(editingId.value, form)
      ElMessage.success('已保存')
    } else {
      await createEmployee(form)
      ElMessage.success('已新增')
    }
    dialogVisible.value = false
    fetchData()
  } finally {
    submitting.value = false
  }
}

async function remove(row: EmployeeVO) {
  try {
    await ElMessageBox.confirm(`确定删除员工「${row.name}」？`, '提示', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  await deleteEmployee(row.id)
  ElMessage.success('已删除')
  fetchData()
}

const importVisible = ref(false)
const importing = ref(false)
const importResult = ref<ImportResult | null>(null)

async function doExport() {
  await exportEmployees({
    keyword: query.keyword || undefined,
    deptId: query.deptId,
    status: query.status,
  })
  ElMessage.success('导出已开始')
}

function openImport() {
  importResult.value = null
  importVisible.value = true
}

async function doImport(options: UploadRequestOptions) {
  importing.value = true
  try {
    importResult.value = await importEmployees(options.file as File)
    if (importResult.value.failed === 0) {
      ElMessage.success(`导入成功 ${importResult.value.success} 条`)
    } else {
      ElMessage.warning(
        `成功 ${importResult.value.success} 条，失败 ${importResult.value.failed} 条`,
      )
    }
    fetchData()
  } finally {
    importing.value = false
  }
}

// ---------- 员工技能抽屉 ----------
interface SkillRow extends EmployeeSkillVO {
  skillId: number
}

const skillDrawer = ref(false)
const skillLoading = ref(false)
const skillSaving = ref(false)
const skillEmployee = ref<EmployeeVO | null>(null)
const skillRows = ref<SkillRow[]>([])
const allSkills = ref<SkillItem[]>([])

async function openSkills(row: EmployeeVO) {
  skillEmployee.value = row
  skillDrawer.value = true
  skillLoading.value = true
  try {
    const [mine, all] = await Promise.all([getEmployeeSkills(row.id), listSkills()])
    skillRows.value = mine.map((s) => ({ ...s, skillId: s.skillId }))
    allSkills.value = all
  } finally {
    skillLoading.value = false
  }
}

function addSkillRow() {
  const used = new Set(skillRows.value.map((r) => r.skillId))
  const candidate = allSkills.value.find((s) => !used.has(s.id))
  if (!candidate) {
    ElMessage.info('所有技能都已添加')
    return
  }
  skillRows.value.push({
    skillId: candidate.id,
    skillName: candidate.name,
    categoryName: '',
    skillLevel: 3,
    masteryMonths: 0,
    certFlag: 0,
  })
}

function removeSkillRow(index: number) {
  skillRows.value.splice(index, 1)
}

function onSkillPick(row: SkillRow, skillId: number) {
  const target = allSkills.value.find((s) => s.id === skillId)
  if (target) {
    row.skillName = target.name
  }
}

async function saveSkills() {
  if (!skillEmployee.value) return
  const payload = skillRows.value
    .filter((r) => r.skillId)
    .map((r) => ({
      skillId: r.skillId,
      skillLevel: r.skillLevel,
      masteryMonths: r.masteryMonths,
      certFlag: r.certFlag,
    }))
  skillSaving.value = true
  try {
    await saveEmployeeSkills(skillEmployee.value.id, payload)
    ElMessage.success('技能已保存')
    skillRows.value = await getEmployeeSkills(skillEmployee.value.id)
  } finally {
    skillSaving.value = false
  }
}

// ---------- 绩效抽屉 ----------
const perfDrawer = ref(false)
const perfEmployee = ref<EmployeeVO | null>(null)

function openPerformance(row: EmployeeVO) {
  perfEmployee.value = row
  perfDrawer.value = true
}

const potentialDrawer = ref(false)
const potentialEmployee = ref<EmployeeVO | null>(null)

function openPotential(row: EmployeeVO) {
  potentialEmployee.value = row
  potentialDrawer.value = true
}

// ---------- 员工 360 ----------
const profileDrawer = ref(false)
const profileEmployee = ref<EmployeeVO | null>(null)

function open360(row: EmployeeVO) {
  profileEmployee.value = row
  profileDrawer.value = true
}

onMounted(async () => {
  await fetchOrg()
  await fetchData()
})
</script>

<template>
  <div class="page">
    <div class="page-eyebrow">Archive</div>
    <h2 class="page-title">员工档案</h2>
    <p class="page-sub">
      共 {{ total }} 条可见记录
      <el-tag size="small" type="info" style="margin-left: 8px">{{ auth.scopeLabel }}</el-tag>
    </p>

    <div class="toolbar">
      <div class="filters">
        <el-input
          v-model="query.keyword"
          placeholder="姓名 / 工号"
          clearable
          style="width: 190px"
          @keyup.enter="search"
        />
        <el-select v-model="query.deptId" placeholder="全部部门" clearable style="width: 148px">
          <el-option v-for="d in depts" :key="d.id" :label="d.deptName" :value="d.id" />
        </el-select>
        <el-select v-model="query.status" placeholder="全部状态" clearable style="width: 118px">
          <el-option label="在职" :value="1" />
          <el-option label="试用" :value="2" />
          <el-option label="离职" :value="3" />
        </el-select>
        <el-button type="primary" @click="search">查询</el-button>
        <el-button @click="resetQuery">重置</el-button>
      </div>
      <div class="actions">
        <el-button v-if="auth.can('employee:import')" plain @click="openImport">导入</el-button>
        <el-button v-if="auth.can('employee:export')" plain @click="doExport">导出</el-button>
        <el-button v-if="auth.can('employee:create')" type="primary" @click="openCreate">
          新增员工
        </el-button>
      </div>
    </div>

    <el-table v-loading="loading" :data="rows" class="flat-table" style="width: 100%">
      <el-table-column label="员工" min-width="150">
        <template #default="{ row }">
          <div class="cell-main">{{ row.name }}</div>
          <div class="cell-sub">{{ row.employeeNo }}</div>
        </template>
      </el-table-column>
      <el-table-column label="部门 / 岗位" min-width="180">
        <template #default="{ row }">
          <div class="cell-main">{{ row.deptName }}</div>
          <div class="cell-sub">{{ row.positionName }}</div>
        </template>
      </el-table-column>
      <el-table-column prop="hireDate" label="入职日期" width="112" />
      <el-table-column prop="education" label="学历" width="82" />
      <el-table-column label="完整度" width="96">
        <template #default="{ row }">
          <div class="completeness-cell">
            <el-progress
              :percentage="row.completeness ?? 0"
              :stroke-width="5"
              :show-text="false"
              :status="(row.completeness ?? 0) >= 90 ? 'success' : (row.completeness ?? 0) >= 70 ? 'warning' : 'exception'"
            />
            <span class="completeness-num">{{ row.completeness ?? 0 }}%</span>
          </div>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="82">
        <template #default="{ row }">
          <el-tag size="small" :type="statusMap[row.status]?.type || 'info'">
            {{ statusMap[row.status]?.label || '未知' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="212" align="right">
        <template #default="{ row }">
          <div class="row-ops">
            <el-button link type="primary" @click="open360(row)">360</el-button>
            <el-button
              v-if="auth.can('potential:list')"
              link
              type="primary"
              @click="openPotential(row)"
            >
              潜力
            </el-button>
            <el-button
              v-if="auth.can('performance:list')"
              link
              type="primary"
              @click="openPerformance(row)"
            >
              绩效
            </el-button>
            <el-dropdown
              v-if="auth.can('skill:list') || auth.can('employee:update') || auth.can('employee:delete')"
              trigger="click"
            >
              <el-button link type="primary">更多</el-button>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item v-if="auth.can('skill:list')" @click="openSkills(row)">
                    技能档案
                  </el-dropdown-item>
                  <el-dropdown-item v-if="auth.can('employee:update')" @click="openEdit(row)">
                    编辑
                  </el-dropdown-item>
                  <el-dropdown-item
                    v-if="auth.can('employee:delete')"
                    divided
                    @click="remove(row)"
                  >
                    删除
                  </el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
          </div>
        </template>
      </el-table-column>
      <template #empty>
        <div style="padding: 32px 0; color: var(--tp-sub)">没有可见数据</div>
      </template>
    </el-table>

    <div class="pager">
      <el-pagination
        v-model:current-page="query.pageNo"
        v-model:page-size="query.pageSize"
        :total="total"
        :page-sizes="[10, 20, 50, 100]"
        layout="total, sizes, prev, pager, next"
        background
        @size-change="search"
        @current-change="fetchData"
      />
    </div>

    <el-dialog
      v-model="dialogVisible"
      :title="editingId ? '编辑员工' : '新增员工'"
      width="620px"
      destroy-on-close
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-position="top">
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="工号" prop="employeeNo">
              <el-input v-model="form.employeeNo" placeholder="如 E1001" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="姓名" prop="name">
              <el-input v-model="form.name" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="部门" prop="deptId">
              <el-select v-model="form.deptId" style="width: 100%" @change="onDeptChange">
                <el-option v-for="d in depts" :key="d.id" :label="d.deptName" :value="d.id" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="岗位" prop="positionId">
              <el-select v-model="form.positionId" style="width: 100%">
                <el-option v-for="p in positions" :key="p.id" :label="p.positionName" :value="p.id" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="入职日期" prop="hireDate">
              <el-date-picker
                v-model="form.hireDate"
                type="date"
                value-format="YYYY-MM-DD"
                style="width: 100%"
              />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="学历">
              <el-select v-model="form.education" style="width: 100%">
                <el-option label="专科" value="专科" />
                <el-option label="本科" value="本科" />
                <el-option label="硕士" value="硕士" />
                <el-option label="博士" value="博士" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="工龄">
              <el-input-number
                v-model="form.workYears"
                :min="0"
                :max="50"
                :precision="1"
                :controls="false"
                style="width: 100%"
              />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="状态">
              <el-select v-model="form.status" style="width: 100%">
                <el-option label="在职" :value="1" />
                <el-option label="试用" :value="2" />
                <el-option label="离职" :value="3" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="手机号">
              <el-input v-model="form.phone" maxlength="11" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="邮箱">
              <el-input v-model="form.email" />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submit">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="importVisible" title="批量导入员工" width="580px">
      <div class="import-tip">
        <span>工号不可重复；部门与岗位需与系统内名称一致；日期格式 yyyy-MM-dd。</span>
        <el-button link type="primary" @click="downloadTemplate">下载模板</el-button>
      </div>

      <el-upload
        drag
        :show-file-list="false"
        :http-request="doImport"
        :disabled="importing"
        accept=".xlsx"
      >
        <div class="upload-text">
          <p>{{ importing ? '导入中，请稍候…' : '点击或拖拽 xlsx 文件到此处' }}</p>
          <span>支持 .xlsx，单次建议不超过 5000 行</span>
        </div>
      </el-upload>

      <div v-if="importResult" class="import-result">
        <el-alert
          :type="importResult.failed ? 'warning' : 'success'"
          :closable="false"
          :title="`共 ${importResult.total} 行：成功 ${importResult.success}，失败 ${importResult.failed}`"
        />
        <el-table
          v-if="importResult.errors.length"
          :data="importResult.errors"
          size="small"
          max-height="200"
          style="margin-top: 10px"
        >
          <el-table-column prop="row" label="Excel 行" width="100" />
          <el-table-column prop="message" label="失败原因" />
        </el-table>
      </div>

      <template #footer>
        <el-button @click="importVisible = false">关闭</el-button>
      </template>
    </el-dialog>

    <PerformanceDrawer v-model="perfDrawer" :employee="perfEmployee" />
    <PotentialDrawer v-model="potentialDrawer" :employee="potentialEmployee" />
    <Employee360Drawer v-model="profileDrawer" :employee="profileEmployee" />

    <el-drawer
      v-model="skillDrawer"
      :title="`${skillEmployee?.name || ''} · 技能档案`"
      size="640px"
    >
      <div v-loading="skillLoading">
        <div class="drawer-tip">
          技能等级 1~5；保存时整组覆盖该员工技能。技能项来自「技能树」维护。
        </div>
        <el-table :data="skillRows" size="small">
          <el-table-column label="技能" min-width="170">
            <template #default="{ row }">
              <el-select
                v-if="auth.can('skill:manage')"
                v-model="row.skillId"
                filterable
                style="width: 100%"
                @change="onSkillPick(row, row.skillId)"
              >
                <el-option v-for="s in allSkills" :key="s.id" :label="s.name" :value="s.id" />
              </el-select>
              <span v-else>{{ row.skillName }}</span>
            </template>
          </el-table-column>
          <el-table-column label="等级" width="100">
            <template #default="{ row }">
              <el-select v-model="row.skillLevel" :disabled="!auth.can('skill:manage')">
                <el-option v-for="l in [1, 2, 3, 4, 5]" :key="l" :label="`${l} 级`" :value="l" />
              </el-select>
            </template>
          </el-table-column>
          <el-table-column label="掌握月数" width="120">
            <template #default="{ row }">
              <el-input-number
                v-model="row.masteryMonths"
                :min="0"
                :max="480"
                :controls="false"
                placeholder="月"
                :disabled="!auth.can('skill:manage')"
                style="width: 100%"
              />
            </template>
          </el-table-column>
          <el-table-column label="认证" width="70">
            <template #default="{ row }">
              <el-switch
                v-model="row.certFlag"
                :active-value="1"
                :inactive-value="0"
                :disabled="!auth.can('skill:manage')"
              />
            </template>
          </el-table-column>
          <el-table-column v-if="auth.can('skill:manage')" width="60">
            <template #default="{ $index }">
              <el-button link type="danger" @click="removeSkillRow($index)">移除</el-button>
            </template>
          </el-table-column>
          <template #empty>
            <div style="padding: 30px 0; color: var(--tp-sub)">尚未录入技能</div>
          </template>
        </el-table>

        <div class="drawer-actions">
          <el-button v-if="auth.can('skill:manage')" @click="addSkillRow">添加技能</el-button>
          <el-button
            v-if="auth.can('skill:manage')"
            type="primary"
            :loading="skillSaving"
            @click="saveSkills"
          >
            保存
          </el-button>
        </div>
      </div>
    </el-drawer>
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

/* 操作列统一 flex 对齐：el-dropdown 是 inline-flex + vertical-align: top，
   与相邻 el-button 的行内基线不一致，"更多"会比"潜力/绩效"高出 1~2px */
.row-ops {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 12px;
}

.row-ops :deep(.el-button + .el-button) {
  margin-left: 0;
}

.row-ops :deep(.el-dropdown) {
  line-height: normal;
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

.completeness-cell {
  display: flex;
  align-items: center;
  gap: 6px;
}

.completeness-cell :deep(.el-progress) {
  flex: 1;
}

.completeness-num {
  font-size: 11px;
  color: var(--tp-sub);
  min-width: 30px;
  text-align: right;
}

.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}

.import-tip {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  font-size: 12px;
  color: var(--tp-sub);
  background: #f7f9fd;
  border: 1px solid var(--tp-line);
  border-radius: 8px;
  padding: 10px 12px;
  margin-bottom: 14px;
}

.upload-text p {
  margin: 0 0 6px;
  font-size: 14px;
  color: var(--tp-ink);
}

.upload-text span {
  font-size: 12px;
  color: var(--tp-sub);
}

.import-result {
  margin-top: 16px;
}

.drawer-tip {
  font-size: 12px;
  color: var(--tp-sub);
  background: #f7f9fd;
  border: 1px solid var(--tp-line);
  border-radius: 8px;
  padding: 10px 12px;
  margin-bottom: 14px;
}

.drawer-actions {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
  margin-top: 16px;
}
</style>

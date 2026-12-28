<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  listDepartments,
  listPositions,
  type Department,
  type Position,
} from '@/api/archive'
import { useEmployeePicker } from '@/composables/useEmployeePicker'
import {
  approveMovement,
  cancelMovement,
  createMovement,
  listMovements,
  submitMovement,
  type MovementForm,
  type MovementVO,
} from '@/api/archiveExt'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const loading = ref(false)
const rows = ref<MovementVO[]>([])
const total = ref(0)
const depts = ref<Department[]>([])
const positions = ref<Position[]>([])
const { employees, employeeLoading, searchEmployees } = useEmployeePicker()

const query = reactive({
  pageNo: 1,
  pageSize: 10,
  keyword: '',
  movementType: '',
  status: null as number | null,
})

const statusMap: Record<number, { label: string; type: 'info' | 'warning' | 'success' | 'danger' }> = {
  0: { label: '草稿', type: 'info' },
  1: { label: '审批中', type: 'warning' },
  2: { label: '已生效', type: 'success' },
  3: { label: '已撤销', type: 'danger' },
}

const typeMap: Record<string, string> = {
  ONBOARD: '入职',
  REGULAR: '转正',
  TRANSFER: '调岗',
  PROMOTION: '晋升',
  LEAVE: '离职',
}

const canManage = computed(() => auth.can('movement:manage'))

async function fetchData() {
  loading.value = true
  try {
    const res = await listMovements({
      pageNo: query.pageNo,
      pageSize: query.pageSize,
      keyword: query.keyword || undefined,
      movementType: query.movementType || undefined,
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

const dialogVisible = ref(false)
const submitting = ref(false)
const form = reactive<MovementForm>({
  employeeId: 0,
  movementType: 'TRANSFER',
  toDeptId: null,
  toPositionId: null,
  toGradeCode: '',
  effectiveDate: '',
  reason: '',
  remark: '',
})

function openCreate() {
  Object.assign(form, {
    employeeId: 0,
    movementType: 'TRANSFER',
    toDeptId: null,
    toPositionId: null,
    toGradeCode: '',
    effectiveDate: '',
    reason: '',
    remark: '',
  })
  positions.value = []
  dialogVisible.value = true
  searchEmployees('')
}

async function onEmployeePick(id: number) {
  const emp = employees.value.find((e) => e.id === id)
  if (!emp) return
  form.toDeptId = emp.deptId
  form.toPositionId = emp.positionId
  positions.value = await listPositions(emp.deptId)
}

async function onDeptChange(id: number) {
  form.toPositionId = null
  positions.value = id ? await listPositions(id) : []
}

async function saveMovement() {
  if (!form.employeeId) {
    ElMessage.warning('请选择员工')
    return
  }
  if (!form.effectiveDate) {
    ElMessage.warning('请选择生效日期')
    return
  }
  submitting.value = true
  try {
    await createMovement(form)
    ElMessage.success('异动单已创建（草稿）')
    dialogVisible.value = false
    fetchData()
  } finally {
    submitting.value = false
  }
}

async function doSubmit(row: MovementVO) {
  await submitMovement(row.id)
  ElMessage.success('已提交审批')
  fetchData()
}

async function doApprove(row: MovementVO) {
  try {
    await ElMessageBox.confirm(
      `审批通过后立即生效，将回写「${row.employeeName}」的部门与岗位，确定继续？`,
      '审批确认',
      { type: 'warning', confirmButtonText: '通过并生效', cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  await approveMovement(row.id)
  ElMessage.success('已审批并生效')
  fetchData()
}

async function doCancel(row: MovementVO) {
  try {
    await ElMessageBox.confirm(`确定撤销异动单「${row.movementNo}」？`, '提示', {
      type: 'warning',
      confirmButtonText: '撤销',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  await cancelMovement(row.id)
  ElMessage.success('已撤销')
  fetchData()
}

function search() {
  query.pageNo = 1
  fetchData()
}

function resetQuery() {
  query.keyword = ''
  query.movementType = ''
  query.status = null
  query.pageNo = 1
  fetchData()
}

onMounted(async () => {
  await fetchOrg()
  await fetchData()
})
</script>

<template>
  <div class="page">
    <div class="page-eyebrow">Movement</div>
    <h2 class="page-title">异动管理</h2>
    <p class="page-sub">
      入职 / 转正 / 调岗 / 晋升 / 离职 五类异动，草稿 → 审批 → 生效全流程留痕。
    </p>

    <div class="toolbar">
      <div class="filters">
        <el-input
          v-model="query.keyword"
          placeholder="异动单号 / 员工姓名"
          clearable
          style="width: 190px"
          @keyup.enter="search"
        />
        <el-select v-model="query.movementType" placeholder="全部类型" clearable style="width: 130px">
          <el-option v-for="(label, key) in typeMap" :key="key" :label="label" :value="key" />
        </el-select>
        <el-select v-model="query.status" placeholder="全部状态" clearable style="width: 120px">
          <el-option v-for="(s, key) in statusMap" :key="key" :label="s.label" :value="Number(key)" />
        </el-select>
        <el-button type="primary" @click="search">查询</el-button>
        <el-button @click="resetQuery">重置</el-button>
      </div>
      <div class="actions">
        <el-button v-if="canManage" type="primary" @click="openCreate">新建异动单</el-button>
      </div>
    </div>

    <el-table v-loading="loading" :data="rows" class="flat-table" style="width: 100%">
      <el-table-column label="异动单" min-width="150">
        <template #default="{ row }">
          <div class="cell-main">{{ row.movementNo }}</div>
          <div class="cell-sub">{{ row.employeeName }}</div>
        </template>
      </el-table-column>
      <el-table-column label="类型" width="82">
        <template #default="{ row }">
          <el-tag size="small" type="info">{{ typeMap[row.movementType] || row.movementType }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="部门变化" min-width="190">
        <template #default="{ row }">
          <div class="cell-main">{{ row.fromDeptName || '—' }} → {{ row.toDeptName || '—' }}</div>
          <div class="cell-sub">
            {{ row.fromPositionName || '—' }} → {{ row.toPositionName || '—' }}
          </div>
        </template>
      </el-table-column>
      <el-table-column prop="effectiveDate" label="生效日期" width="112" />
      <el-table-column label="状态" width="86">
        <template #default="{ row }">
          <el-tag size="small" :type="statusMap[row.status]?.type || 'info'">
            {{ statusMap[row.status]?.label || '未知' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="150" align="right">
        <template #default="{ row }">
          <div class="row-ops">
            <el-button v-if="canManage && row.status === 0" link type="primary" @click="doSubmit(row)">
              提交
            </el-button>
            <el-button v-if="canManage && row.status === 1" link type="primary" @click="doApprove(row)">
              审批
            </el-button>
            <el-button
              v-if="canManage && (row.status === 0 || row.status === 1)"
              link
              type="danger"
              @click="doCancel(row)"
            >
              撤销
            </el-button>
            <span v-if="!canManage && row.status === 2" class="cell-sub">已归档</span>
          </div>
        </template>
      </el-table-column>
      <template #empty>
        <div style="padding: 32px 0; color: var(--tp-sub)">暂无异动单</div>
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

    <el-dialog v-model="dialogVisible" title="新建异动单" width="600px" destroy-on-close>
      <el-form label-position="top">
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="员工">
              <el-select
                v-model="form.employeeId"
                filterable
                remote
                :remote-method="searchEmployees"
                :loading="employeeLoading"
                placeholder="输入姓名或工号搜索"
                style="width: 100%"
                @change="onEmployeePick"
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
            <el-form-item label="异动类型">
              <el-select v-model="form.movementType" style="width: 100%">
                <el-option v-for="(label, key) in typeMap" :key="key" :label="label" :value="key" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col v-if="form.movementType !== 'LEAVE'" :span="12">
            <el-form-item label="调入部门">
              <el-select v-model="form.toDeptId" style="width: 100%" @change="onDeptChange">
                <el-option v-for="d in depts" :key="d.id" :label="d.deptName" :value="d.id" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col v-if="form.movementType !== 'LEAVE'" :span="12">
            <el-form-item label="调入岗位">
              <el-select v-model="form.toPositionId" style="width: 100%">
                <el-option v-for="p in positions" :key="p.id" :label="p.positionName" :value="p.id" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="生效日期">
              <el-date-picker
                v-model="form.effectiveDate"
                type="date"
                value-format="YYYY-MM-DD"
                style="width: 100%"
              />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="目标职级（可选）">
              <el-input v-model="form.toGradeCode" placeholder="如 P6 / M2" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="异动原因">
              <el-input v-model="form.reason" type="textarea" :rows="2" placeholder="如：业务调整 / 晋升评审通过" />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="saveMovement">创建草稿</el-button>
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

.row-ops {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 10px;
}

.row-ops :deep(.el-button + .el-button) {
  margin-left: 0;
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

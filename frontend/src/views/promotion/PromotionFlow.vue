<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  completeFlowNode,
  createFlow,
  getFlowDetail,
  listFlows,
  terminateFlow,
  type FlowDetail,
  type FlowForm,
  type FlowNodeVO,
  type FlowVO,
} from '@/api/promotionExt'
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
const rows = ref<FlowVO[]>([])
const total = ref(0)
const departments = ref<Department[]>([])
const positions = ref<Position[]>([])
const stats = reactive({ total: 0, ongoing: 0, completed: 0, terminated: 0 })

const query = reactive({
  pageNo: 1,
  pageSize: 10,
  keyword: '',
  status: null as number | null,
})

const statusMap: Record<number, { label: string; type: 'info' | 'success' | 'warning' | 'danger' }> = {
  0: { label: '进行中', type: 'warning' },
  1: { label: '已完成', type: 'success' },
  2: { label: '已终止', type: 'info' },
}

const canManage = computed(() => auth.can('promotion:flow:manage'))

const statCards = computed(() => [
  { label: '流程总数', value: stats.total, unit: '条' },
  { label: '进行中', value: stats.ongoing, unit: '条' },
  { label: '已完成', value: stats.completed, unit: '条' },
  { label: '已终止', value: stats.terminated, unit: '条' },
])

async function fetchData() {
  loading.value = true
  try {
    const [res, all] = await Promise.all([
      listFlows({
        pageNo: query.pageNo,
        pageSize: query.pageSize,
        keyword: query.keyword || undefined,
        status: query.status,
      }),
      listFlows({ pageNo: 1, pageSize: 100 }),
    ])
    rows.value = res.records
    total.value = res.total
    stats.total = all.total
    stats.ongoing = all.records.filter((f) => f.status === 0).length
    stats.completed = all.records.filter((f) => f.status === 1).length
    stats.terminated = all.records.filter((f) => f.status === 2).length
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
  query.pageNo = 1
  fetchData()
}

// ---------- 发起流程 ----------
const dialogVisible = ref(false)
const saving = ref(false)
const { employees, employeeLoading, searchEmployees } = useEmployeePicker()
const form = reactive<FlowForm>({
  employeeId: 0,
  targetPositionId: null,
  targetLevel: '',
  startDate: new Date().toISOString().slice(0, 10),
  remark: '',
})

function openCreate() {
  Object.assign(form, {
    employeeId: 0,
    targetPositionId: null,
    targetLevel: '',
    startDate: new Date().toISOString().slice(0, 10),
    remark: '',
  })
  dialogVisible.value = true
  searchEmployees('')
}

async function saveFlow() {
  if (!form.employeeId) {
    ElMessage.warning('请选择晋升员工')
    return
  }
  saving.value = true
  try {
    await createFlow({ ...form })
    ElMessage.success('晋升流程已发起')
    dialogVisible.value = false
    await fetchData()
  } finally {
    saving.value = false
  }
}

// ---------- 详情抽屉 ----------
const drawer = ref(false)
const detailLoading = ref(false)
const detail = ref<FlowDetail | null>(null)
const currentNode = computed<FlowNodeVO | null>(() => {
  if (!detail.value) return null
  return detail.value.nodes.find((n) => n.nodeCode === detail.value?.flow.currentNode) || null
})

const stepActive = computed(() => {
  if (!detail.value) return 0
  const nodes = detail.value.nodes
  const done = nodes.filter((n) => n.status === 1).length
  return detail.value.flow.status === 1 ? nodes.length - 1 : done
})

const nodeStatusText: Record<number, string> = {
  0: '待处理',
  1: '已完成',
  2: '已驳回',
}

function stepStatus(node: FlowNodeVO): 'wait' | 'process' | 'finish' | 'error' {
  if (node.status === 1) return 'finish'
  if (node.status === 2) return 'error'
  if (detail.value?.flow.currentNode === node.nodeCode && detail.value?.flow.status === 0) return 'process'
  return 'wait'
}

const handleForm = reactive({ comment: '' })
const handling = ref(false)

async function openDetail(row: FlowVO) {
  drawer.value = true
  detailLoading.value = true
  handleForm.comment = ''
  try {
    detail.value = await getFlowDetail(row.id)
  } finally {
    detailLoading.value = false
  }
}

async function doComplete(reject: boolean) {
  if (!detail.value || !currentNode.value) return
  if (reject) {
    await ElMessageBox.confirm('驳回将终止整条晋升流程，确认驳回当前节点？', '驳回节点', {
      type: 'warning',
    })
  }
  handling.value = true
  try {
    await completeFlowNode(
      detail.value.flow.id,
      currentNode.value.id,
      handleForm.comment || undefined,
      reject,
    )
    ElMessage.success(reject ? '节点已驳回，流程终止' : '节点已办理')
    handleForm.comment = ''
    detail.value = await getFlowDetail(detail.value.flow.id)
    await fetchData()
  } finally {
    handling.value = false
  }
}

async function doTerminate(row: FlowVO) {
  await ElMessageBox.confirm(`确认终止流程「${row.flowNo}」？`, '终止流程', { type: 'warning' })
  await terminateFlow(row.id)
  ElMessage.success('流程已终止')
  if (detail.value?.flow.id === row.id) {
    detail.value = await getFlowDetail(row.id)
  }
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
    <div class="page-eyebrow">Promotion Flow</div>
    <h2 class="page-title">晋升流程</h2>
    <p class="page-sub">
      提名 → 资格审查 → 评审 → 公示 → 生效，五节点轻量状态机，逐节点办理并保留处理人与时间流水。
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
          placeholder="流程编号"
          clearable
          style="width: 170px"
          @keyup.enter="search"
        />
        <el-select v-model="query.status" placeholder="全部状态" clearable style="width: 120px">
          <el-option v-for="(s, key) in statusMap" :key="key" :label="s.label" :value="Number(key)" />
        </el-select>
        <el-button type="primary" @click="search">查询</el-button>
        <el-button @click="resetQuery">重置</el-button>
      </div>
      <div class="actions">
        <el-button v-if="canManage" type="primary" @click="openCreate">发起晋升流程</el-button>
      </div>
    </div>

    <el-table v-loading="loading" :data="rows" class="flat-table" style="width: 100%">
      <el-table-column label="晋升员工" min-width="190">
        <template #default="{ row }">
          <div class="cell-main">{{ row.employeeName }}</div>
          <div class="cell-sub">{{ row.flowNo }} · {{ row.deptName }}</div>
        </template>
      </el-table-column>
      <el-table-column label="目标岗位" min-width="150">
        <template #default="{ row }">{{ row.targetPositionName || '—' }}</template>
      </el-table-column>
      <el-table-column label="当前进度" min-width="170">
        <template #default="{ row }">
          <div class="cell-main">{{ row.currentNodeName }}</div>
          <div class="cell-sub">{{ row.doneCount }}/{{ row.nodeCount }} 节点已完成</div>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="92">
        <template #default="{ row }">
          <el-tag size="small" :type="statusMap[row.status]?.type || 'info'">
            {{ statusMap[row.status]?.label || '未知' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="开始日期" width="106">
        <template #default="{ row }">{{ row.startDate || '—' }}</template>
      </el-table-column>
      <el-table-column label="操作" width="140" align="right">
        <template #default="{ row }">
          <div class="row-ops">
            <el-button link type="primary" @click="openDetail(row)">
              {{ row.status === 0 ? '办理' : '详情' }}
            </el-button>
            <el-button v-if="canManage && row.status === 0" link type="danger" @click="doTerminate(row)">
              终止
            </el-button>
          </div>
        </template>
      </el-table-column>
      <template #empty>
        <div style="padding: 32px 0; color: var(--tp-sub)">暂无晋升流程</div>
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

    <el-dialog v-model="dialogVisible" title="发起晋升流程" width="560px" destroy-on-close>
      <el-form label-position="top">
        <el-row :gutter="16">
          <el-col :span="14">
            <el-form-item label="晋升员工">
              <el-select
                v-model="form.employeeId"
                filterable
                remote
                :remote-method="searchEmployees"
                :loading="employeeLoading"
                placeholder="搜索员工"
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
          <el-col :span="10">
            <el-form-item label="开始日期">
              <el-date-picker
                v-model="form.startDate"
                type="date"
                value-format="YYYY-MM-DD"
                style="width: 100%"
              />
            </el-form-item>
          </el-col>
          <el-col :span="16">
            <el-form-item label="目标岗位">
              <el-select v-model="form.targetPositionId" clearable filterable style="width: 100%">
                <el-option v-for="p in positions" :key="p.id" :label="p.positionName" :value="p.id" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="目标层级">
              <el-input v-model="form.targetLevel" placeholder="如 P6" />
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
        <el-button type="primary" :loading="saving" @click="saveFlow">发起</el-button>
      </template>
    </el-dialog>

    <el-drawer v-model="drawer" size="720px" :with-header="false">
      <div v-loading="detailLoading" class="drawer-body">
        <template v-if="detail">
          <div class="drawer-title-row">
            <div>
              <div class="page-eyebrow">{{ detail.flow.flowNo }}</div>
              <h3 class="drawer-title">{{ detail.flow.employeeName }} · 晋升流程</h3>
            </div>
            <el-tag :type="statusMap[detail.flow.status]?.type || 'info'">
              {{ statusMap[detail.flow.status]?.label }}
            </el-tag>
          </div>
          <div class="meta-grid">
            <div><span>部门</span>{{ detail.flow.deptName }}</div>
            <div><span>目标岗位</span>{{ detail.flow.targetPositionName || '—' }}</div>
            <div><span>目标层级</span>{{ detail.flow.targetLevel || '—' }}</div>
            <div><span>开始日期</span>{{ detail.flow.startDate || '—' }}</div>
            <div><span>完成日期</span>{{ detail.flow.finishDate || '—' }}</div>
            <div><span>发起人</span>{{ detail.flow.initiatorName || '—' }}</div>
          </div>

          <el-steps :active="stepActive" finish-status="success" align-center class="flow-steps">
            <el-step
              v-for="node in detail.nodes"
              :key="node.id"
              :title="node.nodeName"
              :status="stepStatus(node)"
            />
          </el-steps>

          <div class="panel-head inside">节点流水</div>
          <el-table :data="detail.nodes" class="flat-table" style="width: 100%">
            <el-table-column label="节点" min-width="120">
              <template #default="{ row }">
                <span class="node-seq">{{ row.seqNo }}</span>{{ row.nodeName }}
              </template>
            </el-table-column>
            <el-table-column label="状态" width="90">
              <template #default="{ row }">
                <el-tag
                  size="small"
                  :type="row.status === 1 ? 'success' : row.status === 2 ? 'danger' : 'info'"
                >
                  {{ nodeStatusText[row.status] }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="handlerName" label="处理人" width="96" />
            <el-table-column label="处理时间" width="160">
              <template #default="{ row }">{{ row.handleTime || '—' }}</template>
            </el-table-column>
            <el-table-column prop="comment" label="处理意见" min-width="140" show-overflow-tooltip />
          </el-table>

          <div v-if="canManage && detail.flow.status === 0 && currentNode" class="handle-box">
            <div class="panel-head inside">办理当前节点 · {{ currentNode.nodeName }}</div>
            <el-input
              v-model="handleForm.comment"
              type="textarea"
              :rows="2"
              placeholder="填写处理意见（可选）"
            />
            <div class="handle-actions">
              <el-button type="danger" plain :loading="handling" @click="doComplete(true)">驳回并终止</el-button>
              <el-button type="primary" :loading="handling" @click="doComplete(false)">通过节点</el-button>
            </div>
          </div>

          <div class="drawer-actions">
            <el-button @click="drawer = false">关闭</el-button>
            <el-button
              v-if="canManage && detail.flow.status === 0"
              type="danger"
              plain
              @click="doTerminate(detail.flow)"
            >
              终止流程
            </el-button>
          </div>
        </template>
      </div>
    </el-drawer>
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

.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}

.drawer-body {
  min-height: 300px;
  padding-right: 4px;
}

.drawer-title-row {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 14px;
}

.drawer-title {
  margin: 4px 0 0;
  font-size: 19px;
  font-weight: 650;
  letter-spacing: -0.02em;
}

.meta-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 10px 16px;
  padding: 12px 14px;
  background: #f6f8fb;
  border-radius: 8px;
  margin-bottom: 18px;
  font-size: 12.5px;
}

.meta-grid span {
  display: block;
  font-size: 11px;
  color: var(--tp-sub);
  margin-bottom: 2px;
}

.flow-steps {
  margin: 6px 0 22px;
}

.panel-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 12px 0;
  border-bottom: 1px solid var(--tp-line);
  font-size: 13px;
  font-weight: 600;
}

.panel-head.inside {
  margin-top: 8px;
}

.node-seq {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 18px;
  height: 18px;
  margin-right: 6px;
  border-radius: 50%;
  background: #eef2f8;
  color: var(--tp-sub);
  font-size: 11px;
}

.handle-box {
  margin-top: 18px;
  padding: 4px 0 14px;
  border-top: 1px solid var(--tp-line);
}

.handle-actions {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
  margin-top: 12px;
}

.drawer-actions {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
  margin-top: 18px;
  padding-top: 14px;
  border-top: 1px solid var(--tp-line);
}
</style>

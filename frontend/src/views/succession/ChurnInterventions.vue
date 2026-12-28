<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  addFollowUp,
  closeIntervention,
  createIntervention,
  getInterventionEffect,
  listFollowUps,
  listInterventions,
  listRetentionMeasures,
  saveRetentionMeasure,
  type EffectSummary,
  type FollowUpVO,
  type InterventionForm,
  type InterventionVO,
  type RetentionMeasureVO,
} from '@/api/successionExt'
import { useEmployeePicker } from '@/composables/useEmployeePicker'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const loading = ref(false)
const rows = ref<InterventionVO[]>([])
const total = ref(0)
const measures = ref<RetentionMeasureVO[]>([])
const effect = ref<EffectSummary>({
  total: 0,
  ongoing: 0,
  completed: 0,
  terminated: 0,
  avgEffectRate: 0,
  improved: 0,
  unchanged: 0,
  worsened: 0,
})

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

const measureTypeMap: Record<string, string> = {
  PAY: '薪酬',
  DEVELOP: '发展',
  ENV: '环境',
  CARE: '关怀',
}

const canManage = computed(() => auth.can('churn:intervention:manage'))

const statCards = computed(() => [
  { label: '干预任务', value: effect.value.total, unit: '项' },
  { label: '进行中', value: effect.value.ongoing, unit: '项' },
  { label: '已完成', value: effect.value.completed, unit: '项' },
  {
    label: '平均风险下降',
    value: effect.value.avgEffectRate,
    unit: '%',
    cls: Number(effect.value.avgEffectRate) > 0 ? 'good' : '',
  },
])

async function fetchData() {
  loading.value = true
  try {
    const [res, summary] = await Promise.all([
      listInterventions({
        pageNo: query.pageNo,
        pageSize: query.pageSize,
        keyword: query.keyword || undefined,
        status: query.status,
      }),
      getInterventionEffect(),
    ])
    rows.value = res.records
    total.value = res.total
    effect.value = summary
  } finally {
    loading.value = false
  }
}

async function fetchMeasures() {
  measures.value = await listRetentionMeasures()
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

function effectText(rate: number | null) {
  if (rate === null || rate === undefined) return '—'
  return `${Number(rate) > 0 ? '↓' : ''}${Math.abs(Number(rate))}%`
}

// ---------- 新建干预 ----------
const dialogVisible = ref(false)
const saving = ref(false)
const { employees, employeeLoading, searchEmployees } = useEmployeePicker()
const form = reactive<InterventionForm>({
  employeeId: 0,
  measureId: 0,
  startDate: '',
  planEndDate: null,
  remark: '',
})

function openCreate() {
  Object.assign(form, {
    employeeId: 0,
    measureId: measures.value[0]?.id ?? 0,
    startDate: new Date().toISOString().slice(0, 10),
    planEndDate: null,
    remark: '',
  })
  dialogVisible.value = true
  searchEmployees('')
}

async function saveIntervention() {
  if (!form.employeeId || !form.measureId) {
    ElMessage.warning('请选择员工与留人措施')
    return
  }
  saving.value = true
  try {
    await createIntervention({ ...form })
    ElMessage.success('干预任务已创建')
    dialogVisible.value = false
    await fetchData()
  } finally {
    saving.value = false
  }
}

// ---------- 跟进抽屉 ----------
const drawer = ref(false)
const current = ref<InterventionVO | null>(null)
const followUps = ref<FollowUpVO[]>([])
const detailLoading = ref(false)
const followForm = reactive({
  followDay: 30,
  followDate: '',
  riskScore: 0,
  effectDesc: '',
  remark: '',
})
const followSaving = ref(false)

async function openDetail(row: InterventionVO) {
  current.value = row
  drawer.value = true
  detailLoading.value = true
  try {
    followUps.value = await listFollowUps(row.id)
  } finally {
    detailLoading.value = false
  }
  followForm.followDay = nextFollowDay()
  followForm.followDate = new Date().toISOString().slice(0, 10)
  followForm.riskScore = Number(row.riskScoreAfter ?? row.riskScoreBefore ?? 0)
  followForm.effectDesc = ''
  followForm.remark = ''
}

function nextFollowDay() {
  const used = new Set(followUps.value.map((f) => f.followDay))
  const candidate = [30, 60, 90].find((d) => !used.has(d))
  return candidate ?? 90
}

async function submitFollowUp() {
  if (!current.value) return
  followSaving.value = true
  try {
    await addFollowUp(current.value.id, { ...followForm })
    ElMessage.success('已记录跟进')
    followUps.value = await listFollowUps(current.value.id)
    await fetchData()
    followForm.followDay = nextFollowDay()
  } finally {
    followSaving.value = false
  }
}

async function doClose() {
  if (!current.value) return
  try {
    await ElMessageBox.confirm('关闭后干预进入已完成状态，确定关闭？', '关闭确认', {
      type: 'warning',
      confirmButtonText: '关闭干预',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  await closeIntervention(current.value.id)
  ElMessage.success('干预已关闭')
  drawer.value = false
  fetchData()
}

async function doCloseRow(row: InterventionVO) {
  current.value = row
  await doClose()
}

// ---------- 措施库 ----------
const measureDialog = ref(false)
const measureSaving = ref(false)
const measureForm = reactive<Partial<RetentionMeasureVO>>({
  measureCode: '',
  measureName: '',
  measureType: 'DEVELOP',
  costEstimate: 0,
  durationDays: 30,
  description: '',
  status: 1,
})

function openMeasure() {
  Object.assign(measureForm, {
    id: undefined,
    measureCode: '',
    measureName: '',
    measureType: 'DEVELOP',
    costEstimate: 0,
    durationDays: 30,
    description: '',
    status: 1,
  })
  measureDialog.value = true
}

async function saveMeasureForm() {
  if (!measureForm.measureCode || !measureForm.measureName) {
    ElMessage.warning('请填写措施编码与名称')
    return
  }
  measureSaving.value = true
  try {
    await saveRetentionMeasure(measureForm)
    ElMessage.success('措施已保存')
    measureDialog.value = false
    await fetchMeasures()
  } finally {
    measureSaving.value = false
  }
}

const showMeasures = ref(false)

onMounted(async () => {
  await fetchMeasures()
  await fetchData()
})
</script>

<template>
  <div class="page">
    <div class="page-eyebrow">Retention</div>
    <h2 class="page-title">留人干预</h2>
    <p class="page-sub">流失预警 → 选择留人措施 → 30/60/90 天跟进 → 风险下降与效果评估，形成可回溯的留人闭环。</p>

    <div class="stat-grid">
      <div v-for="s in statCards" :key="s.label" class="stat-card">
        <div class="stat-label">{{ s.label }}</div>
        <div :class="['stat-value', s.cls]">
          {{ s.value }}<span class="unit">{{ s.unit }}</span>
        </div>
      </div>
    </div>

    <div class="toolbar">
      <div class="filters">
        <el-input
          v-model="query.keyword"
          placeholder="措施名称"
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
        <el-button @click="showMeasures = !showMeasures">
          {{ showMeasures ? '收起措施库' : '留人措施库' }}
        </el-button>
        <el-button v-if="canManage" type="primary" @click="openCreate">发起干预</el-button>
      </div>
    </div>

    <el-table v-loading="loading" :data="rows" class="flat-table" style="width: 100%">
      <el-table-column label="干预任务" min-width="190">
        <template #default="{ row }">
          <div class="cell-main">{{ row.employeeName }}</div>
          <div class="cell-sub">{{ row.interventionNo }} · {{ row.deptName }}</div>
        </template>
      </el-table-column>
      <el-table-column prop="measureName" label="留人措施" min-width="150" show-overflow-tooltip />
      <el-table-column label="风险变化" width="140">
        <template #default="{ row }">
          <div class="risk-cell">
            <span class="risk-before">{{ row.riskScoreBefore }}</span>
            <span class="risk-arrow">→</span>
            <span class="risk-after">{{ row.riskScoreAfter ?? '—' }}</span>
            <span v-if="row.effectRate !== null" class="risk-effect">({{ effectText(row.effectRate) }})</span>
          </div>
        </template>
      </el-table-column>
      <el-table-column label="跟进" width="70" align="right">
        <template #default="{ row }">{{ row.followCount }}/3</template>
      </el-table-column>
      <el-table-column label="状态" width="84">
        <template #default="{ row }">
          <el-tag size="small" :type="statusMap[row.status]?.type || 'info'">
            {{ statusMap[row.status]?.label || '未知' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="startDate" label="开始日期" width="106" />
      <el-table-column label="操作" width="130" align="right">
        <template #default="{ row }">
          <div class="row-ops">
            <el-button link type="primary" @click="openDetail(row)">跟进</el-button>
            <el-button v-if="canManage && row.status === 0" link type="success" @click="doCloseRow(row)">
              关闭
            </el-button>
          </div>
        </template>
      </el-table-column>
      <template #empty>
        <div style="padding: 32px 0; color: var(--tp-sub)">暂无干预任务</div>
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

    <div v-if="showMeasures" class="panel">
      <div class="panel-head">
        <span>留人措施库</span>
        <div class="panel-head-ops">
          <span class="panel-sub">{{ measures.length }} 项措施</span>
          <el-button v-if="canManage" size="small" type="primary" @click="openMeasure">新增措施</el-button>
        </div>
      </div>
      <el-table :data="measures" class="flat-table" style="width: 100%">
        <el-table-column label="措施" min-width="190">
          <template #default="{ row }">
            <div class="cell-main">{{ row.measureName }}</div>
            <div class="cell-sub">{{ row.measureCode }}</div>
          </template>
        </el-table-column>
        <el-table-column label="类型" width="90">
          <template #default="{ row }">
            <el-tag size="small" type="info">{{ measureTypeMap[row.measureType] || row.measureType }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="预估成本" width="106" align="right">
          <template #default="{ row }">¥{{ row.costEstimate }}</template>
        </el-table-column>
        <el-table-column label="周期" width="80" align="right">
          <template #default="{ row }">{{ row.durationDays }} 天</template>
        </el-table-column>
        <el-table-column prop="description" label="说明" min-width="240" show-overflow-tooltip />
      </el-table>
    </div>

    <el-dialog v-model="dialogVisible" title="发起留人干预" width="600px" destroy-on-close>
      <el-form label-position="top">
        <el-row :gutter="16">
          <el-col :span="24">
            <el-form-item label="干预员工">
              <el-select
                v-model="form.employeeId"
                filterable
                remote
                :remote-method="searchEmployees"
                :loading="employeeLoading"
                placeholder="输入姓名或工号搜索"
                style="width: 100%"
              >
                <el-option
                  v-for="e in employees"
                  :key="e.id"
                  :label="`${e.name}（${e.employeeNo}）· ${e.deptName}`"
                  :value="e.id"
                />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="留人措施">
              <el-select v-model="form.measureId" style="width: 100%">
                <el-option
                  v-for="m in measures"
                  :key="m.id"
                  :label="`${m.measureName}（${measureTypeMap[m.measureType] || m.measureType}）`"
                  :value="m.id"
                />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="开始日期">
              <el-date-picker
                v-model="form.startDate"
                type="date"
                value-format="YYYY-MM-DD"
                style="width: 100%"
              />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="计划结束日期（可选）">
              <el-date-picker
                v-model="form.planEndDate"
                type="date"
                value-format="YYYY-MM-DD"
                clearable
                style="width: 100%"
              />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="干预说明">
              <el-input v-model="form.remark" type="textarea" :rows="2" placeholder="沟通要点、承诺事项等" />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <div class="dialog-tip">风险基分取自该员工最近一次流失预警；若此前无预警记录，基分为 0。</div>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveIntervention">创建干预</el-button>
      </template>
    </el-dialog>

    <el-drawer v-model="drawer" :title="`${current?.employeeName || ''} · 干预跟进`" size="700px">
      <div v-loading="detailLoading" class="drawer-body">
        <template v-if="current">
          <div class="quick-grid">
            <div class="quick-card">
              <div class="quick-label">干预措施</div>
              <div class="quick-value small">{{ current.measureName }}</div>
              <div class="quick-sub">开始 {{ current.startDate }}</div>
            </div>
            <div class="quick-card">
              <div class="quick-label">风险变化</div>
              <div class="quick-value">
                {{ current.riskScoreBefore }} → {{ current.riskScoreAfter ?? '—' }}
              </div>
              <div class="quick-sub">下降 {{ effectText(current.effectRate) }}</div>
            </div>
            <div class="quick-card">
              <div class="quick-label">跟进进度</div>
              <div class="quick-value">{{ followUps.length }}/3</div>
              <div class="quick-sub">30 / 60 / 90 天观察点</div>
            </div>
          </div>

          <div class="panel-head inside">跟进记录</div>
          <el-table :data="followUps" size="small" class="flat-table" style="width: 100%">
            <el-table-column label="观察点" width="88">
              <template #default="{ row }">{{ row.followDay }} 天</template>
            </el-table-column>
            <el-table-column prop="followDate" label="跟进日期" width="112" />
            <el-table-column label="风险分" width="86" align="right">
              <template #default="{ row }">{{ row.riskScore }}</template>
            </el-table-column>
            <el-table-column prop="effectDesc" label="跟进结论" min-width="220" show-overflow-tooltip />
            <template #empty>
              <div style="padding: 24px 0; color: var(--tp-sub)">尚未跟进</div>
            </template>
          </el-table>

          <div v-if="canManage && current.status === 0" class="follow-form">
            <div class="panel-head inside">新增跟进</div>
            <el-form label-position="top">
              <el-row :gutter="12">
                <el-col :span="6">
                  <el-form-item label="观察点">
                    <el-select v-model="followForm.followDay" style="width: 100%">
                      <el-option label="30 天" :value="30" />
                      <el-option label="60 天" :value="60" />
                      <el-option label="90 天" :value="90" />
                    </el-select>
                  </el-form-item>
                </el-col>
                <el-col :span="9">
                  <el-form-item label="跟进日期">
                    <el-date-picker
                      v-model="followForm.followDate"
                      type="date"
                      value-format="YYYY-MM-DD"
                      style="width: 100%"
                    />
                  </el-form-item>
                </el-col>
                <el-col :span="9">
                  <el-form-item label="当前风险分">
                    <el-input-number
                      v-model="followForm.riskScore"
                      :min="0"
                      :max="100"
                      :controls="false"
                      style="width: 100%"
                    />
                  </el-form-item>
                </el-col>
                <el-col :span="24">
                  <el-form-item label="跟进结论">
                    <el-input v-model="followForm.effectDesc" type="textarea" :rows="2" />
                  </el-form-item>
                </el-col>
              </el-row>
            </el-form>
            <div class="drawer-actions">
              <el-button @click="doClose">关闭干预</el-button>
              <el-button type="primary" :loading="followSaving" @click="submitFollowUp">保存跟进</el-button>
            </div>
          </div>
        </template>
      </div>
    </el-drawer>

    <el-dialog v-model="measureDialog" title="新增留人措施" width="540px" destroy-on-close>
      <el-form label-position="top">
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="措施编码">
              <el-input v-model="measureForm.measureCode" placeholder="如 RM_SALARY_ADJ" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="措施名称">
              <el-input v-model="measureForm.measureName" placeholder="如 调薪保留" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="类型">
              <el-select v-model="measureForm.measureType" style="width: 100%">
                <el-option label="薪酬" value="PAY" />
                <el-option label="发展" value="DEVELOP" />
                <el-option label="环境" value="ENV" />
                <el-option label="关怀" value="CARE" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="预估成本（元）">
              <el-input-number v-model="measureForm.costEstimate" :min="0" :controls="false" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="建议周期（天）">
              <el-input-number v-model="measureForm.durationDays" :min="1" :max="365" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="措施说明">
              <el-input v-model="measureForm.description" type="textarea" :rows="2" />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="measureDialog = false">取消</el-button>
        <el-button type="primary" :loading="measureSaving" @click="saveMeasureForm">保存</el-button>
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

.stat-value.good {
  color: #2e9e6b;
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

.risk-cell {
  display: flex;
  align-items: center;
  gap: 5px;
  font-size: 12.5px;
}

.risk-before {
  color: var(--tp-sub);
}

.risk-arrow {
  color: var(--tp-sub);
}

.risk-after {
  font-weight: 600;
}

.risk-effect {
  font-size: 11px;
  color: #2e9e6b;
}

.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}

.panel {
  margin-top: 18px;
  background: #fff;
  border: 1px solid var(--tp-line);
  border-radius: 8px;
  overflow: hidden;
}

.panel-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 12px 16px;
  border-bottom: 1px solid var(--tp-line);
  font-size: 13px;
  font-weight: 600;
}

.panel-head.inside {
  padding: 14px 0 8px;
  border-bottom: none;
  margin-top: 6px;
}

.panel-head-ops {
  display: flex;
  align-items: center;
  gap: 12px;
}

.panel-sub {
  font-size: 11px;
  font-weight: 400;
  color: var(--tp-sub);
}

.dialog-tip {
  font-size: 11.5px;
  color: var(--tp-sub);
  background: #f7f9fd;
  border: 1px solid var(--tp-line);
  border-radius: 8px;
  padding: 8px 10px;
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
  font-size: 20px;
  font-weight: 650;
}

.quick-value.small {
  font-size: 14px;
}

.quick-sub {
  margin-top: 4px;
  font-size: 11px;
  color: var(--tp-sub);
}

.follow-form {
  margin-top: 8px;
}

.drawer-actions {
  display: flex;
  justify-content: flex-end;
  margin-top: 8px;
}
</style>

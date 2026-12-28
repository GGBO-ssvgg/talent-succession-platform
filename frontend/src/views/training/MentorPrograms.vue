<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { listEmployees, type EmployeeVO } from '@/api/archive'
import {
  closeMentorRelation,
  createMentorRelation,
  listMentorEvaluations,
  listMentorPlans,
  listMentorRelations,
  saveMentorEvaluation,
  saveMentorPlan,
  type MentorEvaluationVO,
  type MentorPlanForm,
  type MentorPlanVO,
  type MentorRelationForm,
  type MentorRelationVO,
} from '@/api/trainingS2'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const loading = ref(false)
const rows = ref<MentorRelationVO[]>([])
const total = ref(0)
const mentors = ref<EmployeeVO[]>([])
const mentees = ref<EmployeeVO[]>([])
const employeeLoading = ref(false)
const canManage = computed(() => auth.can('mentor:manage'))

const query = reactive({
  pageNo: 1,
  pageSize: 10,
  keyword: '',
  status: null as number | null,
})

const statusMap: Record<number, { label: string; type: 'warning' | 'success' | 'info' }> = {
  1: { label: '进行中', type: 'warning' },
  2: { label: '已完成', type: 'success' },
  3: { label: '已终止', type: 'info' },
}
const planStatusMap: Record<number, string> = { 0: '未开始', 1: '进行中', 2: '已完成' }

const stats = computed(() => {
  const ongoing = rows.value.filter((r) => r.status === 1).length
  const avgMatch = rows.value.length
    ? (rows.value.reduce((s, r) => s + Number(r.matchScore || 0), 0) / rows.value.length).toFixed(1)
    : '0.0'
  const avgScore = rows.value.filter((r) => r.avgMentorScore > 0).length
    ? (
        rows.value.filter((r) => r.avgMentorScore > 0).reduce((s, r) => s + Number(r.avgMentorScore), 0) /
        rows.value.filter((r) => r.avgMentorScore > 0).length
      ).toFixed(1)
    : '0.0'
  return [
    { label: '带教关系', value: total.value, unit: '对' },
    { label: '进行中', value: ongoing, unit: '对' },
    { label: '平均匹配分', value: avgMatch, unit: '分' },
    { label: '导师评价均分', value: avgScore, unit: '分' },
  ]
})

async function fetchData() {
  loading.value = true
  try {
    const res = await listMentorRelations({
      pageNo: query.pageNo,
      pageSize: query.pageSize,
      keyword: query.keyword || undefined,
      status: query.status,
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

async function searchMentor(kw: string) {
  employeeLoading.value = true
  try {
    const res = await listEmployees({ keyword: kw || undefined, pageNo: 1, pageSize: 20 })
    mentors.value = res.records
  } finally {
    employeeLoading.value = false
  }
}

async function searchMentee(kw: string) {
  employeeLoading.value = true
  try {
    const res = await listEmployees({ keyword: kw || undefined, pageNo: 1, pageSize: 20 })
    mentees.value = res.records
  } finally {
    employeeLoading.value = false
  }
}

// ---------- 新建关系 ----------
const relationVisible = ref(false)
const relationForm = reactive<MentorRelationForm>({
  mentorId: 0,
  menteeId: 0,
  skillIds: '',
  relationType: 'OFFICIAL',
  startDate: '',
})

function openRelation() {
  Object.assign(relationForm, { mentorId: 0, menteeId: 0, skillIds: '', relationType: 'OFFICIAL', startDate: '' })
  relationVisible.value = true
  searchMentor('')
  searchMentee('')
}

async function saveRelation() {
  if (!relationForm.mentorId || !relationForm.menteeId) {
    ElMessage.warning('请选择导师与学员')
    return
  }
  await createMentorRelation({
    mentorId: relationForm.mentorId,
    menteeId: relationForm.menteeId,
    skillIds: relationForm.skillIds,
    relationType: relationForm.relationType,
    startDate: relationForm.startDate || undefined,
  })
  ElMessage.success('带教关系已创建，匹配分已自动计算')
  relationVisible.value = false
  await fetchData()
}

// ---------- 详情 ----------
const detailVisible = ref(false)
const current = ref<MentorRelationVO | null>(null)
const activeTab = ref('plans')
const plans = ref<MentorPlanVO[]>([])
const evaluations = ref<MentorEvaluationVO[]>([])

async function openDetail(row: MentorRelationVO) {
  current.value = row
  activeTab.value = 'plans'
  detailVisible.value = true
  await Promise.all([fetchPlans(), fetchEvaluations()])
}

async function fetchPlans() {
  if (!current.value) return
  plans.value = await listMentorPlans(current.value.id)
}

async function fetchEvaluations() {
  if (!current.value) return
  evaluations.value = await listMentorEvaluations(current.value.id)
}

// ---------- 阶段计划 ----------
const planVisible = ref(false)
const planForm = reactive<MentorPlanForm & { id: number | null }>({
  id: null,
  stageNo: 1,
  stageName: '',
  objective: '',
  action: '',
  startDate: '',
  endDate: '',
  status: 0,
  progress: 0,
  remark: '',
})

function openPlan(row?: MentorPlanVO) {
  Object.assign(planForm, {
    id: row?.id ?? null,
    stageNo: row?.stageNo ?? plans.value.length + 1,
    stageName: row?.stageName ?? '',
    objective: row?.objective ?? '',
    action: row?.action ?? '',
    startDate: row?.startDate ?? '',
    endDate: row?.endDate ?? '',
    status: row?.status ?? 0,
    progress: row?.progress ?? 0,
    remark: row?.remark ?? '',
  })
  planVisible.value = true
}

async function savePlanForm() {
  if (!current.value || !planForm.stageName) {
    ElMessage.warning('请填写阶段名称')
    return
  }
  const payload: MentorPlanForm = {
    stageNo: planForm.stageNo,
    stageName: planForm.stageName,
    objective: planForm.objective,
    action: planForm.action,
    startDate: planForm.startDate,
    endDate: planForm.endDate,
    status: planForm.status,
    progress: planForm.progress,
    remark: planForm.remark,
  }
  await saveMentorPlan(current.value.id, payload)
  ElMessage.success('带教计划已保存')
  planVisible.value = false
  await fetchPlans()
}

// ---------- 阶段评价 ----------
const evalVisible = ref(false)
const evalForm = reactive({ stageNo: 1, mentorScore: 85, menteeScore: 85, comment: '', evaluatedAt: '' })

function openEvaluation(row?: MentorEvaluationVO) {
  Object.assign(evalForm, {
    stageNo: row?.stageNo ?? plans.value[0]?.stageNo ?? 1,
    mentorScore: row?.mentorScore ?? 85,
    menteeScore: row?.menteeScore ?? 85,
    comment: row?.comment ?? '',
    evaluatedAt: row?.evaluatedAt ?? '',
  })
  evalVisible.value = true
}

async function saveEvalForm() {
  if (!current.value) return
  await saveMentorEvaluation(current.value.id, {
    stageNo: evalForm.stageNo,
    mentorScore: evalForm.mentorScore,
    menteeScore: evalForm.menteeScore,
    comment: evalForm.comment,
    evaluatedAt: evalForm.evaluatedAt || undefined,
  })
  ElMessage.success('阶段评价已保存')
  evalVisible.value = false
  await Promise.all([fetchEvaluations(), fetchData()])
}

async function doClose(row: MentorRelationVO) {
  try {
    await ElMessageBox.confirm(`确定结束「${row.mentorName} → ${row.menteeName}」的带教关系？`, '提示', {
      type: 'warning',
    })
  } catch {
    return
  }
  await closeMentorRelation(row.id)
  ElMessage.success('带教关系已结束')
  await fetchData()
}

onMounted(fetchData)
</script>

<template>
  <div class="page" v-loading="loading">
    <div class="page-eyebrow">Mentor Program</div>
    <h2 class="page-title">导师带教</h2>
    <p class="page-sub">导师匹配、带教阶段计划、阶段评价；匹配分由同部门、技能互补、绩效与年限共同计算。</p>

    <div class="stat-grid">
      <div v-for="s in stats" :key="s.label" class="stat-card">
        <div class="stat-label">{{ s.label }}</div>
        <div class="stat-value">{{ s.value }}<span class="unit">{{ s.unit }}</span></div>
      </div>
    </div>

    <div class="toolbar">
      <div class="filters">
        <el-input v-model="query.keyword" placeholder="导师 / 学员姓名" clearable style="width: 190px" @keyup.enter="search" />
        <el-select v-model="query.status" placeholder="全部状态" clearable style="width: 120px" @change="search">
          <el-option v-for="(s, k) in statusMap" :key="k" :label="s.label" :value="Number(k)" />
        </el-select>
        <el-button type="primary" @click="search">查询</el-button>
      </div>
      <div class="actions">
        <el-button v-if="canManage" type="primary" @click="openRelation">建立带教关系</el-button>
      </div>
    </div>

    <el-table :data="rows" class="flat-table" style="width: 100%">
      <el-table-column label="导师 → 学员" min-width="220">
        <template #default="{ row }">
          <div class="cell-main">{{ row.mentorName }} → {{ row.menteeName }}</div>
          <div class="cell-sub">{{ row.deptName }} · {{ row.relationType === 'OFFICIAL' ? '正式' : '非正式' }}</div>
        </template>
      </el-table-column>
      <el-table-column label="匹配分" width="90">
        <template #default="{ row }">
          <el-tag size="small" :type="row.matchScore >= 80 ? 'success' : row.matchScore >= 65 ? 'warning' : 'info'">
            {{ row.matchScore }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="阶段 / 评价均分" width="150">
        <template #default="{ row }">{{ row.planCount }} / {{ row.avgMentorScore || '—' }}</template>
      </el-table-column>
      <el-table-column label="周期" width="180">
        <template #default="{ row }">{{ row.startDate }} ~ {{ row.endDate || '至今' }}</template>
      </el-table-column>
      <el-table-column label="状态" width="90">
        <template #default="{ row }">
          <el-tag size="small" :type="statusMap[row.status]?.type || 'info'">
            {{ statusMap[row.status]?.label || '未知' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="140" align="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openDetail(row)">详情</el-button>
          <el-button v-if="canManage && row.status === 1" link type="danger" @click="doClose(row)">结束</el-button>
        </template>
      </el-table-column>
      <template #empty>
        <div style="padding: 32px 0; color: var(--tp-sub)">暂无带教关系</div>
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

    <el-dialog v-model="relationVisible" title="建立带教关系" width="560px">
      <el-form label-position="top">
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="导师">
              <el-select v-model="relationForm.mentorId" filterable remote :remote-method="searchMentor" :loading="employeeLoading" placeholder="输入姓名搜索" style="width: 100%">
                <el-option v-for="e in mentors" :key="e.id" :label="`${e.name}（${e.employeeNo}）`" :value="e.id" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="学员">
              <el-select v-model="relationForm.menteeId" filterable remote :remote-method="searchMentee" :loading="employeeLoading" placeholder="输入姓名搜索" style="width: 100%">
                <el-option v-for="e in mentees" :key="e.id" :label="`${e.name}（${e.employeeNo}）`" :value="e.id" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="关系类型">
              <el-select v-model="relationForm.relationType" style="width: 100%">
                <el-option label="正式" value="OFFICIAL" />
                <el-option label="非正式" value="INFORMAL" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12"><el-form-item label="开始日期"><el-date-picker v-model="relationForm.startDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" /></el-form-item></el-col>
          <el-col :span="24"><el-form-item label="带教技能 ID（逗号分隔，可选）"><el-input v-model="relationForm.skillIds" /></el-form-item></el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="relationVisible = false">取消</el-button>
        <el-button type="primary" @click="saveRelation">保存</el-button>
      </template>
    </el-dialog>

    <el-drawer v-model="detailVisible" :title="`${current?.mentorName || ''} → ${current?.menteeName || ''}`" size="65%">
      <div v-if="current" class="drawer-head">
        <div class="cell-sub">
          {{ current.deptName }} · 匹配分 {{ current.matchScore }} · {{ current.startDate }} ~
          {{ current.endDate || '至今' }}
        </div>
        <el-tag size="small" :type="statusMap[current.status]?.type || 'info'">
          {{ statusMap[current.status]?.label }}
        </el-tag>
      </div>
      <el-tabs v-model="activeTab">
        <el-tab-pane label="带教计划" name="plans">
          <div class="tab-actions">
            <el-button v-if="canManage" type="primary" size="small" @click="openPlan()">新增阶段</el-button>
          </div>
          <el-table :data="plans" class="flat-table" style="width: 100%">
            <el-table-column label="阶段" width="150">
              <template #default="{ row }">
                <div class="cell-main">{{ row.stageName }}</div>
                <div class="cell-sub">第 {{ row.stageNo }} 阶段</div>
              </template>
            </el-table-column>
            <el-table-column label="目标 / 动作" min-width="280">
              <template #default="{ row }">
                <div class="cell-main">{{ row.objective || '—' }}</div>
                <div class="cell-sub">{{ row.action || '—' }}</div>
              </template>
            </el-table-column>
            <el-table-column label="周期" width="170">
              <template #default="{ row }">{{ row.startDate || '—' }} ~ {{ row.endDate || '—' }}</template>
            </el-table-column>
            <el-table-column label="进度" width="150">
              <template #default="{ row }">
                <el-progress :percentage="Math.min(100, row.progress)" :stroke-width="8" />
              </template>
            </el-table-column>
            <el-table-column label="状态" width="86">
              <template #default="{ row }">{{ planStatusMap[row.status] }}</template>
            </el-table-column>
            <el-table-column v-if="canManage" label="操作" width="80" align="right">
              <template #default="{ row }"><el-button link type="primary" @click="openPlan(row)">编辑</el-button></template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
        <el-tab-pane label="阶段评价" name="evaluations">
          <div class="tab-actions">
            <el-button v-if="canManage" type="primary" size="small" @click="openEvaluation()">新增评价</el-button>
          </div>
          <el-table :data="evaluations" class="flat-table" style="width: 100%">
            <el-table-column prop="stageNo" label="阶段" width="80" />
            <el-table-column prop="mentorScore" label="导师评分" width="100" />
            <el-table-column prop="menteeScore" label="学员评分" width="100" />
            <el-table-column prop="comment" label="评价意见" min-width="300" />
            <el-table-column prop="evaluatedAt" label="评价日期" width="110" />
            <el-table-column v-if="canManage" label="操作" width="80" align="right">
              <template #default="{ row }"><el-button link type="primary" @click="openEvaluation(row)">编辑</el-button></template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </el-drawer>

    <el-dialog v-model="planVisible" :title="planForm.id ? '编辑阶段计划' : '新增阶段计划'" width="600px">
      <el-form label-position="top">
        <el-row :gutter="16">
          <el-col :span="8"><el-form-item label="阶段序号"><el-input-number v-model="planForm.stageNo" :min="1" style="width: 100%" /></el-form-item></el-col>
          <el-col :span="16"><el-form-item label="阶段名称"><el-input v-model="planForm.stageName" /></el-form-item></el-col>
          <el-col :span="24"><el-form-item label="阶段目标"><el-input v-model="planForm.objective" type="textarea" :rows="2" /></el-form-item></el-col>
          <el-col :span="24"><el-form-item label="带教动作"><el-input v-model="planForm.action" type="textarea" :rows="2" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="开始日期"><el-date-picker v-model="planForm.startDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="结束日期"><el-date-picker v-model="planForm.endDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" /></el-form-item></el-col>
          <el-col :span="12">
            <el-form-item label="状态">
              <el-select v-model="planForm.status" style="width: 100%">
                <el-option label="未开始" :value="0" />
                <el-option label="进行中" :value="1" />
                <el-option label="已完成" :value="2" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12"><el-form-item label="进度（%）"><el-input-number v-model="planForm.progress" :min="0" :max="100" style="width: 100%" /></el-form-item></el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="planVisible = false">取消</el-button>
        <el-button type="primary" @click="savePlanForm">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="evalVisible" :title="evalForm.stageNo ? `阶段 ${evalForm.stageNo} 评价` : '阶段评价'" width="520px">
      <el-form label-position="top">
        <el-row :gutter="16">
          <el-col :span="8"><el-form-item label="阶段序号"><el-input-number v-model="evalForm.stageNo" :min="1" style="width: 100%" /></el-form-item></el-col>
          <el-col :span="8"><el-form-item label="导师评分"><el-input-number v-model="evalForm.mentorScore" :min="0" :max="100" style="width: 100%" /></el-form-item></el-col>
          <el-col :span="8"><el-form-item label="学员评分"><el-input-number v-model="evalForm.menteeScore" :min="0" :max="100" style="width: 100%" /></el-form-item></el-col>
          <el-col :span="24"><el-form-item label="评价意见"><el-input v-model="evalForm.comment" type="textarea" :rows="2" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="评价日期"><el-date-picker v-model="evalForm.evaluatedAt" type="date" value-format="YYYY-MM-DD" style="width: 100%" /></el-form-item></el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="evalVisible = false">取消</el-button>
        <el-button type="primary" @click="saveEvalForm">保存</el-button>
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

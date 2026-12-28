<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  addReviewMember,
  castReviewVote,
  closeReview,
  createReview,
  getReviewDetail,
  listReviewCandidates,
  listReviews,
  listReviewVotes,
  removeReviewMember,
  saveReviewScores,
  updateReview,
  type MemberVO,
  type ReviewCandidateVO,
  type ReviewDetail,
  type ReviewForm,
  type ReviewVO,
  type ReviewVoteVO,
} from '@/api/promotionExt'
import { listPlans, type PlanVO } from '@/api/promotion'
import { listDepartments, type Department } from '@/api/archive'
import { useEmployeePicker } from '@/composables/useEmployeePicker'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const loading = ref(false)
const rows = ref<ReviewVO[]>([])
const total = ref(0)
const departments = ref<Department[]>([])
const plans = ref<PlanVO[]>([])
const stats = reactive({ total: 0, scoring: 0, closed: 0, candidates: 0 })

const query = reactive({
  pageNo: 1,
  pageSize: 10,
  keyword: '',
  status: null as number | null,
})

const statusMap: Record<number, { label: string; type: 'info' | 'success' | 'warning' | 'danger' | 'primary' }> = {
  0: { label: '草稿', type: 'info' },
  1: { label: '评分中', type: 'warning' },
  2: { label: '已票决', type: 'primary' },
  3: { label: '已关闭', type: 'success' },
}

const roleMap: Record<string, string> = {
  CHAIR: '主席',
  MEMBER: '评委',
  HR: 'HR 记录员',
}

const voteMap: Record<string, { label: string; type: 'success' | 'danger' | 'info' }> = {
  PASS: { label: '通过', type: 'success' },
  REJECT: { label: '不通过', type: 'danger' },
  ABSTAIN: { label: '弃权', type: 'info' },
}

const canManage = computed(() => auth.can('promotion:review:manage'))

const statCards = computed(() => [
  { label: '评审会总数', value: stats.total, unit: '场' },
  { label: '评分中', value: stats.scoring, unit: '场' },
  { label: '已关闭', value: stats.closed, unit: '场' },
  { label: '候选人数', value: stats.candidates, unit: '人' },
])

async function fetchData() {
  loading.value = true
  try {
    const [res, all] = await Promise.all([
      listReviews({
        pageNo: query.pageNo,
        pageSize: query.pageSize,
        keyword: query.keyword || undefined,
        status: query.status,
      }),
      listReviews({ pageNo: 1, pageSize: 100 }),
    ])
    rows.value = res.records
    total.value = res.total
    stats.total = all.total
    stats.scoring = all.records.filter((r) => r.status === 1).length
    stats.closed = all.records.filter((r) => r.status === 3).length
    stats.candidates = all.records.reduce((sum, r) => sum + (r.candidateCount || 0), 0)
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

// ---------- 新建 / 编辑评审会 ----------
const dialogVisible = ref(false)
const saving = ref(false)
const editingId = ref<number | null>(null)
const form = reactive<ReviewForm>({
  reviewName: '',
  year: new Date().getFullYear(),
  deptId: 0,
  planId: null,
  targetPositionId: null,
  targetLevel: '',
  reviewDate: new Date().toISOString().slice(0, 10),
  passLine: 75,
  voteRatio: 66.67,
  chairmanId: null,
  remark: '',
})

function openCreate() {
  editingId.value = null
  Object.assign(form, {
    reviewName: '',
    year: new Date().getFullYear(),
    deptId: departments.value[0]?.id ?? 0,
    planId: plans.value[0]?.id ?? null,
    targetPositionId: plans.value[0]?.targetPositionId ?? null,
    targetLevel: '',
    reviewDate: new Date().toISOString().slice(0, 10),
    passLine: 75,
    voteRatio: 66.67,
    chairmanId: null,
    remark: '',
  })
  dialogVisible.value = true
}

function openEdit(row: ReviewVO) {
  editingId.value = row.id
  Object.assign(form, {
    reviewName: row.reviewName,
    year: row.year,
    deptId: row.deptId,
    planId: row.planId,
    targetPositionId: row.targetPositionId,
    targetLevel: row.targetLevel,
    reviewDate: row.reviewDate,
    passLine: Number(row.passLine),
    voteRatio: Number(row.voteRatio),
    chairmanId: row.chairmanId,
    remark: row.remark || '',
    status: row.status,
  })
  dialogVisible.value = true
}

function onPlanChange(planId: number | null) {
  const plan = plans.value.find((p) => p.id === planId)
  if (plan) {
    form.targetPositionId = plan.targetPositionId
  }
}

async function saveForm() {
  if (!form.reviewName || !form.deptId) {
    ElMessage.warning('请填写评审会名称与部门')
    return
  }
  saving.value = true
  try {
    if (editingId.value) {
      await updateReview(editingId.value, { ...form })
      ElMessage.success('评审会已更新')
    } else {
      await createReview({ ...form })
      ElMessage.success('评审会已创建')
    }
    dialogVisible.value = false
    await fetchData()
  } finally {
    saving.value = false
  }
}

// ---------- 详情抽屉 ----------
const drawer = ref(false)
const detailLoading = ref(false)
const detail = ref<ReviewDetail | null>(null)
const activeTab = ref('members')
const candidates = ref<ReviewCandidateVO[]>([])
const votes = ref<ReviewVoteVO[]>([])

async function openDetail(row: ReviewVO) {
  drawer.value = true
  activeTab.value = 'members'
  detailLoading.value = true
  try {
    const [d, c, v] = await Promise.all([
      getReviewDetail(row.id),
      listReviewCandidates(row.id),
      listReviewVotes(row.id),
    ])
    detail.value = d
    candidates.value = c
    votes.value = v
    searchEmployees('')
  } finally {
    detailLoading.value = false
  }
}

async function refreshDetail() {
  if (!detail.value) return
  const id = detail.value.review.id
  const [d, c, v] = await Promise.all([
    getReviewDetail(id),
    listReviewCandidates(id),
    listReviewVotes(id),
  ])
  detail.value = d
  candidates.value = c
  votes.value = v
}

// ---------- 评委 ----------
const { employees, employeeLoading, searchEmployees } = useEmployeePicker()
const memberForm = reactive({ employeeId: 0, roleType: 'MEMBER', scoreWeight: 1 })
const memberSaving = ref(false)

async function addMember() {
  if (!detail.value || !memberForm.employeeId) {
    ElMessage.warning('请选择评委')
    return
  }
  memberSaving.value = true
  try {
    await addReviewMember(detail.value.review.id, { ...memberForm })
    ElMessage.success('评委已加入')
    memberForm.employeeId = 0
    await refreshDetail()
  } finally {
    memberSaving.value = false
  }
}

async function removeMember(row: MemberVO) {
  if (!detail.value) return
  await ElMessageBox.confirm(`确认移除评委「${row.employeeName}」？其评分将一并删除。`, '移除评委', {
    type: 'warning',
  })
  await removeReviewMember(detail.value.review.id, row.id)
  ElMessage.success('已移除')
  await refreshDetail()
}

// ---------- 评分 ----------
const scoreDialog = ref(false)
const scoreSaving = ref(false)
const scoreTarget = ref<ReviewCandidateVO | null>(null)
const scoreForm = reactive({ memberId: 0, score: 80, comment: '' })

function openScore(row: ReviewCandidateVO) {
  scoreTarget.value = row
  scoreForm.memberId = detail.value?.members[0]?.id ?? 0
  scoreForm.score = 80
  scoreForm.comment = ''
  scoreDialog.value = true
}

async function submitScore() {
  if (!detail.value || !scoreTarget.value || !scoreForm.memberId) {
    ElMessage.warning('请选择评委并填写评分')
    return
  }
  scoreSaving.value = true
  try {
    await saveReviewScores(detail.value.review.id, {
      candidateId: scoreTarget.value.id,
      items: [{ memberId: scoreForm.memberId, score: scoreForm.score, comment: scoreForm.comment }],
    })
    ElMessage.success('评分已保存')
    scoreDialog.value = false
    await refreshDetail()
  } finally {
    scoreSaving.value = false
  }
}

// ---------- 投票 ----------
const voteDialog = ref(false)
const voteSaving = ref(false)
const voteTarget = ref<ReviewCandidateVO | null>(null)
const voteForm = reactive({ memberId: 0, vote: 'PASS', remark: '' })

function openVote(row: ReviewCandidateVO) {
  voteTarget.value = row
  voteForm.memberId = detail.value?.members[0]?.id ?? 0
  voteForm.vote = 'PASS'
  voteForm.remark = ''
  voteDialog.value = true
}

async function submitVote() {
  if (!detail.value || !voteTarget.value || !voteForm.memberId) {
    ElMessage.warning('请选择评委')
    return
  }
  voteSaving.value = true
  try {
    await castReviewVote(detail.value.review.id, {
      candidateId: voteTarget.value.id,
      memberId: voteForm.memberId,
      vote: voteForm.vote,
      remark: voteForm.remark,
    })
    ElMessage.success('票决已记录')
    voteDialog.value = false
    await refreshDetail()
  } finally {
    voteSaving.value = false
  }
}

// ---------- 关闭评审 ----------
const closing = ref(false)

async function doClose() {
  if (!detail.value) return
  const review = detail.value.review
  await ElMessageBox.confirm(
    `关闭后将按「去极值加权平均 + 通过线 ${review.passLine} 分 + 票决比例 ${review.voteRatio}%」结算，并回写候选人状态。确认关闭？`,
    '关闭评审',
    { type: 'warning' },
  )
  closing.value = true
  try {
    const res = await closeReview(review.id)
    await ElMessageBox.alert(res.message, '评审结论', { type: 'success' })
    await refreshDetail()
    await fetchData()
  } finally {
    closing.value = false
  }
}

onMounted(async () => {
  const [deptList, planList] = await Promise.all([listDepartments(), listPlans()])
  departments.value = deptList
  plans.value = planList
  await fetchData()
})
</script>

<template>
  <div class="page">
    <div class="page-eyebrow">Promotion Review</div>
    <h2 class="page-title">晋升评审</h2>
    <p class="page-sub">
      评审会组织评委 → 多维评分 → 去极值加权 → 票决，按通过线与 2/3 票决比例自动结算，结论回写晋升候选人。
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
          placeholder="评审会名称"
          clearable
          style="width: 180px"
          @keyup.enter="search"
        />
        <el-select v-model="query.status" placeholder="全部状态" clearable style="width: 120px">
          <el-option v-for="(s, key) in statusMap" :key="key" :label="s.label" :value="Number(key)" />
        </el-select>
        <el-button type="primary" @click="search">查询</el-button>
        <el-button @click="resetQuery">重置</el-button>
      </div>
      <div class="actions">
        <el-button v-if="canManage" type="primary" @click="openCreate">新建评审会</el-button>
      </div>
    </div>

    <el-table v-loading="loading" :data="rows" class="flat-table" style="width: 100%">
      <el-table-column label="评审会" min-width="220">
        <template #default="{ row }">
          <div class="cell-main">{{ row.reviewName }}</div>
          <div class="cell-sub">{{ row.reviewNo }} · {{ row.deptName }} · {{ row.year }} 年</div>
        </template>
      </el-table-column>
      <el-table-column label="关联方案" min-width="160">
        <template #default="{ row }">{{ row.planName || '未关联' }}</template>
      </el-table-column>
      <el-table-column label="通过线 / 票决" width="130">
        <template #default="{ row }">{{ row.passLine }} 分 · {{ row.voteRatio }}%</template>
      </el-table-column>
      <el-table-column label="评委 / 候选" width="110">
        <template #default="{ row }">{{ row.memberCount }} / {{ row.candidateCount }} 人</template>
      </el-table-column>
      <el-table-column label="评审日期" width="106">
        <template #default="{ row }">{{ row.reviewDate || '—' }}</template>
      </el-table-column>
      <el-table-column label="状态" width="92">
        <template #default="{ row }">
          <el-tag size="small" :type="statusMap[row.status]?.type || 'info'">
            {{ statusMap[row.status]?.label || '未知' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="130" align="right">
        <template #default="{ row }">
          <div class="row-ops">
            <el-button link type="primary" @click="openDetail(row)">详情</el-button>
            <el-button v-if="canManage && row.status < 2" link type="primary" @click="openEdit(row)">
              编辑
            </el-button>
          </div>
        </template>
      </el-table-column>
      <template #empty>
        <div style="padding: 32px 0; color: var(--tp-sub)">暂无评审会</div>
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

    <!-- 新建 / 编辑 -->
    <el-dialog
      v-model="dialogVisible"
      :title="editingId ? '编辑评审会' : '新建评审会'"
      width="620px"
      destroy-on-close
    >
      <el-form label-position="top">
        <el-row :gutter="16">
          <el-col :span="16">
            <el-form-item label="评审会名称">
              <el-input v-model="form.reviewName" placeholder="如 2026 年度技术序列晋升评审会" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="年度">
              <el-input-number v-model="form.year" :min="2020" :max="2035" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="所属部门">
              <el-select v-model="form.deptId" style="width: 100%">
                <el-option v-for="d in departments" :key="d.id" :label="d.deptName" :value="d.id" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="16">
            <el-form-item label="关联晋升方案">
              <el-select
                v-model="form.planId"
                clearable
                style="width: 100%"
                @change="onPlanChange"
              >
                <el-option v-for="p in plans" :key="p.id" :label="p.planName" :value="p.id" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="评审日期">
              <el-date-picker
                v-model="form.reviewDate"
                type="date"
                value-format="YYYY-MM-DD"
                style="width: 100%"
              />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="通过分数线">
              <el-input-number v-model="form.passLine" :min="0" :max="100" :precision="2" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="票决通过比例（%）">
              <el-input-number v-model="form.voteRatio" :min="0" :max="100" :precision="2" style="width: 100%" />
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
        <el-button type="primary" :loading="saving" @click="saveForm">保存</el-button>
      </template>
    </el-dialog>

    <!-- 详情抽屉 -->
    <el-drawer v-model="drawer" size="760px" :with-header="false">
      <div v-loading="detailLoading" class="drawer-body">
        <template v-if="detail">
          <div class="drawer-title-row">
            <div>
              <div class="page-eyebrow">{{ detail.review.reviewNo }}</div>
              <h3 class="drawer-title">{{ detail.review.reviewName }}</h3>
            </div>
            <el-tag :type="statusMap[detail.review.status]?.type || 'info'">
              {{ statusMap[detail.review.status]?.label }}
            </el-tag>
          </div>
          <div class="meta-grid">
            <div><span>部门</span>{{ detail.review.deptName }}</div>
            <div><span>关联方案</span>{{ detail.review.planName || '未关联' }}</div>
            <div><span>通过线</span>{{ detail.review.passLine }} 分</div>
            <div><span>票决比例</span>{{ detail.review.voteRatio }}%</div>
            <div><span>评审日期</span>{{ detail.review.reviewDate || '—' }}</div>
            <div><span>主席</span>{{ detail.review.chairmanName || '—' }}</div>
          </div>

          <el-tabs v-model="activeTab">
            <el-tab-pane label="评委名单" name="members">
              <el-table :data="detail.members" class="flat-table" style="width: 100%">
                <el-table-column label="评委" min-width="180">
                  <template #default="{ row }">
                    <div class="cell-main">{{ row.employeeName }}</div>
                    <div class="cell-sub">{{ row.employeeNo }} · {{ row.deptName }}</div>
                  </template>
                </el-table-column>
                <el-table-column label="角色" width="90">
                  <template #default="{ row }">{{ roleMap[row.roleType] || row.roleType }}</template>
                </el-table-column>
                <el-table-column prop="scoreWeight" label="权重" width="80" />
                <el-table-column v-if="canManage && detail.review.status < 2" label="操作" width="80" align="right">
                  <template #default="{ row }">
                    <el-button link type="danger" @click="removeMember(row)">移除</el-button>
                  </template>
                </el-table-column>
                <template #empty>
                  <div class="empty">尚未添加评委</div>
                </template>
              </el-table>
              <div v-if="canManage && detail.review.status < 2" class="inline-form">
                <el-select
                  v-model="memberForm.employeeId"
                  filterable
                  remote
                  :remote-method="searchEmployees"
                  :loading="employeeLoading"
                  placeholder="搜索并选择评委"
                  style="width: 220px"
                >
                  <el-option
                    v-for="e in employees"
                    :key="e.id"
                    :label="`${e.name}（${e.employeeNo}）`"
                    :value="e.id"
                  />
                </el-select>
                <el-select v-model="memberForm.roleType" style="width: 110px">
                  <el-option label="主席" value="CHAIR" />
                  <el-option label="评委" value="MEMBER" />
                  <el-option label="HR 记录员" value="HR" />
                </el-select>
                <el-input-number v-model="memberForm.scoreWeight" :min="0" :max="5" :step="0.5" style="width: 110px" />
                <el-button type="primary" :loading="memberSaving" @click="addMember">加入</el-button>
              </div>
            </el-tab-pane>

            <el-tab-pane label="候选人评分" name="candidates">
              <el-table :data="candidates" class="flat-table" style="width: 100%">
                <el-table-column label="候选人" min-width="170">
                  <template #default="{ row }">
                    <div class="cell-main">{{ row.employeeName }}</div>
                    <div class="cell-sub">{{ row.employeeNo }} · {{ row.deptName }}</div>
                  </template>
                </el-table-column>
                <el-table-column prop="comprehensiveScore" label="综合分" width="80" />
                <el-table-column label="已评分" width="86">
                  <template #default="{ row }">{{ row.scoredCount }}/{{ detail.members.length }}</template>
                </el-table-column>
                <el-table-column label="最终分" width="86">
                  <template #default="{ row }">{{ row.finalScore ?? '—' }}</template>
                </el-table-column>
                <el-table-column label="票决" width="110">
                  <template #default="{ row }">
                    <span class="vote-pass">{{ row.votePass }}通过</span>
                    <span class="vote-sub"> / {{ row.voteReject }}否决 / {{ row.voteAbstain }}弃权</span>
                  </template>
                </el-table-column>
                <el-table-column label="结论" width="80">
                  <template #default="{ row }">
                    <el-tag
                      v-if="row.result"
                      size="small"
                      :type="row.result === 'PASS' ? 'success' : 'danger'"
                    >
                      {{ row.result === 'PASS' ? '通过' : '未通过' }}
                    </el-tag>
                    <span v-else class="cell-sub">待结算</span>
                  </template>
                </el-table-column>
                <el-table-column v-if="canManage && detail.review.status < 2" label="操作" width="120" align="right">
                  <template #default="{ row }">
                    <div class="row-ops">
                      <el-button link type="primary" @click="openScore(row)">评分</el-button>
                      <el-button link type="primary" @click="openVote(row)">投票</el-button>
                    </div>
                  </template>
                </el-table-column>
                <template #empty>
                  <div class="empty">该评审会还没有候选人，请先关联晋升方案并执行筛选</div>
                </template>
              </el-table>
            </el-tab-pane>

            <el-tab-pane label="票决记录" name="votes">
              <el-table :data="votes" class="flat-table" style="width: 100%">
                <el-table-column prop="candidateName" label="候选人" min-width="100" />
                <el-table-column prop="memberName" label="评委" min-width="100" />
                <el-table-column label="投票" width="90">
                  <template #default="{ row }">
                    <el-tag size="small" :type="voteMap[row.vote]?.type || 'info'">
                      {{ voteMap[row.vote]?.label || row.vote }}
                    </el-tag>
                  </template>
                </el-table-column>
                <el-table-column prop="voteTime" label="时间" min-width="150" />
                <el-table-column prop="remark" label="说明" min-width="140" show-overflow-tooltip />
                <template #empty>
                  <div class="empty">暂无票决记录</div>
                </template>
              </el-table>
            </el-tab-pane>
          </el-tabs>

          <div v-if="canManage && detail.review.status < 2" class="drawer-actions">
            <el-button type="danger" plain :loading="closing" @click="doClose">关闭评审并结算</el-button>
          </div>
        </template>
      </div>
      <el-button class="drawer-close" text @click="drawer = false">关闭</el-button>
    </el-drawer>

    <!-- 评分 -->
    <el-dialog v-model="scoreDialog" title="录入评分" width="460px" destroy-on-close>
      <div v-if="scoreTarget" class="dialog-caption">
        候选人：{{ scoreTarget.employeeName }} · 综合分 {{ scoreTarget.comprehensiveScore }}
      </div>
      <el-form label-position="top">
        <el-form-item label="评委">
          <el-select v-model="scoreForm.memberId" style="width: 100%">
            <el-option
              v-for="m in detail?.members || []"
              :key="m.id"
              :label="`${m.employeeName}（${roleMap[m.roleType] || m.roleType}）`"
              :value="m.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="评分（0~100）">
          <el-input-number v-model="scoreForm.score" :min="0" :max="100" :precision="2" style="width: 100%" />
        </el-form-item>
        <el-form-item label="评语">
          <el-input v-model="scoreForm.comment" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="scoreDialog = false">取消</el-button>
        <el-button type="primary" :loading="scoreSaving" @click="submitScore">保存</el-button>
      </template>
    </el-dialog>

    <!-- 投票 -->
    <el-dialog v-model="voteDialog" title="提交票决" width="460px" destroy-on-close>
      <div v-if="voteTarget" class="dialog-caption">候选人：{{ voteTarget.employeeName }}</div>
      <el-form label-position="top">
        <el-form-item label="评委">
          <el-select v-model="voteForm.memberId" style="width: 100%">
            <el-option
              v-for="m in detail?.members || []"
              :key="m.id"
              :label="`${m.employeeName}（${roleMap[m.roleType] || m.roleType}）`"
              :value="m.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="投票">
          <el-radio-group v-model="voteForm.vote">
            <el-radio value="PASS">通过</el-radio>
            <el-radio value="REJECT">不通过</el-radio>
            <el-radio value="ABSTAIN">弃权</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="说明">
          <el-input v-model="voteForm.remark" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="voteDialog = false">取消</el-button>
        <el-button type="primary" :loading="voteSaving" @click="submitVote">提交</el-button>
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

.vote-pass {
  font-weight: 600;
  color: #2e9e6b;
}

.vote-sub {
  font-size: 11px;
  color: var(--tp-sub);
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
  margin-bottom: 8px;
  font-size: 12.5px;
}

.meta-grid span {
  display: block;
  font-size: 11px;
  color: var(--tp-sub);
  margin-bottom: 2px;
}

.inline-form {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  margin-top: 14px;
}

.empty {
  padding: 28px 0;
  color: var(--tp-sub);
  font-size: 12.5px;
}

.drawer-actions {
  display: flex;
  justify-content: flex-end;
  margin-top: 18px;
  padding-top: 14px;
  border-top: 1px solid var(--tp-line);
}

.drawer-close {
  position: absolute;
  top: 12px;
  right: 16px;
}

.dialog-caption {
  font-size: 12.5px;
  color: var(--tp-sub);
  margin-bottom: 12px;
}
</style>

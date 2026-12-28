<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref } from 'vue'
import * as echarts from 'echarts'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  compareCandidates,
  deleteCase,
  deletePlan,
  exportCandidates,
  listCandidates,
  listCases,
  listPlans,
  runFilter,
  saveCase,
  savePlan,
  simulatePromotion,
  type CandidateVO,
  type CaseVO,
  type ConditionVO,
  type PlanVO,
  type SimulateVO,
} from '@/api/promotion'
import { listEmployees, listPositions, type EmployeeVO, type Position } from '@/api/archive'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const activeTab = ref('')

const canFilter = computed(() => auth.can('promotion:filter'))
const canCompare = computed(() => auth.can('promotion:compare'))
const canCase = computed(() => auth.can('promotion:case'))
const canSimulate = computed(() => auth.can('promotion:simulate'))

const itemLabels: Record<string, string> = {
  PERF: '最近绩效',
  POTENTIAL: '潜力得分',
  SKILL_MATCH: '岗位技能匹配',
  WORK_YEARS: '工龄（年）',
}

// ---------- 方案 ----------
const plans = ref<PlanVO[]>([])
const positions = ref<Position[]>([])
const activePlanId = ref<number | null>(null)
const candidates = ref<CandidateVO[]>([])
const selected = ref<CandidateVO[]>([])
const loading = ref(false)

async function loadPlans() {
  plans.value = await listPlans()
  if (!activePlanId.value && plans.value.length) {
    activePlanId.value = plans.value[0].id
    await loadCandidates()
  }
}

async function loadCandidates() {
  if (!activePlanId.value) return
  candidates.value = await listCandidates(activePlanId.value)
}

async function doExportCandidates() {
  if (!activePlanId.value) return
  await exportCandidates(activePlanId.value)
}

async function run() {
  if (!activePlanId.value) return
  loading.value = true
  try {
    const res = await runFilter(activePlanId.value)
    ElMessage.success(res.message)
    await loadCandidates()
    await loadPlans()
  } finally {
    loading.value = false
  }
}

const planVisible = ref(false)
const planEditingId = ref<number | null>(null)
const planForm = reactive({
  planName: '',
  targetPositionId: 0,
  description: '',
  conditions: [] as Omit<ConditionVO, 'id'>[],
})

function openPlanCreate() {
  planEditingId.value = null
  planForm.planName = ''
  planForm.targetPositionId = positions.value[0]?.id ?? 0
  planForm.description = ''
  planForm.conditions = [
    { conditionItem: 'PERF', operator: '>=', thresholdValue: '80', weight: 40 },
    { conditionItem: 'POTENTIAL', operator: '>=', thresholdValue: '70', weight: 30 },
  ]
  planVisible.value = true
}

function openPlanEdit(row: PlanVO) {
  planEditingId.value = row.id
  planForm.planName = row.planName
  planForm.targetPositionId = row.targetPositionId
  planForm.description = row.description
  planForm.conditions = row.conditions.map((c) => ({
    conditionItem: c.conditionItem,
    operator: c.operator,
    thresholdValue: c.thresholdValue,
    weight: Number(c.weight),
  }))
  planVisible.value = true
}

async function submitPlan() {
  if (!planForm.planName.trim() || !planForm.targetPositionId) {
    ElMessage.warning('请填写方案名称与目标岗位')
    return
  }
  await savePlan(planEditingId.value, {
    planName: planForm.planName,
    targetPositionId: planForm.targetPositionId,
    description: planForm.description,
    conditions: planForm.conditions,
  })
  ElMessage.success('方案已保存')
  planVisible.value = false
  loadPlans()
}

async function removePlan(row: PlanVO) {
  try {
    await ElMessageBox.confirm(`删除方案「${row.planName}」？`, '提示', { type: 'warning' })
  } catch {
    return
  }
  await deletePlan(row.id)
  ElMessage.success('已删除')
  if (activePlanId.value === row.id) {
    activePlanId.value = null
    candidates.value = []
  }
  loadPlans()
}

// ---------- 对比 ----------
const compareRows = ref<CandidateVO[]>([])
const compareChart = ref<HTMLDivElement>()
let chart: echarts.ECharts | null = null

async function goCompare() {
  if (!activePlanId.value || selected.value.length < 2) {
    ElMessage.warning('请至少勾选 2 名候选人')
    return
  }
  const plan = plans.value.find((p) => p.id === activePlanId.value)
  compareRows.value = await compareCandidates(
    plan?.targetPositionId || 0,
    selected.value.map((c) => c.employeeId),
  )
  activeTab.value = 'compare'
  await nextTick()
  renderCompare()
}

function renderCompare() {
  if (!compareChart.value) return
  if (!chart) chart = echarts.init(compareChart.value)
  chart.setOption({
    legend: { data: compareRows.value.map((r) => r.name), bottom: 0 },
    radar: {
      indicator: [
        { name: '绩效', max: 100 },
        { name: '潜力', max: 100 },
        { name: '技能匹配', max: 100 },
        { name: '工龄折算', max: 100 },
      ],
      radius: '62%',
      axisName: { color: '#6b7280', fontSize: 11 },
      splitLine: { lineStyle: { color: '#eef1f7' } },
      splitArea: { areaStyle: { color: ['#fbfcff', '#f6f8fd'] } },
    },
    series: [
      {
        type: 'radar',
        data: compareRows.value.map((r) => ({
          name: r.name,
          value: [r.perfScore, r.potentialScore, r.skillMatch, r.workYears],
        })),
      },
    ],
  })
  chart.resize()
}

// ---------- 案例 ----------
const cases = ref<CaseVO[]>([])
const caseKeyword = ref('')
const caseVisible = ref(false)
const caseEditingId = ref<number | null>(null)
const caseForm = reactive({
  targetPositionId: 0,
  decisionResult: 'PROMOTED',
  decisionYear: new Date().getFullYear(),
  candidateProfile: '',
  reviewNote: '',
  tags: '',
})

async function loadCases() {
  cases.value = await listCases({ keyword: caseKeyword.value || undefined })
}

function openCaseCreate() {
  caseEditingId.value = null
  caseForm.targetPositionId = positions.value[0]?.id ?? 0
  caseForm.decisionResult = 'PROMOTED'
  caseForm.decisionYear = new Date().getFullYear()
  caseForm.candidateProfile = ''
  caseForm.reviewNote = ''
  caseForm.tags = ''
  caseVisible.value = true
}

function openCaseEdit(row: CaseVO) {
  caseEditingId.value = row.id
  caseForm.targetPositionId = row.targetPositionId
  caseForm.decisionResult = row.decisionResult
  caseForm.decisionYear = row.decisionYear
  caseForm.candidateProfile = row.candidateProfile
  caseForm.reviewNote = row.reviewNote
  caseForm.tags = row.tags
  caseVisible.value = true
}

async function submitCase() {
  await saveCase(caseEditingId.value, { ...caseForm })
  ElMessage.success('案例已保存')
  caseVisible.value = false
  loadCases()
}

async function removeCase(row: CaseVO) {
  try {
    await ElMessageBox.confirm('删除该案例？', '提示', { type: 'warning' })
  } catch {
    return
  }
  await deleteCase(row.id)
  ElMessage.success('已删除')
  loadCases()
}

// ---------- 模拟 ----------
const employees = ref<EmployeeVO[]>([])
const simForm = reactive({ employeeId: 0, targetPositionId: 0 })
const simResult = ref<SimulateVO | null>(null)
const simLoading = ref(false)

async function searchEmployees(keyword: string) {
  const res = await listEmployees({ keyword: keyword || undefined, pageSize: 20, status: 1 })
  employees.value = res.records
}

async function submitSimulate() {
  if (!simForm.employeeId || !simForm.targetPositionId) {
    ElMessage.warning('请选择员工与目标岗位')
    return
  }
  simLoading.value = true
  try {
    simResult.value = await simulatePromotion(
      simForm.employeeId,
      simForm.targetPositionId,
      activePlanId.value,
    )
  } finally {
    simLoading.value = false
  }
}

onMounted(async () => {
  activeTab.value = canFilter.value
    ? 'plans'
    : canCompare.value
      ? 'compare'
      : canCase.value
        ? 'cases'
        : 'simulate'

  const jobs: Promise<unknown>[] = []
  if (auth.can('employee:list')) {
    positions.value = await listPositions()
    simForm.targetPositionId = positions.value[0]?.id ?? 0
    jobs.push(searchEmployees(''))
  }
  if (canFilter.value) jobs.push(loadPlans())
  if (canCase.value) jobs.push(loadCases())
  await Promise.all(jobs)
})
</script>

<template>
  <div class="page">
    <div class="page-eyebrow">Promotion</div>
    <h2 class="page-title">晋升决策</h2>
    <p class="page-sub">条件筛选 · 多维对比 · 历史案例参照 · 适配模拟</p>

    <div class="tab-block">
      <el-tabs v-model="activeTab">
        <el-tab-pane v-if="canFilter" label="筛选方案" name="plans">
          <div class="toolbar">
            <span class="hint">综合得分按条件权重加权；硬条件全部满足才标记为「达标」</span>
            <div class="spacer" />
            <el-button v-if="auth.can('promotion:filter')" type="primary" plain @click="openPlanCreate">
              新建方案
            </el-button>
          </div>

          <el-table :data="plans" size="small" @row-click="(row: PlanVO) => { activePlanId = row.id; loadCandidates() }">
            <el-table-column prop="planName" label="方案" min-width="160" />
            <el-table-column prop="positionName" label="目标岗位" width="140" />
            <el-table-column label="筛选条件" min-width="280">
              <template #default="{ row }">
                <span class="cond">
                  {{ row.conditions.map((c: ConditionVO) => `${itemLabels[c.conditionItem]} ${c.operator} ${c.thresholdValue}`).join(' 且 ') }}
                </span>
              </template>
            </el-table-column>
            <el-table-column prop="candidateCount" label="候选数" width="90" />
            <el-table-column label="操作" width="180">
              <template #default="{ row }">
                <el-button v-if="auth.can('promotion:filter')" link type="primary" @click.stop="activePlanId = row.id; run()">
                  执行筛选
                </el-button>
                <el-button v-if="auth.can('promotion:filter')" link type="primary" @click.stop="openPlanEdit(row)">
                  编辑
                </el-button>
                <el-button v-if="auth.can('promotion:filter')" link type="danger" @click.stop="removePlan(row)">
                  删除
                </el-button>
              </template>
            </el-table-column>
          </el-table>

          <div class="section-head">
            <span class="section-title">候选名单</span>
            <div>
              <el-button
                v-if="auth.can('promotion:compare')"
                size="small"
                :disabled="!activePlanId || !candidates.length"
                @click="doExportCandidates"
              >
                导出名单
              </el-button>
              <el-button
                v-if="auth.can('promotion:compare')"
                size="small"
                type="primary"
                :disabled="selected.length < 2"
                @click="goCompare"
              >
                对比选中（{{ selected.length }}）
              </el-button>
            </div>
          </div>

          <el-table
            v-loading="loading"
            :data="candidates"
            size="small"
            stripe
            @selection-change="(rows: CandidateVO[]) => (selected = rows)"
          >
            <el-table-column type="selection" width="45" />
            <el-table-column prop="name" label="姓名" width="100" />
            <el-table-column prop="deptName" label="部门" width="120" />
            <el-table-column prop="positionName" label="现任岗位" min-width="130" />
            <el-table-column prop="comprehensiveScore" label="综合得分" width="100" />
            <el-table-column prop="perfScore" label="绩效" width="80" />
            <el-table-column prop="potentialScore" label="潜力" width="80" />
            <el-table-column prop="skillMatch" label="技能匹配" width="90" />
            <el-table-column label="达标" width="80">
              <template #default="{ row }">
                <el-tag size="small" :type="row.qualified ? 'success' : 'info'">
                  {{ row.qualified ? '达标' : '未达标' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="failReasons" label="未达标项" min-width="220" show-overflow-tooltip />
            <template #empty>
              <div class="empty">暂无候选，点击方案行的「执行筛选」</div>
            </template>
          </el-table>
        </el-tab-pane>

        <el-tab-pane v-if="canCompare" label="多维对比" name="compare">
          <div class="chart-box">
            <div ref="compareChart" class="chart"></div>
          </div>
          <el-table :data="compareRows" size="small" stripe>
            <el-table-column prop="name" label="候选人" width="110" />
            <el-table-column prop="positionName" label="现任岗位" min-width="140" />
            <el-table-column prop="comprehensiveScore" label="综合" width="90" />
            <el-table-column prop="perfScore" label="绩效" width="90" />
            <el-table-column prop="potentialScore" label="潜力" width="90" />
            <el-table-column prop="skillMatch" label="技能匹配" width="100" />
            <el-table-column prop="workYears" label="工龄折算" width="100" />
            <template #empty>
              <div class="empty">在「筛选方案」中勾选 2~5 名候选人后点击对比</div>
            </template>
          </el-table>
        </el-tab-pane>

        <el-tab-pane v-if="canCase" label="案例库" name="cases">
          <div class="toolbar">
            <el-input v-model="caseKeyword" placeholder="按标签/复盘关键词搜索" clearable style="width: 260px" @keyup.enter="loadCases" />
            <el-button @click="loadCases">搜索</el-button>
            <div class="spacer" />
            <el-button v-if="auth.can('promotion:case')" type="primary" plain @click="openCaseCreate">
              归档案例
            </el-button>
          </div>
          <el-table :data="cases" size="small" stripe max-height="520">
            <el-table-column prop="positionName" label="目标岗位" width="140" />
            <el-table-column prop="decisionYear" label="年份" width="80" />
            <el-table-column label="结果" width="100">
              <template #default="{ row }">
                <el-tag size="small" :type="row.decisionResult === 'PROMOTED' ? 'success' : 'info'">
                  {{ row.decisionResult === 'PROMOTED' ? '已晋升' : '未通过' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="candidateProfile" label="候选人背景" min-width="220" show-overflow-tooltip />
            <el-table-column prop="reviewNote" label="复盘说明" min-width="220" show-overflow-tooltip />
            <el-table-column prop="tags" label="标签" width="150" />
            <el-table-column label="操作" width="120">
              <template #default="{ row }">
                <el-button v-if="auth.can('promotion:case')" link type="primary" @click="openCaseEdit(row)">编辑</el-button>
                <el-button v-if="auth.can('promotion:case')" link type="danger" @click="removeCase(row)">删除</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane v-if="canSimulate" label="适配模拟" name="simulate">
          <el-form inline label-width="90px">
            <el-form-item label="候选人">
              <el-select
                v-model="simForm.employeeId"
                filterable
                remote
                :remote-method="searchEmployees"
                placeholder="搜索员工"
                style="width: 260px"
              >
                <el-option
                  v-for="e in employees"
                  :key="e.id"
                  :label="`${e.name}（${e.deptName}）`"
                  :value="e.id"
                />
              </el-select>
            </el-form-item>
            <el-form-item label="目标岗位">
              <el-select v-model="simForm.targetPositionId" filterable style="width: 220px">
                <el-option v-for="p in positions" :key="p.id" :label="p.positionName" :value="p.id" />
              </el-select>
            </el-form-item>
            <el-form-item>
              <el-button type="primary" :loading="simLoading" @click="submitSimulate">开始模拟</el-button>
            </el-form-item>
          </el-form>

          <div v-if="simResult" class="sim-card">
            <div class="sim-score">
              <div class="label">晋升适配度</div>
              <div class="value">{{ simResult.fitScore }}</div>
              <div class="label">岗位匹配度 {{ simResult.positionMatch }}</div>
            </div>
            <div class="sim-detail">
              <p><b>目标岗位：</b>{{ simResult.positionName }}</p>
              <p><b>风险隐患：</b>{{ simResult.riskDesc }}</p>
              <p><b>评估结论：</b>{{ simResult.conclusion }}</p>
            </div>
          </div>
          <el-empty v-else description="选择候选人与目标岗位后开始模拟" :image-size="80" />
        </el-tab-pane>
      </el-tabs>
    </div>

    <el-dialog v-model="planVisible" :title="planEditingId ? '编辑方案' : '新建方案'" width="620px">
      <el-form label-position="top">
        <el-form-item label="方案名称">
          <el-input v-model="planForm.planName" maxlength="30" />
        </el-form-item>
        <el-form-item label="目标岗位">
          <el-select v-model="planForm.targetPositionId" filterable style="width: 100%">
            <el-option v-for="p in positions" :key="p.id" :label="p.positionName" :value="p.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="说明">
          <el-input v-model="planForm.description" type="textarea" :rows="2" maxlength="200" />
        </el-form-item>
        <el-form-item label="筛选条件">
          <div class="cond-list">
            <div v-for="(c, i) in planForm.conditions" :key="i" class="cond-row">
              <el-select v-model="c.conditionItem" style="width: 150px">
                <el-option v-for="(label, key) in itemLabels" :key="key" :label="label" :value="key" />
              </el-select>
              <el-select v-model="c.operator" style="width: 80px">
                <el-option v-for="op in ['>=', '>', '<=', '<']" :key="op" :label="op" :value="op" />
              </el-select>
              <el-input v-model="c.thresholdValue" style="width: 90px" />
              <el-input-number
                v-model="c.weight"
                :min="0"
                :max="100"
                :controls="false"
                style="width: 110px"
              />
              <el-button link type="danger" @click="planForm.conditions.splice(i, 1)">移除</el-button>
            </div>
            <el-button size="small" @click="planForm.conditions.push({ conditionItem: 'PERF', operator: '>=', thresholdValue: '80', weight: 20 })">
              添加条件
            </el-button>
            <div class="hint">权重用于综合得分加权，硬条件用于达标判定</div>
          </div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="planVisible = false">取消</el-button>
        <el-button type="primary" @click="submitPlan">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="caseVisible" :title="caseEditingId ? '编辑案例' : '归档案例'" width="600px">
      <el-form label-position="top">
        <el-form-item label="目标岗位">
          <el-select v-model="caseForm.targetPositionId" filterable style="width: 100%">
            <el-option v-for="p in positions" :key="p.id" :label="p.positionName" :value="p.id" />
          </el-select>
        </el-form-item>
        <el-row :gutter="16">
          <el-col :span="14">
            <el-form-item label="决策结果">
              <el-radio-group v-model="caseForm.decisionResult">
                <el-radio value="PROMOTED">已晋升</el-radio>
                <el-radio value="REJECTED">未通过</el-radio>
              </el-radio-group>
            </el-form-item>
          </el-col>
          <el-col :span="10">
            <el-form-item label="年份">
              <el-input-number
                v-model="caseForm.decisionYear"
                :min="2000"
                :max="2100"
                :controls="false"
                style="width: 120px"
              />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="候选人背景">
          <el-input v-model="caseForm.candidateProfile" type="textarea" :rows="2" maxlength="300" />
        </el-form-item>
        <el-form-item label="复盘说明">
          <el-input v-model="caseForm.reviewNote" type="textarea" :rows="3" maxlength="300" />
        </el-form-item>
        <el-form-item label="标签">
          <el-input v-model="caseForm.tags" placeholder="逗号分隔，如 高绩效,管理潜力" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="caseVisible = false">取消</el-button>
        <el-button type="primary" @click="submitCase">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.toolbar {
  display: flex;
  align-items: center;
  gap: 10px;
  margin: 4px 0 14px;
  flex-wrap: wrap;
}

.spacer {
  flex: 1;
}

.hint {
  font-size: 12px;
  color: var(--tp-sub);
}

.cond {
  font-size: 12px;
  color: var(--tp-sub);
}

.section-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin: 18px 0 10px;
}

.section-title {
  font-size: 14px;
  font-weight: 600;
}

.empty {
  padding: 30px 0;
  color: var(--tp-sub);
}

.chart-box {
  border: 1px solid var(--tp-line);
  border-radius: 10px;
  padding: 8px;
  margin-bottom: 14px;
}

.chart {
  height: 300px;
}

.cond-list {
  width: 100%;
}

.cond-row {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 8px;
}

.sim-card {
  display: flex;
  gap: 28px;
  border: 1px solid var(--tp-line);
  border-radius: 10px;
  padding: 18px 22px;
  background: linear-gradient(120deg, #f7faff, #ffffff);
}

.sim-score {
  min-width: 180px;
}

.sim-score .label {
  font-size: 12px;
  color: var(--tp-sub);
}

.sim-score .value {
  font-size: 36px;
  font-weight: 700;
  color: var(--tp-primary);
  line-height: 1.2;
}

.sim-detail p {
  margin: 0 0 8px;
  font-size: 13px;
}
</style>

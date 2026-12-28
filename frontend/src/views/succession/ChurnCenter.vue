<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  calcPool,
  deleteRule,
  exportPoolGap,
  exportWarnings,
  handleWarning,
  listPoolConfigs,
  listPoolMembers,
  listRules,
  listWarningLogs,
  listWarnings,
  savePoolConfig,
  saveRule,
  scanChurn,
  type ChurnRuleVO,
  type ChurnWarningVO,
  type PoolConfigVO,
  type PoolMemberVO,
  type RuleCondition,
} from '@/api/churn'
import { listDepartments, type Department } from '@/api/archive'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()

// 按权限决定可见 Tab：没有对应权限的面板不渲染
const allowedTabs = computed(() => {
  const tabs: string[] = []
  if (auth.can('churn:list')) tabs.push('warnings')
  if (auth.can('churn:rule:manage')) tabs.push('rules')
  if (auth.can('talentpool:manage')) tabs.push('pool')
  if (auth.can('talentpool:manage')) tabs.push('members')
  return tabs
})
const activeTab = ref('')

// ---------- 预警 ----------
const warnings = ref<ChurnWarningVO[]>([])
const warningLoading = ref(false)
const scanning = ref(false)
const filter = reactive({ status: null as number | null, level: null as number | null })

const levelMeta: Record<number, { label: string; type: 'danger' | 'warning' | 'info' }> = {
  3: { label: '高危', type: 'danger' },
  2: { label: '警告', type: 'warning' },
  1: { label: '提示', type: 'info' },
}

const statusMeta: Record<number, { label: string; type: 'danger' | 'warning' | 'success' | 'info' }> = {
  0: { label: '待处理', type: 'danger' },
  1: { label: '跟进中', type: 'warning' },
  2: { label: '已解除', type: 'success' },
  3: { label: '误报', type: 'info' },
}

async function loadWarnings() {
  warningLoading.value = true
  try {
    warnings.value = await listWarnings({
      status: filter.status ?? undefined,
      level: filter.level ?? undefined,
    })
  } finally {
    warningLoading.value = false
  }
}

async function runScan() {
  scanning.value = true
  try {
    const res = await scanChurn()
    ElMessage.success(res.message)
    await loadWarnings()
  } finally {
    scanning.value = false
  }
}

const handleVisible = ref(false)
const handleForm = reactive({ id: 0, name: '', status: 1, remark: '' })

function openHandle(row: ChurnWarningVO) {
  handleForm.id = row.id
  handleForm.name = row.employeeName
  handleForm.status = row.handleStatus === 0 ? 1 : row.handleStatus
  handleForm.remark = ''
  handleVisible.value = true
}

async function submitHandle() {
  await handleWarning(handleForm.id, handleForm.status, handleForm.remark)
  ElMessage.success('已更新处置状态')
  handleVisible.value = false
  loadWarnings()
}

async function doExportWarnings() {
  await exportWarnings({
    status: filter.status ?? undefined,
    level: filter.level ?? undefined,
  })
}

// ---------- 处置流水 ----------
const logVisible = ref(false)
const logTitle = ref('')
const logRows = ref<{ id: number; action: string; remark: string | null; operatorId: number | null; createTime: string }[]>([])
const logLoading = ref(false)

async function openLogs(row: ChurnWarningVO) {
  logTitle.value = `${row.employeeName} · 处置流水`
  logRows.value = []
  logVisible.value = true
  logLoading.value = true
  try {
    logRows.value = await listWarningLogs(row.id)
  } finally {
    logLoading.value = false
  }
}

// ---------- 规则 ----------
const rules = ref<ChurnRuleVO[]>([])
const ruleVisible = ref(false)
const ruleEditingId = ref<number | null>(null)
const ruleForm = reactive({
  ruleName: '',
  riskScore: 25,
  warningLevel: 1,
  enabled: 1,
  conditions: [] as RuleCondition[],
})

const fieldOptions = [
  { value: 'workYears', label: '工龄（年）' },
  { value: 'perfLatest', label: '最近绩效分' },
  { value: 'perfTrend', label: '绩效变化（分）' },
  { value: 'potentialScore', label: '潜力得分' },
  { value: 'skillCount', label: '技能数量' },
]

const opOptions = ['>=', '>', '<=', '<', '=', '!=']

async function loadRules() {
  rules.value = await listRules()
}

function openRuleCreate() {
  ruleEditingId.value = null
  ruleForm.ruleName = ''
  ruleForm.riskScore = 25
  ruleForm.warningLevel = 1
  ruleForm.enabled = 1
  ruleForm.conditions = [{ field: 'workYears', op: '>=', value: '5' }]
  ruleVisible.value = true
}

function openRuleEdit(row: ChurnRuleVO) {
  ruleEditingId.value = row.id
  ruleForm.ruleName = row.ruleName
  ruleForm.riskScore = Number(row.riskScore)
  ruleForm.warningLevel = row.warningLevel
  ruleForm.enabled = row.enabled
  ruleForm.conditions = row.conditions.map((c) => ({ ...c }))
  ruleVisible.value = true
}

function addCondition() {
  ruleForm.conditions.push({ field: 'perfLatest', op: '<', value: '70' })
}

async function submitRule() {
  if (!ruleForm.ruleName.trim()) {
    ElMessage.warning('请输入规则名称')
    return
  }
  if (!ruleForm.conditions.length) {
    ElMessage.warning('至少配置一个条件')
    return
  }
  await saveRule(ruleEditingId.value, {
    ruleName: ruleForm.ruleName,
    conditions: ruleForm.conditions,
    riskScore: Number(ruleForm.riskScore),
    warningLevel: ruleForm.warningLevel,
    enabled: ruleForm.enabled,
    notifyTo: 'DEPT_MANAGER',
  })
  ElMessage.success('已保存规则')
  ruleVisible.value = false
  loadRules()
}

async function removeRule(row: ChurnRuleVO) {
  try {
    await ElMessageBox.confirm(`删除规则「${row.ruleName}」？`, '提示', { type: 'warning' })
  } catch {
    return
  }
  await deleteRule(row.id)
  ElMessage.success('已删除')
  loadRules()
}

function conditionText(c: RuleCondition) {
  const field = fieldOptions.find((f) => f.value === c.field)?.label || c.field
  return `${field} ${c.op} ${c.value}`
}

// ---------- 人才池 ----------
const poolConfigs = ref<PoolConfigVO[]>([])
const depts = ref<Department[]>([])
const calcLoading = ref(false)
const totalGap = computed(() =>
  poolConfigs.value.reduce((sum, c) => sum + Math.max(0, c.gapNum), 0),
)

const poolVisible = ref(false)
const poolForm = reactive({
  deptId: 0,
  positionLevel: 'P',
  turnoverRate: 8,
  growthRate: 10,
  reserveRatio: 2,
  minCapacity: 1,
})

async function loadPool() {
  poolConfigs.value = await listPoolConfigs()
  if (!depts.value.length) {
    depts.value = await listDepartments()
  }
}

function openPoolConfig() {
  poolForm.deptId = depts.value[0]?.id ?? 0
  poolForm.positionLevel = 'P'
  poolForm.turnoverRate = 8
  poolForm.growthRate = 10
  poolForm.reserveRatio = 2
  poolForm.minCapacity = 1
  poolVisible.value = true
}

async function submitPool() {
  if (!poolForm.deptId) {
    ElMessage.warning('请选择部门')
    return
  }
  await savePoolConfig({ ...poolForm })
  ElMessage.success('参数已保存')
  poolVisible.value = false
  loadPool()
}

async function runCalc() {
  calcLoading.value = true
  try {
    const res = await calcPool()
    ElMessage.success(res.message)
    await loadPool()
  } finally {
    calcLoading.value = false
  }
}

async function doExportPool() {
  await exportPoolGap()
}

// ---------- 分层人才池 ----------
const members = ref<PoolMemberVO[]>([])
const memberLoading = ref(false)
const memberLayer = ref<'HIGH' | 'MID' | 'BASE' | ''>('')

const layerMeta: Record<string, { label: string; type: 'danger' | 'warning' | 'info' }> = {
  HIGH: { label: '核心池', type: 'danger' },
  MID: { label: '骨干池', type: 'warning' },
  BASE: { label: '储备池', type: 'info' },
}

const layerCounts = computed(() => {
  const counts = { HIGH: 0, MID: 0, BASE: 0 }
  for (const m of members.value) counts[m.poolLayer] += 1
  return counts
})

const filteredMembers = computed(() =>
  memberLayer.value ? members.value.filter((m) => m.poolLayer === memberLayer.value) : members.value,
)

async function loadMembers() {
  memberLoading.value = true
  try {
    members.value = await listPoolMembers()
  } finally {
    memberLoading.value = false
  }
}

onMounted(async () => {
  activeTab.value = allowedTabs.value[0] || ''
  const jobs: Promise<unknown>[] = []
  if (auth.can('churn:list')) jobs.push(loadWarnings())
  if (auth.can('churn:rule:manage')) jobs.push(loadRules())
  if (auth.can('talentpool:manage')) jobs.push(loadPool())
  if (auth.can('talentpool:manage')) jobs.push(loadMembers())
  await Promise.all(jobs)
})
</script>

<template>
  <div class="page">
    <div class="page-eyebrow">Risk Center</div>
    <h2 class="page-title">流失预警与人才池</h2>
    <p class="page-sub">规则扫描识别高危员工，容量测算发现层级缺口</p>

    <div class="tab-block">
      <el-tabs v-model="activeTab">
        <el-tab-pane v-if="auth.can('churn:list')" label="预警清单" name="warnings">
          <div class="toolbar">
            <el-select v-model="filter.status" placeholder="全部状态" clearable style="width: 140px" @change="loadWarnings">
              <el-option v-for="(m, k) in statusMeta" :key="k" :label="m.label" :value="Number(k)" />
            </el-select>
            <el-select v-model="filter.level" placeholder="全部等级" clearable style="width: 140px" @change="loadWarnings">
              <el-option v-for="(m, k) in levelMeta" :key="k" :label="m.label" :value="Number(k)" />
            </el-select>
            <span class="hint">共 {{ warnings.length }} 条</span>
            <div class="spacer" />
            <el-button v-if="auth.can('churn:list')" @click="doExportWarnings">导出清单</el-button>
            <el-button v-if="auth.can('churn:manage')" type="primary" :loading="scanning" @click="runScan">
              立即扫描
            </el-button>
          </div>

          <el-table v-loading="warningLoading" :data="warnings" stripe>
            <el-table-column prop="employeeName" label="员工" width="90" />
            <el-table-column prop="deptName" label="部门" min-width="100" show-overflow-tooltip />
            <el-table-column prop="positionName" label="岗位" min-width="110" show-overflow-tooltip />
            <el-table-column prop="riskScore" label="风险分" width="80" />
            <el-table-column label="等级" width="80">
              <template #default="{ row }">
                <el-tag size="small" :type="levelMeta[row.warningLevel]?.type">
                  {{ levelMeta[row.warningLevel]?.label }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="triggerDesc" label="命中依据" min-width="200" show-overflow-tooltip />
            <el-table-column label="状态" width="90">
              <template #default="{ row }">
                <el-tag size="small" :type="statusMeta[row.handleStatus]?.type">
                  {{ statusMeta[row.handleStatus]?.label }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="132">
              <template #default="{ row }">
                <el-button v-if="auth.can('churn:manage')" link type="primary" @click="openHandle(row)">
                  处置
                </el-button>
                <el-button link type="primary" @click="openLogs(row)">记录</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane v-if="auth.can('churn:rule:manage')" label="预警规则" name="rules">
          <div class="toolbar">
            <span class="hint">多个条件为「且」关系；命中后累加风险分，达到分数线（默认 40）才生成预警</span>
            <div class="spacer" />
            <el-button v-if="auth.can('churn:rule:manage')" type="primary" @click="openRuleCreate">新增规则</el-button>
          </div>

          <el-table :data="rules" stripe>
            <el-table-column prop="ruleName" label="规则名称" width="180" />
            <el-table-column label="条件" min-width="280">
              <template #default="{ row }">
                <span class="cond">{{ row.conditions.map(conditionText).join(' 且 ') }}</span>
              </template>
            </el-table-column>
            <el-table-column prop="riskScore" label="风险分" width="90" />
            <el-table-column label="等级" width="90">
              <template #default="{ row }">
                <el-tag size="small" :type="levelMeta[row.warningLevel]?.type">
                  {{ levelMeta[row.warningLevel]?.label }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="启用" width="80">
              <template #default="{ row }">
                <el-tag size="small" :type="row.enabled ? 'success' : 'info'">
                  {{ row.enabled ? '启用' : '停用' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="130">
              <template #default="{ row }">
                <el-button v-if="auth.can('churn:rule:manage')" link type="primary" @click="openRuleEdit(row)">
                  编辑
                </el-button>
                <el-button v-if="auth.can('churn:rule:manage')" link type="danger" @click="removeRule(row)">
                  删除
                </el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane v-if="auth.can('talentpool:manage')" label="人才池测算" name="pool">
          <div class="toolbar">
            <span class="hint">需求 = 现有 × (1 + 增长率) + 现有 × 流动率 × 储备比；合计缺口 {{ totalGap }} 人</span>
            <div class="spacer" />
            <el-button v-if="auth.can('talentpool:manage')" @click="openPoolConfig">配置参数</el-button>
            <el-button v-if="auth.can('talentpool:manage')" @click="doExportPool">导出缺口清单</el-button>
            <el-button v-if="auth.can('talentpool:manage')" type="primary" :loading="calcLoading" @click="runCalc">
              重新测算
            </el-button>
          </div>

          <el-table :data="poolConfigs" stripe>
            <el-table-column prop="deptName" label="部门" width="130" />
            <el-table-column label="层级" width="90">
              <template #default="{ row }">
                {{ row.positionLevel === 'M' ? '管理序列 M' : '专业序列 P' }}
              </template>
            </el-table-column>
            <el-table-column prop="currentNum" label="现有" width="80" />
            <el-table-column prop="demandNum" label="需求" width="80" />
            <el-table-column label="缺口" width="90">
              <template #default="{ row }">
                <span :class="row.gapNum > 0 ? 'gap-danger' : 'gap-ok'">
                  {{ row.gapNum > 0 ? '+' + row.gapNum : row.gapNum }}
                </span>
              </template>
            </el-table-column>
            <el-table-column prop="turnoverRate" label="流动率%" width="100" />
            <el-table-column prop="growthRate" label="增长率%" width="100" />
            <el-table-column prop="reserveRatio" label="储备比" width="90" />
          </el-table>
        </el-tab-pane>

        <el-tab-pane v-if="auth.can('talentpool:manage')" label="分层人才池" name="members">
          <div class="toolbar">
            <el-radio-group v-model="memberLayer" size="small">
              <el-radio-button value="">全部 {{ members.length }}</el-radio-button>
              <el-radio-button value="HIGH">核心 {{ layerCounts.HIGH }}</el-radio-button>
              <el-radio-button value="MID">骨干 {{ layerCounts.MID }}</el-radio-button>
              <el-radio-button value="BASE">储备 {{ layerCounts.BASE }}</el-radio-button>
            </el-radio-group>
            <span class="hint">入池门槛：在职 + 司龄 ≥ 1 年 + 绩效 A/B/S 或 ≥ 80 分 + 潜力 ≥ 70</span>
            <div class="spacer" />
            <el-button v-if="auth.can('talentpool:manage')" :loading="memberLoading" @click="loadMembers">
              刷新
            </el-button>
          </div>

          <el-table v-loading="memberLoading" :data="filteredMembers" stripe>
            <el-table-column prop="employeeName" label="员工" width="90" />
            <el-table-column prop="deptName" label="部门" width="110" show-overflow-tooltip />
            <el-table-column prop="positionName" label="岗位" min-width="120" show-overflow-tooltip />
            <el-table-column prop="positionLevel" label="层级" width="70" />
            <el-table-column label="分层" width="90">
              <template #default="{ row }">
                <el-tag size="small" :type="layerMeta[row.poolLayer]?.type">
                  {{ layerMeta[row.poolLayer]?.label }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="最近绩效" width="100">
              <template #default="{ row }">
                <span>{{ row.perfRating || '—' }}</span>
                <span class="muted"> / {{ row.perfScore ?? '—' }}</span>
              </template>
            </el-table-column>
            <el-table-column label="潜力" width="90">
              <template #default="{ row }">
                <span>{{ row.potentialScore ?? '—' }}</span>
                <span v-if="row.potentialLevel" class="muted"> {{ row.potentialLevel }}</span>
              </template>
            </el-table-column>
            <el-table-column label="司龄" width="70">
              <template #default="{ row }">{{ row.workYears ?? '—' }}</template>
            </el-table-column>
            <el-table-column prop="skillCount" label="技能" width="70" />
            <el-table-column label="继任关系" min-width="150" show-overflow-tooltip>
              <template #default="{ row }">
                <span v-if="row.successionTag">{{ row.successionTag }}</span>
                <span v-else class="muted">不在接班序列</span>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </div>

    <el-dialog v-model="handleVisible" :title="`处置预警 · ${handleForm.name}`" width="460px">
      <el-form label-position="top">
        <el-form-item label="处置结果">
          <el-select v-model="handleForm.status" style="width: 100%">
            <el-option label="跟进中" :value="1" />
            <el-option label="已解除" :value="2" />
            <el-option label="误报" :value="3" />
          </el-select>
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="handleForm.remark" type="textarea" :rows="3" maxlength="200" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="handleVisible = false">取消</el-button>
        <el-button type="primary" @click="submitHandle">提交</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="ruleVisible" :title="ruleEditingId ? '编辑规则' : '新增规则'" width="620px">
      <el-form label-position="top">
        <el-form-item label="规则名称">
          <el-input v-model="ruleForm.ruleName" maxlength="30" />
        </el-form-item>
        <el-form-item label="条件">
          <div class="cond-list">
            <div v-for="(c, i) in ruleForm.conditions" :key="i" class="cond-row">
              <el-select v-model="c.field" style="width: 160px">
                <el-option v-for="f in fieldOptions" :key="f.value" :label="f.label" :value="f.value" />
              </el-select>
              <el-select v-model="c.op" style="width: 90px">
                <el-option v-for="op in opOptions" :key="op" :label="op" :value="op" />
              </el-select>
              <el-input v-model="c.value" style="width: 100px" />
              <el-button link type="danger" @click="ruleForm.conditions.splice(i, 1)">移除</el-button>
            </div>
            <el-button size="small" @click="addCondition">添加条件</el-button>
          </div>
        </el-form-item>
        <el-form-item label="预警等级">
          <el-radio-group v-model="ruleForm.warningLevel">
            <el-radio :value="1">提示</el-radio>
            <el-radio :value="2">警告</el-radio>
            <el-radio :value="3">高危</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="风险分">
              <el-input-number
                v-model="ruleForm.riskScore"
                :min="5"
                :max="100"
                :controls="false"
                style="width: 120px"
              />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="启用">
              <el-switch v-model="ruleForm.enabled" :active-value="1" :inactive-value="0" />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="ruleVisible = false">取消</el-button>
        <el-button type="primary" @click="submitRule">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="poolVisible" title="人才池参数" width="520px">
      <el-form label-position="top">
        <el-form-item label="部门">
          <el-select v-model="poolForm.deptId" style="width: 100%">
            <el-option v-for="d in depts" :key="d.id" :label="d.deptName" :value="d.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="层级">
          <el-radio-group v-model="poolForm.positionLevel">
            <el-radio value="P">专业序列 P</el-radio>
            <el-radio value="M">管理序列 M</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="年流动率%">
              <el-input-number
                v-model="poolForm.turnoverRate"
                :min="0"
                :max="100"
                :precision="1"
                :controls="false"
                style="width: 100%"
              />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="年增长率%">
              <el-input-number
                v-model="poolForm.growthRate"
                :min="0"
                :max="100"
                :precision="1"
                :controls="false"
                style="width: 100%"
              />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="储备比">
          <el-input-number
            v-model="poolForm.reserveRatio"
            :min="0"
            :max="5"
            :precision="1"
            :controls="false"
            style="width: 120px"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="poolVisible = false">取消</el-button>
        <el-button type="primary" @click="submitPool">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="logVisible" :title="logTitle" width="560px">
      <el-table v-loading="logLoading" :data="logRows" size="small">
        <el-table-column prop="createTime" label="时间" width="170" />
        <el-table-column prop="action" label="动作" width="100" />
        <el-table-column label="操作人" width="100">
          <template #default="{ row }">{{ row.operatorId ? `HR#${row.operatorId}` : '—' }}</template>
        </el-table-column>
        <el-table-column label="备注" min-width="150">
          <template #default="{ row }">
            <span>{{ row.remark || '—' }}</span>
          </template>
        </el-table-column>
        <template #empty>
          <div style="padding: 24px 0; color: var(--tp-sub)">暂无处置流水</div>
        </template>
      </el-table>
    </el-dialog>
  </div>
</template>

<style scoped>
.toolbar {
  display: flex;
  align-items: center;
  gap: 10px;
  margin: 4px 0 14px;
}

.spacer {
  flex: 1;
}

.hint {
  font-size: 12px;
  color: var(--tp-sub);
}

.cond {
  color: var(--tp-sub);
  font-size: 12px;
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

.gap-danger {
  color: #dc2626;
  font-weight: 600;
}

.gap-ok {
  color: #16a34a;
}
</style>

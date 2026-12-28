<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  assessRisk,
  createKeyPosition,
  deleteKeyPosition,
  exportCandidates,
  exportRisks,
  generateCandidates,
  getCandidates,
  getCompetencies,
  listCandidateLogs,
  listKeyPositions,
  saveCompetencies,
  updateCandidateStatus,
  type CandidateLogVO,
  type CandidateVO,
  type CompetencyVO,
  type KeyPositionVO,
} from '@/api/succession'
import { listPositions, type Position } from '@/api/archive'
import { getSkillTree } from '@/api/skill'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const loading = ref(false)
const rows = ref<KeyPositionVO[]>([])
const positions = ref<Position[]>([])

const riskMeta: Record<number, { label: string; type: 'danger' | 'warning' | 'success' }> = {
  3: { label: '高危', type: 'danger' },
  2: { label: '中风险', type: 'warning' },
  1: { label: '低风险', type: 'success' },
}

const statusMeta: Record<number, { label: string; type: 'info' | 'success' | 'danger' }> = {
  1: { label: '候选', type: 'info' },
  2: { label: '已确认', type: 'success' },
  3: { label: '已淘汰', type: 'danger' },
}

const readinessLabel: Record<string, string> = {
  IMMEDIATE: '立即可接班',
  ONE_YEAR: '一年内可接班',
  TWO_YEAR: '两年内可接班',
}

const stats = computed(() => ({
  total: rows.value.length,
  high: rows.value.filter((r) => r.riskLevel === 3).length,
  noCandidate: rows.value.filter((r) => r.candidateCount === 0 && (r.confirmedCount || 0) === 0).length,
  confirmed: rows.value.reduce((sum, r) => sum + (r.confirmedCount || 0), 0),
}))

function statusLabel(status: number | null) {
  if (!status) return '—'
  return statusMeta[status]?.label ?? String(status)
}

async function load() {
  loading.value = true
  try {
    rows.value = await listKeyPositions()
  } finally {
    loading.value = false
  }
}

// ---------- 岗位地图（部门 × 管理/专业序列） ----------
const viewTab = ref<'list' | 'map'>('list')

interface MapDept {
  deptId: number
  deptName: string
  M: KeyPositionVO[]
  P: KeyPositionVO[]
  total: number
  high: number
}

const mapRows = computed<MapDept[]>(() => {
  const byDept = new Map<number, MapDept>()
  for (const r of rows.value) {
    const key = r.deptId ?? 0
    let cell = byDept.get(key)
    if (!cell) {
      cell = { deptId: key, deptName: r.deptName || '未分配部门', M: [], P: [], total: 0, high: 0 }
      byDept.set(key, cell)
    }
    const level = (r.positionLevel || '').toUpperCase()
    if (level.startsWith('M')) cell.M.push(r)
    else cell.P.push(r)
  }
  for (const cell of byDept.values()) {
    const all = [...cell.M, ...cell.P]
    cell.total = all.length
    cell.high = all.filter((p) => p.riskLevel === 3).length
    cell.M.sort((a, b) => (b.riskLevel || 0) - (a.riskLevel || 0))
    cell.P.sort((a, b) => (b.riskLevel || 0) - (a.riskLevel || 0))
  }
  return [...byDept.values()].sort((a, b) => a.deptId - b.deptId)
})

// ---------- 新增关键岗位 ----------
const addVisible = ref(false)
const addForm = reactive({ positionId: 0, criticalLevel: 2, minReserve: 2, impactDesc: '' })

async function openAdd() {
  if (!positions.value.length) {
    positions.value = await listPositions()
  }
  addForm.positionId = 0
  addForm.criticalLevel = 2
  addForm.minReserve = 2
  addForm.impactDesc = ''
  addVisible.value = true
}

async function submitAdd() {
  if (!addForm.positionId) {
    ElMessage.warning('请选择岗位')
    return
  }
  await createKeyPosition({ ...addForm })
  ElMessage.success('已加入关键岗位')
  addVisible.value = false
  load()
}

async function remove(row: KeyPositionVO) {
  try {
    await ElMessageBox.confirm(`将「${row.positionName}」移出关键岗位？`, '提示', { type: 'warning' })
  } catch {
    return
  }
  await deleteKeyPosition(row.id)
  ElMessage.success('已移除')
  load()
}

// ---------- 胜任力配置 ----------
const compVisible = ref(false)
const compKp = ref<KeyPositionVO | null>(null)
const compRows = ref<{ skillId: number; skillName: string; requiredLevel: number; weight: number }[]>([])
const allSkills = ref<{ id: number; name: string }[]>([])

async function ensureSkills() {
  if (allSkills.value.length) return
  const tree = await getSkillTree()
  allSkills.value = tree.flatMap((c) => c.skills.map((s) => ({ id: s.id, name: s.name })))
}

async function openCompetency(row: KeyPositionVO) {
  compKp.value = row
  await ensureSkills()
  const list: CompetencyVO[] = await getCompetencies(row.id)
  compRows.value = list.map((c) => ({
    skillId: c.skillId,
    skillName: c.skillName,
    requiredLevel: c.requiredLevel,
    weight: Number(c.weight),
  }))
  compVisible.value = true
}

function addCompRow() {
  const used = new Set(compRows.value.map((r) => r.skillId))
  const candidate = allSkills.value.find((s) => !used.has(s.id))
  if (!candidate) {
    ElMessage.info('技能已全部添加')
    return
  }
  compRows.value.push({ skillId: candidate.id, skillName: candidate.name, requiredLevel: 3, weight: 25 })
}

function onCompSkill(row: { skillId: number; skillName: string }) {
  const hit = allSkills.value.find((s) => s.id === row.skillId)
  if (hit) row.skillName = hit.name
}

async function submitCompetency() {
  if (!compKp.value) return
  await saveCompetencies(
    compKp.value.id,
    compRows.value.map((r) => ({
      skillId: r.skillId,
      requiredLevel: r.requiredLevel,
      weight: r.weight,
    })),
  )
  ElMessage.success('胜任力已保存')
  compVisible.value = false
  load()
}

// ---------- 候选与风险 ----------
const drawerVisible = ref(false)
const currentKp = ref<KeyPositionVO | null>(null)
const candidates = ref<CandidateVO[]>([])
const candLoading = ref(false)

async function openCandidates(row: KeyPositionVO) {
  currentKp.value = row
  drawerVisible.value = true
  await loadCandidates()
}

async function loadCandidates() {
  if (!currentKp.value) return
  candLoading.value = true
  try {
    candidates.value = await getCandidates(currentKp.value.id)
  } finally {
    candLoading.value = false
  }
}

async function doExportCandidates() {
  if (!currentKp.value) return
  await exportCandidates(currentKp.value.id)
}

async function doExportRisks() {
  await exportRisks()
}

async function doGenerate() {
  if (!currentKp.value) return
  candLoading.value = true
  try {
    const res = await generateCandidates(currentKp.value.id)
    ElMessage.success(res.message)
    await loadCandidates()
    load()
  } finally {
    candLoading.value = false
  }
}

async function doAssessRisk() {
  if (!currentKp.value) return
  const res = await assessRisk(currentKp.value.id)
  ElMessage.success(`风险等级：${riskMeta[res.riskLevel]?.label}，空缺风险 ${res.vacancyRisk}`)
  await loadCandidates()
  load()
}

/** 候选状态流转：1 候选 / 2 已确认 / 3 淘汰（必须写原因）。 */
async function changeStatus(row: CandidateVO, status: number) {
  if (!currentKp.value) return
  let remark: string | undefined
  if (status === 3) {
    try {
      const { value } = await ElMessageBox.prompt(
        `淘汰「${row.name}」后，该人不再计入「${currentKp.value.positionName}」的储备，请填写原因：`,
        '淘汰候选人',
        {
          inputPlaceholder: '如：连续两年绩效下滑 / 已提出离职',
          inputPattern: /\S+/,
          inputErrorMessage: '必须填写淘汰原因',
        },
      )
      remark = value
    } catch {
      return
    }
  } else {
    const text =
      status === 2
        ? `确认「${row.name}」为「${currentKp.value.positionName}」的接班人？确认后重新生成候选也不会清除该结论。`
        : `把「${row.name}」恢复为候选状态？`
    try {
      await ElMessageBox.confirm(text, status === 2 ? '确认接班' : '恢复候选')
    } catch {
      return
    }
  }
  await updateCandidateStatus(currentKp.value.id, row.candidateId, status, remark)
  ElMessage.success(`已标记为「${statusLabel(status)}」`)
  await loadCandidates()
  load()
}

const logVisible = ref(false)
const logTitle = ref('')
const logRows = ref<CandidateLogVO[]>([])
const logLoading = ref(false)

async function openLogs(row: CandidateVO) {
  if (!currentKp.value) return
  logTitle.value = `${row.name} · 状态流转记录`
  logRows.value = []
  logVisible.value = true
  logLoading.value = true
  try {
    logRows.value = await listCandidateLogs(currentKp.value.id, row.candidateId)
  } finally {
    logLoading.value = false
  }
}

onMounted(load)
</script>

<template>
  <div class="page">
    <div class="page-eyebrow">Succession</div>
    <h2 class="page-title">梯队规划</h2>
    <p class="page-sub">关键岗位识别 · 继任候选排序 · 储备与空缺风险评估</p>

    <div class="card-grid">
      <div class="tp-card">
        <div class="label">关键岗位</div>
        <div class="value">{{ stats.total }}<span class="unit">个</span></div>
      </div>
      <div class="tp-card">
        <div class="label">高危岗位</div>
        <div class="value danger">{{ stats.high }}<span class="unit">个</span></div>
      </div>
      <div class="tp-card">
        <div class="label">尚无候选池</div>
        <div class="value">{{ stats.noCandidate }}<span class="unit">个</span></div>
      </div>
      <div class="tp-card">
        <div class="label">已确认接班</div>
        <div class="value">{{ stats.confirmed }}<span class="unit">人</span></div>
      </div>
    </div>

    <div class="list-block">
      <div class="toolbar">
        <div class="view-switch">
          <el-radio-group v-model="viewTab" size="small">
            <el-radio-button value="list">清单</el-radio-button>
            <el-radio-button value="map">岗位地图</el-radio-button>
          </el-radio-group>
        </div>
        <div>
          <el-button v-if="auth.can('risk:list')" @click="doExportRisks">导出风险清单</el-button>
          <el-button v-if="auth.can('succession:manage')" type="primary" plain @click="openAdd">
            标记关键岗位
          </el-button>
        </div>
      </div>

      <template v-if="viewTab === 'list'">
        <el-table v-loading="loading" :data="rows" class="flat-table">
          <el-table-column prop="deptName" label="部门" width="110" />
          <el-table-column prop="positionName" label="岗位" min-width="130" />
          <el-table-column prop="positionLevel" label="层级" width="70" />
          <el-table-column prop="incumbentName" label="当前任职" width="100" />
          <el-table-column label="关键度" width="84">
            <template #default="{ row }">
              <el-rate :model-value="row.criticalLevel" disabled :max="3" size="small" />
            </template>
          </el-table-column>
          <el-table-column label="候选/确认/淘汰" width="126">
            <template #default="{ row }">
              <span class="count-pool">{{ row.candidateCount }}</span>
              <span class="count-ok"> / {{ row.confirmedCount || 0 }}</span>
              <span class="count-bad"> / {{ row.rejectedCount || 0 }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="bestScore" label="最高分" width="80">
            <template #default="{ row }">{{ row.bestScore ?? '—' }}</template>
          </el-table-column>
          <el-table-column label="风险" width="80">
            <template #default="{ row }">
              <el-tag v-if="row.riskLevel" size="small" :type="riskMeta[row.riskLevel]?.type">
                {{ riskMeta[row.riskLevel]?.label }}
              </el-tag>
              <span v-else class="muted">未评估</span>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="180">
            <template #default="{ row }">
              <el-button link type="primary" @click="openCandidates(row)">候选池</el-button>
              <el-button v-if="auth.can('succession:manage')" link type="primary" @click="openCompetency(row)">
                胜任力
              </el-button>
              <el-button v-if="auth.can('succession:manage')" link type="danger" @click="remove(row)">
                移除
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </template>

      <div v-else class="map-wrap">
        <div class="map-legend">
          <span><i class="dot risk-3" />高危</span>
          <span><i class="dot risk-2" />中风险</span>
          <span><i class="dot risk-1" />低风险</span>
          <span><i class="dot risk-0" />未评估</span>
          <span class="legend-tip muted">按部门铺开，点击岗位卡片直接进候选池</span>
        </div>
        <table class="map-table">
          <thead>
            <tr>
              <th class="col-dept">部门</th>
              <th>管理序列（M）</th>
              <th>专业序列（P）</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="dept in mapRows" :key="dept.deptId">
              <td class="col-dept">
                <div class="dept-name">{{ dept.deptName }}</div>
                <div class="dept-meta">{{ dept.total }} 个关键岗位 · 高危 {{ dept.high }}</div>
              </td>
              <td>
                <div
                  v-for="p in dept.M"
                  :key="p.id"
                  class="kp-chip"
                  :class="'risk-' + (p.riskLevel || 0)"
                  @click="openCandidates(p)"
                >
                  <span class="kp-name">{{ p.positionName }}</span>
                  <span class="kp-meta">
                    候选 {{ p.candidateCount }}
                    <em>确认 {{ p.confirmedCount || 0 }}</em>
                    <em v-if="p.rejectedCount">淘汰 {{ p.rejectedCount }}</em>
                  </span>
                </div>
                <div v-if="!dept.M.length" class="empty-cell">无管理序列关键岗位</div>
              </td>
              <td>
                <div
                  v-for="p in dept.P"
                  :key="p.id"
                  class="kp-chip"
                  :class="'risk-' + (p.riskLevel || 0)"
                  @click="openCandidates(p)"
                >
                  <span class="kp-name">{{ p.positionName }}</span>
                  <span class="kp-meta">
                    候选 {{ p.candidateCount }}
                    <em>确认 {{ p.confirmedCount || 0 }}</em>
                    <em v-if="p.rejectedCount">淘汰 {{ p.rejectedCount }}</em>
                  </span>
                </div>
                <div v-if="!dept.P.length" class="empty-cell">无专业序列关键岗位</div>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>

    <el-dialog v-model="addVisible" title="标记关键岗位" width="520px">
      <el-form label-position="top">
        <el-form-item label="岗位">
          <el-select v-model="addForm.positionId" filterable style="width: 100%">
            <el-option v-for="p in positions" :key="p.id" :label="p.positionName" :value="p.id" />
          </el-select>
        </el-form-item>
        <el-row :gutter="16">
          <el-col :span="14">
            <el-form-item label="关键度">
              <el-radio-group v-model="addForm.criticalLevel">
                <el-radio :value="1">低</el-radio>
                <el-radio :value="2">中</el-radio>
                <el-radio :value="3">高</el-radio>
              </el-radio-group>
            </el-form-item>
          </el-col>
          <el-col :span="10">
            <el-form-item label="储备要求">
              <el-input-number
                v-model="addForm.minReserve"
                :min="1"
                :max="10"
                :controls="false"
                style="width: 90px"
              />
              <span class="hint">人</span>
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="影响说明">
          <el-input v-model="addForm.impactDesc" type="textarea" :rows="2" maxlength="200" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="addVisible = false">取消</el-button>
        <el-button type="primary" @click="submitAdd">确定</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="compVisible" :title="`${compKp?.positionName || ''} · 胜任力要求`" width="640px">
      <el-alert
        type="info"
        :closable="false"
        title="候选人技能匹配度 = Σ(权重 × min(1, 现有等级/要求等级)) / Σ权重"
        style="margin-bottom: 12px"
      />
      <el-table :data="compRows" size="small">
        <el-table-column label="技能" min-width="180">
          <template #default="{ row }">
            <el-select v-model="row.skillId" filterable style="width: 100%" @change="onCompSkill(row)">
              <el-option v-for="s in allSkills" :key="s.id" :label="s.name" :value="s.id" />
            </el-select>
          </template>
        </el-table-column>
        <el-table-column label="要求等级" width="130">
          <template #default="{ row }">
            <el-select v-model="row.requiredLevel">
              <el-option v-for="l in [1, 2, 3, 4, 5]" :key="l" :label="`${l} 级`" :value="l" />
            </el-select>
          </template>
        </el-table-column>
        <el-table-column label="权重" width="130">
          <template #default="{ row }">
            <el-input-number v-model="row.weight" :min="1" :max="100" :controls="false" style="width: 100%" />
          </template>
        </el-table-column>
        <el-table-column width="70">
          <template #default="{ $index }">
            <el-button link type="danger" @click="compRows.splice($index, 1)">移除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div class="dialog-actions">
        <el-button @click="addCompRow">添加技能</el-button>
      </div>
      <template #footer>
        <el-button @click="compVisible = false">取消</el-button>
        <el-button type="primary" @click="submitCompetency">保存</el-button>
      </template>
    </el-dialog>

    <el-drawer v-model="drawerVisible" :title="`${currentKp?.positionName || ''} · 继任候选池`" size="920px">
      <div class="drawer-bar">
        <span class="hint">得分 = 技能匹配 40% + 绩效 30% + 潜力 30%；淘汰需填原因并留流水</span>
        <div>
          <el-button @click="doExportCandidates">导出名单</el-button>
          <el-button v-if="auth.can('succession:manage')" :loading="candLoading" @click="doGenerate">
            生成候选
          </el-button>
          <el-button v-if="auth.can('succession:manage')" type="primary" plain @click="doAssessRisk">
            评估风险
          </el-button>
        </div>
      </div>

      <el-table v-loading="candLoading" :data="candidates" size="small" stripe>
        <el-table-column prop="rankNo" label="#" width="46" />
        <el-table-column prop="name" label="姓名" width="90" />
        <el-table-column prop="positionName" label="现任岗位" min-width="120" />
        <el-table-column prop="matchScore" label="匹配" width="70" />
        <el-table-column prop="perfScore" label="绩效" width="70" />
        <el-table-column prop="potentialScore" label="潜力" width="70" />
        <el-table-column label="总分" width="80">
          <template #default="{ row }">
            <b class="total">{{ row.totalScore }}</b>
          </template>
        </el-table-column>
        <el-table-column label="就绪度" width="106">
          <template #default="{ row }">
            <el-tag
              size="small"
              :type="row.readiness === 'IMMEDIATE' ? 'success' : row.readiness === 'ONE_YEAR' ? 'warning' : 'info'"
            >
              {{ readinessLabel[row.readiness] }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="88">
          <template #default="{ row }">
            <el-tag size="small" :type="statusMeta[row.status || 1]?.type">
              {{ statusLabel(row.status) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="reason" label="评估依据" min-width="200" show-overflow-tooltip />
        <el-table-column label="操作" width="200" fixed="right">
          <template #default="{ row }">
            <template v-if="auth.can('succession:manage')">
              <el-button
                v-if="(row.status || 1) === 1"
                link
                type="success"
                @click="changeStatus(row, 2)"
              >
                确认
              </el-button>
              <el-button
                v-else-if="row.status === 2"
                link
                type="info"
                @click="changeStatus(row, 1)"
              >
                取消确认
              </el-button>
              <el-button v-else link type="primary" @click="changeStatus(row, 1)">恢复候选</el-button>
              <el-button v-if="row.status !== 3" link type="danger" @click="changeStatus(row, 3)">
                淘汰
              </el-button>
            </template>
            <el-button link @click="openLogs(row)">流水</el-button>
          </template>
        </el-table-column>
        <template #empty>
          <div style="padding: 32px 0; color: var(--tp-sub)">尚未生成候选，点击右上角「生成候选」</div>
        </template>
      </el-table>
    </el-drawer>

    <el-dialog v-model="logVisible" :title="logTitle" width="620px">
      <el-table v-loading="logLoading" :data="logRows" size="small">
        <el-table-column prop="action" label="动作" width="100" />
        <el-table-column label="变化" width="150">
          <template #default="{ row }">
            {{ statusLabel(row.fromStatus) }} → {{ statusLabel(row.toStatus) }}
          </template>
        </el-table-column>
        <el-table-column prop="remark" label="原因/备注" min-width="180" show-overflow-tooltip>
          <template #default="{ row }">{{ row.remark || '—' }}</template>
        </el-table-column>
        <el-table-column prop="operatorId" label="操作人" width="80">
          <template #default="{ row }">HR#{{ row.operatorId }}</template>
        </el-table-column>
        <el-table-column prop="createTime" label="时间" width="160" />
        <template #empty>
          <div style="padding: 24px 0; color: var(--tp-sub)">暂无流转记录</div>
        </template>
      </el-table>
    </el-dialog>
  </div>
</template>

<style scoped>
.unit {
  font-size: 12px;
  color: var(--tp-sub);
  margin-left: 4px;
  font-weight: 400;
}

.danger {
  color: #dc2626;
}

.toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}

.section-title {
  font-size: 14px;
  font-weight: 600;
}

.muted {
  color: var(--tp-sub);
}

.hint {
  font-size: 12px;
  color: var(--tp-sub);
  margin-left: 6px;
}

.dialog-actions {
  margin-top: 12px;
}

.drawer-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 14px;
}

.total {
  color: var(--tp-primary);
}

.count-pool {
  color: var(--tp-primary);
  font-weight: 600;
}

.count-ok {
  color: #16a34a;
}

.count-bad {
  color: #94a3b8;
}

/* ---------- 岗位地图 ---------- */
.view-switch {
  display: flex;
  align-items: center;
  gap: 14px;
}

.map-wrap {
  padding-top: 4px;
}

.map-legend {
  display: flex;
  align-items: center;
  gap: 16px;
  font-size: 12px;
  color: var(--tp-sub);
  margin-bottom: 10px;
}

.map-legend span {
  display: inline-flex;
  align-items: center;
  gap: 5px;
}

.legend-tip {
  margin-left: auto;
}

.dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  display: inline-block;
}

.dot.risk-3 {
  background: #dc2626;
}

.dot.risk-2 {
  background: #f59e0b;
}

.dot.risk-1 {
  background: #16a34a;
}

.dot.risk-0 {
  background: #cbd5e1;
}

.map-table {
  width: 100%;
  border-collapse: collapse;
  table-layout: fixed;
}

.map-table th,
.map-table td {
  border-bottom: 1px solid var(--tp-line, #eef1f5);
  padding: 10px 12px;
  vertical-align: top;
  text-align: left;
}

.map-table thead th {
  font-size: 12px;
  font-weight: 600;
  color: var(--tp-sub);
  padding-bottom: 8px;
}

.map-table .col-dept {
  width: 150px;
}

.dept-name {
  font-size: 13px;
  font-weight: 600;
}

.dept-meta {
  font-size: 12px;
  color: var(--tp-sub);
  margin-top: 2px;
}

.kp-chip {
  border-left: 3px solid #cbd5e1;
  background: #f8fafc;
  border-radius: 4px;
  padding: 6px 10px;
  margin-bottom: 6px;
  cursor: pointer;
  transition: background 0.15s;
}

.kp-chip:hover {
  background: #eef4ff;
}

.kp-chip.risk-3 {
  border-left-color: #dc2626;
}

.kp-chip.risk-2 {
  border-left-color: #f59e0b;
}

.kp-chip.risk-1 {
  border-left-color: #16a34a;
}

.kp-name {
  display: block;
  font-size: 13px;
  line-height: 1.4;
}

.kp-meta {
  display: block;
  font-size: 12px;
  color: var(--tp-sub);
  margin-top: 2px;
}

.kp-meta em {
  font-style: normal;
  margin-left: 6px;
}

.empty-cell {
  color: var(--tp-sub);
  font-size: 12px;
  padding: 4px 0;
}
</style>

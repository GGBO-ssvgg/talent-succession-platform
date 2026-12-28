<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import {
  createAgentTool,
  getAgentToolPermissions,
  getAgentToolStats,
  listAgentCallLogs,
  listAgentTools,
  saveAgentToolPermissions,
  updateAgentTool,
  type AgentCallLogVO,
  type AgentToolForm,
  type AgentToolStats,
  type AgentToolVO,
  type RolePermissionVO,
} from '@/api/systemExt'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const activeTab = ref('tools')

const moduleMap: Record<string, string> = {
  archive: '档案底座',
  succession: '梯队风险',
  training: '培训培育',
  promotion: '晋升决策',
  analytics: '分析指标',
  system: '系统平台',
}
const moduleOptions = Object.entries(moduleMap).map(([value, label]) => ({ value, label }))

const stats = ref<AgentToolStats>({
  toolCount: 0,
  enabledCount: 0,
  readOnlyCount: 0,
  callCount: 0,
  successCount: 0,
  successRate: 0,
  avgCostMs: 0,
  topTool: '-',
})

const statCards = computed(() => [
  { label: '工具总数', value: stats.value.toolCount, unit: '个' },
  { label: '启用工具', value: stats.value.enabledCount, unit: '个' },
  { label: '累计调用', value: stats.value.callCount, unit: '次' },
  { label: '调用成功率', value: stats.value.successRate, unit: '%' },
])

const canManage = computed(() => auth.can('agent:tool:manage'))
const canAudit = computed(() => auth.can('agent:audit:view'))

// ---------- 工具台账 ----------
const toolsLoading = ref(false)
const tools = ref<AgentToolVO[]>([])
const toolQuery = reactive({ keyword: '', module: '' })

async function fetchTools() {
  toolsLoading.value = true
  try {
    tools.value = await listAgentTools({
      keyword: toolQuery.keyword || undefined,
      module: toolQuery.module || undefined,
    })
  } finally {
    toolsLoading.value = false
  }
}

const toolDialog = ref(false)
const toolSaving = ref(false)
const editingToolId = ref<number | null>(null)
const toolForm = reactive<AgentToolForm>({
  toolName: '',
  toolDesc: '',
  module: 'analytics',
  ownerBatch: '',
  paramsSchema: '{\n  "type": "object",\n  "properties": {}\n}',
  requiredPerm: '',
  readOnly: 1,
  timeoutSec: 10,
  status: 1,
})

function openCreateTool() {
  editingToolId.value = null
  Object.assign(toolForm, {
    toolName: '',
    toolDesc: '',
    module: 'analytics',
    ownerBatch: '',
    paramsSchema: '{\n  "type": "object",\n  "properties": {}\n}',
    requiredPerm: '',
    readOnly: 1,
    timeoutSec: 10,
    status: 1,
  })
  toolDialog.value = true
}

function openEditTool(row: AgentToolVO) {
  editingToolId.value = row.id
  Object.assign(toolForm, {
    toolName: row.toolName,
    toolDesc: row.toolDesc,
    module: row.module,
    ownerBatch: row.ownerBatch,
    paramsSchema: row.paramsSchema || '{}',
    requiredPerm: row.requiredPerm,
    readOnly: row.readOnly,
    timeoutSec: row.timeoutSec,
    status: row.status,
  })
  toolDialog.value = true
}

async function saveToolData() {
  if (!toolForm.toolName.trim()) {
    ElMessage.warning('请填写工具名')
    return
  }
  try {
    JSON.parse(toolForm.paramsSchema || '{}')
  } catch {
    ElMessage.warning('参数 Schema 不是合法 JSON')
    return
  }
  toolSaving.value = true
  try {
    if (editingToolId.value) {
      await updateAgentTool(editingToolId.value, { ...toolForm })
      ElMessage.success('工具定义已更新')
    } else {
      await createAgentTool({ ...toolForm })
      ElMessage.success('工具定义已创建')
    }
    toolDialog.value = false
    await Promise.all([fetchTools(), fetchStats()])
  } finally {
    toolSaving.value = false
  }
}

// ---------- 权限矩阵 ----------
const permissionsLoading = ref(false)
const rolePermissions = ref<RolePermissionVO[]>([])
const selectedRoleId = ref<number | null>(null)
const selectedToolIds = ref<number[]>([])
const savingPermission = ref(false)

const selectedRole = computed(() =>
  rolePermissions.value.find((role) => role.roleId === selectedRoleId.value),
)

const toolsByModule = computed(() => {
  const map = new Map<string, AgentToolVO[]>()
  for (const tool of tools.value) {
    const list = map.get(tool.module) || []
    list.push(tool)
    map.set(tool.module, list)
  }
  return Array.from(map.entries()).map(([module, list]) => ({
    module,
    label: moduleMap[module] || module,
    tools: list,
  }))
})

async function fetchPermissions() {
  permissionsLoading.value = true
  try {
    rolePermissions.value = await getAgentToolPermissions()
    if (!selectedRoleId.value && rolePermissions.value.length) {
      selectRole(rolePermissions.value[0].roleId)
    }
  } finally {
    permissionsLoading.value = false
  }
}

function selectRole(roleId: number) {
  selectedRoleId.value = roleId
  selectedToolIds.value = [...(selectedRole.value?.toolIds || [])]
}

async function savePermissions() {
  if (!selectedRoleId.value) return
  savingPermission.value = true
  try {
    await saveAgentToolPermissions(selectedRoleId.value, selectedToolIds.value)
    ElMessage.success('角色工具权限已保存')
    await fetchPermissions()
  } finally {
    savingPermission.value = false
  }
}

// ---------- 调用审计 ----------
const auditLoading = ref(false)
const auditRows = ref<AgentCallLogVO[]>([])
const auditTotal = ref(0)
const auditQuery = reactive({
  pageNo: 1,
  pageSize: 10,
  toolName: '',
  success: null as number | null,
})

async function fetchAudit() {
  if (!canAudit.value) return
  auditLoading.value = true
  try {
    const res = await listAgentCallLogs({
      pageNo: auditQuery.pageNo,
      pageSize: auditQuery.pageSize,
      toolName: auditQuery.toolName || undefined,
      success: auditQuery.success,
    })
    auditRows.value = res.records
    auditTotal.value = res.total
  } finally {
    auditLoading.value = false
  }
}

function searchAudit() {
  auditQuery.pageNo = 1
  fetchAudit()
}

async function fetchStats() {
  stats.value = await getAgentToolStats()
}

watch(activeTab, (tab) => {
  if (tab === 'audit' && !auditRows.value.length) {
    fetchAudit()
  }
})

onMounted(async () => {
  await Promise.all([fetchTools(), fetchPermissions(), fetchStats()])
})
</script>

<template>
  <div class="page">
    <div class="page-eyebrow">Agent Governance</div>
    <h2 class="page-title">Agent 工具与审计</h2>
    <p class="page-sub">
      工具定义、角色权限矩阵、调用日志与成功率。工具名与 Agent 运行时注册表一一对应，权限在后端与运行时双重校验。
    </p>

    <div class="stat-grid">
      <div v-for="s in statCards" :key="s.label" class="stat-card">
        <div class="stat-label">{{ s.label }}</div>
        <div class="stat-value">{{ s.value }}<span class="unit">{{ s.unit }}</span></div>
      </div>
    </div>

    <el-tabs v-model="activeTab" class="tp-tabs">
      <el-tab-pane label="工具台账" name="tools">
        <div class="toolbar">
          <div class="filters">
            <el-input
              v-model="toolQuery.keyword"
              placeholder="工具名 / 描述"
              clearable
              style="width: 180px"
              @keyup.enter="fetchTools"
            />
            <el-select v-model="toolQuery.module" placeholder="全部模块" clearable style="width: 140px">
              <el-option v-for="m in moduleOptions" :key="m.value" :label="m.label" :value="m.value" />
            </el-select>
            <el-button type="primary" @click="fetchTools">查询</el-button>
          </div>
          <div class="actions">
            <span class="cell-sub">平均耗时 {{ stats.avgCostMs }} ms · 高频工具 {{ stats.topTool }}</span>
            <el-button v-if="canManage" type="primary" @click="openCreateTool">新增工具</el-button>
          </div>
        </div>

        <el-table v-loading="toolsLoading" :data="tools" class="flat-table" style="width: 100%">
          <el-table-column label="工具" min-width="230">
            <template #default="{ row }">
              <div class="cell-main mono">{{ row.toolName }}</div>
              <div class="cell-sub">{{ row.toolDesc || '无描述' }}</div>
            </template>
          </el-table-column>
          <el-table-column label="模块" width="104">
            <template #default="{ row }">{{ moduleMap[row.module] || row.module }}</template>
          </el-table-column>
          <el-table-column label="所需权限" min-width="150">
            <template #default="{ row }">
              <span class="mono">{{ row.requiredPerm || '无需权限' }}</span>
            </template>
          </el-table-column>
          <el-table-column label="只读 / 超时" width="110">
            <template #default="{ row }">
              <el-tag size="small" :type="row.readOnly === 1 ? 'success' : 'warning'">
                {{ row.readOnly === 1 ? '只读' : '可写' }}
              </el-tag>
              <div class="cell-sub">{{ row.timeoutSec }}s</div>
            </template>
          </el-table-column>
          <el-table-column label="角色覆盖" width="88">
            <template #default="{ row }">{{ row.allowedRoleCount }} 角色</template>
          </el-table-column>
          <el-table-column label="状态" width="76">
            <template #default="{ row }">
              <el-tag size="small" :type="row.status === 1 ? 'success' : 'info'">
                {{ row.status === 1 ? '启用' : '停用' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="74" align="right">
            <template #default="{ row }">
              <el-button v-if="canManage" link type="primary" @click="openEditTool(row)">编辑</el-button>
              <span v-else class="cell-sub">只读</span>
            </template>
          </el-table-column>
          <template #empty>
            <div style="padding: 32px 0; color: var(--tp-sub)">暂无工具定义</div>
          </template>
        </el-table>
      </el-tab-pane>

      <el-tab-pane label="角色权限矩阵" name="permissions">
        <div v-loading="permissionsLoading" class="matrix">
          <div class="role-list">
            <button
              v-for="role in rolePermissions"
              :key="role.roleId"
              :class="['role-card', { active: role.roleId === selectedRoleId }]"
              @click="selectRole(role.roleId)"
            >
              <div class="role-name">{{ role.roleName }}</div>
              <div class="cell-sub">{{ role.roleCode }} · {{ role.toolIds.length }} 个工具</div>
            </button>
          </div>

          <div class="role-detail">
            <div class="detail-head">
              <div>
                <div class="cell-main">{{ selectedRole?.roleName || '选择角色' }}</div>
                <div class="cell-sub">勾选后仅该角色可调用对应工具；未勾选工具由后端权限码再次拦截。</div>
              </div>
              <el-button v-if="canManage" type="primary" :loading="savingPermission" @click="savePermissions">
                保存矩阵
              </el-button>
            </div>

            <div v-for="group in toolsByModule" :key="group.module" class="tool-group">
              <div class="group-title">{{ group.label }}（{{ group.tools.length }}）</div>
              <el-checkbox-group v-model="selectedToolIds" class="tool-checks">
                <el-checkbox v-for="tool in group.tools" :key="tool.id" :value="tool.id">
                  <span class="mono">{{ tool.toolName }}</span>
                </el-checkbox>
              </el-checkbox-group>
            </div>
          </div>
        </div>
      </el-tab-pane>

      <el-tab-pane v-if="canAudit" label="调用审计" name="audit">
        <div class="toolbar">
          <div class="filters">
            <el-input
              v-model="auditQuery.toolName"
              placeholder="工具名"
              clearable
              style="width: 170px"
              @keyup.enter="searchAudit"
            />
            <el-select v-model="auditQuery.success" placeholder="全部结果" clearable style="width: 120px">
              <el-option label="成功" :value="1" />
              <el-option label="失败" :value="0" />
            </el-select>
            <el-button type="primary" @click="searchAudit">查询</el-button>
          </div>
          <div class="actions">
            <span class="cell-sub">
              成功 {{ stats.successCount }} / 共 {{ stats.callCount }} 次 · 平均 {{ stats.avgCostMs }} ms
            </span>
          </div>
        </div>

        <el-table v-loading="auditLoading" :data="auditRows" class="flat-table" style="width: 100%">
          <el-table-column type="expand">
            <template #default="{ row }">
              <div class="audit-expand">
                <div class="audit-block">
                  <div class="block-label">调用参数</div>
                  <pre class="json-block">{{ row.args || '{}' }}</pre>
                </div>
                <div class="audit-block">
                  <div class="block-label">结果摘要</div>
                  <pre class="json-block">{{ row.resultSummary || '无' }}</pre>
                </div>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="时间" width="138">
            <template #default="{ row }">{{ (row.createTime || '').slice(0, 16).replace('T', ' ') }}</template>
          </el-table-column>
          <el-table-column label="工具" min-width="170">
            <template #default="{ row }">
              <div class="cell-main mono">{{ row.toolName }}</div>
              <div class="cell-sub">{{ row.agentKey || 'supervisor' }} · {{ row.sessionId || '无会话' }}</div>
            </template>
          </el-table-column>
          <el-table-column label="结果" width="78">
            <template #default="{ row }">
              <el-tag size="small" :type="row.success === 1 ? 'success' : 'danger'">
                {{ row.success === 1 ? '成功' : '失败' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="耗时" width="74">
            <template #default="{ row }">{{ row.costMs ?? 0 }} ms</template>
          </el-table-column>
          <el-table-column label="调用人" width="88">
            <template #default="{ row }">#{{ row.userId ?? '-' }}</template>
          </el-table-column>
          <el-table-column label="异常信息" min-width="160">
            <template #default="{ row }">
              <span class="cell-sub">{{ row.errorMsg || '-' }}</span>
            </template>
          </el-table-column>
          <template #empty>
            <div style="padding: 32px 0; color: var(--tp-sub)">暂无调用记录</div>
          </template>
        </el-table>

        <div class="pager">
          <el-pagination
            v-model:current-page="auditQuery.pageNo"
            v-model:page-size="auditQuery.pageSize"
            :total="auditTotal"
            :page-sizes="[10, 20, 50]"
            layout="total, sizes, prev, pager, next"
            background
            @size-change="searchAudit"
            @current-change="fetchAudit"
          />
        </div>
      </el-tab-pane>
    </el-tabs>

    <el-dialog
      v-model="toolDialog"
      :title="editingToolId ? '编辑工具定义' : '新增工具定义'"
      width="680px"
      destroy-on-close
    >
      <el-form label-position="top">
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="工具名（与运行时一致）">
              <el-input v-model="toolForm.toolName" placeholder="如 get_metric_definition" />
            </el-form-item>
          </el-col>
          <el-col :span="6">
            <el-form-item label="所属模块">
              <el-select v-model="toolForm.module" style="width: 100%">
                <el-option v-for="m in moduleOptions" :key="m.value" :label="m.label" :value="m.value" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="6">
            <el-form-item label="归属模块">
              <el-input v-model="toolForm.ownerBatch" placeholder="如 数据底座" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="工具描述">
              <el-input v-model="toolForm.toolDesc" type="textarea" :rows="2" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="所需权限码（逗号分隔）">
              <el-input v-model="toolForm.requiredPerm" placeholder="metric:list,agent:tool:list" />
            </el-form-item>
          </el-col>
          <el-col :span="4">
            <el-form-item label="读写">
              <el-select v-model="toolForm.readOnly" style="width: 100%">
                <el-option label="只读" :value="1" />
                <el-option label="可写" :value="0" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="4">
            <el-form-item label="超时(s)">
              <el-input-number v-model="toolForm.timeoutSec" :min="1" :max="120" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="4">
            <el-form-item label="状态">
              <el-select v-model="toolForm.status" style="width: 100%">
                <el-option label="启用" :value="1" />
                <el-option label="停用" :value="0" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="参数 JSON Schema">
              <el-input
                v-model="toolForm.paramsSchema"
                type="textarea"
                :rows="7"
                class="mono-input"
              />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="toolDialog = false">取消</el-button>
        <el-button type="primary" :loading="toolSaving" @click="saveToolData">保存</el-button>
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

.mono {
  font-family: 'JetBrains Mono', Consolas, monospace;
  font-size: 12px;
}

.matrix {
  display: grid;
  grid-template-columns: 220px 1fr;
  gap: 16px;
}

.role-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.role-card {
  text-align: left;
  border: 1px solid var(--tp-line);
  background: #fff;
  border-radius: 8px;
  padding: 11px 13px;
  cursor: pointer;
  transition: all 0.15s;
}

.role-card:hover {
  border-color: #c8d8f0;
}

.role-card.active {
  border-color: var(--tp-primary);
  background: var(--tp-primary-soft);
}

.role-name {
  font-size: 13px;
  font-weight: 600;
  color: var(--tp-ink);
}

.role-detail {
  background: #fff;
  border: 1px solid var(--tp-line);
  border-radius: 8px;
  padding: 16px 18px;
}

.detail-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  padding-bottom: 12px;
  border-bottom: 1px solid var(--tp-line);
}

.tool-group {
  margin-top: 14px;
}

.group-title {
  font-size: 11px;
  font-weight: 650;
  color: #8a8f99;
  letter-spacing: 0.06em;
  margin-bottom: 6px;
}

.tool-checks {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 2px 12px;
}

.audit-expand {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 14px;
  padding: 8px 18px 14px;
}

.block-label {
  font-size: 11px;
  color: var(--tp-sub);
  margin-bottom: 4px;
}

.json-block {
  margin: 0;
  max-height: 150px;
  overflow: auto;
  font-size: 11.5px;
  line-height: 1.5;
  background: #f7f9fc;
  border: 1px solid var(--tp-line);
  border-radius: 6px;
  padding: 8px 10px;
  white-space: pre-wrap;
  word-break: break-all;
}

.mono-input :deep(textarea) {
  font-family: 'JetBrains Mono', Consolas, monospace;
  font-size: 12px;
}

.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}
</style>

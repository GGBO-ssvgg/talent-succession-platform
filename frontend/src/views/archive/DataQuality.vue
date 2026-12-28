<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  fixQualityIssue,
  getQualitySummary,
  ignoreQualityIssue,
  listQualityIssues,
  listQualityRules,
  saveQualityRule,
  scanQuality,
  type QualityIssue,
  type QualityRule,
  type QualitySummary,
} from '@/api/archiveExt'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const rules = ref<QualityRule[]>([])
const issues = ref<QualityIssue[]>([])
const total = ref(0)
const summary = ref<QualitySummary>({
  score: 100,
  total: 0,
  open: 0,
  fixed: 0,
  ignored: 0,
  severe: 0,
  warning: 0,
  info: 0,
})
const loading = ref(false)
const scanning = ref(false)

const query = reactive({
  pageNo: 1,
  pageSize: 10,
  keyword: '',
  status: null as number | null,
  severity: null as number | null,
  ruleId: null as number | null,
})

const statusMap: Record<number, { label: string; type: 'info' | 'warning' | 'success' }> = {
  0: { label: '待修复', type: 'warning' },
  1: { label: '已修复', type: 'success' },
  2: { label: '已忽略', type: 'info' },
}

const severityMap: Record<number, { label: string; type: 'danger' | 'warning' | 'info' }> = {
  3: { label: '严重', type: 'danger' },
  2: { label: '警告', type: 'warning' },
  1: { label: '提示', type: 'info' },
}

const canManage = computed(() => auth.can('quality:manage'))

const scoreClass = computed(() => (summary.value.score >= 90 ? 'good' : summary.value.score >= 70 ? 'warn' : 'bad'))

const statCards = computed(() => [
  { label: '质量分', value: summary.value.score, unit: '分', cls: scoreClass.value },
  { label: '待修复', value: summary.value.open, unit: '条', cls: 'warn' },
  { label: '严重异常', value: summary.value.severe, unit: '条', cls: 'bad' },
  { label: '累计异常', value: summary.value.total, unit: '条', cls: '' },
])

async function fetchRules() {
  rules.value = await listQualityRules()
}

async function fetchSummary() {
  summary.value = await getQualitySummary()
}

async function fetchIssues() {
  loading.value = true
  try {
    const res = await listQualityIssues({
      pageNo: query.pageNo,
      pageSize: query.pageSize,
      keyword: query.keyword || undefined,
      status: query.status,
      severity: query.severity,
      ruleId: query.ruleId,
    })
    issues.value = res.records
    total.value = res.total
  } finally {
    loading.value = false
  }
}

async function fetchAll() {
  await Promise.all([fetchRules(), fetchSummary(), fetchIssues()])
}

async function doScan() {
  scanning.value = true
  try {
    const res = await scanQuality()
    ElMessage.success(
      `扫描完成：${res.rules} 条规则，新增 ${res.created} 条异常${res.skipped ? `，跳过 ${res.skipped} 条` : ''}`,
    )
    query.pageNo = 1
    await Promise.all([fetchSummary(), fetchIssues()])
  } finally {
    scanning.value = false
  }
}

async function doFix(row: QualityIssue) {
  await fixQualityIssue(row.id)
  ElMessage.success('已标记修复')
  await Promise.all([fetchSummary(), fetchIssues()])
}

async function doIgnore(row: QualityIssue) {
  await ignoreQualityIssue(row.id)
  ElMessage.success('已忽略该问题')
  await Promise.all([fetchSummary(), fetchIssues()])
}

function search() {
  query.pageNo = 1
  fetchIssues()
}

function resetQuery() {
  query.keyword = ''
  query.status = null
  query.severity = null
  query.ruleId = null
  query.pageNo = 1
  fetchIssues()
}

const ruleDialog = ref(false)
const savingRule = ref(false)
const ruleForm = reactive<Partial<QualityRule>>({
  ruleCode: '',
  ruleName: '',
  targetTable: 'employee',
  targetField: 'phone',
  ruleType: 'NOT_NULL',
  ruleExpr: '',
  severity: 2,
  enabled: 1,
  remark: '',
})

function openRuleDialog() {
  Object.assign(ruleForm, {
    id: undefined,
    ruleCode: '',
    ruleName: '',
    targetTable: 'employee',
    targetField: 'phone',
    ruleType: 'NOT_NULL',
    ruleExpr: '',
    severity: 2,
    enabled: 1,
    remark: '',
  })
  ruleDialog.value = true
}

async function saveRuleForm() {
  if (!ruleForm.ruleCode || !ruleForm.ruleName) {
    ElMessage.warning('规则编码与名称不能为空')
    return
  }
  savingRule.value = true
  try {
    await saveQualityRule(ruleForm)
    ElMessage.success('规则已保存')
    ruleDialog.value = false
    await fetchRules()
  } finally {
    savingRule.value = false
  }
}

onMounted(fetchAll)
</script>

<template>
  <div class="page">
    <div class="page-eyebrow">Data Quality</div>
    <h2 class="page-title">数据质量中心</h2>
    <p class="page-sub">规则配置 → 全量扫描 → 异常清单 → 修复 / 忽略，让档案数据可度量。</p>

    <div class="stat-grid">
      <div v-for="s in statCards" :key="s.label" class="stat-card">
        <div class="stat-label">{{ s.label }}</div>
        <div :class="['stat-value', s.cls]">
          {{ s.value }}<span class="unit">{{ s.unit }}</span>
        </div>
      </div>
    </div>

    <div class="panel">
      <div class="panel-head">
        <span>校验规则</span>
        <div class="panel-head-ops">
          <span class="panel-sub">{{ rules.length }} 条规则 · 启用 {{ rules.filter((r) => r.enabled === 1).length }} 条</span>
          <el-button v-if="canManage" size="small" type="primary" @click="openRuleDialog">新增规则</el-button>
        </div>
      </div>
      <el-table :data="rules" class="flat-table" style="width: 100%">
        <el-table-column prop="ruleCode" label="规则编码" min-width="150" />
        <el-table-column prop="ruleName" label="规则名称" min-width="180" show-overflow-tooltip />
        <el-table-column label="校验对象" width="190">
          <template #default="{ row }">
            <span class="mono">{{ row.targetTable }}.{{ row.targetField }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="ruleType" label="类型" width="96" />
        <el-table-column label="级别" width="82">
          <template #default="{ row }">
            <el-tag size="small" :type="severityMap[row.severity]?.type || 'info'">
              {{ severityMap[row.severity]?.label || '提示' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="72">
          <template #default="{ row }">
            <el-tag size="small" :type="row.enabled === 1 ? 'success' : 'info'">
              {{ row.enabled === 1 ? '启用' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="remark" label="说明" min-width="150" show-overflow-tooltip />
      </el-table>
    </div>

    <div class="toolbar">
      <div class="filters">
        <el-input
          v-model="query.keyword"
          placeholder="异常描述关键字"
          clearable
          style="width: 180px"
          @keyup.enter="search"
        />
        <el-select v-model="query.ruleId" placeholder="全部规则" clearable style="width: 170px">
          <el-option v-for="r in rules" :key="r.id" :label="r.ruleName" :value="r.id" />
        </el-select>
        <el-select v-model="query.severity" placeholder="全部级别" clearable style="width: 110px">
          <el-option v-for="(s, key) in severityMap" :key="key" :label="s.label" :value="Number(key)" />
        </el-select>
        <el-select v-model="query.status" placeholder="全部状态" clearable style="width: 110px">
          <el-option v-for="(s, key) in statusMap" :key="key" :label="s.label" :value="Number(key)" />
        </el-select>
        <el-button type="primary" @click="search">查询</el-button>
        <el-button @click="resetQuery">重置</el-button>
      </div>
      <div class="actions">
        <el-button v-if="canManage" type="primary" :loading="scanning" @click="doScan">立即扫描</el-button>
      </div>
    </div>

    <el-table v-loading="loading" :data="issues" class="flat-table" style="width: 100%">
      <el-table-column label="异常" min-width="200">
        <template #default="{ row }">
          <div class="cell-main">{{ row.issueDesc }}</div>
          <div class="cell-sub">{{ row.ruleCode }} · {{ row.fieldName }}</div>
        </template>
      </el-table-column>
      <el-table-column prop="deptName" label="部门" width="130" show-overflow-tooltip />
      <el-table-column label="级别" width="82">
        <template #default="{ row }">
          <el-tag size="small" :type="severityMap[row.severity]?.type || 'info'">
            {{ severityMap[row.severity]?.label || '提示' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="86">
        <template #default="{ row }">
          <el-tag size="small" :type="statusMap[row.status]?.type || 'info'">
            {{ statusMap[row.status]?.label || '未知' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="scanBatch" label="扫描批次" width="152" />
      <el-table-column label="操作" width="126" align="right">
        <template #default="{ row }">
          <div class="row-ops">
            <template v-if="canManage && row.status === 0">
              <el-button link type="primary" @click="doFix(row)">修复</el-button>
              <el-button link type="info" @click="doIgnore(row)">忽略</el-button>
            </template>
            <span v-else class="cell-sub">{{ row.status === 0 ? '无处理权限' : '已闭环' }}</span>
          </div>
        </template>
      </el-table-column>
      <template #empty>
        <div style="padding: 32px 0; color: var(--tp-sub)">暂无异常记录，先执行一次扫描</div>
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
        @current-change="fetchIssues"
      />
    </div>

    <el-dialog v-model="ruleDialog" title="新增校验规则" width="560px" destroy-on-close>
      <el-form label-position="top">
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="规则编码">
              <el-input v-model="ruleForm.ruleCode" placeholder="如 EMP_PHONE_NOT_NULL" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="规则名称">
              <el-input v-model="ruleForm.ruleName" placeholder="如 手机号必填" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="目标表">
              <el-input v-model="ruleForm.targetTable" placeholder="employee" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="目标字段">
              <el-input v-model="ruleForm.targetField" placeholder="phone" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="规则类型">
              <el-select v-model="ruleForm.ruleType" style="width: 100%">
                <el-option label="非空校验" value="NOT_NULL" />
                <el-option label="格式校验" value="FORMAT" />
                <el-option label="关联校验" value="RELATION" />
                <el-option label="范围校验" value="RANGE" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="级别">
              <el-select v-model="ruleForm.severity" style="width: 100%">
                <el-option label="严重" :value="3" />
                <el-option label="警告" :value="2" />
                <el-option label="提示" :value="1" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="规则说明">
              <el-input v-model="ruleForm.remark" type="textarea" :rows="2" placeholder="该规则检查什么、发现问题如何修复" />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="ruleDialog = false">取消</el-button>
        <el-button type="primary" :loading="savingRule" @click="saveRuleForm">保存</el-button>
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

.stat-value.warn {
  color: #d08a24;
}

.stat-value.bad {
  color: #d9534f;
}

.unit {
  font-size: 11px;
  font-weight: 400;
  color: var(--tp-sub);
  margin-left: 4px;
}

.panel {
  background: #fff;
  border: 1px solid var(--tp-line);
  border-radius: 8px;
  overflow: hidden;
  margin-bottom: 14px;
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

.mono {
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 11.5px;
  color: var(--tp-sub);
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
</style>

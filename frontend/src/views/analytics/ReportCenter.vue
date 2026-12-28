<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { listDepartments, type Department } from '@/api/archive'
import type { ReportInstanceVO, ReportTemplateVO } from '@/api/analytics'
import {
  createReportSchedule,
  deleteReportSchedule,
  downloadScheduleReport,
  generateScheduleReport,
  listReportSchedules,
  listScheduleInstances,
  listScheduleTemplates,
  runReportSchedule,
  updateReportSchedule,
  type ReportScheduleForm,
  type ReportScheduleVO,
} from '@/api/analyticsS2'

const loading = ref(false)
const error = ref(false)
const templates = ref<ReportTemplateVO[]>([])
const schedules = ref<ReportScheduleVO[]>([])
const instances = ref<ReportInstanceVO[]>([])
const depts = ref<Department[]>([])

const isCompact = ref(window.innerWidth < 1280)
const isNarrow = ref(window.innerWidth < 1100)
const isTiny = ref(window.innerWidth < 820)

const initialLoading = computed(() => loading.value
  && templates.value.length === 0
  && schedules.value.length === 0
  && instances.value.length === 0)

const stats = computed(() => {
  const success = instances.value.filter((i) => i.status === 1).length
  return [
    { label: '报表模板', value: templates.value.length, unit: '个' },
    { label: '定时订阅', value: schedules.value.length, unit: '个' },
    { label: '生成实例', value: instances.value.length, unit: '份' },
    { label: '生成成功', value: success, unit: '份' },
  ]
})

// ---------- 筛选条件（本地记忆） ----------
const FILTER_KEY = 'tp.report.filters'
interface ReportFilters {
  scheduleKeyword: string
  scheduleEnabled: string
  instanceTemplateName: string
  instanceStatus: string
}
const defaultFilters: ReportFilters = {
  scheduleKeyword: '',
  scheduleEnabled: '',
  instanceTemplateName: '',
  instanceStatus: '',
}
function readFilters(): ReportFilters {
  try {
    const raw = localStorage.getItem(FILTER_KEY)
    if (raw) {
      return { ...defaultFilters, ...(JSON.parse(raw) as Partial<ReportFilters>) }
    }
  } catch {
    // 本地存储不可用时退回默认筛选
  }
  return { ...defaultFilters }
}
const filters = reactive<ReportFilters>(readFilters())
const hasScheduleFilters = computed(() => Boolean(filters.scheduleKeyword || filters.scheduleEnabled))
const hasInstanceFilters = computed(() => Boolean(filters.instanceTemplateName || filters.instanceStatus))
const hasFilters = computed(() => hasScheduleFilters.value || hasInstanceFilters.value)

const filteredSchedules = computed(() => {
  const keyword = filters.scheduleKeyword.trim().toLowerCase()
  return schedules.value.filter((s) => {
    const hitKeyword = !keyword || [s.scheduleName, s.templateName, s.deptName, s.recipients || '']
      .some((v) => v.toLowerCase().includes(keyword))
    const hitEnabled = !filters.scheduleEnabled || String(s.enabled) === filters.scheduleEnabled
    return hitKeyword && hitEnabled
  })
})

const filteredInstances = computed(() => instances.value.filter((i) => {
  const hitTemplate = !filters.instanceTemplateName || i.templateName === filters.instanceTemplateName
  const hitStatus = !filters.instanceStatus || String(i.status) === filters.instanceStatus
  return hitTemplate && hitStatus
}))

// ---------- 分页 ----------
const schedulePage = ref(1)
const schedulePageSize = 10
const instancePage = ref(1)
const instancePageSize = 5
const pagedSchedules = computed(() => filteredSchedules.value
  .slice((schedulePage.value - 1) * schedulePageSize, schedulePage.value * schedulePageSize))
const pagedInstances = computed(() => filteredInstances.value
  .slice((instancePage.value - 1) * instancePageSize, instancePage.value * instancePageSize))

watch(filters, () => {
  try {
    localStorage.setItem(FILTER_KEY, JSON.stringify(filters))
  } catch {
    // 忽略本地存储失败
  }
  schedulePage.value = 1
  instancePage.value = 1
}, { deep: true })

function clearFilters() {
  Object.assign(filters, defaultFilters)
}

// ---------- 数据加载（并行 + 请求去重） ----------
const inflight = new Map<string, Promise<void>>()
function dedupe(key: string, task: () => Promise<void>) {
  const current = inflight.get(key)
  if (current) return current
  const promise = task().finally(() => inflight.delete(key))
  inflight.set(key, promise)
  return promise
}

function loadAll() {
  return dedupe('all', async () => {
    loading.value = true
    error.value = false
    try {
      const [d, t, s, i] = await Promise.all([
        listDepartments(),
        listScheduleTemplates(),
        listReportSchedules(),
        listScheduleInstances(),
      ])
      depts.value = d
      templates.value = t
      schedules.value = s
      instances.value = i
    } catch {
      error.value = true
    } finally {
      loading.value = false
    }
  })
}

function refreshSchedules() {
  return dedupe('schedules', async () => {
    schedules.value = await listReportSchedules()
  })
}

function refreshInstances() {
  return dedupe('instances', async () => {
    instances.value = await listScheduleInstances()
  })
}

// ---------- 交互状态 ----------
const saving = ref(false)
const generating = ref(false)
const runningId = ref<number | null>(null)
const deletingId = ref<number | null>(null)
const downloadingId = ref<number | null>(null)
const downloadProgress = reactive<Record<number, number>>({})

const dialogVisible = ref(false)
const form = reactive<ReportScheduleForm & { id: number | null }>({
  id: null,
  scheduleName: '',
  templateId: 0,
  deptId: null,
  cronExpr: '0 8 * * MON',
  recipients: '',
  fileFormat: 'EXCEL',
  enabled: 1,
})

function openSchedule(row?: ReportScheduleVO) {
  Object.assign(form, {
    id: row?.id ?? null,
    scheduleName: row?.scheduleName ?? '',
    templateId: row?.templateId ?? templates.value[0]?.id ?? 0,
    deptId: row?.deptId ?? null,
    cronExpr: row?.cronExpr ?? '0 8 * * MON',
    recipients: row?.recipients ?? '',
    fileFormat: row?.fileFormat ?? 'EXCEL',
    enabled: row?.enabled ?? 1,
  })
  dialogVisible.value = true
}

async function saveForm() {
  if (!form.scheduleName || !form.templateId || !form.cronExpr) {
    ElMessage.warning('请填写订阅名称、模板与 cron 表达式')
    return
  }
  if (saving.value) return
  saving.value = true
  const payload: ReportScheduleForm = {
    scheduleName: form.scheduleName,
    templateId: form.templateId,
    deptId: form.deptId,
    cronExpr: form.cronExpr,
    recipients: form.recipients,
    fileFormat: form.fileFormat,
    enabled: form.enabled,
  }
  try {
    if (form.id) await updateReportSchedule(form.id, payload)
    else await createReportSchedule(payload)
    ElMessage.success('报表订阅已保存')
    dialogVisible.value = false
    await refreshSchedules()
  } catch {
    // 错误提示由请求拦截器统一展示
  } finally {
    saving.value = false
  }
}

async function doRun(row: ReportScheduleVO) {
  if (runningId.value !== null) return
  runningId.value = row.id
  try {
    await runReportSchedule(row.id)
    ElMessage.success('报表已生成，可在下方实例中下载')
    await Promise.all([refreshSchedules(), refreshInstances()])
  } catch {
    // 错误提示由请求拦截器统一展示
  } finally {
    runningId.value = null
  }
}

async function doDelete(row: ReportScheduleVO) {
  try {
    await ElMessageBox.confirm(`确定删除订阅「${row.scheduleName}」？`, '提示', { type: 'warning' })
  } catch {
    return
  }
  if (deletingId.value !== null) return
  deletingId.value = row.id
  try {
    await deleteReportSchedule(row.id)
    ElMessage.success('已删除')
    await refreshSchedules()
  } catch {
    // 错误提示由请求拦截器统一展示
  } finally {
    deletingId.value = null
  }
}

const quickTemplateId = ref<number | null>(null)

async function quickGenerate() {
  if (!quickTemplateId.value) {
    ElMessage.warning('请先选择报表模板')
    return
  }
  if (generating.value) return
  generating.value = true
  try {
    await generateScheduleReport(quickTemplateId.value)
    ElMessage.success('报表已生成')
    await refreshInstances()
  } catch {
    // 错误提示由请求拦截器统一展示
  } finally {
    generating.value = false
  }
}

async function download(row: ReportInstanceVO) {
  if (downloadingId.value === row.id) return
  downloadingId.value = row.id
  downloadProgress[row.id] = 0
  try {
    await downloadScheduleReport(row.id, `${row.templateName}.xlsx`, (percent) => {
      downloadProgress[row.id] = percent
    })
    ElMessage.success('报表已开始下载')
  } catch {
    ElMessage.error('下载失败，请稍后重试')
  } finally {
    downloadingId.value = null
    delete downloadProgress[row.id]
  }
}

function onResize() {
  isCompact.value = window.innerWidth < 1280
  isNarrow.value = window.innerWidth < 1100
  isTiny.value = window.innerWidth < 820
}

onMounted(() => {
  onResize()
  window.addEventListener('resize', onResize)
  loadAll()
})

onBeforeUnmount(() => window.removeEventListener('resize', onResize))
</script>

<template>
  <div class="page" v-loading="loading && !initialLoading">
    <div class="page-eyebrow">Report Center</div>
    <h2 class="page-title">报表中心</h2>
    <p class="page-sub">模板、手动生成、定时订阅与下载历史；订阅表达式只做配置与手动触发，不启动外部调度器。</p>

    <div v-if="error" class="state-box">
      数据加载失败，请稍后重试
      <el-button link type="primary" size="small" @click="loadAll">重试</el-button>
    </div>

    <div class="stat-grid">
      <template v-if="initialLoading">
        <div v-for="n in 4" :key="`sk-${n}`" class="stat-card skeleton-card" />
      </template>
      <template v-else>
        <div v-for="s in stats" :key="s.label" class="stat-card">
          <div class="stat-label">{{ s.label }}</div>
          <div class="stat-value">{{ s.value }}<span class="unit">{{ s.unit }}</span></div>
        </div>
      </template>
    </div>

    <div class="toolbar">
      <div class="filters">
        <el-select v-model="quickTemplateId" placeholder="选择模板立即生成" clearable style="width: 220px">
          <el-option v-for="t in templates" :key="t.id" :label="t.templateName" :value="t.id" />
        </el-select>
        <el-button type="primary" :loading="generating" :disabled="!quickTemplateId" @click="quickGenerate">
          立即生成
        </el-button>
      </div>
      <div class="actions">
        <el-button @click="openSchedule()">新建订阅</el-button>
      </div>
    </div>

    <div class="filter-bar">
      <el-input
        v-model="filters.scheduleKeyword"
        placeholder="搜索订阅 / 模板 / 接收人"
        clearable
        size="small"
        style="width: 240px"
      />
      <el-select v-model="filters.scheduleEnabled" placeholder="全部状态" clearable size="small" style="width: 120px">
        <el-option label="启用" value="1" />
        <el-option label="停用" value="0" />
      </el-select>
      <el-button v-if="hasFilters" link type="primary" size="small" @click="clearFilters">清空筛选</el-button>
      <span class="filter-hint">筛选条件自动记忆</span>
    </div>

    <div v-if="initialLoading" class="table-skeleton">
      <div v-for="n in 5" :key="`row-${n}`" class="skeleton-row" />
    </div>

    <template v-else>
      <el-table :data="pagedSchedules" class="flat-table" style="width: 100%">
        <el-table-column label="订阅" min-width="170">
          <template #default="{ row }">
            <div class="cell-main">{{ row.scheduleName }}</div>
            <div class="cell-sub">{{ row.templateName }} · {{ row.deptName }}</div>
          </template>
        </el-table-column>
        <el-table-column v-if="!isNarrow" prop="cronExpr" label="cron" width="120" />
        <el-table-column v-if="!isNarrow" prop="recipients" label="接收人" min-width="150" />
        <el-table-column label="启用" width="70">
          <template #default="{ row }">
            <el-tag size="small" :type="row.enabled === 1 ? 'success' : 'info'">
              {{ row.enabled === 1 ? '启用' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="lastRunTime" label="上次运行" width="140" />
        <el-table-column v-if="!isCompact" prop="nextRunTime" label="下次运行" width="140" />
        <el-table-column label="操作" width="150" align="right">
          <template #default="{ row }">
            <el-button link type="primary" :loading="runningId === row.id" @click="doRun(row)">运行</el-button>
            <el-button link type="primary" @click="openSchedule(row)">编辑</el-button>
            <el-button link type="danger" :loading="deletingId === row.id" @click="doDelete(row)">删除</el-button>
          </template>
        </el-table-column>
        <template #empty>
          <div style="padding: 28px 0; color: var(--tp-sub)">
            {{ hasScheduleFilters ? '暂无符合条件的订阅' : '暂无报表订阅' }}
          </div>
        </template>
      </el-table>
      <div v-if="filteredSchedules.length > schedulePageSize" class="pager">
        <el-pagination
          v-model:current-page="schedulePage"
          :page-size="schedulePageSize"
          :total="filteredSchedules.length"
          layout="total, prev, pager, next"
          size="small"
          background
        />
      </div>

      <div class="section-head">
        <div class="section-title">生成历史</div>
        <div class="section-tools">
          <el-select
            v-model="filters.instanceTemplateName"
            placeholder="全部模板"
            clearable
            size="small"
            style="width: 150px"
          >
            <el-option v-for="t in templates" :key="t.id" :label="t.templateName" :value="t.templateName" />
          </el-select>
          <el-select v-model="filters.instanceStatus" placeholder="全部状态" clearable size="small" style="width: 120px">
            <el-option label="成功" value="1" />
            <el-option label="失败" value="2" />
            <el-option label="生成中" value="0" />
          </el-select>
          <span class="cell-sub">{{ filteredInstances.length }} 份</span>
        </div>
      </div>
      <el-table :data="pagedInstances" class="flat-table" style="width: 100%">
        <el-table-column prop="templateName" label="报表" min-width="200" />
        <el-table-column v-if="!isTiny" prop="fileFormat" label="格式" width="80" />
        <el-table-column label="状态" width="80">
          <template #default="{ row }">
            <el-tag size="small" :type="row.status === 1 ? 'success' : row.status === 2 ? 'danger' : 'info'">
              {{ row.status === 1 ? '成功' : row.status === 2 ? '失败' : '生成中' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column v-if="!isNarrow" prop="costMs" label="耗时(ms)" width="90" align="right" />
        <el-table-column v-if="!isTiny" prop="generateTime" label="生成时间" width="170" />
        <el-table-column label="操作" width="90" align="right">
          <template #default="{ row }">
            <el-button
              v-if="row.status === 1"
              link
              type="primary"
              :loading="downloadingId === row.id"
              @click="download(row)"
            >
              {{ downloadingId === row.id ? `${downloadProgress[row.id] ?? 0}%` : '下载' }}
            </el-button>
          </template>
        </el-table-column>
        <template #empty>
          <div style="padding: 24px 0; color: var(--tp-sub)">暂无符合条件的生成记录</div>
        </template>
      </el-table>
      <div v-if="filteredInstances.length > instancePageSize" class="pager">
        <el-pagination
          v-model:current-page="instancePage"
          :page-size="instancePageSize"
          :total="filteredInstances.length"
          layout="total, prev, pager, next"
          size="small"
          background
        />
      </div>
    </template>

    <el-dialog
      v-model="dialogVisible"
      :title="form.id ? '编辑报表订阅' : '新建报表订阅'"
      width="600px"
      :close-on-click-modal="!saving"
    >
      <el-form label-position="top">
        <el-row :gutter="16">
          <el-col :span="12"><el-form-item label="订阅名称"><el-input v-model="form.scheduleName" /></el-form-item></el-col>
          <el-col :span="12">
            <el-form-item label="报表模板">
              <el-select v-model="form.templateId" style="width: 100%">
                <el-option v-for="t in templates" :key="t.id" :label="t.templateName" :value="t.id" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="订阅部门">
              <el-select v-model="form.deptId" clearable placeholder="全公司" style="width: 100%">
                <el-option v-for="d in depts" :key="d.id" :label="d.deptName" :value="d.id" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12"><el-form-item label="cron 表达式"><el-input v-model="form.cronExpr" placeholder="0 8 * * MON" /></el-form-item></el-col>
          <el-col :span="12">
            <el-form-item label="格式">
              <el-select v-model="form.fileFormat" style="width: 100%">
                <el-option label="EXCEL" value="EXCEL" />
                <el-option label="PDF" value="PDF" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="状态">
              <el-select v-model="form.enabled" style="width: 100%">
                <el-option label="启用" :value="1" />
                <el-option label="停用" :value="0" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="24"><el-form-item label="接收人（逗号分隔）"><el-input v-model="form.recipients" /></el-form-item></el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveForm">保存</el-button>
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
  margin-bottom: 12px;
}
.filters,
.actions,
.section-tools {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}
.filter-bar {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  margin-bottom: 12px;
}
.filter-hint {
  font-size: 12px;
  color: var(--tp-sub);
}
.state-box {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 10px 14px;
  margin-bottom: 14px;
  border: 1px solid var(--tp-border);
  border-radius: 8px;
  background: #fff;
  font-size: 12px;
  color: var(--tp-sub);
}
.skeleton-card {
  height: 84px;
  background: #f4f5f8;
  border-color: transparent;
}
.table-skeleton {
  border-top: 1px solid var(--tp-line);
  border-bottom: 1px solid var(--tp-line);
  padding: 10px 0;
  margin-bottom: 16px;
}
.skeleton-row {
  height: 44px;
  margin: 8px 0;
  border-radius: 8px;
  background: #f4f5f8;
}
.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 10px;
}
.cell-main {
  font-size: 13px;
  font-weight: 500;
  line-height: 1.4;
}
.cell-sub {
  font-size: 12px;
  color: var(--tp-sub);
  line-height: 1.4;
  margin-top: 2px;
}
.section-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  margin: 20px 0 8px;
}
.section-title {
  font-size: 13px;
  font-weight: 600;
}
@media (max-width: 1100px) {
  .page {
    padding: 20px 20px 32px;
  }
}
@media (max-width: 768px) {
  .page {
    padding: 16px 16px 28px;
  }
  .toolbar,
  .filter-bar,
  .section-head {
    align-items: flex-start;
  }
}
</style>

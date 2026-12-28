<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  calculateMetricSnapshot,
  createMetric,
  getMetricSummary,
  listMetricLineage,
  listMetrics,
  listMetricSnapshots,
  saveMetricLineage,
  updateMetric,
  type MetricForm,
  type MetricLineageItem,
  type MetricSnapshotVO,
  type MetricSummary,
  type MetricVO,
} from '@/api/analyticsExt'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const loading = ref(false)
const rows = ref<MetricVO[]>([])
const summary = ref<MetricSummary>({
  total: 0,
  enabled: 0,
  withSnapshot: 0,
  lineageCount: 0,
  lastCalcTime: null,
})

const query = reactive({ keyword: '', group: '' })
const groupMap: Record<string, string> = {
  talent_flow: '人才流动',
  team_health: '梯队健康',
  promotion: '晋升效能',
  performance: '绩效潜力',
}
const groupOptions = Object.entries(groupMap).map(([value, label]) => ({ value, label }))

const canManage = computed(() => auth.can('metric:manage'))

const statCards = computed(() => [
  { label: '指标总数', value: summary.value.total, unit: '个' },
  { label: '启用指标', value: summary.value.enabled, unit: '个' },
  { label: '已有快照', value: summary.value.withSnapshot, unit: '个' },
  { label: '血缘条目', value: summary.value.lineageCount, unit: '条' },
])

async function fetchData() {
  loading.value = true
  try {
    const [list, sum] = await Promise.all([
      listMetrics({ keyword: query.keyword || undefined, group: query.group || undefined }),
      getMetricSummary(),
    ])
    rows.value = list
    summary.value = sum
  } finally {
    loading.value = false
  }
}

function resetQuery() {
  query.keyword = ''
  query.group = ''
  fetchData()
}

// ---------- 新建 / 编辑指标 ----------
const dialogVisible = ref(false)
const saving = ref(false)
const editingId = ref<number | null>(null)
const form = reactive<MetricForm>({
  metricCode: '',
  metricName: '',
  metricGroup: 'talent_flow',
  unit: '%',
  formulaDesc: '',
  sourceTables: '',
  scopeType: 2,
  sortNo: 0,
  enabled: 1,
})

function openCreate() {
  editingId.value = null
  Object.assign(form, {
    metricCode: '',
    metricName: '',
    metricGroup: 'talent_flow',
    unit: '%',
    formulaDesc: '',
    sourceTables: '',
    scopeType: 2,
    sortNo: 0,
    enabled: 1,
  })
  dialogVisible.value = true
}

function openEdit(row: MetricVO) {
  editingId.value = row.id
  Object.assign(form, {
    metricCode: row.metricCode,
    metricName: row.metricName,
    metricGroup: row.metricGroup,
    unit: row.unit,
    formulaDesc: row.formulaDesc,
    sourceTables: row.sourceTables,
    scopeType: row.scopeType,
    sortNo: row.sortNo,
    enabled: row.enabled,
  })
  dialogVisible.value = true
}

async function saveMetric() {
  if (!form.metricCode.trim() || !form.metricName.trim()) {
    ElMessage.warning('请填写指标编码与名称')
    return
  }
  saving.value = true
  try {
    if (editingId.value) {
      await updateMetric(editingId.value, { ...form })
      ElMessage.success('指标已更新')
    } else {
      await createMetric({ ...form })
      ElMessage.success('指标已创建')
    }
    dialogVisible.value = false
    await fetchData()
  } finally {
    saving.value = false
  }
}

// ---------- 快照 ----------
const snapshotVisible = ref(false)
const snapshotLoading = ref(false)
const snapshotMetric = ref<MetricVO | null>(null)
const snapshots = ref<MetricSnapshotVO[]>([])
const calcPeriod = ref(currentMonth())
const calculating = ref(false)

function currentMonth() {
  const now = new Date()
  return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}`
}

async function openSnapshots(row: MetricVO) {
  snapshotMetric.value = row
  snapshotVisible.value = true
  snapshotLoading.value = true
  try {
    snapshots.value = await listMetricSnapshots(row.id)
  } finally {
    snapshotLoading.value = false
  }
}

async function doCalc() {
  if (!snapshotMetric.value || !calcPeriod.value) {
    ElMessage.warning('请选择统计周期')
    return
  }
  calculating.value = true
  try {
    await calculateMetricSnapshot(snapshotMetric.value.id, calcPeriod.value)
    ElMessage.success(`已生成 ${calcPeriod.value} 快照`)
    snapshots.value = await listMetricSnapshots(snapshotMetric.value.id)
    await fetchData()
  } finally {
    calculating.value = false
  }
}

// ---------- 血缘 ----------
const lineageVisible = ref(false)
const lineageLoading = ref(false)
const lineageMetric = ref<MetricVO | null>(null)
const lineageItems = ref<MetricLineageItem[]>([])

async function openLineage(row: MetricVO) {
  lineageMetric.value = row
  lineageVisible.value = true
  lineageLoading.value = true
  try {
    const data = await listMetricLineage(row.id)
    lineageItems.value = data.length
      ? data.map((item) => ({
          seqNo: item.seqNo,
          sourceTable: item.sourceTable,
          sourceField: item.sourceField,
          transformDesc: item.transformDesc,
        }))
      : [{ seqNo: 1, sourceTable: '', sourceField: '', transformDesc: '' }]
  } finally {
    lineageLoading.value = false
  }
}

function addLineageRow() {
  lineageItems.value.push({
    seqNo: lineageItems.value.length + 1,
    sourceTable: '',
    sourceField: '',
    transformDesc: '',
  })
}

function removeLineageRow(index: number) {
  lineageItems.value.splice(index, 1)
}

async function saveLineageData() {
  if (!lineageMetric.value) return
  const valid = lineageItems.value.filter((item) => item.sourceTable.trim())
  if (!valid.length) {
    ElMessage.warning('至少填写一条来源表')
    return
  }
  lineageLoading.value = true
  try {
    await saveMetricLineage(
      lineageMetric.value.id,
      valid.map((item, index) => ({ ...item, seqNo: index + 1 })),
    )
    ElMessage.success('血缘已保存')
    lineageVisible.value = false
    await fetchData()
  } finally {
    lineageLoading.value = false
  }
}

onMounted(fetchData)
</script>

<template>
  <div class="page">
    <div class="page-eyebrow">Metric Center</div>
    <h2 class="page-title">指标管理</h2>
    <p class="page-sub">
      全平台指标唯一口径：定义公式与来源表、按周期冻结快照、维护字段级血缘，看板 / 报表 / Agent 统一取数。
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
          placeholder="指标名称 / 编码"
          clearable
          style="width: 180px"
          @keyup.enter="fetchData"
        />
        <el-select v-model="query.group" placeholder="全部指标分组" clearable style="width: 150px">
          <el-option v-for="g in groupOptions" :key="g.value" :label="g.label" :value="g.value" />
        </el-select>
        <el-button type="primary" @click="fetchData">查询</el-button>
        <el-button @click="resetQuery">重置</el-button>
      </div>
      <div class="actions">
        <span v-if="summary.lastCalcTime" class="cell-sub">
          最近计算：{{ summary.lastCalcTime.slice(0, 16).replace('T', ' ') }}
        </span>
        <el-button v-if="canManage" type="primary" @click="openCreate">新增指标</el-button>
      </div>
    </div>

    <el-table v-loading="loading" :data="rows" class="flat-table" style="width: 100%">
      <el-table-column label="指标" min-width="210">
        <template #default="{ row }">
          <div class="cell-main">{{ row.metricName }}</div>
          <div class="cell-sub">{{ row.metricCode }}</div>
        </template>
      </el-table-column>
      <el-table-column label="分组" width="102">
        <template #default="{ row }">{{ groupMap[row.metricGroup] || row.metricGroup }}</template>
      </el-table-column>
      <el-table-column label="单位" width="64">
        <template #default="{ row }">{{ row.unit || '-' }}</template>
      </el-table-column>
      <el-table-column label="口径说明" min-width="230">
        <template #default="{ row }">
          <div class="formula">{{ row.formulaDesc || '未维护口径' }}</div>
          <div class="cell-sub">来源：{{ row.sourceTables || '-' }}</div>
        </template>
      </el-table-column>
      <el-table-column label="最新快照" width="128">
        <template #default="{ row }">
          <div v-if="row.latestValue !== null" class="snap-value">
            {{ row.latestValue }}<span class="unit">{{ row.unit }}</span>
          </div>
          <div v-else class="cell-sub">尚未生成</div>
          <div v-if="row.latestPeriod" class="cell-sub">{{ row.latestPeriod }}</div>
        </template>
      </el-table-column>
      <el-table-column label="快照 / 血缘" width="106">
        <template #default="{ row }">{{ row.snapshotCount }} 期 · {{ row.lineageCount }} 链</template>
      </el-table-column>
      <el-table-column label="状态" width="80">
        <template #default="{ row }">
          <el-tag size="small" :type="row.enabled === 1 ? 'success' : 'info'">
            {{ row.enabled === 1 ? '启用' : '停用' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="168" align="right">
        <template #default="{ row }">
          <div class="row-ops">
            <el-button link type="primary" @click="openSnapshots(row)">快照</el-button>
            <el-button link type="primary" @click="openLineage(row)">血缘</el-button>
            <el-button v-if="canManage" link type="primary" @click="openEdit(row)">编辑</el-button>
          </div>
        </template>
      </el-table-column>
      <template #empty>
        <div style="padding: 32px 0; color: var(--tp-sub)">暂无指标定义</div>
      </template>
    </el-table>

    <el-dialog
      v-model="dialogVisible"
      :title="editingId ? '编辑指标' : '新增指标'"
      width="640px"
      destroy-on-close
    >
      <el-form label-position="top">
        <el-row :gutter="16">
          <el-col :span="10">
            <el-form-item label="指标编码">
              <el-input v-model="form.metricCode" placeholder="如 avg_time_to_fill" />
            </el-form-item>
          </el-col>
          <el-col :span="14">
            <el-form-item label="指标名称">
              <el-input v-model="form.metricName" placeholder="如 平均空缺填补周期" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="指标分组">
              <el-select v-model="form.metricGroup" style="width: 100%">
                <el-option v-for="g in groupOptions" :key="g.value" :label="g.label" :value="g.value" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="单位">
              <el-input v-model="form.unit" placeholder="% / 人 / 分" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="统计范围">
              <el-select v-model="form.scopeType" style="width: 100%">
                <el-option label="仅全公司" :value="1" />
                <el-option label="可区分部门" :value="2" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="来源表（逗号分隔）">
              <el-input v-model="form.sourceTables" placeholder="employee,key_position" />
            </el-form-item>
          </el-col>
          <el-col :span="6">
            <el-form-item label="排序">
              <el-input-number v-model="form.sortNo" :min="0" :max="999" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="6">
            <el-form-item label="状态">
              <el-select v-model="form.enabled" style="width: 100%">
                <el-option label="启用" :value="1" />
                <el-option label="停用" :value="0" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="口径说明">
              <el-input
                v-model="form.formulaDesc"
                type="textarea"
                :rows="3"
                placeholder="说明分子、分母与时间窗口，供报表与 Agent 解释"
              />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveMetric">保存</el-button>
      </template>
    </el-dialog>

    <el-drawer
      v-model="snapshotVisible"
      :title="`指标快照 · ${snapshotMetric?.metricName || ''}`"
      size="620px"
    >
      <div class="drawer-toolbar">
        <el-date-picker
          v-model="calcPeriod"
          type="month"
          value-format="YYYY-MM"
          placeholder="选择统计周期"
          style="width: 160px"
        />
        <el-button v-if="canManage" type="primary" :loading="calculating" @click="doCalc">
          生成快照
        </el-button>
        <span class="cell-sub">快照一旦生成即冻结口径，后续指标口径调整不影响历史。</span>
      </div>
      <el-table v-loading="snapshotLoading" :data="snapshots" class="flat-table">
        <el-table-column prop="period" label="周期" width="96" />
        <el-table-column label="指标值" width="120">
          <template #default="{ row }">
            <span class="snap-value">{{ row.metricValue }}</span>
            <span class="unit">{{ snapshotMetric?.unit }}</span>
          </template>
        </el-table-column>
        <el-table-column label="计算时间" min-width="140">
          <template #default="{ row }">{{ (row.calcTime || '').slice(0, 16).replace('T', ' ') }}</template>
        </el-table-column>
        <el-table-column prop="sourceDesc" label="取数说明" min-width="150" />
        <template #empty>
          <div style="padding: 24px 0; color: var(--tp-sub)">暂无快照，选择周期后生成</div>
        </template>
      </el-table>
    </el-drawer>

    <el-dialog
      v-model="lineageVisible"
      :title="`指标血缘 · ${lineageMetric?.metricName || ''}`"
      width="760px"
      destroy-on-close
    >
      <div class="lineage-tip">
        按顺序描述该指标从来源表到结果值的加工链路，Agent 解释数值时会引用此链路。
      </div>
      <el-table v-loading="lineageLoading" :data="lineageItems" class="flat-table">
        <el-table-column label="#" width="46">
          <template #default="{ $index }">{{ $index + 1 }}</template>
        </el-table-column>
        <el-table-column label="来源表" width="170">
          <template #default="{ row }">
            <el-input v-model="row.sourceTable" size="small" placeholder="如 performance_record" />
          </template>
        </el-table-column>
        <el-table-column label="字段" width="150">
          <template #default="{ row }">
            <el-input v-model="row.sourceField" size="small" placeholder="如 score" />
          </template>
        </el-table-column>
        <el-table-column label="加工说明" min-width="240">
          <template #default="{ row }">
            <el-input v-model="row.transformDesc" size="small" placeholder="如 取最新年度均值" />
          </template>
        </el-table-column>
        <el-table-column label="操作" width="64" align="right">
          <template #default="{ $index }">
            <el-button link type="danger" @click="removeLineageRow($index)">移除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div class="lineage-actions">
        <el-button @click="addLineageRow">新增一行</el-button>
      </div>
      <template #footer>
        <el-button @click="lineageVisible = false">取消</el-button>
        <el-button v-if="canManage" type="primary" :loading="lineageLoading" @click="saveLineageData">
          保存血缘
        </el-button>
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

.formula {
  font-size: 12.5px;
  line-height: 1.5;
  color: #3d434d;
}

.snap-value {
  font-size: 16px;
  font-weight: 650;
  letter-spacing: -0.02em;
}

.row-ops {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 8px;
}

.row-ops :deep(.el-button + .el-button) {
  margin-left: 0;
}

.drawer-toolbar {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  margin-bottom: 14px;
  padding-bottom: 14px;
  border-bottom: 1px solid var(--tp-line);
}

.lineage-tip {
  font-size: 12px;
  color: var(--tp-sub);
  background: #f7f9fc;
  border-radius: 6px;
  padding: 9px 12px;
  margin-bottom: 12px;
  line-height: 1.6;
}

.lineage-actions {
  margin-top: 10px;
}
</style>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { listDepartments, type Department } from '@/api/archive'
import {
  calcReview,
  closeReview,
  createReview,
  getReviewDetail,
  listReviewItems,
  listReviews,
  updateReviewItem,
  type ReviewDetail,
  type ReviewForm,
  type ReviewItemVO,
  type ReviewVO,
} from '@/api/archiveS2'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const loading = ref(false)
const reviews = ref<ReviewVO[]>([])
const reviewTotal = ref(0)
const selectedId = ref<number | null>(null)
const detail = ref<ReviewDetail | null>(null)
const items = ref<ReviewItemVO[]>([])
const itemTotal = ref(0)
const depts = ref<Department[]>([])
const activeCell = ref('')

const canManage = computed(() => auth.can('talentreview:manage'))

const query = reactive({
  pageNo: 1,
  pageSize: 10,
  keyword: '',
  gridCell: '',
  deptId: null as number | null,
  isKeyTalent: null as number | null,
})

const statusMap: Record<number, { label: string; type: 'info' | 'warning' | 'success' | 'danger' }> = {
  0: { label: '草稿', type: 'info' },
  1: { label: '进行中', type: 'warning' },
  2: { label: '已校准', type: 'success' },
  3: { label: '已归档', type: 'info' },
}

const selectedReview = computed(() => reviews.value.find((r) => r.id === selectedId.value) || null)

const stats = computed(() => [
  { label: '盘点批次', value: reviewTotal.value, unit: '批' },
  { label: '当前批次人数', value: detail.value?.total ?? 0, unit: '人' },
  { label: '核心人才', value: detail.value?.keyTalentCount ?? 0, unit: '人' },
  {
    label: '九宫格覆盖',
    value: `${detail.value?.cells.filter((c) => c.count > 0).length ?? 0}/9`,
    unit: '',
  },
])

async function fetchReviews() {
  const res = await listReviews({ pageNo: 1, pageSize: 50 })
  reviews.value = res.records
  reviewTotal.value = res.total
  if (!selectedId.value && reviews.value.length) {
    selectedId.value = reviews.value[0].id
  }
}

async function fetchDetail() {
  if (!selectedId.value) {
    detail.value = null
    return
  }
  detail.value = await getReviewDetail(selectedId.value)
}

async function fetchItems() {
  if (!selectedId.value) {
    items.value = []
    itemTotal.value = 0
    return
  }
  const res = await listReviewItems(selectedId.value, {
    pageNo: query.pageNo,
    pageSize: query.pageSize,
    gridCell: query.gridCell || undefined,
    keyword: query.keyword || undefined,
    deptId: query.deptId ?? undefined,
    isKeyTalent: query.isKeyTalent ?? undefined,
  })
  items.value = res.records
  itemTotal.value = res.total
}

async function selectReview(id: number) {
  selectedId.value = id
  query.pageNo = 1
  query.gridCell = ''
  query.keyword = ''
  query.deptId = null
  query.isKeyTalent = null
  activeCell.value = ''
  loading.value = true
  try {
    await Promise.all([fetchDetail(), fetchItems()])
  } finally {
    loading.value = false
  }
}

async function fetchAll() {
  loading.value = true
  try {
    await fetchReviews()
    await Promise.all([fetchDetail(), fetchItems()])
  } finally {
    loading.value = false
  }
}

function clickCell(cell: string) {
  if (!cell) return
  if (query.gridCell === cell) {
    query.gridCell = ''
    activeCell.value = ''
  } else {
    query.gridCell = cell
    activeCell.value = cell
  }
  query.pageNo = 1
  fetchItems()
}

function search() {
  query.pageNo = 1
  fetchItems()
}

function resetQuery() {
  query.keyword = ''
  query.deptId = null
  query.isKeyTalent = null
  query.gridCell = ''
  activeCell.value = ''
  query.pageNo = 1
  fetchItems()
}

// ---------- 新建批次 ----------
const createVisible = ref(false)
const reviewForm = reactive<ReviewForm>({
  reviewName: '',
  period: '',
  scopeDesc: '全公司各部门在职员工',
  startDate: '',
  endDate: '',
  remark: '',
})

function openCreate() {
  Object.assign(reviewForm, {
    reviewName: '',
    period: '',
    scopeDesc: '全公司各部门在职员工',
    startDate: '',
    endDate: '',
    remark: '',
  })
  createVisible.value = true
}

async function saveReview() {
  if (!reviewForm.reviewName || !reviewForm.period) {
    ElMessage.warning('请填写盘点名称与周期')
    return
  }
  const id = await createReview(reviewForm)
  ElMessage.success('盘点批次已创建')
  createVisible.value = false
  await fetchReviews()
  await selectReview(id)
}

async function doCalc() {
  if (!selectedId.value) return
  try {
    await ElMessageBox.confirm(
      '将按员工最新绩效与潜力重算九宫格，手工备注保留；确定继续？',
      '重算九宫格',
      { type: 'warning' },
    )
  } catch {
    return
  }
  const count = await calcReview(selectedId.value)
  ElMessage.success(`已重算 ${count} 名员工`)
  await Promise.all([fetchReviews(), fetchDetail(), fetchItems()])
}

async function doClose() {
  if (!selectedId.value) return
  try {
    await ElMessageBox.confirm('归档后批次只读，确定归档？', '归档批次', { type: 'warning' })
  } catch {
    return
  }
  await closeReview(selectedId.value)
  ElMessage.success('盘点批次已归档')
  await Promise.all([fetchReviews(), fetchDetail()])
}

// ---------- 编辑明细 ----------
const editVisible = ref(false)
const editForm = reactive({ id: 0, employeeName: '', actionSuggestion: '', isKeyTalent: 0, remark: '' })

function openEdit(row: ReviewItemVO) {
  Object.assign(editForm, {
    id: row.id,
    employeeName: row.employeeName,
    actionSuggestion: row.actionSuggestion ?? '',
    isKeyTalent: row.isKeyTalent,
    remark: row.remark ?? '',
  })
  editVisible.value = true
}

async function saveItem() {
  if (!selectedId.value) return
  await updateReviewItem(selectedId.value, editForm.id, {
    actionSuggestion: editForm.actionSuggestion,
    isKeyTalent: editForm.isKeyTalent,
    remark: editForm.remark,
  })
  ElMessage.success('盘点结论已更新')
  editVisible.value = false
  await Promise.all([fetchDetail(), fetchItems()])
}

onMounted(async () => {
  depts.value = await listDepartments()
  await fetchAll()
})
</script>

<template>
  <div class="page" v-loading="loading">
    <div class="page-eyebrow">Talent Review</div>
    <h2 class="page-title">人才盘点</h2>
    <p class="page-sub">按绩效 × 潜力生成九宫格，支持批次管理、校准结论与核心人才标记。</p>

    <div class="stat-grid">
      <div v-for="s in stats" :key="s.label" class="stat-card">
        <div class="stat-label">{{ s.label }}</div>
        <div class="stat-value">{{ s.value }}<span v-if="s.unit" class="unit">{{ s.unit }}</span></div>
      </div>
    </div>

    <div class="toolbar">
      <div class="filters">
        <el-select v-model="selectedId" placeholder="选择盘点批次" style="width: 230px" @change="selectReview">
          <el-option
            v-for="r in reviews"
            :key="r.id"
            :label="`${r.reviewName}（${r.period}）`"
            :value="r.id"
          />
        </el-select>
        <el-tag v-if="selectedReview" size="small" :type="statusMap[selectedReview.status]?.type || 'info'">
          {{ statusMap[selectedReview.status]?.label }}
        </el-tag>
        <span v-if="selectedReview" class="cell-sub">{{ selectedReview.reviewNo }}</span>
      </div>
      <div class="actions">
        <el-button v-if="canManage" @click="openCreate">新建批次</el-button>
        <el-button
          v-if="canManage && selectedReview && selectedReview.status !== 3"
          type="primary"
          @click="doCalc"
        >
          重算九宫格
        </el-button>
        <el-button
          v-if="canManage && selectedReview && selectedReview.status !== 3"
          @click="doClose"
        >
          归档批次
        </el-button>
      </div>
    </div>

    <div v-if="detail" class="grid-panel">
      <div class="grid-head">
        <div class="axis-y">潜力 ↑</div>
        <div class="grid-title">九宫格分布（点击格子筛选）</div>
        <div class="legend">
          <span class="legend-item"><i class="dot h" />高</span>
          <span class="legend-item"><i class="dot m" />中</span>
        </div>
      </div>
      <div class="nine-grid">
        <button
          v-for="cell in detail.cells"
          :key="cell.cell"
          :class="['grid-cell', `cell-${cell.cell.toLowerCase().replace('-', '')}`, { active: activeCell === cell.cell, empty: cell.count === 0 }]"
          @click="clickCell(cell.cell)"
        >
          <span class="grid-count">{{ cell.count }}</span>
          <span class="grid-label">{{ cell.label }}</span>
          <span class="grid-code">{{ cell.cell }}</span>
        </button>
      </div>
      <div class="axis-x">绩效 →</div>
    </div>

    <div class="toolbar">
      <div class="filters">
        <el-input
          v-model="query.keyword"
          placeholder="姓名 / 工号"
          clearable
          style="width: 160px"
          @keyup.enter="search"
        />
        <el-select v-model="query.deptId" placeholder="全部部门" clearable style="width: 140px" @change="search">
          <el-option v-for="d in depts" :key="d.id" :label="d.deptName" :value="d.id" />
        </el-select>
        <el-select v-model="query.isKeyTalent" placeholder="全部人才" clearable style="width: 130px" @change="search">
          <el-option label="核心人才" :value="1" />
          <el-option label="非核心" :value="0" />
        </el-select>
        <el-button type="primary" @click="search">查询</el-button>
        <el-button @click="resetQuery">重置</el-button>
      </div>
      <div class="actions">
        <span v-if="query.gridCell" class="cell-sub">当前筛选：{{ query.gridCell }}</span>
      </div>
    </div>

    <el-table :data="items" class="flat-table" style="width: 100%">
      <el-table-column label="员工" min-width="140">
        <template #default="{ row }">
          <div class="cell-main">{{ row.employeeName }}</div>
          <div class="cell-sub">{{ row.employeeNo }} · {{ row.positionName }}</div>
        </template>
      </el-table-column>
      <el-table-column prop="deptName" label="部门" width="120" />
      <el-table-column label="绩效 / 潜力" width="150">
        <template #default="{ row }">
          {{ row.performanceScore }}（{{ row.performanceLevel }}） /
          {{ row.potentialScore }}（{{ row.potentialLevel }}）
        </template>
      </el-table-column>
      <el-table-column label="九宫格" width="110">
        <template #default="{ row }">
          <el-tag size="small" :type="row.isKeyTalent === 1 ? 'danger' : 'info'">
            {{ row.gridCell }} {{ row.gridLabel }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="行动建议" min-width="250">
        <template #default="{ row }">
          <el-tooltip :content="row.actionSuggestion || '—'" placement="top" :show-after="300">
            <div class="desc-line">{{ row.actionSuggestion || '—' }}</div>
          </el-tooltip>
        </template>
      </el-table-column>
      <el-table-column label="核心人才" width="90">
        <template #default="{ row }">
          <el-tag v-if="row.isKeyTalent === 1" size="small" type="danger">核心</el-tag>
          <span v-else class="cell-sub">—</span>
        </template>
      </el-table-column>
      <el-table-column v-if="canManage" label="操作" width="80" align="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
        </template>
      </el-table-column>
      <template #empty>
        <div style="padding: 32px 0; color: var(--tp-sub)">当前筛选下暂无盘点明细</div>
      </template>
    </el-table>

    <div class="pager">
      <el-pagination
        v-model:current-page="query.pageNo"
        v-model:page-size="query.pageSize"
        :total="itemTotal"
        :page-sizes="[10, 20, 50]"
        layout="total, sizes, prev, pager, next"
        background
        @size-change="search"
        @current-change="fetchItems"
      />
    </div>

    <el-dialog v-model="createVisible" title="新建人才盘点批次" width="560px">
      <el-form label-position="top">
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="盘点名称"><el-input v-model="reviewForm.reviewName" /></el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="盘点周期"><el-input v-model="reviewForm.period" placeholder="如 2026H2" /></el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="开始日期">
              <el-date-picker v-model="reviewForm.startDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="结束日期">
              <el-date-picker v-model="reviewForm.endDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="盘点范围"><el-input v-model="reviewForm.scopeDesc" /></el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="备注"><el-input v-model="reviewForm.remark" type="textarea" :rows="2" /></el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" @click="saveReview">创建</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="editVisible" :title="`盘点结论 · ${editForm.employeeName}`" width="520px">
      <el-form label-position="top">
        <el-form-item label="行动建议">
          <el-input v-model="editForm.actionSuggestion" type="textarea" :rows="3" />
        </el-form-item>
        <el-form-item label="核心人才">
          <el-switch :active-value="1" :inactive-value="0" v-model="editForm.isKeyTalent" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="editForm.remark" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editVisible = false">取消</el-button>
        <el-button type="primary" @click="saveItem">保存</el-button>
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
.legend {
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

.desc-line {
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  font-size: 12.5px;
  color: var(--tp-sub);
  line-height: 1.5;
}

.grid-panel {
  border: 1px solid var(--tp-border);
  border-radius: 10px;
  padding: 14px 16px 10px;
  margin-bottom: 18px;
  position: relative;
}

.grid-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 10px;
}

.grid-title {
  font-size: 13px;
  font-weight: 600;
}

.axis-y {
  font-size: 11.5px;
  color: var(--tp-sub);
}

.axis-x {
  text-align: center;
  font-size: 11.5px;
  color: var(--tp-sub);
  margin-top: 6px;
}

.legend-item {
  font-size: 11.5px;
  color: var(--tp-sub);
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

.dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  display: inline-block;
}

.dot.h {
  background: #2563eb;
}

.dot.m {
  background: #94a3b8;
}

.nine-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 8px;
}

.grid-cell {
  border: 1px solid transparent;
  border-radius: 8px;
  padding: 10px 12px;
  text-align: left;
  cursor: pointer;
  display: flex;
  flex-direction: column;
  gap: 2px;
  font-family: inherit;
  transition: transform 0.15s ease, box-shadow 0.15s ease;
  background: #f8fafc;
  color: #0f172a;
}

.grid-cell:hover {
  transform: translateY(-1px);
  box-shadow: 0 4px 12px rgba(15, 23, 42, 0.08);
}

.grid-cell.active {
  border-color: #2563eb;
  box-shadow: 0 0 0 2px rgba(37, 99, 235, 0.15);
}

.grid-cell.empty {
  opacity: 0.72;
}

.cell-hh,
.cell-hm,
.cell-mh {
  background: #eff6ff;
}

.cell-hl,
.cell-lh,
.cell-mm {
  background: #f8fafc;
}

.cell-ml,
.cell-lm,
.cell-ll {
  background: #fef2f2;
}

.grid-count {
  font-size: 20px;
  font-weight: 700;
  line-height: 1.1;
}

.grid-label {
  font-size: 12.5px;
  font-weight: 500;
}

.grid-code {
  font-size: 10.5px;
  color: var(--tp-sub);
  letter-spacing: 0.05em;
}

.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}
</style>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { listPositions, type Position } from '@/api/archive'
import {
  deleteCase,
  listCases,
  saveCase,
  type CaseVO,
} from '@/api/promotion'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const loading = ref(false)
const rows = ref<CaseVO[]>([])
const positions = ref<Position[]>([])
const query = reactive({ targetPositionId: null as number | null, keyword: '' })
const canManage = computed(() => auth.can('promotion:case'))

const stats = computed(() => {
  const promoted = rows.value.filter((r) => r.decisionResult === 'PROMOTED').length
  const rejected = rows.value.filter((r) => r.decisionResult === 'REJECTED').length
  const rate = rows.value.length ? ((promoted / rows.value.length) * 100).toFixed(1) : '0.0'
  return [
    { label: '案例总数', value: rows.value.length, unit: '条' },
    { label: '晋升通过', value: promoted, unit: '条' },
    { label: '未通过', value: rejected, unit: '条' },
    { label: '通过率', value: rate, unit: '%' },
  ]
})

async function fetchData() {
  loading.value = true
  try {
    rows.value = await listCases({
      targetPositionId: query.targetPositionId ?? undefined,
      keyword: query.keyword || undefined,
    })
  } finally {
    loading.value = false
  }
}

const dialogVisible = ref(false)
const form = reactive({
  id: null as number | null,
  targetPositionId: 0,
  candidateProfile: '',
  decisionResult: 'PROMOTED',
  decisionYear: new Date().getFullYear(),
  reviewNote: '',
  tags: '',
})

function openCase(row?: CaseVO) {
  Object.assign(form, {
    id: row?.id ?? null,
    targetPositionId: row?.targetPositionId ?? positions.value[0]?.id ?? 0,
    candidateProfile: row?.candidateProfile ?? '',
    decisionResult: row?.decisionResult ?? 'PROMOTED',
    decisionYear: row?.decisionYear ?? new Date().getFullYear(),
    reviewNote: row?.reviewNote ?? '',
    tags: row?.tags ?? '',
  })
  dialogVisible.value = true
}

async function saveForm() {
  if (!form.targetPositionId) {
    ElMessage.warning('请选择目标岗位')
    return
  }
  await saveCase(form.id, {
    targetPositionId: form.targetPositionId,
    candidateProfile: form.candidateProfile,
    decisionResult: form.decisionResult,
    decisionYear: form.decisionYear,
    reviewNote: form.reviewNote,
    tags: form.tags,
  })
  ElMessage.success('晋升案例已保存')
  dialogVisible.value = false
  await fetchData()
}

async function doDelete(row: CaseVO) {
  try {
    await ElMessageBox.confirm(`确定删除「${row.positionName}」的案例？`, '提示', { type: 'warning' })
  } catch {
    return
  }
  await deleteCase(row.id)
  ElMessage.success('已删除')
  await fetchData()
}

onMounted(async () => {
  positions.value = await listPositions()
  await fetchData()
})
</script>

<template>
  <div class="page" v-loading="loading">
    <div class="page-eyebrow">Promotion Cases</div>
    <h2 class="page-title">晋升案例</h2>
    <p class="page-sub">沉淀历史晋升决策与复盘说明，支持按目标岗位与关键词检索，供相似场景参考。</p>

    <div class="stat-grid">
      <div v-for="s in stats" :key="s.label" class="stat-card">
        <div class="stat-label">{{ s.label }}</div>
        <div class="stat-value">{{ s.value }}<span class="unit">{{ s.unit }}</span></div>
      </div>
    </div>

    <div class="toolbar">
      <div class="filters">
        <el-select v-model="query.targetPositionId" placeholder="全部目标岗位" clearable style="width: 190px" @change="fetchData">
          <el-option v-for="p in positions" :key="p.id" :label="p.positionName" :value="p.id" />
        </el-select>
        <el-input v-model="query.keyword" placeholder="复盘说明 / 标签" clearable style="width: 200px" @keyup.enter="fetchData" />
        <el-button type="primary" @click="fetchData">查询</el-button>
      </div>
      <div class="actions">
        <el-button v-if="canManage" type="primary" @click="openCase()">新建案例</el-button>
      </div>
    </div>

    <el-table :data="rows" class="flat-table" style="width: 100%">
      <el-table-column label="目标岗位" min-width="170">
        <template #default="{ row }">
          <div class="cell-main">{{ row.positionName }}</div>
          <div class="cell-sub">{{ row.deptName }} · {{ row.decisionYear }}</div>
        </template>
      </el-table-column>
      <el-table-column label="决策结果" width="100">
        <template #default="{ row }">
          <el-tag size="small" :type="row.decisionResult === 'PROMOTED' ? 'success' : 'danger'">
            {{ row.decisionResult === 'PROMOTED' ? '晋升通过' : '未通过' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="候选人背景" min-width="220">
        <template #default="{ row }">{{ row.candidateProfile || '—' }}</template>
      </el-table-column>
      <el-table-column label="复盘说明" min-width="280">
        <template #default="{ row }">
          <el-tooltip :content="row.reviewNote || '—'" placement="top" :show-after="300">
            <div class="desc-line">{{ row.reviewNote || '—' }}</div>
          </el-tooltip>
        </template>
      </el-table-column>
      <el-table-column label="标签" width="180">
        <template #default="{ row }">
          <div class="tag-wrap">
            <el-tag v-for="tag in (row.tags || '').split(',').filter(Boolean)" :key="tag" size="small" type="info">{{ tag }}</el-tag>
          </div>
        </template>
      </el-table-column>
      <el-table-column v-if="canManage" label="操作" width="110" align="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openCase(row)">编辑</el-button>
          <el-button link type="danger" @click="doDelete(row)">删除</el-button>
        </template>
      </el-table-column>
      <template #empty>
        <div style="padding: 32px 0; color: var(--tp-sub)">暂无晋升案例</div>
      </template>
    </el-table>

    <el-dialog v-model="dialogVisible" :title="form.id ? '编辑晋升案例' : '新建晋升案例'" width="640px">
      <el-form label-position="top">
        <el-row :gutter="16">
          <el-col :span="14">
            <el-form-item label="目标岗位">
              <el-select v-model="form.targetPositionId" filterable style="width: 100%">
                <el-option v-for="p in positions" :key="p.id" :label="p.positionName" :value="p.id" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="10">
            <el-form-item label="决策结果">
              <el-select v-model="form.decisionResult" style="width: 100%">
                <el-option label="晋升通过" value="PROMOTED" />
                <el-option label="未通过" value="REJECTED" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="10"><el-form-item label="决策年度"><el-input-number v-model="form.decisionYear" :min="2000" :max="2100" style="width: 100%" /></el-form-item></el-col>
          <el-col :span="14"><el-form-item label="标签（逗号分隔）"><el-input v-model="form.tags" placeholder="高绩效,跨部门,技术转管理" /></el-form-item></el-col>
          <el-col :span="24"><el-form-item label="候选人背景"><el-input v-model="form.candidateProfile" type="textarea" :rows="2" /></el-form-item></el-col>
          <el-col :span="24"><el-form-item label="复盘说明"><el-input v-model="form.reviewNote" type="textarea" :rows="3" /></el-form-item></el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" @click="saveForm">保存</el-button>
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
.desc-line {
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  font-size: 12.5px;
  color: var(--tp-sub);
  line-height: 1.5;
}
.tag-wrap {
  display: flex;
  gap: 4px;
  flex-wrap: wrap;
}
</style>

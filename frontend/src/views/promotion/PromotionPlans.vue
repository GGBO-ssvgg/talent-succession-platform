<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { listPositions, type Position } from '@/api/archive'
import {
  deletePlan,
  listPlans,
  runFilter,
  savePlan,
  type PlanVO,
} from '@/api/promotion'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const loading = ref(false)
const plans = ref<PlanVO[]>([])
const positions = ref<Position[]>([])
const canManage = computed(() => auth.can('promotion:filter'))

const itemMap: Record<string, string> = {
  PERF: '最近绩效',
  POTENTIAL: '潜力得分',
  SKILL_MATCH: '岗位技能匹配',
  WORK_YEARS: '工龄',
}
const opMap: Record<string, string> = { '>=': '≥', '<=': '≤', '=': '=', IN: '包含', CONTAINS: '包含' }

const stats = computed(() => {
  const conditions = plans.value.reduce((s, p) => s + p.conditions.length, 0)
  const candidates = plans.value.reduce((s, p) => s + p.candidateCount, 0)
  return [
    { label: '晋升方案', value: plans.value.length, unit: '个' },
    { label: '筛选条件', value: conditions, unit: '条' },
    { label: '候选总数', value: candidates, unit: '人' },
    { label: '平均条件/方案', value: plans.value.length ? (conditions / plans.value.length).toFixed(1) : 0, unit: '条' },
  ]
})

async function fetchData() {
  loading.value = true
  try {
    plans.value = await listPlans()
  } finally {
    loading.value = false
  }
}

const dialogVisible = ref(false)
const form = reactive({
  id: null as number | null,
  planName: '',
  targetPositionId: 0,
  description: '',
  conditions: [] as Array<{ conditionItem: string; operator: string; thresholdValue: string; weight: number }>,
})

function openPlan(row?: PlanVO) {
  Object.assign(form, {
    id: row?.id ?? null,
    planName: row?.planName ?? '',
    targetPositionId: row?.targetPositionId ?? positions.value[0]?.id ?? 0,
    description: row?.description ?? '',
    conditions: row?.conditions?.map((c) => ({
      conditionItem: c.conditionItem,
      operator: c.operator,
      thresholdValue: c.thresholdValue,
      weight: Number(c.weight),
    })) ?? [
      { conditionItem: 'PERF', operator: '>=', thresholdValue: '80', weight: 40 },
      { conditionItem: 'POTENTIAL', operator: '>=', thresholdValue: '70', weight: 30 },
    ],
  })
  dialogVisible.value = true
}

function addCondition() {
  form.conditions.push({ conditionItem: 'PERF', operator: '>=', thresholdValue: '80', weight: 10 })
}

function removeCondition(index: number) {
  form.conditions.splice(index, 1)
}

const weightTotal = computed(() => form.conditions.reduce((s, c) => s + Number(c.weight || 0), 0))

async function saveForm() {
  if (!form.planName || !form.targetPositionId) {
    ElMessage.warning('请填写方案名称与目标岗位')
    return
  }
  await savePlan(form.id, {
    planName: form.planName,
    targetPositionId: form.targetPositionId,
    description: form.description,
    conditions: form.conditions,
  })
  ElMessage.success('晋升方案已保存')
  dialogVisible.value = false
  await fetchData()
}

async function doRun(row: PlanVO) {
  const res = await runFilter(row.id)
  ElMessage.success(res.message)
  await fetchData()
}

async function doDelete(row: PlanVO) {
  try {
    await ElMessageBox.confirm(`确定删除晋升方案「${row.planName}」？`, '提示', { type: 'warning' })
  } catch {
    return
  }
  await deletePlan(row.id)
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
    <div class="page-eyebrow">Promotion Plan</div>
    <h2 class="page-title">晋升方案</h2>
    <p class="page-sub">用硬条件 + 权重组合定义晋升筛选口径；方案可运行生成候选名单，权重合计建议 100。</p>

    <div class="stat-grid">
      <div v-for="s in stats" :key="s.label" class="stat-card">
        <div class="stat-label">{{ s.label }}</div>
        <div class="stat-value">{{ s.value }}<span class="unit">{{ s.unit }}</span></div>
      </div>
    </div>

    <div class="toolbar">
      <div class="filters">
        <span class="cell-sub">方案运行后可在「晋升候选」页面查看名单</span>
      </div>
      <div class="actions">
        <el-button v-if="canManage" type="primary" @click="openPlan()">新建方案</el-button>
      </div>
    </div>

    <el-table :data="plans" class="flat-table" style="width: 100%">
      <el-table-column label="方案" min-width="200">
        <template #default="{ row }">
          <div class="cell-main">{{ row.planName }}</div>
          <div class="cell-sub">{{ row.description || '—' }}</div>
        </template>
      </el-table-column>
      <el-table-column prop="positionName" label="目标岗位" width="150" />
      <el-table-column label="筛选条件" min-width="300">
        <template #default="{ row }">
          <div class="cond-wrap">
            <el-tag v-for="c in row.conditions" :key="c.id" size="small" type="info">
              {{ itemMap[c.conditionItem] || c.conditionItem }} {{ opMap[c.operator] || c.operator }} {{ c.thresholdValue }}
              <span v-if="c.weight">（{{ c.weight }}%）</span>
            </el-tag>
            <span v-if="!row.conditions.length" class="cell-sub">默认权重</span>
          </div>
        </template>
      </el-table-column>
      <el-table-column prop="candidateCount" label="候选数" width="86" />
      <el-table-column label="操作" width="160" align="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="doRun(row)">运行筛选</el-button>
          <el-button v-if="canManage" link type="primary" @click="openPlan(row)">编辑</el-button>
          <el-button v-if="canManage" link type="danger" @click="doDelete(row)">删除</el-button>
        </template>
      </el-table-column>
      <template #empty>
        <div style="padding: 32px 0; color: var(--tp-sub)">暂无晋升方案</div>
      </template>
    </el-table>

    <el-dialog v-model="dialogVisible" :title="form.id ? '编辑晋升方案' : '新建晋升方案'" width="700px">
      <el-form label-position="top">
        <el-row :gutter="16">
          <el-col :span="12"><el-form-item label="方案名称"><el-input v-model="form.planName" /></el-form-item></el-col>
          <el-col :span="12">
            <el-form-item label="目标岗位">
              <el-select v-model="form.targetPositionId" filterable style="width: 100%">
                <el-option v-for="p in positions" :key="p.id" :label="`${p.positionName}（${p.deptId}）`" :value="p.id" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="24"><el-form-item label="方案说明"><el-input v-model="form.description" /></el-form-item></el-col>
        </el-row>
        <div class="cond-head">
          <span>筛选条件</span>
          <span class="cell-sub">权重合计 {{ weightTotal }}%</span>
        </div>
        <div v-for="(c, index) in form.conditions" :key="index" class="cond-row">
          <el-select v-model="c.conditionItem" style="width: 150px">
            <el-option v-for="(label, key) in itemMap" :key="key" :label="label" :value="key" />
          </el-select>
          <el-select v-model="c.operator" style="width: 100px">
            <el-option v-for="(label, key) in opMap" :key="key" :label="label" :value="key" />
          </el-select>
          <el-input v-model="c.thresholdValue" placeholder="阈值" style="width: 130px" />
          <el-input-number v-model="c.weight" :min="0" :max="100" style="width: 120px" />
          <el-button link type="danger" @click="removeCondition(index)">删除</el-button>
        </div>
        <el-button link type="primary" @click="addCondition">+ 添加条件</el-button>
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
.cond-wrap {
  display: flex;
  gap: 6px;
  flex-wrap: wrap;
}
.cond-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  font-size: 13px;
  font-weight: 600;
  margin: 8px 0;
}
.cond-row {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 8px;
  flex-wrap: wrap;
}
</style>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  createCompetencyModel,
  deleteCompetencyModel,
  getCompetencyItems,
  listCompetencyModels,
  publishCompetencyModel,
  updateCompetencyModel,
  type CompetencyItemInput,
  type CompetencyModelForm,
  type CompetencyModelVO,
} from '@/api/successionExt'
import { getJobFamilies, type JobFamily } from '@/api/archiveExt'
import { listSkills, type SkillItem } from '@/api/skill'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const loading = ref(false)
const models = ref<CompetencyModelVO[]>([])
const families = ref<JobFamily[]>([])
const skills = ref<SkillItem[]>([])

const stats = computed(() => [
  { label: '模型总数', value: models.value.length, unit: '个' },
  { label: '已发布', value: models.value.filter((m) => m.status === 1).length, unit: '个' },
  { label: '草稿', value: models.value.filter((m) => m.status === 0).length, unit: '个' },
  { label: '条目总数', value: models.value.reduce((s, m) => s + m.itemCount, 0), unit: '条' },
])

const statusMap: Record<number, { label: string; type: 'info' | 'success' | 'warning' }> = {
  0: { label: '草稿', type: 'info' },
  1: { label: '已发布', type: 'success' },
  2: { label: '已归档', type: 'warning' },
}

const canManage = computed(() => auth.can('competency:manage'))

async function fetchAll() {
  loading.value = true
  try {
    const [list, fams, skillList] = await Promise.all([
      listCompetencyModels(),
      getJobFamilies(),
      listSkills(),
    ])
    models.value = list
    families.value = fams
    skills.value = skillList
  } finally {
    loading.value = false
  }
}

const dialogVisible = ref(false)
const saving = ref(false)
const editingId = ref<number | null>(null)
const form = reactive<CompetencyModelForm>({
  modelCode: '',
  modelName: '',
  jobFamilyId: null,
  series: 'P',
  version: 'v1.0',
  description: '',
  items: [],
})

const weightSum = computed(() =>
  form.items.reduce((s, i) => s + (Number(i.weight) || 0), 0),
)

function openCreate() {
  editingId.value = null
  Object.assign(form, {
    modelCode: '',
    modelName: '',
    jobFamilyId: families.value[0]?.id ?? null,
    series: 'P',
    version: 'v1.0',
    description: '',
    items: [],
  })
  addItem()
  dialogVisible.value = true
}

async function openEdit(row: CompetencyModelVO) {
  editingId.value = row.id
  Object.assign(form, {
    modelCode: row.modelCode,
    modelName: row.modelName,
    jobFamilyId: row.jobFamilyId,
    series: row.series,
    version: row.version,
    description: row.description || '',
    items: [],
  })
  const items = await getCompetencyItems(row.id)
  form.items = items.map((i) => ({
    id: i.id,
    itemType: i.itemType,
    skillId: i.skillId,
    itemName: i.itemName,
    requiredLevel: i.requiredLevel,
    weight: Number(i.weight),
    itemDesc: i.itemDesc || '',
    sortNo: i.sortNo,
  }))
  dialogVisible.value = true
}

function addItem() {
  form.items.push({
    itemType: 'SKILL',
    skillId: null,
    itemName: '',
    requiredLevel: 3,
    weight: 10,
    itemDesc: '',
    sortNo: form.items.length,
  })
}

function removeItem(index: number) {
  form.items.splice(index, 1)
}

function onSkillPick(item: CompetencyItemInput, skillId: number) {
  const target = skills.value.find((s) => s.id === skillId)
  if (target) item.itemName = target.name
}

async function saveModel() {
  if (!form.modelCode || !form.modelName) {
    ElMessage.warning('请填写模型编码与名称')
    return
  }
  if (form.items.some((i) => !i.itemName)) {
    ElMessage.warning('存在未命名的条目')
    return
  }
  saving.value = true
  try {
    if (editingId.value) {
      await updateCompetencyModel(editingId.value, { ...form, items: [...form.items] })
      ElMessage.success('模型已更新')
    } else {
      await createCompetencyModel({ ...form, items: [...form.items] })
      ElMessage.success('模型已创建')
    }
    dialogVisible.value = false
    await fetchAll()
  } finally {
    saving.value = false
  }
}

async function doPublish(row: CompetencyModelVO) {
  try {
    await ElMessageBox.confirm(`发布后模型可用于岗位与继任评估，确定发布「${row.modelName}」？`, '发布确认', {
      type: 'warning',
      confirmButtonText: '发布',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  await publishCompetencyModel(row.id)
  ElMessage.success('模型已发布')
  fetchAll()
}

async function doDelete(row: CompetencyModelVO) {
  try {
    await ElMessageBox.confirm(`确定删除模型「${row.modelName}」及其条目？`, '删除确认', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  await deleteCompetencyModel(row.id)
  ElMessage.success('已删除')
  fetchAll()
}

onMounted(fetchAll)
</script>

<template>
  <div class="page">
    <div class="page-eyebrow">Competency</div>
    <h2 class="page-title">胜任力模型库</h2>
    <p class="page-sub">按职位族 / 序列维护技能与素质要求，权重合计 100，发布后供岗位评估与继任计划使用。</p>

    <div class="stat-grid">
      <div v-for="s in stats" :key="s.label" class="stat-card">
        <div class="stat-label">{{ s.label }}</div>
        <div class="stat-value">{{ s.value }}<span class="unit">{{ s.unit }}</span></div>
      </div>
    </div>

    <div class="toolbar">
      <div class="filters">
        <span class="tool-label">共 {{ models.length }} 个模型</span>
      </div>
      <div class="actions">
        <el-button v-if="canManage" type="primary" @click="openCreate">新建模型</el-button>
      </div>
    </div>

    <el-table v-loading="loading" :data="models" class="flat-table" style="width: 100%">
      <el-table-column label="模型" min-width="210">
        <template #default="{ row }">
          <div class="cell-main">{{ row.modelName }}</div>
          <div class="cell-sub">{{ row.modelCode }} · {{ row.version }}</div>
        </template>
      </el-table-column>
      <el-table-column prop="familyName" label="职位族" width="120" show-overflow-tooltip />
      <el-table-column label="序列" width="70" align="center">
        <template #default="{ row }">{{ row.series }}</template>
      </el-table-column>
      <el-table-column label="条目" width="70" align="right">
        <template #default="{ row }">{{ row.itemCount }}</template>
      </el-table-column>
      <el-table-column label="状态" width="86">
        <template #default="{ row }">
          <el-tag size="small" :type="statusMap[row.status]?.type || 'info'">
            {{ statusMap[row.status]?.label || '未知' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="description" label="说明" min-width="190" show-overflow-tooltip />
      <el-table-column label="操作" width="188" align="right">
        <template #default="{ row }">
          <div class="row-ops">
            <el-button link type="primary" @click="openEdit(row)">
              {{ canManage ? '编辑' : '查看' }}
            </el-button>
            <el-button
              v-if="canManage && row.status === 0"
              link
              type="success"
              @click="doPublish(row)"
            >
              发布
            </el-button>
            <el-button v-if="canManage" link type="danger" @click="doDelete(row)">删除</el-button>
          </div>
        </template>
      </el-table-column>
      <template #empty>
        <div style="padding: 32px 0; color: var(--tp-sub)">暂无胜任力模型</div>
      </template>
    </el-table>

    <el-dialog
      v-model="dialogVisible"
      :title="editingId ? '编辑胜任力模型' : '新建胜任力模型'"
      width="800px"
      destroy-on-close
      top="6vh"
    >
      <el-form label-position="top">
        <el-row :gutter="16">
          <el-col :span="8">
            <el-form-item label="模型编码">
              <el-input v-model="form.modelCode" placeholder="如 FAM_TECH_P" :disabled="!canManage" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="模型名称">
              <el-input v-model="form.modelName" placeholder="如 技术序列胜任力模型" :disabled="!canManage" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="职位族">
              <el-select v-model="form.jobFamilyId" clearable style="width: 100%" :disabled="!canManage">
                <el-option v-for="f in families" :key="f.id" :label="f.familyName" :value="f.id" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="序列">
              <el-select v-model="form.series" style="width: 100%" :disabled="!canManage">
                <el-option label="P 专业序列" value="P" />
                <el-option label="M 管理序列" value="M" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="版本">
              <el-input v-model="form.version" :disabled="!canManage" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="权重合计">
              <div :class="['weight-sum', { bad: weightSum !== 100 }]">{{ weightSum }}%</div>
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="模型说明">
              <el-input v-model="form.description" type="textarea" :rows="2" :disabled="!canManage" />
            </el-form-item>
          </el-col>
        </el-row>

        <div class="items-head">
          <span class="items-title">模型条目</span>
          <el-button v-if="canManage" size="small" @click="addItem">添加条目</el-button>
        </div>
        <el-table :data="form.items" size="small" class="flat-table" style="width: 100%">
          <el-table-column label="类型" width="104">
            <template #default="{ row }">
              <el-select v-model="row.itemType" :disabled="!canManage">
                <el-option label="技能" value="SKILL" />
                <el-option label="素质" value="COMPETENCY" />
              </el-select>
            </template>
          </el-table-column>
          <el-table-column label="条目" min-width="190">
            <template #default="{ row }">
              <el-select
                v-if="row.itemType === 'SKILL'"
                v-model="row.skillId"
                filterable
                style="width: 100%"
                :disabled="!canManage"
                @change="onSkillPick(row, row.skillId)"
              >
                <el-option v-for="s in skills" :key="s.id" :label="s.name" :value="s.id" />
              </el-select>
              <el-input v-else v-model="row.itemName" placeholder="素质项名称" :disabled="!canManage" />
            </template>
          </el-table-column>
          <el-table-column label="要求等级" width="118">
            <template #default="{ row }">
              <el-select v-model="row.requiredLevel" :disabled="!canManage">
                <el-option v-for="l in [1, 2, 3, 4, 5]" :key="l" :label="`${l} 级`" :value="l" />
              </el-select>
            </template>
          </el-table-column>
          <el-table-column label="权重 %" width="120">
            <template #default="{ row }">
              <el-input-number
                v-model="row.weight"
                :min="0"
                :max="100"
                :controls="false"
                :disabled="!canManage"
                style="width: 100%"
              />
            </template>
          </el-table-column>
          <el-table-column v-if="canManage" label="操作" width="64" align="right">
            <template #default="{ $index }">
              <el-button link type="danger" @click="removeItem($index)">移除</el-button>
            </template>
          </el-table-column>
          <template #empty>
            <div style="padding: 24px 0; color: var(--tp-sub)">尚未添加条目</div>
          </template>
        </el-table>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">{{ canManage ? '取消' : '关闭' }}</el-button>
        <el-button v-if="canManage" type="primary" :loading="saving" @click="saveModel">保存</el-button>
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
  margin-bottom: 12px;
}

.tool-label {
  font-size: 12px;
  color: var(--tp-sub);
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

.items-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin: 6px 0 8px;
}

.items-title {
  font-size: 13px;
  font-weight: 600;
}

.weight-sum {
  font-size: 18px;
  font-weight: 650;
  color: #2e9e6b;
  line-height: 32px;
}

.weight-sum.bad {
  color: #d08a24;
}
</style>

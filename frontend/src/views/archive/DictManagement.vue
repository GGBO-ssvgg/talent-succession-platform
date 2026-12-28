<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  deleteDictItem,
  deleteDictType,
  getDictItems,
  getDictTypes,
  saveDictItem,
  saveDictType,
  updateDictItem,
  updateDictType,
  type DictItem,
  type DictType,
} from '@/api/archiveExt'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const loading = ref(false)
const types = ref<DictType[]>([])
const items = ref<DictItem[]>([])
const selected = ref<DictType | null>(null)
const canManage = computed(() => auth.can('dict:manage'))

const stats = computed(() => [
  { label: '字典类型', value: types.value.length, unit: '类' },
  { label: '当前字典项', value: items.value.length, unit: '项' },
  { label: '启用项', value: items.value.filter((i) => i.status === 1).length, unit: '项' },
])

async function fetchTypes() {
  types.value = await getDictTypes()
  if (!selected.value && types.value.length) {
    await pickType(types.value[0])
  } else if (selected.value) {
    const latest = types.value.find((t) => t.id === selected.value?.id)
    if (latest) selected.value = latest
  }
}

async function pickType(row: DictType) {
  selected.value = row
  items.value = await getDictItems(row.dictCode)
}

async function fetchAll() {
  loading.value = true
  try {
    await fetchTypes()
  } finally {
    loading.value = false
  }
}

// ---------- 字典类型 ----------
const typeVisible = ref(false)
const typeForm = reactive({ id: null as number | null, dictCode: '', dictName: '', remark: '', status: 1 })

function openType(row?: DictType) {
  Object.assign(typeForm, {
    id: row?.id ?? null,
    dictCode: row?.dictCode ?? '',
    dictName: row?.dictName ?? '',
    remark: row?.remark ?? '',
    status: row?.status ?? 1,
  })
  typeVisible.value = true
}

async function saveTypeForm() {
  if (!typeForm.dictCode || !typeForm.dictName) {
    ElMessage.warning('请填写字典编码与名称')
    return
  }
  const payload = {
    dictCode: typeForm.dictCode,
    dictName: typeForm.dictName,
    remark: typeForm.remark,
    status: typeForm.status,
  }
  if (typeForm.id) await updateDictType(typeForm.id, payload)
  else await saveDictType(payload)
  ElMessage.success('字典类型已保存')
  typeVisible.value = false
  await fetchAll()
}

async function removeType(row: DictType) {
  try {
    await ElMessageBox.confirm(`删除「${row.dictName}」会同时删除其下所有字典项，确定继续？`, '提示', {
      type: 'warning',
    })
  } catch {
    return
  }
  await deleteDictType(row.id)
  if (selected.value?.id === row.id) selected.value = null
  ElMessage.success('已删除')
  await fetchAll()
}

// ---------- 字典项 ----------
const itemVisible = ref(false)
const itemForm = reactive({
  id: null as number | null,
  dictTypeId: 0,
  itemValue: '',
  itemLabel: '',
  sortNo: 0,
  status: 1,
  remark: '',
})

function openItem(row?: DictItem) {
  if (!selected.value) {
    ElMessage.warning('请先选择字典类型')
    return
  }
  Object.assign(itemForm, {
    id: row?.id ?? null,
    dictTypeId: row?.dictTypeId ?? selected.value.id,
    itemValue: row?.itemValue ?? '',
    itemLabel: row?.itemLabel ?? '',
    sortNo: row?.sortNo ?? 0,
    status: row?.status ?? 1,
    remark: row?.remark ?? '',
  })
  itemVisible.value = true
}

async function saveItemForm() {
  if (!itemForm.itemValue || !itemForm.itemLabel) {
    ElMessage.warning('请填写项值与显示名')
    return
  }
  const payload = {
    dictTypeId: itemForm.dictTypeId,
    itemValue: itemForm.itemValue,
    itemLabel: itemForm.itemLabel,
    sortNo: itemForm.sortNo,
    status: itemForm.status,
    remark: itemForm.remark,
  }
  if (itemForm.id) await updateDictItem(itemForm.id, payload)
  else await saveDictItem(payload)
  ElMessage.success('字典项已保存')
  itemVisible.value = false
  if (selected.value) items.value = await getDictItems(selected.value.dictCode)
}

async function removeItem(row: DictItem) {
  try {
    await ElMessageBox.confirm(`确定删除字典项「${row.itemLabel}」？`, '提示', { type: 'warning' })
  } catch {
    return
  }
  await deleteDictItem(row.id)
  ElMessage.success('已删除')
  if (selected.value) items.value = await getDictItems(selected.value.dictCode)
}

onMounted(fetchAll)
</script>

<template>
  <div class="page" v-loading="loading">
    <div class="page-eyebrow">Data Dictionary</div>
    <h2 class="page-title">数据字典</h2>
    <p class="page-sub">统一学历、证书类型、岗位序列等枚举口径；修改后各页面下拉即时生效。</p>

    <div class="stat-grid">
      <div v-for="s in stats" :key="s.label" class="stat-card">
        <div class="stat-label">{{ s.label }}</div>
        <div class="stat-value">{{ s.value }}<span class="unit">{{ s.unit }}</span></div>
      </div>
    </div>

    <div class="split">
      <div class="panel type-panel">
        <div class="panel-head">
          <span>字典类型</span>
          <el-button v-if="canManage" link type="primary" @click="openType()">新建</el-button>
        </div>
        <el-table
          :data="types"
          class="flat-table"
          highlight-current-row
          style="width: 100%"
          @row-click="pickType"
        >
          <el-table-column label="类型" min-width="150">
            <template #default="{ row }">
              <div class="cell-main">{{ row.dictName }}</div>
              <div class="cell-sub">{{ row.dictCode }}</div>
            </template>
          </el-table-column>
          <el-table-column v-if="canManage" label="操作" width="86" align="right">
            <template #default="{ row }">
              <el-button link type="primary" @click.stop="openType(row)">编辑</el-button>
            </template>
          </el-table-column>
          <template #empty>
            <div style="padding: 24px 0; color: var(--tp-sub)">暂无字典类型</div>
          </template>
        </el-table>
      </div>

      <div class="panel item-panel">
        <div class="panel-head">
          <span>{{ selected ? `${selected.dictName} · 字典项` : '字典项' }}</span>
          <div class="head-actions">
            <el-button v-if="canManage && selected" link type="danger" @click="removeType(selected)">
              删除该类型
            </el-button>
            <el-button v-if="canManage && selected" link type="primary" @click="openItem()">新增项</el-button>
          </div>
        </div>
        <el-table :data="items" class="flat-table" style="width: 100%">
          <el-table-column prop="itemValue" label="项值" width="140" />
          <el-table-column prop="itemLabel" label="显示名" min-width="170" />
          <el-table-column prop="sortNo" label="排序" width="80" />
          <el-table-column label="状态" width="88">
            <template #default="{ row }">
              <el-tag size="small" :type="row.status === 1 ? 'success' : 'info'">
                {{ row.status === 1 ? '启用' : '停用' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="remark" label="备注" min-width="160" />
          <el-table-column v-if="canManage" label="操作" width="100" align="right">
            <template #default="{ row }">
              <el-button link type="primary" @click="openItem(row)">编辑</el-button>
              <el-button link type="danger" @click="removeItem(row)">删除</el-button>
            </template>
          </el-table-column>
          <template #empty>
            <div style="padding: 24px 0; color: var(--tp-sub)">选择左侧字典类型后查看字典项</div>
          </template>
        </el-table>
      </div>
    </div>

    <el-dialog v-model="typeVisible" :title="typeForm.id ? '编辑字典类型' : '新建字典类型'" width="500px">
      <el-form label-position="top">
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="字典编码"><el-input v-model="typeForm.dictCode" placeholder="如 education" /></el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="字典名称"><el-input v-model="typeForm.dictName" /></el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="状态">
              <el-select v-model="typeForm.status" style="width: 100%">
                <el-option label="启用" :value="1" />
                <el-option label="停用" :value="0" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="备注"><el-input v-model="typeForm.remark" /></el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="typeVisible = false">取消</el-button>
        <el-button type="primary" @click="saveTypeForm">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="itemVisible" :title="itemForm.id ? '编辑字典项' : '新增字典项'" width="500px">
      <el-form label-position="top">
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="项值"><el-input v-model="itemForm.itemValue" /></el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="显示名"><el-input v-model="itemForm.itemLabel" /></el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="排序">
              <el-input-number v-model="itemForm.sortNo" :min="0" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="状态">
              <el-select v-model="itemForm.status" style="width: 100%">
                <el-option label="启用" :value="1" />
                <el-option label="停用" :value="0" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="备注"><el-input v-model="itemForm.remark" /></el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="itemVisible = false">取消</el-button>
        <el-button type="primary" @click="saveItemForm">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.split {
  display: grid;
  grid-template-columns: 340px 1fr;
  gap: 18px;
  align-items: start;
}

.panel {
  border: 1px solid var(--tp-border);
  border-radius: 10px;
  overflow: hidden;
}

.panel-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 10px 14px;
  font-size: 13px;
  font-weight: 600;
  border-bottom: 1px solid var(--tp-border);
}

.head-actions {
  display: flex;
  align-items: center;
  gap: 6px;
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
</style>

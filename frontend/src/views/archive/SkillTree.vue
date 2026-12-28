<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  createCategory,
  createSkill,
  deleteCategory,
  deleteSkill,
  getSkillTree,
  updateCategory,
  updateSkill,
  type CategoryNode,
  type SkillItem,
} from '@/api/skill'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()

const loading = ref(false)
const tree = ref<CategoryNode[]>([])
const activeId = ref<number | null>(null)

const activeCategory = computed(() => tree.value.find((c) => c.id === activeId.value) || null)

const categoryDialog = ref(false)
const categoryEditingId = ref<number | null>(null)
const categoryForm = reactive({ categoryName: '', sortNo: 0 })

const skillDialog = ref(false)
const skillEditingId = ref<number | null>(null)
const skillForm = reactive({ skillName: '', skillDesc: '', isCore: 0 })

async function load() {
  loading.value = true
  try {
    tree.value = await getSkillTree()
    if (!activeId.value && tree.value.length) {
      activeId.value = tree.value[0].id
    }
  } finally {
    loading.value = false
  }
}

function selectCategory(id: number) {
  activeId.value = id
}

function openCategoryCreate() {
  categoryEditingId.value = null
  categoryForm.categoryName = ''
  categoryForm.sortNo = (tree.value.length + 1) * 10
  categoryDialog.value = true
}

function openCategoryEdit(c: CategoryNode) {
  categoryEditingId.value = c.id
  categoryForm.categoryName = c.name
  categoryForm.sortNo = c.sortNo
  categoryDialog.value = true
}

async function submitCategory() {
  if (!categoryForm.categoryName.trim()) {
    ElMessage.warning('请输入分类名称')
    return
  }
  if (categoryEditingId.value) {
    await updateCategory(categoryEditingId.value, { ...categoryForm })
    ElMessage.success('已保存')
  } else {
    const id = await createCategory({ ...categoryForm })
    activeId.value = id
    ElMessage.success('已新增分类')
  }
  categoryDialog.value = false
  load()
}

async function removeCategory(c: CategoryNode) {
  try {
    await ElMessageBox.confirm(`删除分类「${c.name}」？`, '提示', { type: 'warning' })
  } catch {
    return
  }
  await deleteCategory(c.id)
  ElMessage.success('已删除')
  if (activeId.value === c.id) {
    activeId.value = null
  }
  load()
}

function openSkillCreate() {
  if (!activeCategory.value) return
  skillEditingId.value = null
  skillForm.skillName = ''
  skillForm.skillDesc = ''
  skillForm.isCore = 0
  skillDialog.value = true
}

function openSkillEdit(s: SkillItem) {
  skillEditingId.value = s.id
  skillForm.skillName = s.name
  skillForm.skillDesc = s.desc || ''
  skillForm.isCore = s.isCore || 0
  skillDialog.value = true
}

async function submitSkill() {
  if (!activeCategory.value) return
  if (!skillForm.skillName.trim()) {
    ElMessage.warning('请输入技能名称')
    return
  }
  const payload = { categoryId: activeCategory.value.id, ...skillForm }
  if (skillEditingId.value) {
    await updateSkill(skillEditingId.value, payload)
    ElMessage.success('已保存')
  } else {
    await createSkill(payload)
    ElMessage.success('已新增技能')
  }
  skillDialog.value = false
  load()
}

async function removeSkill(s: SkillItem) {
  try {
    await ElMessageBox.confirm(`删除技能「${s.name}」？`, '提示', { type: 'warning' })
  } catch {
    return
  }
  await deleteSkill(s.id)
  ElMessage.success('已删除')
  load()
}

onMounted(load)
</script>

<template>
  <div class="page">
    <h2 class="page-title">技能树</h2>
    <p class="page-sub">企业标准化技能体系，供人才画像、岗位匹配与培训推荐使用</p>

    <div class="cat-bar tp-card" v-loading="loading">
      <span class="bar-title">技能分类</span>
      <ul class="cat-list">
        <li
          v-for="c in tree"
          :key="c.id"
          :class="{ active: c.id === activeId }"
          @click="selectCategory(c.id)"
        >
          <span class="cat-name">{{ c.name }}</span>
          <span class="cat-count">{{ c.skills.length }}</span>
        </li>
        <li v-if="!tree.length" class="empty">暂无分类</li>
      </ul>
      <el-button v-if="auth.can('skill:manage')" link type="primary" @click="openCategoryCreate">
        新增
      </el-button>
    </div>

    <div class="tp-card main">
      <div class="main-head">
        <div>
          <span class="title">{{ activeCategory?.name || '请选择分类' }}</span>
          <span v-if="activeCategory" class="count">
            共 {{ activeCategory.skills.length }} 项
          </span>
        </div>
        <div v-if="activeCategory" class="actions">
          <el-button v-if="auth.can('skill:manage')" link type="primary" @click="openCategoryEdit(activeCategory)">
            改名
          </el-button>
          <el-button v-if="auth.can('skill:manage')" link type="danger" @click="removeCategory(activeCategory)">
            删除分类
          </el-button>
          <el-button v-if="auth.can('skill:manage')" type="primary" plain size="small" @click="openSkillCreate">
            新增技能
          </el-button>
        </div>
      </div>

      <el-table :data="activeCategory?.skills || []" stripe>
        <el-table-column prop="name" label="技能名称" min-width="160" />
        <el-table-column prop="desc" label="说明" min-width="220" show-overflow-tooltip />
        <el-table-column label="核心" width="90">
          <template #default="{ row }">
            <el-tag v-if="row.isCore" size="small" type="danger">核心</el-tag>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="130">
          <template #default="{ row }">
            <el-button v-if="auth.can('skill:manage')" link type="primary" @click="openSkillEdit(row)">
              编辑
            </el-button>
            <el-button v-if="auth.can('skill:manage')" link type="danger" @click="removeSkill(row)">
              删除
            </el-button>
          </template>
        </el-table-column>
        <template #empty>
          <div style="padding: 40px 0; color: var(--tp-sub)">该分类下暂无技能</div>
        </template>
      </el-table>
    </div>

    <el-dialog v-model="categoryDialog" :title="categoryEditingId ? '编辑分类' : '新增分类'" width="420px">
      <el-form label-position="top">
        <el-form-item label="名称">
          <el-input v-model="categoryForm.categoryName" maxlength="20" />
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number
            v-model="categoryForm.sortNo"
            :min="0"
            :max="999"
            :controls="false"
            style="width: 120px"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="categoryDialog = false">取消</el-button>
        <el-button type="primary" @click="submitCategory">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="skillDialog" :title="skillEditingId ? '编辑技能' : '新增技能'" width="500px">
      <el-form label-position="top">
        <el-row :gutter="16">
          <el-col :span="16">
            <el-form-item label="名称">
              <el-input v-model="skillForm.skillName" maxlength="30" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="核心技能">
              <el-switch v-model="skillForm.isCore" :active-value="1" :inactive-value="0" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="说明">
          <el-input v-model="skillForm.skillDesc" type="textarea" :rows="3" maxlength="120" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="skillDialog = false">取消</el-button>
        <el-button type="primary" @click="submitSkill">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.cat-bar {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 10px 14px;
  margin-bottom: 14px;
}

.bar-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--tp-sub);
  white-space: nowrap;
}

.cat-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex: 1;
  gap: 8px;
  min-width: 0;
}

.cat-list li {
  flex: 1;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  padding: 8px 10px;
  border-radius: 6px;
  cursor: pointer;
  font-size: 13px;
  white-space: nowrap;
  overflow: hidden;
  transition: background 0.15s;
}

.cat-list li:hover {
  background: #f4f7fd;
}

.cat-list li.active {
  background: #eef3ff;
  color: var(--tp-primary);
  font-weight: 600;
}

.cat-name {
  overflow: hidden;
  text-overflow: ellipsis;
}

.cat-count {
  color: var(--tp-sub);
  font-size: 12px;
  flex: none;
}

.cat-list li.empty {
  color: var(--tp-sub);
  cursor: default;
  justify-content: center;
}

.main {
  padding: 0;
  overflow: hidden;
}

.main-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 14px 16px;
  border-bottom: 1px solid var(--tp-line);
}

.title {
  font-size: 14px;
  font-weight: 600;
}

.count {
  color: var(--tp-sub);
  font-size: 12px;
  margin-left: 8px;
}

.actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.muted {
  color: var(--tp-sub);
}
</style>

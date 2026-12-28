<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { listDepartments, type Department } from '@/api/archive'
import {
  getGrades,
  getJobFamilies,
  type GradeRow,
  type JobFamily,
} from '@/api/archiveExt'
import {
  createJobFamily,
  createJobGrade,
  deleteJobFamily,
  deleteJobGrade,
  listPositionRows,
  updateJobFamily,
  updateJobGrade,
  type JobFamilyForm,
  type JobGradeForm,
  type PositionRow,
} from '@/api/archiveS2'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const loading = ref(false)
const tab = ref('positions')
const depts = ref<Department[]>([])
const positions = ref<PositionRow[]>([])
const families = ref<JobFamily[]>([])
const grades = ref<GradeRow[]>([])

const query = reactive({ deptId: null as number | null, keyword: '', isKey: null as number | null })
const canManage = computed(() => auth.can('position:frame:manage'))

const stats = computed(() => {
  const head = positions.value.reduce((s, p) => s + (p.headcount || 0), 0)
  const gap = positions.value.reduce((s, p) => s + (p.gapNum || 0), 0)
  return [
    { label: '岗位数', value: positions.value.length, unit: '个' },
    { label: '关键岗位', value: positions.value.filter((p) => p.isKey === 1).length, unit: '个' },
    { label: '编制总数', value: head, unit: '人' },
    { label: '编制缺口', value: gap, unit: '人', danger: gap > 0 },
  ]
})

async function fetchAll() {
  loading.value = true
  try {
    const [p, f, g] = await Promise.all([
      listPositionRows({
        deptId: query.deptId || undefined,
        keyword: query.keyword || undefined,
        isKey: query.isKey ?? undefined,
      }),
      getJobFamilies(),
      getGrades(),
    ])
    positions.value = p
    families.value = f
    grades.value = g
  } finally {
    loading.value = false
  }
}

function search() {
  fetchAll()
}

function resetQuery() {
  query.deptId = null
  query.keyword = ''
  query.isKey = null
  fetchAll()
}

// ---------- 职位族 ----------
const familyVisible = ref(false)
const familyForm = reactive<JobFamilyForm & { id: number | null }>({
  id: null,
  familyCode: '',
  familyName: '',
  description: '',
  sortNo: 0,
  status: 1,
})

function openFamily(row?: JobFamily) {
  Object.assign(familyForm, {
    id: row?.id ?? null,
    familyCode: row?.familyCode ?? '',
    familyName: row?.familyName ?? '',
    description: row?.description ?? '',
    sortNo: row?.sortNo ?? 0,
    status: row?.status ?? 1,
  })
  familyVisible.value = true
}

async function saveFamily() {
  if (!familyForm.familyCode || !familyForm.familyName) {
    ElMessage.warning('请填写职位族编码与名称')
    return
  }
  const payload: JobFamilyForm = {
    familyCode: familyForm.familyCode,
    familyName: familyForm.familyName,
    description: familyForm.description,
    sortNo: familyForm.sortNo,
    status: familyForm.status,
  }
  if (familyForm.id) await updateJobFamily(familyForm.id, payload)
  else await createJobFamily(payload)
  ElMessage.success('职位族已保存')
  familyVisible.value = false
  await fetchAll()
}

async function removeFamily(row: JobFamily) {
  try {
    await ElMessageBox.confirm(`确定删除职位族「${row.familyName}」？`, '提示', { type: 'warning' })
  } catch {
    return
  }
  await deleteJobFamily(row.id)
  ElMessage.success('已删除')
  await fetchAll()
}

// ---------- 职级 ----------
const gradeVisible = ref(false)
const gradeForm = reactive<JobGradeForm & { id: number | null }>({
  id: null,
  gradeCode: '',
  gradeName: '',
  jobFamilyId: null,
  series: 'P',
  levelNo: 0,
  minSalary: 0,
  maxSalary: 0,
  description: '',
  status: 1,
})

function openGrade(row?: GradeRow) {
  Object.assign(gradeForm, {
    id: row?.id ?? null,
    gradeCode: row?.gradeCode ?? '',
    gradeName: row?.gradeName ?? '',
    jobFamilyId: row?.jobFamilyId ?? null,
    series: row?.series ?? 'P',
    levelNo: row?.levelNo ?? 0,
    minSalary: row?.minSalary ?? 0,
    maxSalary: row?.maxSalary ?? 0,
    description: '',
    status: 1,
  })
  gradeVisible.value = true
}

async function saveGrade() {
  if (!gradeForm.gradeCode || !gradeForm.gradeName) {
    ElMessage.warning('请填写职级编码与名称')
    return
  }
  const payload: JobGradeForm = {
    gradeCode: gradeForm.gradeCode,
    gradeName: gradeForm.gradeName,
    jobFamilyId: gradeForm.jobFamilyId,
    series: gradeForm.series,
    levelNo: gradeForm.levelNo,
    minSalary: gradeForm.minSalary,
    maxSalary: gradeForm.maxSalary,
    description: gradeForm.description,
    status: gradeForm.status,
  }
  if (gradeForm.id) await updateJobGrade(gradeForm.id, payload)
  else await createJobGrade(payload)
  ElMessage.success('职级已保存')
  gradeVisible.value = false
  await fetchAll()
}

async function removeGrade(row: GradeRow) {
  try {
    await ElMessageBox.confirm(`确定删除职级「${row.gradeName}」？`, '提示', { type: 'warning' })
  } catch {
    return
  }
  await deleteJobGrade(row.id)
  ElMessage.success('已删除')
  await fetchAll()
}

onMounted(async () => {
  depts.value = await listDepartments()
  await fetchAll()
})
</script>

<template>
  <div class="page" v-loading="loading">
    <div class="page-eyebrow">Position Framework</div>
    <h2 class="page-title">岗位与职级</h2>
    <p class="page-sub">职位族、序列与职级带宽、岗位说明书；编制与在岗缺口随员工数据实时汇总。</p>

    <div class="stat-grid">
      <div v-for="s in stats" :key="s.label" class="stat-card">
        <div class="stat-label">{{ s.label }}</div>
        <div :class="['stat-value', { danger: s.danger }]">
          {{ s.value }}<span class="unit">{{ s.unit }}</span>
        </div>
      </div>
    </div>

    <div class="toolbar">
      <div class="filters">
        <el-select v-model="query.deptId" placeholder="全部部门" clearable style="width: 150px">
          <el-option v-for="d in depts" :key="d.id" :label="d.deptName" :value="d.id" />
        </el-select>
        <el-input
          v-model="query.keyword"
          placeholder="岗位名称 / 编码"
          clearable
          style="width: 190px"
          @keyup.enter="search"
        />
        <el-select v-model="query.isKey" placeholder="全部岗位" clearable style="width: 120px">
          <el-option label="关键岗位" :value="1" />
          <el-option label="非关键" :value="0" />
        </el-select>
        <el-button type="primary" @click="search">查询</el-button>
        <el-button @click="resetQuery">重置</el-button>
      </div>
      <div class="actions">
        <el-button
          v-if="canManage && tab !== 'positions'"
          type="primary"
          @click="tab === 'families' ? openFamily() : openGrade()"
        >
          新建{{ tab === 'families' ? '职位族' : '职级' }}
        </el-button>
      </div>
    </div>

    <el-tabs v-model="tab" class="tab-block">
      <el-tab-pane label="岗位分布" name="positions">
        <el-table :data="positions" class="flat-table" style="width: 100%">
          <el-table-column label="岗位" min-width="210">
            <template #default="{ row }">
              <div class="cell-main">{{ row.positionName }}</div>
              <div class="cell-sub">{{ row.positionCode }} · {{ row.positionLevel }}</div>
            </template>
          </el-table-column>
          <el-table-column prop="deptName" label="所属部门" width="130" />
          <el-table-column label="编制 / 在岗" width="130">
            <template #default="{ row }">
              {{ row.headcount }} / {{ row.onboardCount }}
              <el-tag v-if="row.gapNum > 0" size="small" type="warning" style="margin-left: 6px">
                缺 {{ row.gapNum }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="类型" width="92">
            <template #default="{ row }">
              <el-tag size="small" :type="row.isKey === 1 ? 'danger' : 'info'">
                {{ row.isKey === 1 ? '关键岗位' : '普通岗位' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="岗位说明书" min-width="260">
            <template #default="{ row }">
              <el-tooltip :content="row.description || '暂无说明书'" placement="top" :show-after="300">
                <div class="desc-line">{{ row.description || '暂未维护岗位说明书' }}</div>
              </el-tooltip>
            </template>
          </el-table-column>
          <template #empty>
            <div style="padding: 32px 0; color: var(--tp-sub)">暂无岗位数据</div>
          </template>
        </el-table>
      </el-tab-pane>

      <el-tab-pane label="职位族" name="families">
        <el-table :data="families" class="flat-table" style="width: 100%">
          <el-table-column prop="familyCode" label="编码" width="110" />
          <el-table-column prop="familyName" label="职位族名称" width="160" />
          <el-table-column prop="description" label="说明" min-width="300" />
          <el-table-column prop="sortNo" label="排序" width="80" />
          <el-table-column label="状态" width="90">
            <template #default="{ row }">
              <el-tag size="small" :type="row.status === 1 ? 'success' : 'info'">
                {{ row.status === 1 ? '启用' : '停用' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column v-if="canManage" label="操作" width="120" align="right">
            <template #default="{ row }">
              <el-button link type="primary" @click="openFamily(row)">编辑</el-button>
              <el-button link type="danger" @click="removeFamily(row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <el-tab-pane label="职级带宽" name="grades">
        <el-table :data="grades" class="flat-table" style="width: 100%">
          <el-table-column prop="gradeCode" label="职级" width="90" />
          <el-table-column prop="gradeName" label="名称" min-width="170" />
          <el-table-column prop="familyName" label="职位族" width="120" />
          <el-table-column label="序列" width="80">
            <template #default="{ row }">
              <el-tag size="small" type="info">{{ row.series }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="levelNo" label="层级" width="80" />
          <el-table-column label="薪酬带宽（展示）" width="190">
            <template #default="{ row }">
              {{ Number(row.minSalary).toLocaleString() }} ~ {{ Number(row.maxSalary).toLocaleString() }}
            </template>
          </el-table-column>
          <el-table-column v-if="canManage" label="操作" width="120" align="right">
            <template #default="{ row }">
              <el-button link type="primary" @click="openGrade(row)">编辑</el-button>
              <el-button link type="danger" @click="removeGrade(row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>
    </el-tabs>

    <el-dialog v-model="familyVisible" :title="familyForm.id ? '编辑职位族' : '新建职位族'" width="520px">
      <el-form label-position="top">
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="职位族编码"><el-input v-model="familyForm.familyCode" /></el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="职位族名称"><el-input v-model="familyForm.familyName" /></el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="排序"><el-input-number v-model="familyForm.sortNo" :min="0" /></el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="状态">
              <el-select v-model="familyForm.status">
                <el-option label="启用" :value="1" />
                <el-option label="停用" :value="0" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="说明">
              <el-input v-model="familyForm.description" type="textarea" :rows="2" />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="familyVisible = false">取消</el-button>
        <el-button type="primary" @click="saveFamily">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="gradeVisible" :title="gradeForm.id ? '编辑职级' : '新建职级'" width="560px">
      <el-form label-position="top">
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="职级编码"><el-input v-model="gradeForm.gradeCode" /></el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="职级名称"><el-input v-model="gradeForm.gradeName" /></el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="职位族">
              <el-select v-model="gradeForm.jobFamilyId" clearable style="width: 100%">
                <el-option v-for="f in families" :key="f.id" :label="f.familyName" :value="f.id" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="序列">
              <el-select v-model="gradeForm.series" style="width: 100%">
                <el-option label="专业 P" value="P" />
                <el-option label="管理 M" value="M" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="层级序号">
              <el-input-number v-model="gradeForm.levelNo" :min="0" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="状态">
              <el-select v-model="gradeForm.status" style="width: 100%">
                <el-option label="启用" :value="1" />
                <el-option label="停用" :value="0" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="带宽下限">
              <el-input-number v-model="gradeForm.minSalary" :min="0" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="带宽上限">
              <el-input-number v-model="gradeForm.maxSalary" :min="0" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="说明">
              <el-input v-model="gradeForm.description" type="textarea" :rows="2" />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="gradeVisible = false">取消</el-button>
        <el-button type="primary" @click="saveGrade">保存</el-button>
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
</style>

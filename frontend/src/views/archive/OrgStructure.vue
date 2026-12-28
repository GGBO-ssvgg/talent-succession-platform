<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  getGrades,
  getHeadcount,
  getJobFamilies,
  getOrgTree,
  scanHeadcount,
  updateHeadcount,
  type GradeRow,
  type HeadcountRow,
  type JobFamily,
  type OrgNode,
} from '@/api/archiveExt'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const year = ref(new Date().getFullYear())
const tree = ref<OrgNode[]>([])
const rows = ref<HeadcountRow[]>([])
const grades = ref<GradeRow[]>([])
const families = ref<JobFamily[]>([])
const loading = ref(false)
const scanning = ref(false)

const stats = computed(() => {
  const headcount = rows.value.reduce((s, r) => s + (r.headcount || 0), 0)
  const onboard = rows.value.reduce((s, r) => s + (r.onboardCount || 0), 0)
  const gap = rows.value.reduce((s, r) => s + (r.gapNum || 0), 0)
  return [
    { label: '部门数', value: rows.value.length, unit: '个' },
    { label: '编制总数', value: headcount, unit: '人' },
    { label: '在岗人数', value: onboard, unit: '人' },
    { label: '编制缺口', value: gap, unit: '人', danger: gap > 0 },
  ]
})

const editVisible = ref(false)
const editForm = reactive({ deptId: 0, deptName: '', headcount: 0, remark: '' })

async function fetchAll() {
  loading.value = true
  try {
    const [t, h, g, f] = await Promise.all([
      getOrgTree(),
      getHeadcount(year.value),
      getGrades(),
      getJobFamilies(),
    ])
    tree.value = t
    rows.value = h
    grades.value = g
    families.value = f
  } finally {
    loading.value = false
  }
}

async function doScan() {
  scanning.value = true
  try {
    rows.value = await scanHeadcount(year.value)
    tree.value = await getOrgTree()
    ElMessage.success('编制扫描完成，已回写在岗人数与缺口')
  } finally {
    scanning.value = false
  }
}

function openEdit(row: HeadcountRow) {
  editForm.deptId = row.deptId
  editForm.deptName = row.deptName
  editForm.headcount = row.headcount
  editForm.remark = row.remark || ''
  editVisible.value = true
}

async function saveEdit() {
  await updateHeadcount(editForm.deptId, year.value, {
    headcount: editForm.headcount,
    remark: editForm.remark,
  })
  ElMessage.success('编制已保存')
  editVisible.value = false
  rows.value = await getHeadcount(year.value)
  tree.value = await getOrgTree()
}

function gapType(row: HeadcountRow) {
  if (row.gapNum >= 5) return 'danger'
  if (row.gapNum > 0) return 'warning'
  return 'success'
}

onMounted(fetchAll)
</script>

<template>
  <div class="page" v-loading="loading">
    <div class="page-eyebrow">Organization</div>
    <h2 class="page-title">组织架构</h2>
    <p class="page-sub">部门树、负责人、编制与在岗缺口；扫描时按当前在职员工回写。</p>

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
        <span class="tool-label">编制年度</span>
        <el-select v-model="year" style="width: 120px" @change="fetchAll">
          <el-option v-for="y in [year - 1, year, year + 1]" :key="y" :label="`${y} 年`" :value="y" />
        </el-select>
      </div>
      <div class="actions">
        <el-button v-if="auth.can('org:manage')" type="primary" :loading="scanning" @click="doScan">
          扫描编制
        </el-button>
      </div>
    </div>

    <div class="split">
      <div class="panel tree-panel">
        <div class="panel-head">部门树</div>
        <el-tree
          :data="tree"
          node-key="id"
          default-expand-all
          :expand-on-click-node="false"
          class="org-tree"
        >
          <template #default="{ data }">
            <div class="tree-node">
              <div class="tree-name">
                {{ data.deptName }}
                <span class="tree-code">{{ data.deptCode }}</span>
              </div>
              <div class="tree-meta">
                <span>{{ data.onboardCount }}/{{ data.headcount }} 人</span>
                <el-tag size="small" :type="data.gapNum > 0 ? 'warning' : 'success'">
                  缺口 {{ data.gapNum }}
                </el-tag>
              </div>
            </div>
          </template>
        </el-tree>
      </div>

      <div class="panel table-panel">
        <div class="panel-head">
          编制明细
          <span class="panel-sub">{{ rows.length }} 个部门 · {{ year }} 年</span>
        </div>
        <el-table :data="rows" class="flat-table" style="width: 100%">
          <el-table-column prop="deptName" label="部门" min-width="130" />
          <el-table-column prop="headcount" label="编制" width="76" align="right" />
          <el-table-column prop="onboardCount" label="在岗" width="76" align="right" />
          <el-table-column label="缺口" width="84" align="right">
            <template #default="{ row }">
              <el-tag size="small" :type="gapType(row)">{{ row.gapNum }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="饱和度" width="92" align="right">
            <template #default="{ row }">{{ row.rate }}%</template>
          </el-table-column>
          <el-table-column prop="remark" label="备注" min-width="110" show-overflow-tooltip />
          <el-table-column v-if="auth.can('org:manage')" label="操作" width="72" align="right">
            <template #default="{ row }">
              <el-button link type="primary" @click="openEdit(row)">调整</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>

    <div class="panel grade-panel">
      <div class="panel-head">
        职位族与职级带宽
        <span class="panel-sub">{{ families.length }} 个职位族 · {{ grades.length }} 个职级</span>
      </div>
      <div class="family-row">
        <div v-for="f in families" :key="f.id" class="family-chip">
          <span class="family-name">{{ f.familyName }}</span>
          <span class="family-code">{{ f.familyCode }}</span>
        </div>
      </div>
      <el-table :data="grades" class="flat-table" style="width: 100%">
        <el-table-column prop="gradeCode" label="职级" width="84" />
        <el-table-column prop="gradeName" label="名称" min-width="130" />
        <el-table-column prop="series" label="序列" width="70" />
        <el-table-column prop="levelNo" label="层级" width="70" align="center" />
        <el-table-column prop="familyName" label="职位族" width="110" />
        <el-table-column label="带宽" min-width="160">
          <template #default="{ row }">
            {{ row.minSalary }} ~ {{ row.maxSalary }}
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-dialog v-model="editVisible" :title="`调整编制 · ${editForm.deptName}`" width="420px">
      <el-form label-position="top">
        <el-form-item :label="`${year} 年编制人数`">
          <el-input-number v-model="editForm.headcount" :min="0" :max="9999" style="width: 100%" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="editForm.remark" placeholder="调整原因，可选" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editVisible = false">取消</el-button>
        <el-button type="primary" @click="saveEdit">保存</el-button>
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

.stat-value.danger {
  color: #d9534f;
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

.filters {
  display: flex;
  align-items: center;
  gap: 8px;
}

.tool-label {
  font-size: 12px;
  color: var(--tp-sub);
}

.split {
  display: grid;
  grid-template-columns: 330px 1fr;
  gap: 12px;
  margin-bottom: 12px;
}

.panel {
  background: #fff;
  border: 1px solid var(--tp-line);
  border-radius: 8px;
  overflow: hidden;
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

.panel-sub {
  font-size: 11px;
  font-weight: 400;
  color: var(--tp-sub);
}

.tree-panel {
  max-height: 520px;
  overflow-y: auto;
}

.org-tree {
  padding: 8px 6px 12px;
}

.tree-node {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  width: 100%;
  padding-right: 8px;
}

.tree-name {
  font-size: 12.5px;
  font-weight: 500;
}

.tree-code {
  font-size: 10px;
  color: var(--tp-sub);
  margin-left: 4px;
}

.tree-meta {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 11px;
  color: var(--tp-sub);
}

.grade-panel {
  margin-bottom: 16px;
}

.family-row {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  padding: 12px 16px 4px;
}

.family-chip {
  display: flex;
  align-items: center;
  gap: 6px;
  border: 1px solid var(--tp-line);
  background: #fafbfd;
  border-radius: 6px;
  padding: 5px 10px;
  font-size: 12px;
}

.family-code {
  font-size: 10px;
  color: var(--tp-sub);
}
</style>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useEmployeePicker } from '@/composables/useEmployeePicker'
import {
  addPoolMember,
  calcPool,
  createPool,
  getPoolDetail,
  listPoolMembers,
  listPools,
  removePoolMember,
  updatePool,
  type PoolDetail,
  type PoolMemberVO,
  type PoolSaveForm,
  type PoolVO,
} from '@/api/successionS2'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const loading = ref(false)
const pools = ref<PoolVO[]>([])
const selectedId = ref<number | null>(null)
const detail = ref<PoolDetail | null>(null)
const members = ref<PoolMemberVO[]>([])
const memberTotal = ref(0)
const { employees, employeeLoading, searchEmployees } = useEmployeePicker()

const canManage = computed(() => auth.can('pool:manage') || auth.can('talentpool:manage'))
const selectedPool = computed(() => pools.value.find((p) => p.id === selectedId.value) || null)

const query = reactive({
  pageNo: 1,
  pageSize: 10,
  keyword: '',
  readiness: '',
  status: 1 as number | null,
})

const typeMap: Record<string, { label: string; color: string }> = {
  HIPO: { label: '高潜池', color: '#7c3aed' },
  KEY_POS: { label: '关键岗池', color: '#dc2626' },
  BACKUP: { label: '后备池', color: '#2563eb' },
}

const readinessMap: Record<string, string> = {
  IMMEDIATE: '立即可用',
  ONE_YEAR: '1 年内',
  TWO_YEAR: '2 年内',
}

const stats = computed(() => [
  { label: '在池人数', value: detail.value?.memberCount ?? 0, unit: '人' },
  { label: '平均潜力', value: detail.value?.avgPotential ?? 0, unit: '分' },
  { label: '平均绩效', value: detail.value?.avgPerformance ?? 0, unit: '分' },
  {
    label: '就绪结构',
    value: `${detail.value?.immediateCount ?? 0}/${detail.value?.oneYearCount ?? 0}/${detail.value?.twoYearCount ?? 0}`,
    unit: '人',
  },
])

async function fetchPools() {
  pools.value = await listPools()
  if (!selectedId.value && pools.value.length) {
    selectedId.value = pools.value[0].id
  }
  if (selectedId.value) {
    detail.value = await getPoolDetail(selectedId.value)
  }
}

async function fetchMembers() {
  if (!selectedId.value) {
    members.value = []
    memberTotal.value = 0
    return
  }
  const res = await listPoolMembers(selectedId.value, {
    pageNo: query.pageNo,
    pageSize: query.pageSize,
    keyword: query.keyword || undefined,
    readiness: query.readiness || undefined,
    status: query.status,
  })
  members.value = res.records
  memberTotal.value = res.total
}

async function selectPool(id: number) {
  selectedId.value = id
  query.pageNo = 1
  query.keyword = ''
  query.readiness = ''
  loading.value = true
  try {
    detail.value = await getPoolDetail(id)
    await fetchMembers()
  } finally {
    loading.value = false
  }
}

async function fetchAll() {
  loading.value = true
  try {
    await fetchPools()
    await fetchMembers()
  } finally {
    loading.value = false
  }
}

function search() {
  query.pageNo = 1
  fetchMembers()
}

// ---------- 池定义 ----------
const poolVisible = ref(false)
const poolForm = reactive<PoolSaveForm & { id: number | null }>({
  id: null,
  poolCode: '',
  poolName: '',
  poolType: 'HIPO',
  description: '',
  criteriaDesc: '',
  targetSize: 40,
  status: 1,
})

function openPool(row?: PoolVO) {
  Object.assign(poolForm, {
    id: row?.id ?? null,
    poolCode: row?.poolCode ?? '',
    poolName: row?.poolName ?? '',
    poolType: row?.poolType ?? 'HIPO',
    description: row?.description ?? '',
    criteriaDesc: row?.criteriaDesc ?? '',
    targetSize: row?.targetSize ?? 40,
    status: row?.status ?? 1,
  })
  poolVisible.value = true
}

async function savePool() {
  if (!poolForm.poolCode || !poolForm.poolName) {
    ElMessage.warning('请填写池编码与名称')
    return
  }
  const payload: PoolSaveForm = {
    poolCode: poolForm.poolCode,
    poolName: poolForm.poolName,
    poolType: poolForm.poolType,
    description: poolForm.description,
    criteriaDesc: poolForm.criteriaDesc,
    targetSize: poolForm.targetSize,
    status: poolForm.status,
  }
  if (poolForm.id) await updatePool(poolForm.id, payload)
  else await createPool(payload)
  ElMessage.success('人才池已保存')
  poolVisible.value = false
  await fetchPools()
}

// ---------- 自动补池 ----------
const calcLoading = ref(false)
async function doCalc() {
  if (!selectedId.value) return
  calcLoading.value = true
  try {
    const res = await calcPool(selectedId.value)
    ElMessage.success(res.message)
    await fetchAll()
  } finally {
    calcLoading.value = false
  }
}

// ---------- 成员 ----------
const memberVisible = ref(false)
const memberForm = reactive({ employeeId: 0, inReason: '' })

function openMember() {
  Object.assign(memberForm, { employeeId: 0, inReason: '' })
  memberVisible.value = true
  searchEmployees('')
}

async function saveMember() {
  if (!selectedId.value || !memberForm.employeeId) {
    ElMessage.warning('请选择员工')
    return
  }
  await addPoolMember(selectedId.value, {
    employeeId: memberForm.employeeId,
    inReason: memberForm.inReason,
  })
  ElMessage.success('已加入人才池')
  memberVisible.value = false
  await fetchAll()
}

async function outMember(row: PoolMemberVO) {
  try {
    await ElMessageBox.confirm(`确定将「${row.employeeName}」移出人才池？`, '提示', { type: 'warning' })
  } catch {
    return
  }
  if (!selectedId.value) return
  await removePoolMember(selectedId.value, row.id)
  ElMessage.success('已移出人才池')
  await fetchAll()
}

onMounted(fetchAll)
</script>

<template>
  <div class="page" v-loading="loading">
    <div class="page-eyebrow">Talent Pools</div>
    <h2 class="page-title">分层人才池</h2>
    <p class="page-sub">高潜池 / 关键岗池 / 后备池，支持规则自动入池、手工进出池与就绪度结构分析。</p>

    <div class="pool-grid">
      <button
        v-for="pool in pools"
        :key="pool.id"
        :class="['pool-card', { active: pool.id === selectedId }]"
        @click="selectPool(pool.id)"
      >
        <div class="pool-head">
          <span class="pool-name">{{ pool.poolName }}</span>
          <el-tag size="small" :color="typeMap[pool.poolType]?.color" effect="dark">
            {{ typeMap[pool.poolType]?.label || pool.poolType }}
          </el-tag>
        </div>
        <div class="pool-count">{{ pool.memberCount }}<span class="unit">/ {{ pool.targetSize }} 人</span></div>
        <el-progress
          :percentage="Math.min(100, pool.targetSize ? Math.round((pool.memberCount / pool.targetSize) * 100) : 0)"
          :show-text="false"
          :stroke-width="6"
          color="#3b6ef5"
        />
        <div class="pool-desc">{{ pool.criteriaDesc || pool.description || '—' }}</div>
      </button>
    </div>

    <div class="stat-grid">
      <div v-for="s in stats" :key="s.label" class="stat-card">
        <div class="stat-label">{{ s.label }}</div>
        <div class="stat-value">{{ s.value }}<span class="unit">{{ s.unit }}</span></div>
      </div>
    </div>

    <div class="toolbar">
      <div class="filters">
        <el-input
          v-model="query.keyword"
          placeholder="姓名"
          clearable
          style="width: 150px"
          @keyup.enter="search"
        />
        <el-select v-model="query.readiness" placeholder="全部就绪度" clearable style="width: 130px" @change="search">
          <el-option label="立即可用" value="IMMEDIATE" />
          <el-option label="1 年内" value="ONE_YEAR" />
          <el-option label="2 年内" value="TWO_YEAR" />
        </el-select>
        <el-select v-model="query.status" placeholder="全部状态" clearable style="width: 120px" @change="search">
          <el-option label="在池" :value="1" />
          <el-option label="已出池" :value="2" />
        </el-select>
        <el-button type="primary" @click="search">查询</el-button>
      </div>
      <div class="actions">
        <el-button v-if="canManage" @click="openPool(selectedPool || undefined)">编辑池</el-button>
        <el-button v-if="canManage" @click="openPool()">新建池</el-button>
        <el-button v-if="canManage" :loading="calcLoading" @click="doCalc">规则补池</el-button>
        <el-button v-if="canManage" type="primary" @click="openMember">添加成员</el-button>
      </div>
    </div>

    <el-table :data="members" class="flat-table" style="width: 100%">
      <el-table-column label="员工" min-width="150">
        <template #default="{ row }">
          <div class="cell-main">{{ row.employeeName }}</div>
          <div class="cell-sub">{{ row.employeeNo }} · {{ row.deptName }}</div>
        </template>
      </el-table-column>
      <el-table-column prop="positionName" label="岗位" width="130" />
      <el-table-column label="来源" width="82">
        <template #default="{ row }">
          <el-tag size="small" type="info">{{ row.source === 'RULE' ? '规则' : '手工' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="matchScore" label="匹配分" width="86" />
      <el-table-column label="潜力 / 绩效" width="120">
        <template #default="{ row }">{{ row.potentialScore }} / {{ row.performanceScore }}</template>
      </el-table-column>
      <el-table-column label="就绪度" width="96">
        <template #default="{ row }">
          <el-tag size="small" :type="row.readiness === 'IMMEDIATE' ? 'success' : row.readiness === 'ONE_YEAR' ? 'warning' : 'info'">
            {{ readinessMap[row.readiness] || row.readiness }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="inDate" label="入池时间" width="108" />
      <el-table-column label="状态" width="88">
        <template #default="{ row }">
          <el-tag size="small" :type="row.status === 1 ? 'success' : 'info'">
            {{ row.status === 1 ? '在池' : '已出池' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column v-if="canManage" label="操作" width="86" align="right">
        <template #default="{ row }">
          <el-button v-if="row.status === 1" link type="danger" @click="outMember(row)">出池</el-button>
          <span v-else class="cell-sub">已出池</span>
        </template>
      </el-table-column>
      <template #empty>
        <div style="padding: 32px 0; color: var(--tp-sub)">该人才池暂无成员</div>
      </template>
    </el-table>

    <div class="pager">
      <el-pagination
        v-model:current-page="query.pageNo"
        v-model:page-size="query.pageSize"
        :total="memberTotal"
        :page-sizes="[10, 20, 50]"
        layout="total, sizes, prev, pager, next"
        background
        @size-change="search"
        @current-change="fetchMembers"
      />
    </div>

    <el-dialog v-model="poolVisible" :title="poolForm.id ? '编辑人才池' : '新建人才池'" width="560px">
      <el-form label-position="top">
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="池编码"><el-input v-model="poolForm.poolCode" placeholder="如 HIPO_2027" /></el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="池名称"><el-input v-model="poolForm.poolName" /></el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="池类型">
              <el-select v-model="poolForm.poolType" style="width: 100%">
                <el-option label="高潜池" value="HIPO" />
                <el-option label="关键岗池" value="KEY_POS" />
                <el-option label="后备池" value="BACKUP" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="目标人数">
              <el-input-number v-model="poolForm.targetSize" :min="1" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="入池规则说明"><el-input v-model="poolForm.criteriaDesc" /></el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="描述">
              <el-input v-model="poolForm.description" type="textarea" :rows="2" />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="poolVisible = false">取消</el-button>
        <el-button type="primary" @click="savePool">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="memberVisible" title="添加池成员" width="520px">
      <el-form label-position="top">
        <el-form-item label="员工">
          <el-select
            v-model="memberForm.employeeId"
            filterable
            remote
            :remote-method="searchEmployees"
            :loading="employeeLoading"
            placeholder="输入姓名搜索"
            style="width: 100%"
          >
            <el-option v-for="e in employees" :key="e.id" :label="`${e.name}（${e.employeeNo}）`" :value="e.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="入池原因">
          <el-input v-model="memberForm.inReason" type="textarea" :rows="2" placeholder="如：关键岗位继任人选" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="memberVisible = false">取消</el-button>
        <el-button type="primary" @click="saveMember">加入</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.pool-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 14px;
  margin-bottom: 18px;
}

.pool-card {
  text-align: left;
  border: 1px solid var(--tp-border);
  border-radius: 10px;
  padding: 14px 16px;
  background: #fff;
  cursor: pointer;
  font-family: inherit;
  transition: border-color 0.15s ease, box-shadow 0.15s ease, transform 0.15s ease;
}

.pool-card:hover {
  transform: translateY(-1px);
  box-shadow: 0 6px 16px rgba(15, 23, 42, 0.06);
}

.pool-card.active {
  border-color: #3b6ef5;
  box-shadow: 0 0 0 2px rgba(59, 110, 245, 0.12);
}

.pool-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 8px;
}

.pool-name {
  font-size: 13.5px;
  font-weight: 600;
}

.pool-count {
  font-size: 22px;
  font-weight: 700;
  line-height: 1.2;
  margin-bottom: 6px;
}

.pool-count .unit {
  font-size: 11px;
  color: var(--tp-sub);
  font-weight: 400;
  margin-left: 2px;
}

.pool-desc {
  font-size: 11.5px;
  color: var(--tp-sub);
  line-height: 1.5;
  margin-top: 8px;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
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

.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}
</style>

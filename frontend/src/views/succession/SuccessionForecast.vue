<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  getForecastSupply,
  listVacancies,
  simulateVacancy,
  type SupplyRow,
  type VacancyVO,
} from '@/api/successionS2'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const loading = ref(false)
const supply = ref<SupplyRow[]>([])
const vacancies = ref<VacancyVO[]>([])
const query = reactive({ keyword: '', criticalLevel: null as number | null })

const canSimulate = computed(() => auth.can('succession:manage'))

const filtered = computed(() =>
  supply.value.filter((row) => {
    const kw = query.keyword.trim()
    const matchKw = !kw || row.positionName.includes(kw) || row.deptName.includes(kw)
    const matchCritical = query.criticalLevel == null || row.criticalLevel === query.criticalLevel
    return matchKw && matchCritical
  }),
)

const stats = computed(() => {
  const avg = filtered.value.length
    ? filtered.value.reduce((s, r) => s + r.coverage, 0) / filtered.value.length
    : 0
  const gaps = filtered.value.filter((r) => r.coverage < 100).length
  const highRisk = vacancies.value.filter((v) => v.impactLevel === 3).length
  return [
    { label: '关键岗位', value: filtered.value.length, unit: '个' },
    { label: '平均覆盖率', value: avg.toFixed(1), unit: '%', danger: avg < 100 },
    { label: '存在缺口', value: gaps, unit: '个', danger: gaps > 0 },
    { label: '高风险空缺', value: highRisk, unit: '个', danger: highRisk > 0 },
  ]
})

const criticalMap: Record<number, string> = { 1: '低', 2: '中', 3: '高' }
const impactMap: Record<number, { label: string; type: 'info' | 'warning' | 'danger' }> = {
  1: { label: '低影响', type: 'info' },
  2: { label: '中影响', type: 'warning' },
  3: { label: '高影响', type: 'danger' },
}

async function fetchData() {
  loading.value = true
  try {
    const [rows, history] = await Promise.all([getForecastSupply(), listVacancies()])
    supply.value = rows
    vacancies.value = history
  } finally {
    loading.value = false
  }
}

const simVisible = ref(false)
const simLoading = ref(false)
const simRows = ref<VacancyVO[]>([])

async function doSimulate() {
  simLoading.value = true
  try {
    simRows.value = await simulateVacancy({})
    simVisible.value = true
    ElMessage.success(`已完成 ${simRows.value.length} 个岗位的空缺模拟`)
    vacancies.value = await listVacancies()
  } finally {
    simLoading.value = false
  }
}

onMounted(fetchData)
</script>

<template>
  <div class="page" v-loading="loading">
    <div class="page-eyebrow">Succession Forecast</div>
    <h2 class="page-title">继任供给预测</h2>
    <p class="page-sub">按就绪度折算各关键岗位的储备供给，量化缺口并模拟空缺影响。</p>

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
        <el-input
          v-model="query.keyword"
          placeholder="岗位 / 部门"
          clearable
          style="width: 180px"
        />
        <el-select v-model="query.criticalLevel" placeholder="全部关键度" clearable style="width: 130px">
          <el-option label="高关键度" :value="3" />
          <el-option label="中关键度" :value="2" />
          <el-option label="低关键度" :value="1" />
        </el-select>
      </div>
      <div class="actions">
        <el-button @click="fetchData">刷新</el-button>
        <el-button v-if="canSimulate" type="primary" :loading="simLoading" @click="doSimulate">
          空缺模拟
        </el-button>
      </div>
    </div>

    <el-table :data="filtered" class="flat-table" style="width: 100%">
      <el-table-column label="关键岗位" min-width="180">
        <template #default="{ row }">
          <div class="cell-main">{{ row.positionName }}</div>
          <div class="cell-sub">{{ row.deptName }}</div>
        </template>
      </el-table-column>
      <el-table-column label="关键度" width="76">
        <template #default="{ row }">
          <el-tag size="small" :type="row.criticalLevel === 3 ? 'danger' : row.criticalLevel === 2 ? 'warning' : 'info'">
            {{ criticalMap[row.criticalLevel] }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="minReserve" label="储备要求" width="82" />
      <el-table-column label="即时 / 1年 / 2年" width="150">
        <template #default="{ row }">
          {{ row.immediateCount }} / {{ row.oneYearCount }} / {{ row.twoYearCount }}
        </template>
      </el-table-column>
      <el-table-column label="供给期望" width="86">
        <template #default="{ row }">{{ row.expectedSupply }}</template>
      </el-table-column>
      <el-table-column label="覆盖率" width="150">
        <template #default="{ row }">
          <el-progress :percentage="Math.min(100, row.coverage)" :stroke-width="8" :color="row.coverage >= 100 ? '#16a34a' : row.coverage >= 60 ? '#f59e0b' : '#dc2626'" />
          <div class="cell-sub">{{ row.coverage }}%</div>
        </template>
      </el-table-column>
      <el-table-column label="缺口" width="72">
        <template #default="{ row }">
          <span :class="{ 'danger-text': row.gap > 0 }">{{ row.gap > 0 ? row.gap : '—' }}</span>
        </template>
      </el-table-column>
      <el-table-column label="现任 / 风险" min-width="130">
        <template #default="{ row }">
          <div class="cell-main">{{ row.incumbentName }}</div>
          <div class="cell-sub">流失风险 {{ row.incumbentRisk }}</div>
        </template>
      </el-table-column>
      <template #empty>
        <div style="padding: 32px 0; color: var(--tp-sub)">暂无关键岗位供给数据</div>
      </template>
    </el-table>

    <div class="section-head">
      <div class="section-title">空缺模拟历史</div>
      <span class="cell-sub">共 {{ vacancies.length }} 次模拟</span>
    </div>
    <el-table :data="vacancies" class="flat-table" style="width: 100%">
      <el-table-column label="岗位 / 部门" min-width="180">
        <template #default="{ row }">
          <div class="cell-main">{{ row.positionName }}</div>
          <div class="cell-sub">{{ row.deptName }} · {{ row.simulationNo }}</div>
        </template>
      </el-table-column>
      <el-table-column label="影响分" width="86">
        <template #default="{ row }">{{ row.impactScore }}</template>
      </el-table-column>
      <el-table-column label="影响等级" width="92">
        <template #default="{ row }">
          <el-tag size="small" :type="impactMap[row.impactLevel]?.type || 'info'">
            {{ impactMap[row.impactLevel]?.label }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="现任风险" width="92">
        <template #default="{ row }">{{ row.incumbentRisk }}</template>
      </el-table-column>
      <el-table-column label="应对建议" min-width="330">
        <template #default="{ row }">
          <el-tooltip :content="row.suggestion || '—'" placement="top" :show-after="300">
            <div class="desc-line">{{ row.suggestion || '—' }}</div>
          </el-tooltip>
        </template>
      </el-table-column>
      <el-table-column prop="simulateDate" label="模拟日期" width="110" />
      <template #empty>
        <div style="padding: 24px 0; color: var(--tp-sub)">暂无模拟记录，点击右上角「空缺模拟」生成</div>
      </template>
    </el-table>

    <el-dialog v-model="simVisible" title="空缺影响模拟结果" width="880px">
      <el-table :data="simRows" class="flat-table" style="width: 100%" max-height="430">
        <el-table-column label="岗位" min-width="160">
          <template #default="{ row }">
            <div class="cell-main">{{ row.positionName }}</div>
            <div class="cell-sub">{{ row.deptName }}</div>
          </template>
        </el-table-column>
        <el-table-column prop="impactScore" label="影响分" width="86" />
        <el-table-column label="等级" width="90">
          <template #default="{ row }">
            <el-tag size="small" :type="impactMap[row.impactLevel]?.type || 'info'">
              {{ impactMap[row.impactLevel]?.label }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="关键度 / 唯一性 / 现任风险 / 储备缺口" width="240">
          <template #default="{ row }">
            {{ row.criticalLevel }} / {{ row.uniquenessScore }} / {{ row.incumbentRisk }} / {{ row.reserveGapScore }}
          </template>
        </el-table-column>
        <el-table-column prop="suggestion" label="建议" min-width="280" />
      </el-table>
      <template #footer>
        <el-button @click="simVisible = false">关闭</el-button>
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

.danger-text {
  color: #dc2626;
  font-weight: 600;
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

.section-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  margin: 24px 0 8px;
}

.section-title {
  font-size: 14px;
  font-weight: 600;
}
</style>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { getEmployee360, type Employee360 } from '@/api/archiveExt'
import { listDepartments, listPositions, type EmployeeVO, type Position } from '@/api/archive'
import type { Department } from '@/api/archive'

const props = defineProps<{ modelValue: boolean; employee: EmployeeVO | null }>()
const emit = defineEmits<{ (e: 'update:modelValue', v: boolean): void }>()

const loading = ref(false)
const data = ref<Employee360 | null>(null)
const deptMap = ref<Record<number, string>>({})
const positionMap = ref<Record<number, string>>({})

const visible = computed({
  get: () => props.modelValue,
  set: (v: boolean) => emit('update:modelValue', v),
})

const statusMap: Record<number, { label: string; type: 'success' | 'warning' | 'info' }> = {
  1: { label: '在职', type: 'success' },
  2: { label: '试用', type: 'warning' },
  3: { label: '离职', type: 'info' },
}

const completeness = computed(() => data.value?.completeness ?? 0)
const progressStatus = computed(() =>
  completeness.value >= 90 ? 'success' : completeness.value >= 70 ? 'warning' : 'exception',
)

const performance = computed(() => data.value?.latestPerformance as Record<string, unknown> | null)
const potential = computed(() => data.value?.latestPotential as Record<string, unknown> | null)

function str(value: unknown): string {
  return value === null || value === undefined || value === '' ? '—' : String(value)
}

async function load() {
  if (!props.employee) return
  loading.value = true
  data.value = null
  try {
    const [detail, depts] = await Promise.all([getEmployee360(props.employee.id), listDepartments()])
    data.value = detail
    deptMap.value = Object.fromEntries((depts as Department[]).map((d) => [d.id, d.deptName]))

    const deptIds = Array.from(
      new Set(
        (detail.jobHistory || [])
          .map((h) => Number(h.deptId))
          .filter((id) => Number.isFinite(id) && id > 0),
      ),
    )
    const positionGroups = await Promise.all(
      deptIds.map((id) => listPositions(id).catch(() => [] as Position[])),
    )
    const map: Record<number, string> = {}
    positionGroups.flat().forEach((p) => {
      map[p.id] = p.positionName
    })
    positionMap.value = map
  } finally {
    loading.value = false
  }
}

watch(
  () => [props.modelValue, props.employee?.id],
  ([open]) => {
    if (open) load()
  },
)
</script>

<template>
  <el-drawer v-model="visible" :title="`${employee?.name || ''} · 360 人才档案`" size="740px">
    <div v-loading="loading" class="drawer-body">
      <template v-if="data">
        <div class="profile">
          <div class="avatar">{{ (data.employee.name || '?').slice(0, 1) }}</div>
          <div class="profile-main">
            <div class="profile-name">
              {{ data.employee.name }}
              <el-tag size="small" :type="statusMap[data.employee.status]?.type || 'info'">
                {{ statusMap[data.employee.status]?.label || '未知' }}
              </el-tag>
            </div>
            <div class="profile-sub">
              {{ data.employee.employeeNo }} · {{ data.employee.deptName }} ·
              {{ data.employee.positionName }}
            </div>
          </div>
          <div class="profile-meta">
            <div><span>入职</span>{{ str(data.employee.hireDate) }}</div>
            <div><span>工龄</span>{{ str(data.employee.workYears) }} 年</div>
            <div><span>学历</span>{{ str(data.employee.education) }}</div>
          </div>
        </div>

        <div class="completeness">
          <div class="completeness-head">
            <span>档案完整度</span>
            <span class="completeness-value">{{ completeness }}%</span>
          </div>
          <el-progress :percentage="completeness" :status="progressStatus" :stroke-width="8" />
          <div v-if="data.missingFields.length" class="missing">
            缺失项：
            <el-tag v-for="m in data.missingFields" :key="m" size="small" type="warning" effect="plain">
              {{ m }}
            </el-tag>
          </div>
          <div v-else class="missing ok">档案信息完整，可放心用于人才盘点与晋升评审。</div>
        </div>

        <div class="quick-grid">
          <div class="quick-card">
            <div class="quick-label">最近绩效</div>
            <div class="quick-value">
              {{ performance ? str(performance.score) : '暂无' }}
              <span v-if="performance" class="quick-tag">{{ str(performance.rating) }}</span>
            </div>
            <div class="quick-sub">
              {{ performance ? `${str(performance.perfYear)} 年 / ${str(performance.perfPeriod)}` : '尚未录入绩效' }}
            </div>
          </div>
          <div class="quick-card">
            <div class="quick-label">潜力评估</div>
            <div class="quick-value">
              {{ potential ? str(potential.totalScore) : '暂无' }}
              <span v-if="potential" class="quick-tag">{{ str(potential.level) }}</span>
            </div>
            <div class="quick-sub">
              {{ potential ? `${str(potential.assessYear)} 年评估` : '尚未完成潜力评分' }}
            </div>
          </div>
          <div class="quick-card">
            <div class="quick-label">技能项</div>
            <div class="quick-value">{{ data.skills.length }}</div>
            <div class="quick-sub">{{ data.skillNames.slice(0, 3).join('、') || '尚未录入技能' }}</div>
          </div>
        </div>

        <el-tabs class="detail-tabs">
          <el-tab-pane :label="`任职经历 ${data.jobHistory.length}`">
            <el-table :data="data.jobHistory" size="small" class="flat-table">
              <el-table-column label="部门 / 岗位" min-width="180">
                <template #default="{ row }">
                  <div class="cell-main">{{ deptMap[Number(row.deptId)] || '—' }}</div>
                  <div class="cell-sub">{{ positionMap[Number(row.positionId)] || '—' }}</div>
                </template>
              </el-table-column>
              <el-table-column label="职级" width="76">
                <template #default="{ row }">{{ str(row.gradeCode) }}</template>
              </el-table-column>
              <el-table-column label="起止" width="180">
                <template #default="{ row }">{{ str(row.startDate) }} ~ {{ str(row.endDate) }}</template>
              </el-table-column>
              <el-table-column label="类型" width="96">
                <template #default="{ row }">{{ str(row.changeType) }}</template>
              </el-table-column>
              <template #empty>
                <div class="empty-tip">暂无任职历史</div>
              </template>
            </el-table>
          </el-tab-pane>

          <el-tab-pane :label="`教育经历 ${data.educations.length}`">
            <el-table :data="data.educations" size="small" class="flat-table">
              <el-table-column prop="school" label="学校" min-width="150" />
              <el-table-column prop="major" label="专业" min-width="120" />
              <el-table-column prop="degree" label="学历" width="84" />
              <el-table-column label="起止" width="180">
                <template #default="{ row }">{{ str(row.startDate) }} ~ {{ str(row.endDate) }}</template>
              </el-table-column>
              <el-table-column label="全日制" width="76">
                <template #default="{ row }">{{ row.isFulltime === 1 ? '是' : '否' }}</template>
              </el-table-column>
              <template #empty>
                <div class="empty-tip">暂无教育经历</div>
              </template>
            </el-table>
          </el-tab-pane>

          <el-tab-pane :label="`合同 ${data.contracts.length}`">
            <el-table :data="data.contracts" size="small" class="flat-table">
              <el-table-column prop="contractNo" label="合同编号" min-width="150" />
              <el-table-column prop="contractType" label="类型" width="100" />
              <el-table-column label="期限" min-width="180">
                <template #default="{ row }">{{ str(row.startDate) }} ~ {{ str(row.endDate) }}</template>
              </el-table-column>
              <el-table-column label="状态" width="84">
                <template #default="{ row }">
                  <el-tag size="small" :type="row.status === 1 ? 'success' : 'info'">
                    {{ row.status === 1 ? '生效中' : '已结束' }}
                  </el-tag>
                </template>
              </el-table-column>
              <template #empty>
                <div class="empty-tip">暂无合同记录，建议在数据质量中心补齐</div>
              </template>
            </el-table>
          </el-tab-pane>

          <el-tab-pane :label="`技能 ${data.skills.length}`">
            <el-table :data="data.skills" size="small" class="flat-table">
              <el-table-column label="技能" min-width="150">
                <template #default="{ row, $index }">
                  {{ data.skillNames[$index] || `技能 #${row.skillId}` }}
                </template>
              </el-table-column>
              <el-table-column label="等级" width="120">
                <template #default="{ row }">
                  <el-rate :model-value="Number(row.skillLevel)" disabled />
                </template>
              </el-table-column>
              <el-table-column label="掌握月数" width="92" align="right">
                <template #default="{ row }">{{ str(row.masteryMonths) }}</template>
              </el-table-column>
              <el-table-column label="认证" width="72">
                <template #default="{ row }">{{ row.certFlag === 1 ? '是' : '否' }}</template>
              </el-table-column>
              <template #empty>
                <div class="empty-tip">暂无技能记录</div>
              </template>
            </el-table>
          </el-tab-pane>
        </el-tabs>
      </template>
      <div v-else-if="!loading" class="empty-tip">暂无数据</div>
    </div>
  </el-drawer>
</template>

<style scoped>
.drawer-body {
  min-height: 320px;
}

.profile {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 16px;
  border: 1px solid var(--tp-line);
  border-radius: 10px;
  background: #fafbfd;
}

.avatar {
  width: 46px;
  height: 46px;
  border-radius: 50%;
  background: #2f5bd0;
  color: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 18px;
  font-weight: 600;
}

.profile-main {
  flex: 1;
}

.profile-name {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 16px;
  font-weight: 600;
}

.profile-sub {
  margin-top: 4px;
  font-size: 12px;
  color: var(--tp-sub);
}

.profile-meta {
  display: flex;
  gap: 18px;
  font-size: 12px;
  color: var(--tp-ink);
}

.profile-meta span {
  display: block;
  font-size: 11px;
  color: var(--tp-sub);
  margin-bottom: 2px;
}

.completeness {
  margin-top: 14px;
  padding: 14px 16px;
  border: 1px solid var(--tp-line);
  border-radius: 10px;
}

.completeness-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 13px;
  font-weight: 600;
  margin-bottom: 8px;
}

.completeness-value {
  font-size: 18px;
  font-weight: 650;
  color: #2f5bd0;
}

.missing {
  margin-top: 10px;
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
  font-size: 12px;
  color: var(--tp-sub);
}

.missing.ok {
  display: block;
}

.quick-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 10px;
  margin-top: 14px;
}

.quick-card {
  padding: 12px 14px;
  border: 1px solid var(--tp-line);
  border-radius: 10px;
}

.quick-label {
  font-size: 11.5px;
  color: var(--tp-sub);
}

.quick-value {
  margin-top: 6px;
  font-size: 20px;
  font-weight: 650;
  letter-spacing: -0.02em;
}

.quick-tag {
  margin-left: 6px;
  font-size: 11px;
  font-weight: 500;
  color: #2f5bd0;
  background: #eef2ff;
  border-radius: 4px;
  padding: 1px 6px;
}

.quick-sub {
  margin-top: 4px;
  font-size: 11px;
  color: var(--tp-sub);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.detail-tabs {
  margin-top: 16px;
}

.cell-main {
  font-size: 12.5px;
  font-weight: 500;
  line-height: 1.4;
}

.cell-sub {
  font-size: 11.5px;
  color: var(--tp-sub);
  line-height: 1.4;
  margin-top: 2px;
}

.empty-tip {
  padding: 28px 0;
  text-align: center;
  font-size: 12px;
  color: var(--tp-sub);
}
</style>

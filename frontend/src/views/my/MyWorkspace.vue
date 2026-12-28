<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { getEmployee, type EmployeeVO } from '@/api/archive'
import { getEmployeePerformance, type PerformanceRecordVO } from '@/api/performance'
import { getEmployeeSkills, type EmployeeSkillVO } from '@/api/skill'
import { getPotential, type AssessmentVO } from '@/api/potential'
import { getPath, listPaths, type PathInstanceVO } from '@/api/training'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const employeeId = computed(() => auth.user?.employeeId ?? null)

const loading = ref(true)
const profile = ref<EmployeeVO | null>(null)
const performance = ref<PerformanceRecordVO[]>([])
const skills = ref<EmployeeSkillVO[]>([])
const potential = ref<AssessmentVO | null>(null)
const paths = ref<PathInstanceVO[]>([])

const activeTab = ref('performance')

const statusLabel: Record<number, string> = { 1: '在职', 2: '试用', 3: '离职' }
const levelLabel: Record<number, string> = { 1: '入门', 2: '熟练', 3: '精通', 4: '专家' }
const pathStatusLabel: Record<number, string> = { 1: '进行中', 2: '已完成', 3: '已终止' }
const taskStatusLabel: Record<number, string> = { 0: '未开始', 1: '进行中', 2: '已完成' }

const phoneMasked = computed(() => {
  const p = profile.value?.phone || ''
  return p.length === 11 ? `${p.slice(0, 3)}****${p.slice(7)}` : p
})

const skillCount = computed(() => skills.value.length)
const coreSkillCount = computed(() => skills.value.filter((s) => s.certFlag === 1).length)

async function load() {
  loading.value = true
  try {
    if (!employeeId.value) return
    const id = employeeId.value
    const [p, perf, sk, po, pa] = await Promise.all([
      getEmployee(id),
      getEmployeePerformance(id),
      getEmployeeSkills(id),
      getPotential(id).catch(() => null),
      listPaths(id),
    ])
    profile.value = p
    performance.value = perf
    skills.value = sk
    potential.value = po
    paths.value = pa
  } finally {
    loading.value = false
  }
}

// 学习路径详情
const detailVisible = ref(false)
const currentPath = ref<PathInstanceVO | null>(null)
const taskStatusFilter = ref(0)

async function openPath(id: number) {
  taskStatusFilter.value = 0
  currentPath.value = await getPath(id)
  detailVisible.value = true
}

const visibleTasks = computed(() => {
  const tasks = currentPath.value?.tasks || []
  return taskStatusFilter.value === 0
    ? tasks
    : tasks.filter((t) => t.taskStatus === taskStatusFilter.value)
})

onMounted(load)
</script>

<template>
  <div class="page">
    <div class="page-eyebrow">Self Service</div>
    <h2 class="page-title">我的工作台</h2>
    <p class="page-sub">查看本人档案、历年绩效、技能画像与学习路径；数据由 HR 维护，本页仅展示本人信息。</p>

    <el-alert
      v-if="!employeeId"
      type="warning"
      :closable="false"
      title="当前账号未绑定员工档案，请联系 HR 在「员工档案」中维护账号与员工的关联。"
    />

    <div v-loading="loading">
      <div class="profile tp-card">
        <div class="avatar">{{ (profile?.name || 'U').slice(0, 1) }}</div>
        <div class="who">
          <div class="name-row">
            <span class="name">{{ profile?.name || '—' }}</span>
            <el-tag v-if="profile" size="small" :type="profile.status === 1 ? 'success' : 'info'">
              {{ statusLabel[profile.status] || '—' }}
            </el-tag>
          </div>
          <div class="meta">{{ profile?.deptName || '—' }} · {{ profile?.positionName || '—' }}</div>
        </div>
        <div class="facts">
          <div><span class="k">工号</span><span class="v">{{ profile?.employeeNo || '—' }}</span></div>
          <div><span class="k">入职时间</span><span class="v">{{ profile?.hireDate || '—' }}</span></div>
          <div><span class="k">学历</span><span class="v">{{ profile?.education || '—' }}</span></div>
          <div><span class="k">司龄</span><span class="v">{{ profile?.workYears ?? '—' }} 年</span></div>
          <div><span class="k">联系方式</span><span class="v">{{ phoneMasked || '—' }}</span></div>
          <div><span class="k">邮箱</span><span class="v">{{ profile?.email || '—' }}</span></div>
        </div>
      </div>

      <div class="card-grid">
        <div class="tp-card stat">
          <div class="label">最新绩效</div>
          <div class="value">{{ performance[0]?.score ?? '—' }}<span class="unit">{{ performance[0]?.rating || '' }}</span></div>
          <div class="foot">{{ performance[0] ? `${performance[0].perfYear} 年 · 部门排名 ${performance[0].rankInDept ?? '—'}` : '暂无绩效记录' }}</div>
        </div>
        <div class="tp-card stat">
          <div class="label">潜力得分</div>
          <div class="value">{{ potential?.totalScore ?? '—' }}<span class="unit">{{ potential?.level || '' }}</span></div>
          <div class="foot">{{ potential ? `${potential.assessYear} 年 · 模型 ${potential.modelVersion}` : '暂无潜力评估' }}</div>
        </div>
        <div class="tp-card stat">
          <div class="label">已掌握技能</div>
          <div class="value">{{ skillCount }}<span class="unit">项</span></div>
          <div class="foot">其中持证 {{ coreSkillCount }} 项</div>
        </div>
        <div class="tp-card stat">
          <div class="label">学习路径</div>
          <div class="value">{{ paths.length }}<span class="unit">条</span></div>
          <div class="foot">{{ paths.filter((p) => p.status === 1).length }} 条进行中</div>
        </div>
      </div>

      <div class="tab-block">
        <el-tabs v-model="activeTab">
          <el-tab-pane label="绩效记录" name="performance">
            <el-table :data="performance" class="flat-table" stripe>
              <el-table-column prop="perfYear" label="年度" width="80" />
              <el-table-column label="综合得分" width="100">
                <template #default="{ row }">{{ row.score }}</template>
              </el-table-column>
              <el-table-column prop="rating" label="评级" width="90" />
              <el-table-column prop="rankInDept" label="部门排名" width="100" />
              <el-table-column label="维度得分" min-width="420">
                <template #default="{ row }">
                  <span class="dims">
                    <span v-for="d in row.dims" :key="d.dimensionId" class="dim">
                      {{ d.dimensionName }} <b>{{ d.score }}</b>
                    </span>
                  </span>
                </template>
              </el-table-column>
              <el-table-column prop="comment" label="评语" min-width="220" show-overflow-tooltip />
            </el-table>

            <div v-if="potential" class="potential">
              <div class="section-title">潜力评估 · {{ potential.assessYear }} 年（{{ potential.level }}）</div>
              <el-table :data="potential.indicators" class="flat-table" size="small" stripe>
                <el-table-column prop="name" label="指标" min-width="160" />
                <el-table-column prop="weight" label="权重" width="90" />
                <el-table-column prop="value" label="指标值" width="100" />
                <el-table-column prop="contribution" label="贡献分" width="100" />
                <el-table-column label="来源" width="100">
                  <template #default="{ row }">
                    <el-tag size="small" :type="row.auto ? 'info' : 'success'">
                      {{ row.auto ? '自动计算' : '人工评估' }}
                    </el-tag>
                  </template>
                </el-table-column>
              </el-table>
            </div>
          </el-tab-pane>

          <el-tab-pane label="我的技能" name="skills">
            <el-table :data="skills" class="flat-table" stripe>
              <el-table-column prop="skillName" label="技能" min-width="160" />
              <el-table-column prop="categoryName" label="分类" width="130" />
              <el-table-column label="等级" width="100">
                <template #default="{ row }">{{ levelLabel[row.skillLevel] || row.skillLevel }}</template>
              </el-table-column>
              <el-table-column prop="masteryMonths" label="掌握时长(月)" width="120" />
              <el-table-column label="认证" width="90">
                <template #default="{ row }">
                  <el-tag v-if="row.certFlag === 1" size="small" type="success">已认证</el-tag>
                  <span v-else class="muted">—</span>
                </template>
              </el-table-column>
              <el-table-column prop="lastUseDate" label="最近使用" width="120" />
            </el-table>
          </el-tab-pane>

          <el-tab-pane label="我的学习路径" name="paths">
            <el-table :data="paths" class="flat-table" stripe>
              <el-table-column prop="targetPositionName" label="目标岗位" min-width="150" />
              <el-table-column prop="gapSkills" label="短板诊断" min-width="260" show-overflow-tooltip />
              <el-table-column label="进度" width="170">
                <template #default="{ row }">
                  <el-progress :percentage="Number(row.progress)" :stroke-width="10" />
                </template>
              </el-table-column>
              <el-table-column label="周期" width="200">
                <template #default="{ row }">{{ row.startDate }} ~ {{ row.endDate }}</template>
              </el-table-column>
              <el-table-column label="状态" width="90">
                <template #default="{ row }">
                  <el-tag size="small" :type="row.status === 2 ? 'success' : 'info'">
                    {{ pathStatusLabel[row.status] }}
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column label="操作" width="80" fixed="right">
                <template #default="{ row }">
                  <el-button link type="primary" @click="openPath(row.id)">查看</el-button>
                </template>
              </el-table-column>
            </el-table>
          </el-tab-pane>
        </el-tabs>
      </div>
    </div>

    <el-drawer v-model="detailVisible" :title="`${currentPath?.targetPositionName || ''} · 学习路径`" size="720px">
      <div v-if="currentPath">
        <div class="path-head">
          <div><span class="k">周期</span><span class="v">{{ currentPath.startDate }} ~ {{ currentPath.endDate }}</span></div>
          <div><span class="k">总课时</span><span class="v">{{ currentPath.tasks.reduce((s, t) => s + Number(t.durationHours || 0), 0) }} h</span></div>
          <div><span class="k">进度</span><span class="v">{{ currentPath.progress }}%</span></div>
        </div>
        <el-alert type="info" :closable="false" :title="`短板诊断：${currentPath.gapSkills}`" style="margin-bottom: 12px" />

        <el-radio-group v-model="taskStatusFilter" size="small" style="margin-bottom: 10px">
          <el-radio-button :value="0">全部</el-radio-button>
          <el-radio-button :value="1">进行中</el-radio-button>
          <el-radio-button :value="2">已完成</el-radio-button>
        </el-radio-group>

        <el-table :data="visibleTasks" size="small" stripe>
          <el-table-column label="阶段" width="90">
            <template #default="{ row }">第 {{ row.stageNo }} 阶段</template>
          </el-table-column>
          <el-table-column prop="courseName" label="课程" min-width="200" />
          <el-table-column prop="durationHours" label="时长(h)" width="90" />
          <el-table-column label="状态" width="100">
            <template #default="{ row }">
              <el-tag size="small" :type="row.taskStatus === 2 ? 'success' : 'info'">
                {{ taskStatusLabel[row.taskStatus] }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="score" label="得分" width="80" />
        </el-table>
      </div>
    </el-drawer>
  </div>
</template>

<style scoped>
.profile {
  display: flex;
  align-items: center;
  gap: 18px;
  padding: 20px 24px;
  margin-bottom: 14px;
  flex-wrap: wrap;
}

.avatar {
  width: 52px;
  height: 52px;
  border-radius: 50%;
  background: #eef3ff;
  color: var(--tp-primary);
  font-size: 20px;
  font-weight: 650;
  display: flex;
  align-items: center;
  justify-content: center;
}

.who {
  min-width: 180px;
}

.name-row {
  display: flex;
  align-items: center;
  gap: 10px;
}

.name {
  font-size: 18px;
  font-weight: 650;
}

.meta {
  color: var(--tp-sub);
  font-size: 12.5px;
  margin-top: 6px;
}

.facts {
  display: grid;
  grid-template-columns: repeat(3, minmax(170px, 1fr));
  gap: 8px 26px;
  flex: 1;
  border-left: 1px solid var(--tp-line);
  padding-left: 24px;
}

.facts .k,
.path-head .k {
  color: var(--tp-sub);
  font-size: 12px;
  margin-right: 8px;
}

.facts .v,
.path-head .v {
  font-size: 12.5px;
  font-weight: 600;
}

.stat {
  padding: 16px 20px;
}

.stat .foot {
  margin-top: 6px;
  color: var(--tp-sub);
  font-size: 11.5px;
}

.tab-block {
  margin-top: 16px;
  border-top: 1px solid var(--tp-line);
}

.section-title {
  font-size: 13px;
  font-weight: 600;
  margin: 18px 0 10px;
}

.dims {
  display: inline-flex;
  flex-wrap: wrap;
  gap: 6px 14px;
}

.dim {
  font-size: 12px;
  color: var(--tp-sub);
}

.dim b {
  color: var(--tp-ink);
  font-weight: 600;
}

.muted {
  color: var(--tp-sub);
}

.potential {
  margin-top: 6px;
}

.path-head {
  display: flex;
  gap: 32px;
  border: 1px solid var(--tp-line);
  border-radius: 10px;
  padding: 14px 18px;
  margin-bottom: 14px;
}
</style>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useAuthStore } from '@/stores/auth'
import AgentDrawer from '@/components/AgentDrawer.vue'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

interface MenuItem {
  path: string
  label: string
  perm?: string
  permAny?: string[]
  self?: boolean
}

interface MenuGroup {
  key: string
  title: string
  items: MenuItem[]
  /** 无分组标题，菜单项直接铺开 */
  plain?: boolean
}

// 6 组导航：分组只做信息架构，权限仍由三层（路由/菜单/Tab）控制
const menuGroups: MenuGroup[] = [
  {
    key: 'workbench',
    title: '工作台',
    plain: true,
    items: [
      { path: '/home', label: '总览' },
      { path: '/my', label: '我的工作台', self: true },
    ],
  },
  {
    key: 'archive',
    title: '人才数据底座',
    items: [
      { path: '/archive', label: '员工档案', perm: 'employee:list' },
      { path: '/org', label: '组织架构', perm: 'org:list' },
      { path: '/org/positions', label: '岗位与职级', perm: 'position:frame:list' },
      { path: '/archive/movements', label: '异动管理', perm: 'movement:list' },
      {
        path: '/archive/performance',
        label: '绩效管理',
        permAny: ['performance:list', 'performance:manage', 'performance:cycle:manage'],
      },
      { path: '/archive/talent-review', label: '人才盘点', perm: 'talentreview:list' },
      { path: '/archive/quality', label: '数据质量中心', perm: 'quality:list' },
      { path: '/archive/imports', label: '导入导出中心', perm: 'import:batch:list' },
      { path: '/archive/dict', label: '数据字典', perm: 'dict:manage' },
      { path: '/archive/skills', label: '技能树', perm: 'skill:list' },
    ],
  },
  {
    key: 'succession',
    title: '梯队与风险',
    items: [
      { path: '/succession', label: '关键岗位地图', perm: 'succession:list' },
      { path: '/succession/competency', label: '胜任力模型库', perm: 'competency:list' },
      { path: '/succession/plans', label: '继任计划', perm: 'succession:plan:list' },
      { path: '/succession/forecast', label: '继任预测', permAny: ['succession:list', 'succession:view'] },
      {
        path: '/succession/pools',
        label: '分层人才池',
        permAny: ['pool:list', 'talentpool:manage', 'succession:list'],
      },
      { path: '/succession/churn', label: '流失预警', permAny: ['churn:list', 'talentpool:manage'] },
      {
        path: '/succession/churn/analysis',
        label: '流失风险分析',
        permAny: ['churn:list', 'churn:manage'],
      },
      {
        path: '/succession/churn/interventions',
        label: '留人干预',
        permAny: ['churn:intervention:manage', 'churn:list'],
      },
    ],
  },
  {
    key: 'talent',
    title: '培育与晋升',
    items: [
      { path: '/training', label: '智能培训', permAny: ['course:list', 'path:list'] },
      {
        path: '/training/needs',
        label: '培训需求',
        permAny: ['training:need:list', 'training:need:manage'],
      },
      { path: '/training/programs', label: '培训项目', perm: 'training:program:list' },
      { path: '/training/effects', label: '培训效果', perm: 'effect:view' },
      { path: '/training/credits', label: '认证与学分', permAny: ['cert:list', 'cert:manage'] },
      { path: '/training/mentors', label: '导师带教', perm: 'mentor:list' },
      { path: '/promotion/plans', label: '晋升方案', perm: 'promotion:filter' },
      { path: '/promotion/candidates', label: '晋升候选', perm: 'promotion:compare' },
      { path: '/promotion/cases', label: '晋升案例', perm: 'promotion:case' },
      { path: '/promotion/simulate', label: '晋升模拟', perm: 'promotion:simulate' },
      {
        path: '/promotion',
        label: '晋升决策',
        permAny: ['promotion:filter', 'promotion:compare', 'promotion:case', 'promotion:simulate'],
      },
      {
        path: '/promotion/reviews',
        label: '晋升评审',
        permAny: ['promotion:review:list', 'promotion:review:manage'],
      },
      {
        path: '/promotion/flow',
        label: '晋升流程',
        perm: 'promotion:flow:manage',
      },
    ],
  },
  { key: 'analytics', title: '分析与智能', items: [
    { path: '/analytics/capital', label: '人力资本看板', perm: 'capital:view' },
    { path: '/analytics/flow', label: '人才流动分析', perm: 'flow:view' },
    { path: '/analytics/succession', label: '梯队健康度', perm: 'succession:view' },
    { path: '/analytics/training', label: '培训效能', perm: 'training:view' },
    { path: '/analytics/promotion', label: '晋升效能', perm: 'promotion:view' },
    {
      path: '/analytics/reports',
      label: '报表中心',
      perm: 'report:schedule',
    },
    {
      path: '/analytics/metrics',
      label: '指标管理',
      permAny: ['metric:list', 'metric:manage'],
    },
    {
      path: '/agent/tools',
      label: 'Agent 工具与审计',
      permAny: ['agent:tool:list', 'agent:tool:manage', 'agent:audit:view'],
    },
  ] },
  { key: 'system', title: '平台管理', items: [
    {
      path: '/system/users',
      label: '用户与角色',
      permAny: ['system:user:list', 'system:user:manage', 'system:role:manage'],
    },
    {
      path: '/system/monitor',
      label: '系统监控',
      perm: 'system:monitor:view',
    },
    {
      path: '/system/kb',
      label: '知识库',
      permAny: ['kb:read'],
    },
  ] },
]

const collapsed = ref<Record<string, boolean>>({})
const keyword = ref('')

function canSee(m: MenuItem): boolean {
  if (m.self) return auth.user?.dataScope === 3 && Boolean(auth.user?.employeeId)
  if (m.perm) return auth.can(m.perm)
  if (m.permAny) return auth.canAny(m.permAny)
  return true
}

const visibleGroups = computed(() =>
  menuGroups
    .map((g) => ({ ...g, items: g.items.filter(canSee) }))
    .filter((g) => g.items.length > 0),
)

const allMenus = computed(() => menuGroups.flatMap((g) => g.items).filter(canSee))

const searchResults = computed(() => {
  const kw = keyword.value.trim()
  if (!kw) return []
  return allMenus.value.filter((m) => m.label.includes(kw) || m.path.includes(kw))
})

const active = computed(() => route.path)
const currentGroup = computed(
  () => menuGroups.find((g) => g.items.some((m) => m.path === active.value))?.title || '人才梯队',
)
const currentLabel = computed(
  () =>
    menuGroups.flatMap((g) => g.items).find((m) => m.path === active.value)?.label ||
    (route.meta.title as string) ||
    '总览',
)
const initial = computed(() => (auth.user?.realName || auth.user?.username || 'U').slice(0, 1))
const roleLabel = computed(() => {
  const roles = auth.user?.roles || []
  if (roles.includes('ADMIN')) return '系统管理员'
  if (roles.includes('DEPT_MANAGER')) return '部门主管'
  return '普通员工'
})

function toggle(key: string) {
  collapsed.value[key] = !collapsed.value[key]
}

async function logout() {
  try {
    await ElMessageBox.confirm('确定退出登录？', '提示', {
      confirmButtonText: '退出',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  await auth.logout()
  ElMessage.success('已退出')
  router.replace('/login')
}

function go(path: string) {
  keyword.value = ''
  router.push(path)
}

onMounted(() => {
  if (!auth.user) {
    auth.fetchMe().catch(() => router.replace('/login'))
  }
})
</script>

<template>
  <el-container class="layout">
    <el-aside width="236px" class="aside">
      <div class="brand">
        <div class="logo">TP</div>
        <div class="brand-text">
          <div class="name">人才梯队平台</div>
          <div class="sub">Talent Platform</div>
        </div>
      </div>

      <div class="menu-search">
        <input v-model="keyword" placeholder="搜索菜单，如 预警 / 评审" />
      </div>

      <div class="menu-scroll">
        <template v-if="keyword.trim()">
          <div class="nav-label">搜索结果</div>
          <nav class="menu">
            <button
              v-for="m in searchResults"
              :key="m.path"
              :class="['menu-item', { active: active === m.path }]"
              @click="go(m.path)"
            >
              <span class="dot" />
              <span>{{ m.label }}</span>
            </button>
          </nav>
          <div v-if="searchResults.length === 0" class="empty-tip">无匹配菜单</div>
        </template>

        <template v-else>
          <div v-for="g in visibleGroups" :key="g.key" :class="['group', { plain: g.plain }]">
            <button v-if="!g.plain" class="group-head" @click="toggle(g.key)">
              <span>{{ g.title }}</span>
              <svg
                :class="['chev', { closed: collapsed[g.key] }]"
                viewBox="0 0 24 24"
                width="12"
                height="12"
                aria-hidden="true"
              >
                <path d="M12 15.8 5.2 8.2h13.6L12 15.8Z" fill="currentColor" />
              </svg>
            </button>
            <nav v-show="g.plain || !collapsed[g.key]" class="menu">
              <button
                v-for="m in g.items"
                :key="m.path"
                :class="['menu-item', { active: active === m.path }]"
                @click="go(m.path)"
              >
                <span class="dot" />
                <span>{{ m.label }}</span>
              </button>
            </nav>
          </div>
        </template>
      </div>

      <div class="aside-foot">
        <div class="agent-state">
          <span class="pulse" />
          <span>Agent 在线</span>
        </div>
        <div class="user-card">
          <div class="avatar">{{ initial }}</div>
          <div class="user-info">
            <div class="user-name">{{ auth.user?.realName || '未登录' }}</div>
            <div class="user-role">{{ roleLabel }}</div>
          </div>
          <button class="logout" title="退出登录" @click="logout">退出</button>
        </div>
      </div>
    </el-aside>

    <el-container class="body">
      <el-header class="header">
        <div class="header-left">
          <span class="crumb">{{ currentGroup }}</span>
          <span class="slash">/</span>
          <span class="current">{{ currentLabel }}</span>
        </div>
        <div class="header-right">
          <span class="scope-pill">{{ auth.scopeLabel }}</span>
          <el-button class="ghost" size="small" @click="go('/home')">总览</el-button>
        </div>
      </el-header>

      <el-main class="main">
        <router-view :key="route.path" />
      </el-main>
    </el-container>

    <AgentDrawer />
  </el-container>
</template>

<style scoped>
.layout {
  height: 100%;
  background: var(--tp-bg);
}

.aside {
  background: #fff;
  border-right: 1px solid var(--tp-line);
  display: flex;
  flex-direction: column;
  padding: 0 12px;
  min-height: 0;
}

.brand {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 20px 8px 12px;
}

.logo {
  width: 34px;
  height: 34px;
  border-radius: 8px;
  background: linear-gradient(135deg, #2b8bf5, #7cc7ff);
  color: #fff;
  font-weight: 700;
  font-size: 13px;
  letter-spacing: 0.02em;
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: 0 4px 10px rgba(43, 139, 245, 0.22);
}

.brand-text .name {
  font-size: 14px;
  font-weight: 650;
  letter-spacing: -0.2px;
}

.brand-text .sub {
  font-size: 10px;
  color: var(--tp-sub);
  letter-spacing: 0.12em;
  text-transform: uppercase;
  margin-top: 2px;
}

.menu-search {
  padding: 0 4px 8px;
}

.menu-search input {
  width: 100%;
  height: 32px;
  border: 1px solid var(--tp-line);
  border-radius: 6px;
  background: #fafbfd;
  padding: 0 10px;
  font-size: 12px;
  color: var(--tp-ink);
  outline: none;
}

.menu-search input:focus {
  border-color: var(--tp-primary);
  background: #fff;
}

.menu-scroll {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  padding-bottom: 8px;
}

.group {
  margin-bottom: 4px;
}

.group.plain {
  margin-bottom: 8px;
  padding-top: 4px;
}

.nav-label {
  font-size: 10px;
  font-weight: 600;
  letter-spacing: 0.14em;
  text-transform: uppercase;
  color: #a7abb4;
  padding: 8px 10px;
}

.group-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  width: 100%;
  border: none;
  background: transparent;
  padding: 14px 10px 8px;
  font-size: 14px;
  font-weight: 650;
  letter-spacing: 0.01em;
  color: #2f343b;
  cursor: pointer;
}

.group-head:hover {
  color: var(--tp-ink);
}

.chev {
  flex-shrink: 0;
  color: #8a8f99;
  transform-origin: center;
  transition: transform 0.2s ease, color 0.15s;
}

.group-head:hover .chev {
  color: var(--tp-ink);
}

.chev.closed {
  transform: rotate(-90deg);
}

.menu {
  display: flex;
  flex-direction: column;
  gap: 1px;
}

.menu-item {
  display: flex;
  align-items: center;
  gap: 10px;
  width: 100%;
  height: 34px;
  padding: 0 12px;
  border: none;
  border-radius: 6px;
  background: transparent;
  color: #565b64;
  font-size: 12.5px;
  font-weight: 500;
  text-align: left;
  cursor: pointer;
  transition: background 0.15s, color 0.15s;
}

.menu-item .dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: #d7dae1;
  transition: background 0.15s;
}

.menu-item:hover {
  background: #f7f8fc;
  color: var(--tp-ink);
}

.menu-item.active {
  background: var(--tp-primary-soft);
  color: var(--tp-primary);
  font-weight: 600;
}

.menu-item.active .dot {
  background: var(--tp-primary);
}

.empty-tip {
  padding: 18px 10px;
  font-size: 12px;
  color: #a7abb4;
  text-align: center;
}

.aside-foot {
  margin-top: auto;
  padding: 10px 4px 16px;
}

.agent-state {
  display: flex;
  align-items: center;
  gap: 7px;
  font-size: 11px;
  color: #6b7079;
  padding: 8px 10px;
  border-radius: 8px;
  background: #f8fbf9;
  margin-bottom: 10px;
}

.pulse {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: #16a34a;
  box-shadow: 0 0 0 3px rgba(22, 163, 74, 0.15);
}

.user-card {
  display: flex;
  align-items: center;
  gap: 9px;
  padding: 9px 10px;
  border: 1px solid var(--tp-line);
  border-radius: 8px;
  background: #fff;
}

.avatar {
  width: 30px;
  height: 30px;
  border-radius: 50%;
  background: #eef3ff;
  color: var(--tp-primary);
  font-size: 13px;
  font-weight: 650;
  display: flex;
  align-items: center;
  justify-content: center;
}

.user-info {
  flex: 1;
  min-width: 0;
}

.user-name {
  font-size: 12.5px;
  font-weight: 600;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.user-role {
  font-size: 10.5px;
  color: var(--tp-sub);
  margin-top: 1px;
}

.logout {
  border: none;
  background: transparent;
  color: var(--tp-sub);
  font-size: 11px;
  cursor: pointer;
  padding: 4px;
}

.logout:hover {
  color: var(--tp-danger);
}

.body {
  background: var(--tp-bg);
}

.header {
  height: 60px;
  background: #fff;
  border-bottom: 1px solid var(--tp-line);
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 28px;
}

.header-left {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
}

.crumb,
.slash {
  color: #a7abb4;
}

.current {
  color: var(--tp-ink);
  font-weight: 600;
}

.header-right {
  display: flex;
  align-items: center;
  gap: 12px;
}

.scope-pill {
  font-size: 11.5px;
  color: #5b6068;
  background: #f5f7fb;
  border: 1px solid var(--tp-line);
  border-radius: 999px;
  padding: 4px 11px;
}

.ghost {
  border-radius: 8px;
  border-color: var(--tp-line);
  color: #3d434d;
  background: #fff;
}

.main {
  padding: 0;
  background: var(--tp-bg);
  overflow-y: auto;
}
</style>

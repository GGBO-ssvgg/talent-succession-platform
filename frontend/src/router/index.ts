import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router'
import MainLayout from '@/layouts/MainLayout.vue'
import { useAuthStore } from '@/stores/auth'

const routes: RouteRecordRaw[] = [
  {
    path: '/login',
    name: 'Login',
    component: () => import('@/views/Login.vue'),
    meta: { title: '登录', public: true },
  },
  {
    path: '/',
    component: MainLayout,
    redirect: '/home',
    children: [
      {
        path: 'home',
        name: 'Home',
        component: () => import('@/views/Home.vue'),
        meta: { title: '总览' },
      },
      {
        path: 'my',
        name: 'MyWorkspace',
        component: () => import('@/views/my/MyWorkspace.vue'),
        meta: { title: '我的工作台', permAny: ['employee:self', 'path:self'] },
      },
      {
        path: 'archive',
        name: 'Archive',
        component: () => import('@/views/archive/EmployeeList.vue'),
        meta: { title: '员工档案', perm: 'employee:list' },
      },
      {
        path: 'org',
        name: 'OrgStructure',
        component: () => import('@/views/archive/OrgStructure.vue'),
        meta: { title: '组织架构', perm: 'org:list' },
      },
      {
        path: 'org/positions',
        name: 'PositionFramework',
        component: () => import('@/views/archive/PositionFramework.vue'),
        meta: { title: '岗位与职级', perm: 'position:frame:list' },
      },
      {
        path: 'archive/movements',
        name: 'MovementCenter',
        component: () => import('@/views/archive/MovementCenter.vue'),
        meta: { title: '异动管理', perm: 'movement:list' },
      },
      {
        path: 'archive/performance',
        name: 'PerformanceManagement',
        component: () => import('@/views/archive/PerformanceManagement.vue'),
        meta: {
          title: '绩效管理',
          permAny: ['performance:list', 'performance:manage', 'performance:cycle:manage'],
        },
      },
      {
        path: 'archive/talent-review',
        name: 'TalentReview',
        component: () => import('@/views/archive/TalentReview.vue'),
        meta: { title: '人才盘点', perm: 'talentreview:list' },
      },
      {
        path: 'archive/imports',
        name: 'ImportCenter',
        component: () => import('@/views/archive/ImportCenter.vue'),
        meta: { title: '导入导出中心', perm: 'import:batch:list' },
      },
      {
        path: 'archive/dict',
        name: 'DictManagement',
        component: () => import('@/views/archive/DictManagement.vue'),
        meta: { title: '数据字典', perm: 'dict:manage' },
      },
      {
        path: 'archive/quality',
        name: 'DataQuality',
        component: () => import('@/views/archive/DataQuality.vue'),
        meta: { title: '数据质量中心', perm: 'quality:list' },
      },
      {
        path: 'archive/skills',
        name: 'SkillTree',
        component: () => import('@/views/archive/SkillTree.vue'),
        meta: { title: '技能树', perm: 'skill:list' },
      },
      {
        path: 'succession',
        name: 'Succession',
        component: () => import('@/views/succession/Succession.vue'),
        meta: { title: '梯队规划', perm: 'succession:list' },
      },
      {
        path: 'succession/churn',
        name: 'ChurnCenter',
        component: () => import('@/views/succession/ChurnCenter.vue'),
        meta: {
          title: '流失预警与人才池',
          permAny: ['churn:list', 'talentpool:manage'],
        },
      },
      {
        path: 'succession/competency',
        name: 'CompetencyModels',
        component: () => import('@/views/succession/CompetencyModels.vue'),
        meta: { title: '胜任力模型库', perm: 'competency:list' },
      },
      {
        path: 'succession/plans',
        name: 'SuccessionPlans',
        component: () => import('@/views/succession/SuccessionPlans.vue'),
        meta: { title: '继任计划', perm: 'succession:plan:list' },
      },
      {
        path: 'succession/churn/interventions',
        name: 'ChurnInterventions',
        component: () => import('@/views/succession/ChurnInterventions.vue'),
        meta: {
          title: '留人干预',
          permAny: ['churn:intervention:manage', 'churn:list'],
        },
      },
      {
        path: 'succession/forecast',
        name: 'SuccessionForecast',
        component: () => import('@/views/succession/SuccessionForecast.vue'),
        meta: { title: '继任预测', permAny: ['succession:list', 'succession:view'] },
      },
      {
        path: 'succession/pools',
        name: 'TalentPools',
        component: () => import('@/views/succession/TalentPools.vue'),
        meta: {
          title: '分层人才池',
          permAny: ['pool:list', 'talentpool:manage', 'succession:list'],
        },
      },
      {
        path: 'succession/churn/analysis',
        name: 'ChurnAnalysis',
        component: () => import('@/views/succession/ChurnAnalysis.vue'),
        meta: { title: '流失风险分析', permAny: ['churn:list', 'churn:manage'] },
      },
      {
        path: 'training',
        name: 'Training',
        component: () => import('@/views/training/Training.vue'),
        meta: { title: '智能培训', permAny: ['course:list', 'path:list'] },
      },
      {
        path: 'training/needs',
        name: 'TrainingNeeds',
        component: () => import('@/views/training/TrainingNeeds.vue'),
        meta: {
          title: '培训需求',
          permAny: ['training:need:list', 'training:need:manage'],
        },
      },
      {
        path: 'training/programs',
        name: 'TrainingPrograms',
        component: () => import('@/views/training/TrainingPrograms.vue'),
        meta: { title: '培训项目', perm: 'training:program:list' },
      },
      {
        path: 'training/effects',
        name: 'TrainingEffects',
        component: () => import('@/views/training/TrainingEffects.vue'),
        meta: { title: '培训效果', perm: 'effect:view' },
      },
      {
        path: 'training/credits',
        name: 'TrainingCredits',
        component: () => import('@/views/training/TrainingCredits.vue'),
        meta: { title: '认证与学分', permAny: ['cert:list', 'cert:manage'] },
      },
      {
        path: 'training/mentors',
        name: 'MentorPrograms',
        component: () => import('@/views/training/MentorPrograms.vue'),
        meta: { title: '导师带教', perm: 'mentor:list' },
      },
      {
        path: 'promotion/plans',
        name: 'PromotionPlans',
        component: () => import('@/views/promotion/PromotionPlans.vue'),
        meta: { title: '晋升方案', perm: 'promotion:filter' },
      },
      {
        path: 'promotion/candidates',
        name: 'PromotionCandidates',
        component: () => import('@/views/promotion/PromotionCandidates.vue'),
        meta: { title: '晋升候选', perm: 'promotion:compare' },
      },
      {
        path: 'promotion/cases',
        name: 'PromotionCases',
        component: () => import('@/views/promotion/PromotionCases.vue'),
        meta: { title: '晋升案例', perm: 'promotion:case' },
      },
      {
        path: 'promotion/simulate',
        name: 'PromotionSimulate',
        component: () => import('@/views/promotion/PromotionSimulate.vue'),
        meta: { title: '晋升模拟', perm: 'promotion:simulate' },
      },
      {
        path: 'promotion',
        name: 'Promotion',
        component: () => import('@/views/promotion/Promotion.vue'),
        meta: {
          title: '晋升决策',
          permAny: ['promotion:filter', 'promotion:compare', 'promotion:case', 'promotion:simulate'],
        },
      },
      {
        path: 'promotion/reviews',
        name: 'PromotionReviews',
        component: () => import('@/views/promotion/PromotionReviews.vue'),
        meta: {
          title: '晋升评审',
          permAny: ['promotion:review:list', 'promotion:review:manage'],
        },
      },
      {
        path: 'promotion/flow',
        name: 'PromotionFlow',
        component: () => import('@/views/promotion/PromotionFlow.vue'),
        meta: { title: '晋升流程', perm: 'promotion:flow:manage' },
      },
      {
        path: 'analytics/capital',
        name: 'CapitalDashboard',
        component: () => import('@/views/analytics/CapitalDashboard.vue'),
        meta: { title: '人力资本看板', perm: 'capital:view' },
      },
      {
        path: 'analytics/flow',
        name: 'FlowAnalysis',
        component: () => import('@/views/analytics/FlowAnalysis.vue'),
        meta: { title: '人才流动分析', perm: 'flow:view' },
      },
      {
        path: 'analytics/succession',
        name: 'SuccessionHealth',
        component: () => import('@/views/analytics/SuccessionHealth.vue'),
        meta: { title: '梯队健康度', perm: 'succession:view' },
      },
      {
        path: 'analytics/training',
        name: 'TrainingEfficiency',
        component: () => import('@/views/analytics/TrainingEfficiency.vue'),
        meta: { title: '培训效能', perm: 'training:view' },
      },
      {
        path: 'analytics/promotion',
        name: 'PromotionEfficiency',
        component: () => import('@/views/analytics/PromotionEfficiency.vue'),
        meta: { title: '晋升效能', perm: 'promotion:view' },
      },
      {
        path: 'analytics/reports',
        name: 'ReportCenter',
        component: () => import('@/views/analytics/ReportCenter.vue'),
        meta: { title: '报表中心', perm: 'report:schedule' },
      },
      {
        path: 'agent',
        name: 'AgentWorkbench',
        component: () => import('@/views/agent/AgentWorkbench.vue'),
        meta: { title: 'Agent 工作台', perm: 'agent:workbench' },
      },
      {
        path: 'system/monitor',
        name: 'SystemMonitor',
        component: () => import('@/views/system/SystemMonitor.vue'),
        meta: { title: '系统监控', perm: 'system:monitor:view' },
      },
      {
        path: 'system/kb',
        name: 'KnowledgeBase',
        component: () => import('@/views/system/KnowledgeBase.vue'),
        meta: { title: '知识库', permAny: ['kb:read'] },
      },
      {
        path: 'analytics/metrics',
        name: 'MetricManagement',
        component: () => import('@/views/analytics/MetricManagement.vue'),
        meta: {
          title: '指标管理',
          permAny: ['metric:list', 'metric:manage'],
        },
      },
      {
        path: 'agent/tools',
        name: 'AgentTools',
        component: () => import('@/views/agent/AgentTools.vue'),
        meta: {
          title: 'Agent 工具与审计',
          permAny: ['agent:tool:list', 'agent:tool:manage', 'agent:audit:view'],
        },
      },
      {
        path: 'system/users',
        name: 'UsersRoles',
        component: () => import('@/views/system/UsersRoles.vue'),
        meta: {
          title: '用户与角色',
          permAny: ['system:user:list', 'system:user:manage', 'system:role:manage'],
        },
      },
      {
        // 数据分析已并入总览，旧书签跳转
        path: 'analytics',
        redirect: '/home',
      },
      {
        path: '403',
        name: 'Forbidden',
        component: () => import('@/views/Error403.vue'),
        meta: { title: '无访问权限' },
      },
    ],
  },
]

const router = createRouter({
  history: createWebHistory(),
  routes,
})

router.beforeEach(async (to) => {
  const auth = useAuthStore()

  if (to.meta.public) {
    return auth.isLogin && to.path === '/login' ? '/home' : true
  }
  if (!auth.isLogin) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  if (!auth.user) {
    try {
      await auth.fetchMe()
    } catch {
      return '/login'
    }
  }

  // 路由级权限：没有权限直接拦到 403，不渲染页面（避免空列表误导）
  const perm = to.meta.perm as string | undefined
  const permAny = to.meta.permAny as string[] | undefined
  if (perm && !auth.can(perm)) {
    return { path: '/403', query: { from: to.meta.title as string } }
  }
  if (permAny && !auth.canAny(permAny)) {
    return { path: '/403', query: { from: to.meta.title as string } }
  }
  return true
})

router.afterEach((to) => {
  const title = (to.meta.title as string) || ''
  document.title = title ? `${title} - 人才梯队平台` : '智能企业人才梯队建设平台'
})

export default router

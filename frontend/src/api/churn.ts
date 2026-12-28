import { api, download } from './http'

export interface RuleCondition {
  field: string
  op: string
  value: string
}

export interface ChurnRuleVO {
  id: number
  ruleName: string
  conditions: RuleCondition[]
  riskScore: number
  warningLevel: number
  enabled: number
  notifyTo: string
}

export interface ChurnWarningVO {
  id: number
  employeeId: number
  employeeName: string
  deptName: string
  positionName: string
  riskScore: number
  warningLevel: number
  triggerDesc: string
  warningTime: string
  handleStatus: number
  handlerName: string | null
  handleTime: string | null
}

export interface PoolConfigVO {
  id: number
  deptId: number
  deptName: string
  positionLevel: string
  turnoverRate: number
  growthRate: number
  reserveRatio: number
  minCapacity: number
  currentNum: number
  demandNum: number
  gapNum: number
}

export const listRules = () => api.get<ChurnRuleVO[]>('/succession/churn/rules')

export const saveRule = (
  id: number | null,
  data: {
    ruleName: string
    conditions: RuleCondition[]
    riskScore: number
    warningLevel: number
    enabled: number
    notifyTo?: string
  },
) => (id ? api.put<number>(`/succession/churn/rules/${id}`, data) : api.post<number>('/succession/churn/rules', data))

export const deleteRule = (id: number) => api.del<void>(`/succession/churn/rules/${id}`)

export const scanChurn = () =>
  api.post<{ scanned: number; created: number; skipped: number; message: string }>(
    '/succession/churn/scan',
  )

export const listWarnings = (params?: { status?: number; level?: number }) =>
  api.get<ChurnWarningVO[]>('/succession/churn/warnings', params as Record<string, unknown>)

export const handleWarning = (id: number, status: number, remark: string) =>
  api.post<void>(`/succession/churn/warnings/${id}/handle`, { status, remark })

export const listWarningLogs = (id: number) =>
  api.get<
    { id: number; action: string; remark: string | null; operatorId: number | null; createTime: string }[]
  >(`/succession/churn/warnings/${id}/logs`)

/** 预警清单导出：按当前筛选条件导出，口径与页面一致 */
export const exportWarnings = (params?: { status?: number; level?: number }) =>
  download(
    '/succession/churn/warnings/export',
    params as Record<string, unknown>,
    '流失预警清单.xlsx',
  )

export const listPoolConfigs = () => api.get<PoolConfigVO[]>('/succession/talent-pool/configs')

export const savePoolConfig = (data: {
  deptId: number
  positionLevel: string
  turnoverRate: number
  growthRate: number
  reserveRatio: number
  minCapacity?: number
}) => api.post<number>('/succession/talent-pool/configs', data)

export const calcPool = () =>
  api.post<{ rows: number; totalGap: number; message: string }>('/succession/talent-pool/calc')

/** 人才池缺口清单导出（按当前配置实时测算） */
export const exportPoolGap = () =>
  download('/succession/talent-pool/export', undefined, '人才池缺口清单.xlsx')

/** 分层人才池成员（按绩效 + 潜力 + 层级门槛实时圈选，不分页） */
export interface PoolMemberVO {
  employeeId: number
  employeeName: string
  deptId: number
  deptName: string
  positionName: string
  positionLevel: string
  /** HIGH 核心池 / MID 骨干池 / BASE 储备池 */
  poolLayer: 'HIGH' | 'MID' | 'BASE'
  perfRating: string | null
  perfScore: number | null
  potentialScore: number | null
  potentialLevel: string | null
  workYears: number | null
  skillCount: number
  reason: string
  successionTag: string | null
}

export const listPoolMembers = () => api.get<PoolMemberVO[]>('/succession/talent-pool/members')

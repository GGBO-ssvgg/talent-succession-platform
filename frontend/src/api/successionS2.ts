import { api } from './http'

// ---------- 分层人才池 ----------
export interface PoolVO {
  id: number
  poolCode: string
  poolName: string
  poolType: string
  description: string | null
  criteriaDesc: string | null
  targetSize: number
  memberCount: number
  ownerId: number | null
  status: number
}

export interface PoolSaveForm {
  poolCode: string
  poolName: string
  poolType: string
  description?: string
  criteriaDesc?: string
  targetSize?: number
  status?: number
}

export interface PoolDetail {
  pool: PoolVO
  memberCount: number
  avgPotential: number
  avgPerformance: number
  immediateCount: number
  oneYearCount: number
  twoYearCount: number
}

export interface PoolMemberVO {
  id: number
  poolId: number
  employeeId: number
  employeeNo: string
  employeeName: string
  deptId: number
  deptName: string
  positionName: string
  source: string
  matchScore: number
  potentialScore: number
  performanceScore: number
  readiness: string
  inReason: string | null
  inDate: string
  status: number
  outDate: string | null
  outReason: string | null
}

export interface PoolMemberQuery {
  pageNo?: number
  pageSize?: number
  keyword?: string
  readiness?: string
  status?: number | null
}

export interface PoolCalcResult {
  added: number
  total: number
  message: string
}

export const listPools = () => api.get<PoolVO[]>('/succession/pools')
export const createPool = (data: PoolSaveForm) => api.post<number>('/succession/pools', data)
export const updatePool = (id: number, data: PoolSaveForm) =>
  api.post<number>(`/succession/pools/${id}`, data)
export const getPoolDetail = (id: number) => api.get<PoolDetail>(`/succession/pools/${id}`)
export const listPoolMembers = (id: number, params: PoolMemberQuery) =>
  api.get<{ total: number; records: PoolMemberVO[] }>(
    `/succession/pools/${id}/members`,
    params as Record<string, unknown>,
  )
export const addPoolMember = (id: number, data: { employeeId: number; inReason?: string }) =>
  api.post<number>(`/succession/pools/${id}/members`, data)
export const removePoolMember = (id: number, memberId: number) =>
  api.del<void>(`/succession/pools/${id}/members/${memberId}`)
export const calcPool = (id: number) => api.post<PoolCalcResult>(`/succession/pools/${id}/calc`)

// ---------- 继任供给预测与空缺模拟 ----------
export interface SupplyRow {
  keyPositionId: number
  positionId: number
  positionName: string
  deptId: number
  deptName: string
  criticalLevel: number
  minReserve: number
  immediateCount: number
  oneYearCount: number
  twoYearCount: number
  expectedSupply: number
  coverage: number
  gap: number
  incumbentName: string
  incumbentRisk: number
}

export interface VacancyVO {
  id: number
  simulationNo: string
  keyPositionId: number
  positionId: number
  positionName: string
  deptId: number
  deptName: string
  criticalLevel: number
  incumbentName: string | null
  incumbentRisk: number
  uniquenessScore: number
  reserveGapScore: number
  impactScore: number
  impactLevel: number
  scenario: string
  simulateDate: string
  affectedDesc: string | null
  suggestion: string | null
}

export const getForecastSupply = () => api.get<SupplyRow[]>('/succession/forecast/supply')
export const simulateVacancy = (data?: { keyPositionId?: number | null; scenario?: string }) =>
  api.post<VacancyVO[]>('/succession/forecast/vacancy', data ?? {})
export const listVacancies = () => api.get<VacancyVO[]>('/succession/forecast/vacancies')

// ---------- 流失风险分析 ----------
export interface ChurnFactorVO {
  id: number
  factorCode: string
  factorName: string
  factorType: string
  weight: number
  avgScore: number
  contribution: number
  calcRule: string | null
  description: string | null
}

export interface DistributionItem {
  name: string
  count: number
  ratio: number
  avgRisk: number
}

export interface TrendPoint {
  period: string
  warningCount: number
  churnCount: number
  avgRisk: number
  riskIndex: number
}

export interface DeptRiskRow {
  deptId: number
  deptName: string
  employeeCount: number
  avgRisk: number
  highCount: number
  warningCount: number
  churnCount: number
  riskIndex: number
  period: number
}

export interface ModelRow {
  employeeId: number
  employeeName: string
  deptName: string
  positionName: string
  ruleScore: number
  modelScore: number
  riskLevel: number
  topFactor: string
}

export interface ChurnAnalysis {
  warningCount: number
  highCount: number
  midCount: number
  lowCount: number
  avgRisk: number
  openCount: number
  modelHighCount: number
  deptDist: DistributionItem[]
  tenureDist: DistributionItem[]
  performanceDist: DistributionItem[]
  positionDist: DistributionItem[]
  factors: ChurnFactorVO[]
  trend: TrendPoint[]
  deptRisks: DeptRiskRow[]
  modelRows: ModelRow[]
  generatedAt: string
}

export const getChurnAnalysis = () => api.get<ChurnAnalysis>('/succession/churn/analysis')

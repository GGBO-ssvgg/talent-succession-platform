import { api, download } from './http'

export interface ConditionVO {
  id?: number
  conditionItem: string
  operator: string
  thresholdValue: string
  weight: number
}

export interface PlanVO {
  id: number
  planName: string
  targetPositionId: number
  positionName: string
  description: string
  conditions: ConditionVO[]
  candidateCount: number
}

export interface CandidateVO {
  employeeId: number
  name: string
  deptName: string
  positionName: string
  comprehensiveScore: number
  perfScore: number
  potentialScore: number
  skillMatch: number
  workYears: number
  qualified: number
  failReasons: string | null
}

export interface CaseVO {
  id: number
  targetPositionId: number
  positionName: string
  deptName: string
  candidateProfile: string
  decisionResult: string
  decisionYear: number
  reviewNote: string
  tags: string
}

export interface SimulateVO {
  employeeId: number
  name: string
  targetPositionId: number
  positionName: string
  fitScore: number
  positionMatch: number
  riskDesc: string
  conclusion: string
  generateTime: string
}

export interface DeptConversion {
  deptId: number
  deptName: string
  trainedTotal: number
  trainedQualified: number
  trainedRate: number
  controlTotal: number
  controlQualified: number
  controlRate: number
  gain: number
}

export interface ConversionVO {
  trainedTotal: number
  trainedQualified: number
  trainedRate: number
  controlTotal: number
  controlQualified: number
  controlRate: number
  gain: number
  deptConversions: DeptConversion[]
}

export const listPlans = () => api.get<PlanVO[]>('/promotion/plans')

export const savePlan = (
  id: number | null,
  data: {
    planName: string
    targetPositionId: number
    description?: string
    conditions: Omit<ConditionVO, 'id'>[]
  },
) => (id ? api.put<number>(`/promotion/plans/${id}`, data) : api.post<number>('/promotion/plans', data))

export const deletePlan = (id: number) => api.del<void>(`/promotion/plans/${id}`)

export const runFilter = (planId: number) =>
  api.post<{ total: number; qualified: number; message: string; funnel: { name: string; count: number }[] }>(`/promotion/plans/${planId}/run`)

export const listCandidates = (planId: number) =>
  api.get<CandidateVO[]>(`/promotion/plans/${planId}/candidates`)

export const exportCandidates = (planId: number) =>
  download(`/promotion/plans/${planId}/candidates/export`, undefined, '晋升候选名单.xlsx')

export const compareCandidates = (targetPositionId: number, employeeIds: number[]) =>
  api.post<CandidateVO[]>('/promotion/compare', { targetPositionId, employeeIds })

export const listCases = (params?: { targetPositionId?: number; keyword?: string }) =>
  api.get<CaseVO[]>('/promotion/cases', params as Record<string, unknown>)

export const saveCase = (
  id: number | null,
  data: {
    targetPositionId: number
    candidateProfile?: string
    decisionResult: string
    decisionYear?: number
    reviewNote?: string
    tags?: string
  },
) => (id ? api.put<number>(`/promotion/cases/${id}`, data) : api.post<number>('/promotion/cases', data))

export const deleteCase = (id: number) => api.del<void>(`/promotion/cases/${id}`)

export const simulatePromotion = (employeeId: number, targetPositionId: number, planId?: number | null) =>
  api.post<SimulateVO>('/promotion/simulate', { employeeId, targetPositionId, planId })

export const getConversion = (planId?: number | null) =>
  api.get<ConversionVO>('/promotion/conversion', planId ? { planId } : undefined)

export interface SensitivityVO {
  rateLabels: string[]
  passLabels: string[]
  heatmap: number[][]
  bestValue: number
  bestCombo: string
  baseValue: number
}

export const getSensitivity = (employeeId: number, targetPositionId: number) =>
  api.get<SensitivityVO>('/promotion/sensitivity', { employeeId, targetPositionId }, { silent: true })

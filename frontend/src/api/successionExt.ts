import { api } from './http'

// ---------- 胜任力模型 ----------
export interface CompetencyModelVO {
  id: number
  modelCode: string
  modelName: string
  jobFamilyId: number | null
  familyName: string
  series: string
  version: string
  status: number
  description: string | null
  itemCount: number
  updateTime: string
}

export interface CompetencyItemInput {
  id?: number
  itemType: string
  skillId: number | null
  itemName: string
  requiredLevel: number
  weight: number
  itemDesc: string | null
  sortNo: number
}

export interface CompetencyItemVO extends CompetencyItemInput {
  id: number
  modelId: number
}

export interface CompetencyModelForm {
  modelCode: string
  modelName: string
  jobFamilyId: number | null
  series: string
  version: string
  description: string
  items: CompetencyItemInput[]
}

export const listCompetencyModels = () =>
  api.get<CompetencyModelVO[]>('/succession/competency-models')
export const createCompetencyModel = (data: CompetencyModelForm) =>
  api.post<number>('/succession/competency-models', data)
export const updateCompetencyModel = (id: number, data: CompetencyModelForm) =>
  api.put<number>(`/succession/competency-models/${id}`, data)
export const getCompetencyItems = (id: number) =>
  api.get<CompetencyItemVO[]>(`/succession/competency-models/${id}/items`)
export const publishCompetencyModel = (id: number) =>
  api.post<void>(`/succession/competency-models/${id}/publish`)
export const deleteCompetencyModel = (id: number) =>
  api.del<void>(`/succession/competency-models/${id}`)

// ---------- 继任计划 ----------
export interface SuccessionPlanVO {
  id: number
  planNo: string
  planName: string
  year: number
  deptId: number
  deptName: string
  keyPositionId: number | null
  positionName: string
  targetNum: number
  readyNum: number
  achievementRate: number
  status: number
  ownerId: number | null
  remark: string | null
  candidateCount: number
  updateTime: string
}

export interface SuccessionPlanForm {
  planName: string
  year: number
  deptId: number
  keyPositionId: number | null
  targetNum: number
  ownerId?: number | null
  remark: string
}

export interface PlanCandidateVO {
  id: number
  planId: number
  employeeId: number
  employeeName: string
  employeeNo: string
  deptId: number
  deptName: string
  positionName: string
  readiness: string
  readinessScore: number
  actionPlan: string | null
  targetDate: string | null
  status: number
  remark: string | null
}

export interface ReadinessVO {
  planId: number
  planName: string
  targetNum: number
  readyNum: number
  achievementRate: number
  candidateTotal: number
  immediateTotal: number
  oneYearTotal: number
  twoYearTotal: number
  snapshotDate: string
  trend: Array<{
    snapshotDate: string
    candidateTotal: number
    readyTotal: number
    achievementRate: number
  }>
}

export const listSuccessionPlans = (params: Record<string, unknown>) =>
  api.get<{ total: number; records: SuccessionPlanVO[] }>('/succession/plans', params)
export const createSuccessionPlan = (data: SuccessionPlanForm) =>
  api.post<number>('/succession/plans', data)
export const updateSuccessionPlan = (id: number, data: SuccessionPlanForm) =>
  api.put<number>(`/succession/plans/${id}`, data)
export const generatePlanCandidates = (id: number) =>
  api.post<number>(`/succession/plans/${id}/generate`)
export const publishSuccessionPlan = (id: number) =>
  api.post<void>(`/succession/plans/${id}/publish`)
export const getPlanCandidates = (id: number) =>
  api.get<PlanCandidateVO[]>(`/succession/plans/${id}/candidates`)
export const updatePlanCandidate = (
  planId: number,
  candidateId: number,
  data: {
    readiness: string
    readinessScore: number
    actionPlan: string
    targetDate: string | null
    status: number
    remark: string
  },
) => api.put<void>(`/succession/plans/${planId}/candidates/${candidateId}`, data)
export const getPlanReadiness = (id: number) =>
  api.get<ReadinessVO>(`/succession/plans/${id}/readiness`)
export const snapshotPlanReadiness = (id: number) =>
  api.post<ReadinessVO>(`/succession/plans/${id}/snapshot`)

// ---------- 留人措施与干预 ----------
export interface RetentionMeasureVO {
  id: number
  measureCode: string
  measureName: string
  measureType: string
  costEstimate: number
  durationDays: number
  description: string | null
  status: number
}

export interface InterventionVO {
  id: number
  interventionNo: string
  warningId: number | null
  employeeId: number
  employeeName: string
  employeeNo: string
  deptId: number
  deptName: string
  measureId: number
  measureName: string
  riskScoreBefore: number
  riskScoreAfter: number | null
  effectRate: number | null
  ownerId: number | null
  startDate: string
  planEndDate: string | null
  status: number
  closeTime: string | null
  remark: string | null
  followCount: number
  createTime: string
}

export interface InterventionForm {
  warningId?: number | null
  employeeId: number
  measureId: number
  ownerId?: number | null
  startDate: string
  planEndDate: string | null
  remark: string
}

export interface FollowUpVO {
  id: number
  interventionId: number
  followDay: number
  followDate: string
  riskScore: number
  effectDesc: string | null
  operatorId: number | null
  remark: string | null
}

export interface EffectSummary {
  total: number
  ongoing: number
  completed: number
  terminated: number
  avgEffectRate: number
  improved: number
  unchanged: number
  worsened: number
}

export const listRetentionMeasures = () =>
  api.get<RetentionMeasureVO[]>('/succession/retention-measures')
export const saveRetentionMeasure = (data: Partial<RetentionMeasureVO>) =>
  api.post<number>('/succession/retention-measures', data)

export const listInterventions = (params: Record<string, unknown>) =>
  api.get<{ total: number; records: InterventionVO[] }>(
    '/succession/churn/interventions',
    params,
  )
export const createIntervention = (data: InterventionForm) =>
  api.post<number>('/succession/churn/interventions', data)
export const getInterventionEffect = () =>
  api.get<EffectSummary>('/succession/churn/interventions/effect')
export const listFollowUps = (id: number) =>
  api.get<FollowUpVO[]>(`/succession/churn/interventions/${id}/follow-ups`)
export const addFollowUp = (
  id: number,
  data: {
    followDay: number
    followDate: string
    riskScore: number
    effectDesc: string
    remark: string
  },
) => api.post<void>(`/succession/churn/interventions/${id}/follow-ups`, data)
export const closeIntervention = (id: number) =>
  api.post<void>(`/succession/churn/interventions/${id}/close`)

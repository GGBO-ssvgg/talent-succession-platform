import { api, download } from './http'

export interface KeyPositionVO {
  id: number
  positionId: number
  positionName: string
  positionLevel: string
  deptId: number
  deptName: string
  incumbentId: number | null
  incumbentName: string
  criticalLevel: number
  minReserve: number
  impactDesc: string
  /** 在池候选数（status=1，不含已确认与淘汰） */
  candidateCount: number
  /** 已确认接班人（status=2） */
  confirmedCount: number
  /** 已淘汰（status=3） */
  rejectedCount: number
  bestScore: number | null
  riskLevel: number | null
}

export interface CompetencyVO {
  id: number
  skillId: number
  skillName: string
  requiredLevel: number
  weight: number
}

export interface CandidateVO {
  candidateId: number
  name: string
  deptName: string
  positionName: string
  matchScore: number
  perfScore: number
  potentialScore: number
  totalScore: number
  readiness: string
  rankNo: number
  reason: string
  status: number
}

export interface CandidateLogVO {
  id: number
  action: string
  fromStatus: number | null
  toStatus: number
  remark: string | null
  operatorId: number | null
  createTime: string
}

export const listKeyPositions = () => api.get<KeyPositionVO[]>('/succession/key-positions')

export const createKeyPosition = (data: {
  positionId: number
  criticalLevel: number
  minReserve?: number
  impactDesc?: string
}) => api.post<number>('/succession/key-positions', data)

export const deleteKeyPosition = (id: number) => api.del<void>(`/succession/key-positions/${id}`)

export const getCompetencies = (id: number) =>
  api.get<CompetencyVO[]>(`/succession/key-positions/${id}/competencies`)

export const saveCompetencies = (
  id: number,
  items: { skillId: number; requiredLevel: number; weight: number }[],
) => api.put<void>(`/succession/key-positions/${id}/competencies`, { items })

export const getCandidates = (id: number) =>
  api.get<CandidateVO[]>(`/succession/key-positions/${id}/candidates`)

export const generateCandidates = (id: number) =>
  api.post<{
    candidateCount: number
    bestScore: number
    message: string
    keptConfirmed: number
    keptRejected: number
  }>(`/succession/key-positions/${id}/candidates/generate`)

/** 候选状态流转：1 候选 / 2 已确认 / 3 淘汰（淘汰必须带原因） */
export const updateCandidateStatus = (id: number, candidateId: number, status: number, remark?: string) =>
  api.put<void>(`/succession/key-positions/${id}/candidates/${candidateId}/status`, { status, remark })

export const listCandidateLogs = (id: number, candidateId: number) =>
  api.get<CandidateLogVO[]>(`/succession/key-positions/${id}/candidates/${candidateId}/logs`)

export const assessRisk = (id: number) =>
  api.post<{
    riskLevel: number
    vacancyRisk: number
    reserveRisk: number
    riskDesc: string
    impactScope: string
  }>(`/succession/key-positions/${id}/risk/assess`)

export const exportCandidates = (id: number) =>
  download(`/succession/key-positions/${id}/candidates/export`, undefined, '继任候选名单.xlsx')

export const exportRisks = () => download('/succession/risks/export', undefined, '关键岗位风险清单.xlsx')


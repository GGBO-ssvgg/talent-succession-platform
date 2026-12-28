import { api } from './http'

export interface PageResult<T> {
  total: number
  pageNo: number
  pageSize: number
  records: T[]
}

export interface TrainingNeedVO {
  id: number
  needNo: string
  needTitle: string
  needType: string
  deptId: number
  deptName: string
  positionId: number | null
  positionName: string
  employeeId: number | null
  employeeName: string
  source: string
  businessImpact: number
  coverageNum: number
  urgency: number
  costControl: number
  priorityScore: number
  priorityLevel: string
  status: number
  proposerId: number | null
  proposerName: string
  description: string
  createTime: string
}

export interface TrainingNeedForm {
  needTitle: string
  needType: string
  deptId: number
  positionId?: number | null
  employeeId?: number | null
  source: string
  businessImpact: number
  coverageNum: number
  urgency: number
  costControl: number
  description?: string
}

export interface TrainingNeedSummary {
  total: number
  pending: number
  approved: number
  toProgram: number
  rejected: number
  avgScore: number
}

export interface TrainingNeedQuery {
  pageNo: number
  pageSize: number
  keyword?: string
  status?: number | null
  deptId?: number | null
  needType?: string | null
}

export const listTrainingNeeds = (params: TrainingNeedQuery) =>
  api.get<PageResult<TrainingNeedVO>>('/training/needs', params as unknown as Record<string, unknown>)

export const getTrainingNeedSummary = () => api.get<TrainingNeedSummary>('/training/needs/summary')

export const createTrainingNeed = (data: TrainingNeedForm) => api.post<number>('/training/needs', data)

export const updateTrainingNeed = (id: number, data: TrainingNeedForm) =>
  api.put<number>(`/training/needs/${id}`, data)

export const approveTrainingNeed = (id: number) => api.post<void>(`/training/needs/${id}/approve`)

export const rejectTrainingNeed = (id: number) => api.post<void>(`/training/needs/${id}/reject`)

export const toTrainingProgram = (id: number) => api.post<void>(`/training/needs/${id}/to-program`)

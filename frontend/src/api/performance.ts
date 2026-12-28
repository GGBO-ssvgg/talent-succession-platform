import { api } from './http'

export interface DimensionVO {
  id: number
  code: string
  name: string
  weight: number
}

export interface DimScoreVO {
  dimensionId: number
  dimensionName: string
  weight: number
  score: number
}

export interface PerformanceRecordVO {
  recordId: number
  perfYear: number
  perfPeriod: string
  score: number
  rating: string
  rankInDept: number | null
  comment: string | null
  dims: DimScoreVO[]
}

export interface PerformanceSavePayload {
  perfYear: number
  perfPeriod?: string
  score: number
  rating?: string
  comment?: string
  dims?: { dimensionId: number; score: number }[]
}

export const getDimensions = () => api.get<DimensionVO[]>('/archive/performance/dimensions')

export const getEmployeePerformance = (employeeId: number) =>
  api.get<PerformanceRecordVO[]>(`/archive/employees/${employeeId}/performance`)

export const savePerformance = (employeeId: number, data: PerformanceSavePayload) =>
  api.post<number>(`/archive/employees/${employeeId}/performance`, data)

export const deletePerformance = (recordId: number) =>
  api.del<void>(`/archive/performance-records/${recordId}`)

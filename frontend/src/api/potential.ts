import { api } from './http'

export interface IndicatorVO {
  id: number
  code: string
  name: string
  weight: number
}

export interface IndicatorScore {
  code: string
  name: string
  weight: number
  value: number
  contribution: number
  auto: boolean
}

export interface AssessmentVO {
  id: number
  assessYear: number
  totalScore: number
  level: string
  modelVersion: string
  indicators: IndicatorScore[]
}

export const getIndicators = () => api.get<IndicatorVO[]>('/archive/potential/indicators')

export const getPotential = (employeeId: number, year?: number) =>
  api.get<AssessmentVO | null>(
    `/archive/employees/${employeeId}/potential`,
    year ? { year } : undefined,
  )

export const assessPotential = (
  employeeId: number,
  data: { assessYear: number; values: Record<string, number> },
) => api.post<AssessmentVO>(`/archive/employees/${employeeId}/potential`, data)

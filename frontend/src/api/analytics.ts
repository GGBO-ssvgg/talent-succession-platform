import { api, download } from './http'

export interface DeptStat {
  deptId: number
  deptName: string
  headcount: number
  avgPerf: number
  avgPotential: number
  warningCount: number
  keyPositions: number
}

export interface RiskDist {
  level: number
  label: string
  count: number
}

export interface OverviewVO {
  metrics: Record<string, number>
  deptCompare: DeptStat[]
  riskDist: RiskDist[]
}

export interface ForecastPoint {
  metricCode: string
  period: string
  value: number
  lower: number
  upper: number
  forecast: boolean
}

export interface ModelLogVO {
  id: number
  modelCode: string
  modelName: string
  trainType: string
  trainParams: string
  accuracy: number
  datasetSize: number
  version: string
  trainTime: string
  operator: string
  remark: string
}

export interface ReportTemplateVO {
  id: number
  templateName: string
  bizModule: string
  description: string
  configJson: string
  status: number
}

export const getOverview = () => api.get<OverviewVO>('/analytics/overview')

export const runForecast = (deptId?: number) =>
  api.post<ForecastPoint[]>(deptId ? `/analytics/forecast?deptId=${deptId}` : '/analytics/forecast')

export const listModelLogs = () => api.get<ModelLogVO[]>('/analytics/model-logs')

export interface ReportInstanceVO {
  id: number
  templateName: string
  fileFormat: string
  status: number
  errorMsg: string | null
  generateTime: string
  costMs: number | null
}

export const listReportTemplates = () => api.get<ReportTemplateVO[]>('/analytics/report-templates')

export const listReports = () => api.get<ReportInstanceVO[]>('/analytics/reports')

export const generateReport = (templateId: number) =>
  api.post<number>('/analytics/reports/generate', { templateId })

export const downloadReport = (id: number, name = '报表.xlsx') =>
  download(`/analytics/reports/${id}/download`, undefined, name)

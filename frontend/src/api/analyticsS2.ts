import { api, download } from './http'
import type { ReportInstanceVO, ReportTemplateVO } from './analytics'

export interface Kpi {
  code: string
  label: string
  unit: string
  value: number
  hint: string
}

export interface Distribution {
  name: string
  count: number
  ratio: number
}

export interface YearPoint {
  year: number
  inflow: number
  outflow: number
}

export interface DeptCapitalRow {
  deptId: number
  deptName: string
  headcount: number
  avgPerf: number
  avgPotential: number
  keyPositions: number
  keyCoverage: number
  warningCount: number
}

export interface CapitalVO {
  kpis: Kpi[]
  education: Distribution[]
  age: Distribution[]
  tenure: Distribution[]
  level: Distribution[]
  flowTrend: YearPoint[]
  deptRows: DeptCapitalRow[]
}

export interface FlowDeptRow {
  deptId: number
  deptName: string
  headcount: number
  inflow: number
  outflow: number
  net: number
  internalMove: number
  churnRate: number
}

export interface MovementRow {
  movementNo: string
  employeeName: string
  movementType: string
  fromDeptName: string
  toDeptName: string
  effectiveDate: string
  status: number
}

export interface MonthFlow {
  month: number
  inflow: number
  outflow: number
}

export interface PositionFlowRow {
  positionName: string
  inflow: number
  outflow: number
}

export interface FlowVO {
  kpis: Kpi[]
  trend: YearPoint[]
  monthlyFlow: MonthFlow[]
  positionFlow: PositionFlowRow[]
  deptRows: FlowDeptRow[]
  movementTypes: Distribution[]
  recentMovements: MovementRow[]
}

export interface PositionReadiness {
  positionName: string
  deptName: string
  immediate: number
  oneYear: number
  twoYear: number
}

export interface SuccessionDeptRow {
  deptId: number
  deptName: string
  keyPositions: number
  covered: number
  sufficient: number
  coverageRate: number
  highRisk: number
}

export interface GapRow {
  positionName: string
  deptName: string
  minReserve: number
  immediate: number
  oneYear: number
  twoYear: number
  expected: number
  coverage: number
  riskLevel: number
}

export interface SuccessionVO {
  kpis: Kpi[]
  positionReadiness: PositionReadiness[]
  deptRows: SuccessionDeptRow[]
  gaps: GapRow[]
}

export interface TrainingProgramRow {
  programId: number
  programName: string
  deptName: string
  status: number
  enrolled: number
  completed: number
  attendanceRate: number
  avgL1: number
  avgL2: number
  avgL3: number
  avgL4: number
  avgRoi: number
  actualCostPerPerson: number
  budgetCostPerPerson: number
  startDate: string
  endDate: string
  targetNum: number
  budget: number
  actualCost: number
  evalCount: number
}

/** 学分来源：credit 为学分合计，ratio 为占年度总学分比例（%）。 */
export interface CreditSource {
  name: string
  credit: number
  ratio: number
}

export interface MonthlyPoint {
  month: string
  completed: number
}

export interface DeptOption {
  id: number
  name: string
}

export interface TrainingVO {
  kpis: Kpi[]
  programs: TrainingProgramRow[]
  creditDist: CreditSource[]
  monthlyTrend: MonthlyPoint[]
  deptOptions: DeptOption[]
  creditYear: number
  creditYears: number[]
  roiSample: number
  asOf: string
}

export interface PromotionPlanRow {
  planId: number
  planName: string
  positionName: string
  candidateCount: number
  qualifiedCount: number
  qualifiedRate: number
  avgScore: number
}

export interface PromotionReviewRow {
  reviewId: number
  reviewName: string
  deptName: string
  status: number
  candidateCount: number
  passedCount: number
  decidedCount: number
  passRate: number | null
}

export interface CaseYearRow {
  year: number
  promoted: number
  rejected: number
}

export interface PromotionVO {
  kpis: Kpi[]
  plans: PromotionPlanRow[]
  reviews: PromotionReviewRow[]
  caseTrend: CaseYearRow[]
  deptOptions: DeptOption[]
  caseYears: number[]
  caseYear: number | null
  asOf: string
}

export const getCapitalBoard = () => api.get<CapitalVO>('/analytics/boards/capital')
export const getFlowBoard = () => api.get<FlowVO>('/analytics/boards/flow')
export const getSuccessionBoard = () => api.get<SuccessionVO>('/analytics/boards/succession')
export const getTrainingBoard = (params?: { year?: number; deptId?: number }) =>
  api.get<TrainingVO>('/analytics/boards/training', params)
export const getPromotionBoard = (params?: { year?: number; deptId?: number }) =>
  api.get<PromotionVO>('/analytics/boards/promotion', params)

// ---------- 报表中心 ----------
export interface ReportScheduleVO {
  id: number
  scheduleName: string
  templateId: number
  templateName: string
  deptId: number | null
  deptName: string
  cronExpr: string
  recipients: string | null
  fileFormat: string
  enabled: number
  lastRunTime: string | null
  nextRunTime: string | null
}

export interface ReportScheduleForm {
  scheduleName: string
  templateId: number
  deptId?: number | null
  cronExpr: string
  recipients?: string
  fileFormat?: string
  enabled?: number
}

export const listReportSchedules = () =>
  api.get<ReportScheduleVO[]>('/analytics/report-schedules')
export const listScheduleTemplates = () =>
  api.get<ReportTemplateVO[]>('/analytics/report-schedules/templates')
export const listScheduleInstances = () =>
  api.get<ReportInstanceVO[]>('/analytics/report-schedules/instances')
export const createReportSchedule = (data: ReportScheduleForm) =>
  api.post<number>('/analytics/report-schedules', data)
export const updateReportSchedule = (id: number, data: ReportScheduleForm) =>
  api.put<number>(`/analytics/report-schedules/${id}`, data)
export const deleteReportSchedule = (id: number) => api.del<void>(`/analytics/report-schedules/${id}`)
export const runReportSchedule = (id: number) =>
  api.post<number>(`/analytics/report-schedules/${id}/run`)
export const generateScheduleReport = (templateId: number) =>
  api.post<number>('/analytics/report-schedules/generate', { templateId })
export const downloadScheduleReport = (
  id: number,
  name = '报表.xlsx',
  onProgress?: (percent: number) => void,
) => download(`/analytics/report-schedules/instances/${id}/download`, undefined, name, onProgress)

// ---------- 系统监控 ----------
export interface MonitorServiceRow {
  name: string
  status: 'UP' | 'DOWN'
  detail: string
  latencyMs: number
}

export interface MonitorVO {
  services: MonitorServiceRow[]
  counts: Record<string, number>
  agentStats: {
    totalCalls: number
    successCount: number
    successRate: number
    avgCostMs: number
    topTools: Array<{ tool: string; count: number }>
  }
  recentOperations: Array<Record<string, unknown>>
  recentLogins: Array<Record<string, unknown>>
  recentReports: Array<Record<string, unknown>>
  generatedAt: string
}

export const getSystemMonitor = () => api.get<MonitorVO>('/system/monitor')

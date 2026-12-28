import { api } from './http'

// ---------- 岗位与职级 ----------
export interface PositionRow {
  id: number
  positionCode: string
  positionName: string
  deptId: number
  deptName: string
  positionLevel: string
  isKey: number
  headcount: number
  onboardCount: number
  gapNum: number
  description: string | null
  status: number
}

export interface JobFamily {
  id: number
  familyCode: string
  familyName: string
  description: string | null
  sortNo: number
  status: number
}

export interface GradeRow {
  id: number
  gradeCode: string
  gradeName: string
  series: string
  levelNo: number
  jobFamilyId: number | null
  familyName: string
  minSalary: number
  maxSalary: number
}

export interface JobFamilyForm {
  familyCode: string
  familyName: string
  description?: string
  sortNo?: number
  status?: number
}

export interface JobGradeForm {
  gradeCode: string
  gradeName: string
  jobFamilyId?: number | null
  series: string
  levelNo?: number
  minSalary?: number
  maxSalary?: number
  description?: string
  status?: number
}

export const listPositionRows = (params?: { deptId?: number; keyword?: string; isKey?: number }) =>
  api.get<PositionRow[]>('/org/positions', params as Record<string, unknown>)

export const createJobFamily = (data: JobFamilyForm) => api.post<number>('/org/job-families', data)
export const updateJobFamily = (id: number, data: JobFamilyForm) =>
  api.put<number>(`/org/job-families/${id}`, data)
export const deleteJobFamily = (id: number) => api.del<void>(`/org/job-families/${id}`)

export const createJobGrade = (data: JobGradeForm) => api.post<number>('/org/grades', data)
export const updateJobGrade = (id: number, data: JobGradeForm) => api.put<number>(`/org/grades/${id}`, data)
export const deleteJobGrade = (id: number) => api.del<void>(`/org/grades/${id}`)

// ---------- 绩效周期 / 目标 / 校准 ----------
export interface PerformanceCycle {
  id: number
  cycleCode: string
  cycleName: string
  cycleType: string
  year: number
  startDate: string
  endDate: string
  status: number
  goalCount: number
  remark: string | null
}

export interface CycleForm {
  cycleCode: string
  cycleName: string
  cycleType: string
  year: number
  startDate: string
  endDate: string
  status?: number
  remark?: string
}

export interface GoalVO {
  id: number
  cycleId: number
  cycleName: string
  employeeId: number
  employeeNo: string
  employeeName: string
  deptId: number
  deptName: string
  goalName: string
  goalType: string
  weight: number
  targetValue: string | null
  unit: string | null
  selfScore: number | null
  leaderScore: number | null
  finalScore: number | null
  status: number
  remark: string | null
}

export interface GoalQuery {
  pageNo?: number
  pageSize?: number
  cycleId?: number | null
  deptId?: number | null
  keyword?: string
  status?: number | null
}

export interface GoalForm {
  cycleId: number
  employeeId: number
  goalName: string
  goalType: string
  weight: number
  targetValue?: string
  unit?: string
  selfScore?: number | null
  leaderScore?: number | null
  finalScore?: number | null
  status?: number
  remark?: string
}

export interface CalibrationVO {
  id: number
  cycleId: number
  cycleName: string
  employeeId: number
  employeeName: string
  deptId: number
  deptName: string
  beforeScore: number
  afterScore: number
  beforeRating: string | null
  afterRating: string | null
  adjustReason: string | null
  calibrateTime: string
}

export interface CalibrationForm {
  cycleId: number
  employeeId: number
  afterScore: number
  adjustReason?: string
}

export const listCycles = () => api.get<PerformanceCycle[]>('/archive/performance/cycles')
export const createCycle = (data: CycleForm) => api.post<number>('/archive/performance/cycles', data)
export const updateCycle = (id: number, data: CycleForm) =>
  api.put<number>(`/archive/performance/cycles/${id}`, data)
export const closeCycle = (id: number) => api.post<void>(`/archive/performance/cycles/${id}/close`)

export const listGoals = (params: GoalQuery) =>
  api.get<{ total: number; records: GoalVO[] }>('/archive/performance/goals', params as Record<string, unknown>)
export const createGoal = (data: GoalForm) => api.post<number>('/archive/performance/goals', data)
export const updateGoal = (id: number, data: GoalForm) =>
  api.put<number>(`/archive/performance/goals/${id}`, data)
export const deleteGoal = (id: number) => api.del<void>(`/archive/performance/goals/${id}`)

export const listCalibrations = (params?: { cycleId?: number; deptId?: number }) =>
  api.get<CalibrationVO[]>('/archive/performance/calibrations', params as Record<string, unknown>)
export const createCalibration = (data: CalibrationForm) =>
  api.post<number>('/archive/performance/calibrations', data)

// ---------- 人才盘点 ----------
export interface ReviewVO {
  id: number
  reviewNo: string
  reviewName: string
  period: string
  scopeDesc: string | null
  startDate: string | null
  endDate: string | null
  status: number
  itemCount: number
  remark: string | null
  createTime: string
}

export interface ReviewForm {
  reviewName: string
  period: string
  scopeDesc?: string
  startDate?: string
  endDate?: string
  remark?: string
}

export interface ReviewItemVO {
  id: number
  reviewId: number
  employeeId: number
  employeeNo: string
  employeeName: string
  deptId: number
  deptName: string
  positionName: string
  performanceScore: number
  potentialScore: number
  performanceLevel: string
  potentialLevel: string
  gridCell: string
  gridLabel: string
  actionSuggestion: string | null
  isKeyTalent: number
  remark: string | null
}

export interface GridCellVO {
  cell: string
  label: string
  count: number
  suggestion: string
}

export interface ReviewDetail {
  review: ReviewVO
  cells: GridCellVO[]
  total: number
  keyTalentCount: number
}

export interface ReviewItemQuery {
  pageNo?: number
  pageSize?: number
  gridCell?: string
  keyword?: string
  deptId?: number | null
  isKeyTalent?: number | null
}

export const listReviews = (params?: Record<string, unknown>) =>
  api.get<{ total: number; records: ReviewVO[] }>('/archive/talent-reviews', params)

export const createReview = (data: ReviewForm) => api.post<number>('/archive/talent-reviews', data)
export const getReviewDetail = (id: number) => api.get<ReviewDetail>(`/archive/talent-reviews/${id}`)
export const listReviewItems = (id: number, params: ReviewItemQuery) =>
  api.get<{ total: number; records: ReviewItemVO[] }>(
    `/archive/talent-reviews/${id}/items`,
    params as Record<string, unknown>,
  )
export const calcReview = (id: number) => api.post<number>(`/archive/talent-reviews/${id}/calc`)
export const updateReviewItem = (
  reviewId: number,
  itemId: number,
  data: { actionSuggestion?: string; isKeyTalent?: number; remark?: string },
) => api.put<void>(`/archive/talent-reviews/${reviewId}/items/${itemId}`, data)
export const closeReview = (id: number) => api.post<void>(`/archive/talent-reviews/${id}/close`)

// ---------- 导入批次 ----------
export interface ImportBatchVO {
  id: number
  batchNo: string
  bizType: string
  fileName: string | null
  totalRows: number
  successRows: number
  failedRows: number
  status: number
  operatorId: number | null
  operatorName: string | null
  remark: string | null
  createTime: string
}

export interface ImportRowVO {
  id: number
  batchId: number
  rowNo: number
  employeeNo: string | null
  employeeName: string | null
  fieldName: string | null
  errorMsg: string
  rawData: string | null
}

export interface ImportBatchQuery {
  pageNo?: number
  pageSize?: number
  bizType?: string
  status?: number | null
  keyword?: string
}

export const listImportBatches = (params: ImportBatchQuery) =>
  api.get<{ total: number; records: ImportBatchVO[] }>(
    '/archive/import-batches',
    params as Record<string, unknown>,
  )
export const listImportRows = (id: number) => api.get<ImportRowVO[]>(`/archive/import-batches/${id}/rows`)

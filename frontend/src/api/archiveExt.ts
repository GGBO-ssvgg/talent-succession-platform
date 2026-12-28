import { api } from './http'

export interface OrgNode {
  id: number
  parentId: number
  deptCode: string
  deptName: string
  leaderId: number | null
  leaderName: string
  headcount: number
  onboardCount: number
  gapNum: number
  keyPositionCount: number
  rate: number
  children: OrgNode[]
}

export interface HeadcountRow {
  id: number | null
  deptId: number
  deptName: string
  year: number
  headcount: number
  onboardCount: number
  gapNum: number
  rate: number
  remark: string | null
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

export interface JobFamily {
  id: number
  familyCode: string
  familyName: string
  description: string
  sortNo: number
  status: number
}

export const getOrgTree = () => api.get<OrgNode[]>('/org/tree')

export const getHeadcount = (year?: number) =>
  api.get<HeadcountRow[]>('/org/headcount', year ? { year } : undefined)

export const scanHeadcount = (year?: number) =>
  api.post<HeadcountRow[]>(year ? `/org/headcount/scan?year=${year}` : '/org/headcount/scan')

export const updateHeadcount = (deptId: number, year: number, data: { headcount: number; remark?: string }) =>
  api.put<void>(`/org/headcount/${deptId}?year=${year}`, data)

export const getJobFamilies = () => api.get<JobFamily[]>('/org/job-families')

export const getGrades = () => api.get<GradeRow[]>('/org/grades')

// ---------- 异动 ----------
export interface MovementVO {
  id: number
  movementNo: string
  employeeId: number
  employeeName: string
  movementType: string
  fromDeptName: string
  toDeptName: string
  fromPositionName: string
  toPositionName: string
  fromGradeCode: string | null
  toGradeCode: string | null
  effectiveDate: string
  reason: string | null
  status: number
  approveTime: string | null
  createTime: string
}

export interface MovementForm {
  employeeId: number
  movementType: string
  toDeptId?: number | null
  toPositionId?: number | null
  toGradeCode?: string | null
  effectiveDate: string
  reason?: string
  remark?: string
}

export interface MovementQuery {
  pageNo?: number
  pageSize?: number
  keyword?: string
  movementType?: string
  status?: number | null
  deptId?: number | null
}

export const listMovements = (params: MovementQuery) =>
  api.get<{ total: number; records: MovementVO[] }>('/archive/movements', params as Record<string, unknown>)

export const createMovement = (data: MovementForm) => api.post<number>('/archive/movements', data)

export const submitMovement = (id: number) => api.post<void>(`/archive/movements/${id}/submit`)
export const approveMovement = (id: number) => api.post<void>(`/archive/movements/${id}/approve`)
export const cancelMovement = (id: number) => api.post<void>(`/archive/movements/${id}/cancel`)

// ---------- 数据质量 ----------
export interface QualityRule {
  id: number
  ruleCode: string
  ruleName: string
  targetTable: string
  targetField: string
  ruleType: string
  ruleExpr: string | null
  severity: number
  enabled: number
  remark: string | null
}

export interface QualityIssue {
  id: number
  ruleId: number
  ruleCode: string
  ruleName: string
  deptId: number
  deptName: string
  employeeId: number | null
  employeeName: string
  targetTable: string
  targetId: number | null
  fieldName: string
  issueDesc: string
  severity: number
  status: number
  fixTime: string | null
  scanBatch: string | null
  createTime: string
}

export interface QualitySummary {
  score: number
  total: number
  open: number
  fixed: number
  ignored: number
  severe: number
  warning: number
  info: number
}

export interface ScanResult {
  batch: string
  rules: number
  created: number
  skipped: number
}

export const listQualityRules = () => api.get<QualityRule[]>('/archive/quality/rules')
export const saveQualityRule = (data: Partial<QualityRule>) =>
  api.post<number>('/archive/quality/rules', data)

export const listQualityIssues = (params: Record<string, unknown>) =>
  api.get<{ total: number; records: QualityIssue[] }>('/archive/quality/issues', params)

export const getQualitySummary = () => api.get<QualitySummary>('/archive/quality/summary')
export const scanQuality = () => api.post<ScanResult>('/archive/quality/scan')
export const fixQualityIssue = (id: number) => api.post<void>(`/archive/quality/issues/${id}/fix`)
export const ignoreQualityIssue = (id: number) => api.post<void>(`/archive/quality/issues/${id}/ignore`)

// ---------- 字典 ----------
export interface DictType {
  id: number
  dictCode: string
  dictName: string
  remark: string | null
  status: number
}

export interface DictItem {
  id: number
  dictTypeId: number
  itemValue: string
  itemLabel: string
  sortNo: number
  status: number
  remark: string | null
}

export const getDictTypes = () => api.get<DictType[]>('/archive/dict/types')
export const getDictItems = (code: string) => api.get<DictItem[]>(`/archive/dict/types/${code}/items`)
export const saveDictType = (data: Partial<DictType>) => api.post<number>('/archive/dict/types', data)
export const saveDictItem = (data: Partial<DictItem>) => api.post<number>('/archive/dict/items', data)
export const updateDictType = (id: number, data: Partial<DictType>) =>
  api.put<number>(`/archive/dict/types/${id}`, data)
export const deleteDictType = (id: number) => api.del<void>(`/archive/dict/types/${id}`)
export const updateDictItem = (id: number, data: Partial<DictItem>) =>
  api.put<number>(`/archive/dict/items/${id}`, data)
export const deleteDictItem = (id: number) => api.del<void>(`/archive/dict/items/${id}`)

// ---------- 员工 360 ----------
export interface Employee360 {
  employee: {
    id: number
    employeeNo: string
    name: string
    gender: number
    deptId: number
    deptName: string
    positionId: number
    positionName: string
    hireDate: string
    birthDate: string | null
    education: string
    workYears: number
    phone: string
    email: string
    status: number
    remark: string
    completeness: number
  }
  educations: Array<Record<string, unknown>>
  contracts: Array<Record<string, unknown>>
  jobHistory: Array<Record<string, unknown>>
  skills: Array<Record<string, unknown>>
  skillNames: string[]
  latestPerformance: Record<string, unknown> | null
  latestPotential: Record<string, unknown> | null
  completeness: number
  missingFields: string[]
}

export const getEmployee360 = (id: number) => api.get<Employee360>(`/archive/employees/${id}/360`)

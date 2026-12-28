import { api } from './http'

export interface PageResult<T> {
  total: number
  pageNo: number
  pageSize: number
  records: T[]
}

// ---------- 培训项目 ----------
export interface ProgramVO {
  id: number
  programNo: string
  programName: string
  programType: string
  deptId: number
  deptName: string
  courseId: number | null
  courseName: string
  ownerId: number | null
  trainer: string | null
  startDate: string
  endDate: string
  location: string | null
  budget: number
  actualCost: number
  targetNum: number
  enrolledNum: number
  status: number
  description: string | null
  sessionCount: number
  evaluationCount: number
}

export interface ProgramForm {
  programNo?: string
  programName: string
  programType: string
  deptId: number
  courseId?: number | null
  trainer?: string
  startDate: string
  endDate: string
  location?: string
  budget?: number
  actualCost?: number
  targetNum?: number
  status?: number
  description?: string
}

export interface ProgramQuery {
  pageNo?: number
  pageSize?: number
  keyword?: string
  status?: number | null
  deptId?: number | null
}

export interface SessionVO {
  id: number
  programId: number
  sessionNo: string
  sessionName: string
  courseId: number | null
  courseName: string
  trainer: string | null
  startTime: string
  endTime: string
  location: string | null
  hours: number
  status: number
}

export interface SessionForm {
  sessionNo: string
  sessionName: string
  courseId?: number | null
  trainer?: string
  startTime: string
  endTime: string
  location?: string
  hours?: number
  status?: number
}

export interface EnrollmentVO {
  id: number
  programId: number
  employeeId: number
  employeeNo: string
  employeeName: string
  deptId: number
  deptName: string
  positionName: string
  source: string
  enrollTime: string
  status: number
  score: number | null
  completedAt: string | null
  remark: string | null
}

export interface EnrollmentQuery {
  pageNo?: number
  pageSize?: number
  keyword?: string
  status?: number | null
  deptId?: number | null
}

export interface AttendanceVO {
  id: number
  sessionId: number
  employeeId: number
  employeeName: string
  status: number
  checkinTime: string | null
  remark: string | null
}

export const listPrograms = (params: ProgramQuery) =>
  api.get<PageResult<ProgramVO>>('/training/programs', params as Record<string, unknown>)
export const createProgram = (data: ProgramForm) => api.post<number>('/training/programs', data)
export const updateProgram = (id: number, data: ProgramForm) =>
  api.put<number>(`/training/programs/${id}`, data)
export const closeProgram = (id: number) => api.post<void>(`/training/programs/${id}/close`)
export const listSessions = (programId: number) =>
  api.get<SessionVO[]>(`/training/programs/${programId}/sessions`)
export const createSession = (programId: number, data: SessionForm) =>
  api.post<number>(`/training/programs/${programId}/sessions`, data)
export const updateSession = (programId: number, sessionId: number, data: SessionForm) =>
  api.put<number>(`/training/programs/${programId}/sessions/${sessionId}`, data)
export const listEnrollments = (programId: number, params: EnrollmentQuery) =>
  api.get<PageResult<EnrollmentVO>>(
    `/training/programs/${programId}/enrollments`,
    params as Record<string, unknown>,
  )
export const enrollEmployee = (programId: number, data: { employeeId: number; source?: string; remark?: string }) =>
  api.post<number>(`/training/programs/${programId}/enroll`, data)
export const listAttendance = (sessionId: number) =>
  api.get<AttendanceVO[]>(`/training/sessions/${sessionId}/attendance`)
export const saveAttendance = (sessionId: number, items: Array<{ employeeId: number; status: number; remark?: string }>) =>
  api.post<number>(`/training/sessions/${sessionId}/attendance`, { items })

// ---------- 柯氏四级 ----------
export interface EvaluationVO {
  id: number
  programId: number
  programName: string
  employeeId: number
  employeeName: string
  deptId: number
  deptName: string
  l1Score: number
  l2Score: number
  l3Score: number
  l4Value: number
  roi: number
  evaluatedAt: string
  comment: string | null
}

export interface EvaluationForm {
  programId: number
  employeeId: number
  l1Score?: number
  l2Score?: number
  l3Score?: number
  l4Value?: number
  roi?: number | null
  evaluatedAt?: string
  comment?: string
}

export interface EffectSummary {
  programId: number
  programName: string
  evaluatedCount: number
  avgL1: number
  avgL2: number
  avgL3: number
  avgL4: number
  avgRoi: number
  totalCost: number
  costPerPerson: number
}

export const listEvaluations = (programId: number, keyword?: string) =>
  api.get<EvaluationVO[]>('/training/evaluations', { programId, keyword })
export const getEffectSummary = (programId: number) =>
  api.get<EffectSummary>('/training/evaluations/summary', { programId })
export const saveEvaluation = (data: EvaluationForm) => api.post<number>('/training/evaluations', data)

// ---------- 认证与学分 ----------
export interface CertificationVO {
  id: number
  certCode: string
  certName: string
  certType: string
  issuer: string | null
  level: string | null
  credit: number
  validMonths: number
  description: string | null
  status: number
  holderCount: number
}

export interface CertificationForm {
  certCode: string
  certName: string
  certType: string
  issuer?: string
  level?: string
  credit?: number
  validMonths?: number
  description?: string
  status?: number
}

export interface EmployeeCertVO {
  id: number
  employeeId: number
  employeeNo: string
  employeeName: string
  deptId: number
  deptName: string
  certificationId: number
  certName: string
  certType: string
  certNo: string
  issueDate: string
  expireDate: string | null
  status: number
  creditEarned: number
  remark: string | null
}

export interface EmployeeCertQuery {
  pageNo?: number
  pageSize?: number
  keyword?: string
  certType?: string
  status?: number | null
  deptId?: number | null
}

export interface CreditRecordVO {
  id: number
  employeeId: number
  employeeName: string
  deptId: number
  deptName: string
  sourceType: string
  sourceId: number | null
  credit: number
  year: number
  reason: string | null
  recordDate: string
}

export interface CreditSummaryVO {
  employeeId: number
  employeeNo: string
  employeeName: string
  deptId: number | null
  deptName: string
  totalCredit: number
  courseCredit: number
  certCredit: number
  mentorCredit: number
  recordCount: number
}

export const listCertifications = () => api.get<CertificationVO[]>('/training/certifications')
export const createCertification = (data: CertificationForm) =>
  api.post<number>('/training/certifications', data)
export const updateCertification = (id: number, data: CertificationForm) =>
  api.put<number>(`/training/certifications/${id}`, data)
export const listEmployeeCerts = (params: EmployeeCertQuery) =>
  api.get<PageResult<EmployeeCertVO>>('/training/employee-certifications', params as Record<string, unknown>)
export const grantCertification = (data: {
  employeeId: number
  certificationId: number
  certNo?: string
  issueDate?: string
  expireDate?: string
  remark?: string
}) => api.post<number>('/training/employee-certifications', data)
export const listCredits = (params: Record<string, unknown>) =>
  api.get<PageResult<CreditRecordVO>>('/training/credits', params)
export const listCreditSummaries = (year?: number) =>
  api.get<CreditSummaryVO[]>('/training/credits/summary', year ? { year } : undefined)

// ---------- 导师带教 ----------
export interface MentorRelationVO {
  id: number
  mentorId: number
  mentorName: string
  menteeId: number
  menteeName: string
  deptId: number
  deptName: string
  skillIds: string | null
  matchScore: number
  relationType: string
  startDate: string
  endDate: string | null
  status: number
  planCount: number
  avgMentorScore: number
}

export interface MentorRelationForm {
  mentorId: number
  menteeId: number
  skillIds?: string
  relationType?: string
  startDate?: string
}

export interface MentorPlanVO {
  id: number
  relationId: number
  stageNo: number
  stageName: string
  objective: string | null
  action: string | null
  startDate: string | null
  endDate: string | null
  status: number
  progress: number
  remark: string | null
}

export interface MentorPlanForm {
  stageNo: number
  stageName: string
  objective?: string
  action?: string
  startDate?: string
  endDate?: string
  status?: number
  progress?: number
  remark?: string
}

export interface MentorEvaluationVO {
  id: number
  relationId: number
  stageNo: number
  mentorScore: number
  menteeScore: number
  comment: string | null
  evaluatedAt: string
}

export interface MentorQuery {
  pageNo?: number
  pageSize?: number
  keyword?: string
  status?: number | null
  deptId?: number | null
}

export const listMentorRelations = (params: MentorQuery) =>
  api.get<PageResult<MentorRelationVO>>('/training/mentors/relations', params as Record<string, unknown>)
export const createMentorRelation = (data: MentorRelationForm) =>
  api.post<number>('/training/mentors/relations', data)
export const closeMentorRelation = (id: number) => api.post<void>(`/training/mentors/relations/${id}/close`)
export const listMentorPlans = (id: number) => api.get<MentorPlanVO[]>(`/training/mentors/relations/${id}/plans`)
export const saveMentorPlan = (id: number, data: MentorPlanForm) =>
  api.post<number>(`/training/mentors/relations/${id}/plans`, data)
export const listMentorEvaluations = (id: number) =>
  api.get<MentorEvaluationVO[]>(`/training/mentors/relations/${id}/evaluations`)
export const saveMentorEvaluation = (
  id: number,
  data: { stageNo: number; mentorScore?: number; menteeScore?: number; comment?: string; evaluatedAt?: string },
) => api.post<number>(`/training/mentors/relations/${id}/evaluations`, data)

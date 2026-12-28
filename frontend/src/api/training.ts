import { api } from './http'

export interface CourseCategoryVO {
  id: number
  name: string
  sortNo: number
  courseCount: number
}

export interface CourseVO {
  id: number
  categoryId: number
  categoryName: string
  courseName: string
  courseType: string
  skillNames: string
  applicablePositionId: number | null
  applicablePositionName: string
  difficulty: number
  durationHours: number
  provider: string
  outline: string
  status: number
}

export interface CourseForm {
  categoryId: number
  courseName: string
  courseType?: string
  skillId?: number | null
  applicablePositionId?: number | null
  difficulty?: number
  durationHours?: number
  provider?: string
  outline?: string
  status?: number
}

export interface NodeVO {
  id: number
  stageNo: number
  stageName: string
  courseId: number
  courseName: string
  seqNo: number
  difficulty: number
  durationHours: number
  preNodeIds: string | null
  requiredFlag: number
  targetSkills: string | null
}

export interface TemplateVO {
  id: number
  templateName: string
  targetPositionId: number | null
  positionName: string
  applicableLevel: string
  totalHours: number
  description: string
  status: number
  nodes: NodeVO[]
}

export interface TaskVO {
  id: number
  stageNo: number
  seqNo: number
  courseId: number
  courseName: string
  difficulty: number
  durationHours: number
  taskStatus: number
  score: number | null
}

export interface PathInstanceVO {
  id: number
  employeeId: number
  employeeName: string
  deptName: string
  targetPositionId: number
  targetPositionName: string
  gapSkills: string
  startDate: string
  endDate: string
  progress: number
  status: number
  generatedBy: string
  tasks: TaskVO[]
}

export interface EffectVO {
  id: number
  instanceId: number
  joinRate: number
  passRate: number
  scoreBefore: number
  scoreAfter: number
  improveValue: number
  simulateFlag: number
  createTime: string
}

export const listCourseCategories = () =>
  api.get<CourseCategoryVO[]>('/training/course-categories')

export const saveCourseCategory = (id: number | null, data: { categoryName: string; sortNo?: number }) =>
  id
    ? api.put<number>(`/training/course-categories/${id}`, data)
    : api.post<number>('/training/course-categories', data)

export const listCourses = (params?: { keyword?: string; categoryId?: number }) =>
  api.get<CourseVO[]>('/training/courses', params as Record<string, unknown>)

export const saveCourse = (id: number | null, data: CourseForm) =>
  id ? api.put<number>(`/training/courses/${id}`, data) : api.post<number>('/training/courses', data)

export const deleteCourse = (id: number) => api.del<void>(`/training/courses/${id}`)

export const listTemplates = () => api.get<TemplateVO[]>('/training/templates')

export const generatePath = (data: {
  employeeId: number
  targetPositionId: number
  templateId?: number | null
  startDate?: string
}) =>
  api.post<{ instanceId: number; taskCount: number; totalHours: number; gapSkills: string; message: string }>(
    '/training/paths/generate',
    data,
  )

export const listPaths = (employeeId?: number) =>
  api.get<PathInstanceVO[]>('/training/paths', employeeId ? { employeeId } : undefined)

export const getPath = (id: number) => api.get<PathInstanceVO>(`/training/paths/${id}`)

export const deletePathInstance = (id: number) => api.del<void>(`/training/paths/${id}`)

export const completeTask = (pathId: number, taskId: number, score: number) =>
  api.post<void>(`/training/paths/${pathId}/tasks/${taskId}/complete`, { score })

export const simulatePath = (pathId: number, joinRate: number, passRate: number) =>
  api.post<EffectVO>(`/training/paths/${pathId}/simulate`, { joinRate, passRate })

export const listEffects = (pathId: number) => api.get<EffectVO[]>(`/training/paths/${pathId}/effects`)

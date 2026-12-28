import { api } from './http'

export interface SkillItem {
  id: number
  name: string
  desc: string
  isCore: number
}

export interface CategoryNode {
  id: number
  name: string
  sortNo: number
  skills: SkillItem[]
}

export interface EmployeeSkillVO {
  skillId: number
  skillName: string
  categoryName: string
  skillLevel: number
  masteryMonths: number
  certFlag: number
  lastUseDate?: string
}

export interface EmployeeSkillPayload {
  skillId: number
  skillLevel: number
  masteryMonths?: number
  certFlag?: number
}

export const getSkillTree = () => api.get<CategoryNode[]>('/archive/skill-tree')

export const createCategory = (data: { categoryName: string; sortNo?: number }) =>
  api.post<number>('/archive/skill-categories', data)

export const updateCategory = (id: number, data: { categoryName: string; sortNo?: number }) =>
  api.put<void>(`/archive/skill-categories/${id}`, data)

export const deleteCategory = (id: number) => api.del<void>(`/archive/skill-categories/${id}`)

export const listSkills = (categoryId?: number) =>
  api.get<SkillItem[]>('/archive/skills', categoryId ? { categoryId } : undefined)

export const createSkill = (data: {
  categoryId: number
  skillName: string
  skillDesc?: string
  isCore?: number
}) => api.post<number>('/archive/skills', data)

export const updateSkill = (
  id: number,
  data: { categoryId: number; skillName: string; skillDesc?: string; isCore?: number },
) => api.put<void>(`/archive/skills/${id}`, data)

export const deleteSkill = (id: number) => api.del<void>(`/archive/skills/${id}`)

export const getEmployeeSkills = (employeeId: number) =>
  api.get<EmployeeSkillVO[]>(`/archive/employees/${employeeId}/skills`)

export const saveEmployeeSkills = (employeeId: number, items: EmployeeSkillPayload[]) =>
  api.put<void>(`/archive/employees/${employeeId}/skills`, items)

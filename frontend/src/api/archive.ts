import { api, download } from './http'

export interface ImportRowError {
  row: number
  message: string
}

export interface ImportResult {
  total: number
  success: number
  failed: number
  errors: ImportRowError[]
}

export interface EmployeeVO {
  id: number
  employeeNo: string
  name: string
  gender: number
  deptId: number
  deptName: string
  positionId: number
  positionName: string
  hireDate: string
  education: string
  workYears: number
  phone: string
  email: string
  status: number
  remark: string
  /** 档案完整度 0~100 */
  completeness?: number
}

export interface PageResult<T> {
  total: number
  pageNo: number
  pageSize: number
  records: T[]
}

export interface EmployeeQuery {
  pageNo?: number
  pageSize?: number
  keyword?: string
  deptId?: number | null
  positionId?: number | null
  status?: number | null
}

export interface EmployeeForm {
  employeeNo: string
  name: string
  gender?: number
  deptId: number
  positionId: number
  hireDate: string
  education?: string
  workYears?: number
  phone?: string
  email?: string
  status?: number
  remark?: string
}

export interface Department {
  id: number
  deptName: string
  deptCode: string
}

export interface Position {
  id: number
  positionName: string
  deptId: number
}

export const listEmployees = (params: EmployeeQuery) =>
  api.get<PageResult<EmployeeVO>>('/archive/employees', params as Record<string, unknown>)

export const getEmployee = (id: number) => api.get<EmployeeVO>(`/archive/employees/${id}`)

export const createEmployee = (data: EmployeeForm) => api.post<number>('/archive/employees', data)

export const updateEmployee = (id: number, data: EmployeeForm) =>
  api.put<void>(`/archive/employees/${id}`, data)

export const deleteEmployee = (id: number) => api.del<void>(`/archive/employees/${id}`)

export const listDepartments = () => api.get<Department[]>('/archive/departments')

export const listPositions = (deptId?: number) =>
  api.get<Position[]>('/archive/positions', deptId ? { deptId } : undefined)

export const downloadTemplate = () =>
  download('/archive/employees/template', undefined, '员工导入模板.xlsx')

export const exportEmployees = (params: EmployeeQuery) =>
  download('/archive/employees/export', params as Record<string, unknown>, '员工档案.xlsx')

export const importEmployees = (file: File) => {
  const form = new FormData()
  form.append('file', file)
  return api.post<ImportResult>('/archive/employees/import', form)
}

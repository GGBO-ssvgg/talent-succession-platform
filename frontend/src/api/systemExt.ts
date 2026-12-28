import { api } from './http'

export interface PageResult<T> {
  total: number
  pageNo: number
  pageSize: number
  records: T[]
}

// ---------- Agent 工具治理 ----------

export interface AgentToolVO {
  id: number
  toolName: string
  toolDesc: string
  module: string
  ownerBatch: string
  paramsSchema: string
  requiredPerm: string
  readOnly: number
  timeoutSec: number
  status: number
  allowedRoleCount: number
  updateTime: string
}

export interface AgentToolForm {
  toolName: string
  toolDesc?: string
  module: string
  ownerBatch?: string
  paramsSchema?: string
  requiredPerm?: string
  readOnly: number
  timeoutSec: number
  status: number
}

export interface RolePermissionVO {
  roleId: number
  roleCode: string
  roleName: string
  toolIds: number[]
}

export interface AgentCallLogVO {
  id: number
  sessionId: string
  agentKey: string
  toolName: string
  args: string
  resultSummary: string
  success: number
  errorMsg: string
  costMs: number
  userId: number | null
  deptId: number | null
  createTime: string
}

export interface AgentToolStats {
  toolCount: number
  enabledCount: number
  readOnlyCount: number
  callCount: number
  successCount: number
  successRate: number
  avgCostMs: number
  topTool: string
}

export const listAgentTools = (params?: { keyword?: string; module?: string }) =>
  api.get<AgentToolVO[]>('/agent/tools/defs', params as Record<string, unknown> | undefined)

export const createAgentTool = (data: AgentToolForm) => api.post<number>('/agent/tools/defs', data)

export const updateAgentTool = (id: number, data: AgentToolForm) =>
  api.put<number>(`/agent/tools/defs/${id}`, data)

export const getAgentToolPermissions = () =>
  api.get<RolePermissionVO[]>('/agent/tools/permissions')

export const saveAgentToolPermissions = (roleId: number, toolIds: number[]) =>
  api.put<void>('/agent/tools/permissions', { roleId, toolIds })

export const listAgentCallLogs = (params: {
  pageNo: number
  pageSize: number
  toolName?: string
  success?: number | null
}) => api.get<PageResult<AgentCallLogVO>>('/agent/audit', params as unknown as Record<string, unknown>)

export const getAgentToolStats = () => api.get<AgentToolStats>('/agent/audit/stats')

// ---------- 用户与角色 ----------

export interface SysUserVO {
  id: number
  username: string
  realName: string
  employeeId: number | null
  deptId: number
  deptName: string
  dataScope: number
  status: number
  lastLoginTime: string | null
  createTime: string
  roleIds: number[]
  roleNames: string[]
}

export interface SysUserForm {
  username: string
  realName: string
  employeeId?: number | null
  deptId: number
  dataScope: number
  status: number
  password?: string
  roleIds?: number[]
}

export interface SysRoleVO {
  id: number
  roleCode: string
  roleName: string
  dataScope: number
  remark: string
  userCount: number
  permCount: number
}

export interface SysPermissionVO {
  id: number
  permCode: string
  permName: string
  module: string
  permType: number
  parentId: number
  sortNo: number
}

export interface LoginLogVO {
  id: number
  userId: number | null
  username: string
  deptId: number | null
  ip: string
  userAgent: string
  success: number
  failReason: string
  loginTime: string
}

export const listUsers = (params: {
  pageNo: number
  pageSize: number
  keyword?: string
  status?: number | null
}) => api.get<PageResult<SysUserVO>>('/system/users', params as unknown as Record<string, unknown>)

export const createUser = (data: SysUserForm) => api.post<number>('/system/users', data)

export const updateUser = (id: number, data: SysUserForm) => api.put<number>(`/system/users/${id}`, data)

export const resetUserPassword = (id: number, password?: string) =>
  api.post<void>(`/system/users/${id}/reset-password`, { password })

export const updateUserStatus = (id: number, status: number) =>
  api.post<void>(`/system/users/${id}/status`, { status })

export const listRoles = () => api.get<SysRoleVO[]>('/system/roles')

export const listPermissions = (module?: string) =>
  api.get<SysPermissionVO[]>('/system/permissions', module ? { module } : undefined)

export const saveRolePermissions = (roleId: number, permissionIds: number[]) =>
  api.put<void>(`/system/roles/${roleId}/permissions`, { permissionIds })

export const getRolePermissionIds = (roleId: number) =>
  api.get<number[]>(`/system/roles/${roleId}/permissions`)

export const listLoginLogs = (params: {
  pageNo: number
  pageSize: number
  keyword?: string
  success?: number | null
}) => api.get<PageResult<LoginLogVO>>('/system/login-logs', params as unknown as Record<string, unknown>)

import { api } from './http'

export interface KbDocVO {
  id: number
  title: string
  source?: string
  chunkCount: number
  status: number
  statusText: string
  errorMsg?: string
  contentLength: number
  createTime?: string
}

export interface KbChunkVO {
  id: number
  chunkIndex: number
  heading?: string
  text: string
  dim: number
}

export interface KbStatus {
  chunks: number
  dims: Record<string, number>
  embeddingModel: string
  embeddingConfigured: boolean
  topK: number
  minScore: number
}

export interface KbSyncResult {
  pending: number
  docs: number
  chunks: number
  failed?: string[]
}

export const listKbDocs = () => api.get<KbDocVO[]>('/system/kb/documents')

export const createKbDoc = (data: { title: string; source?: string; content: string }) =>
  api.post<KbDocVO>('/system/kb/documents', data)

export const deleteKbDoc = (id: number) => api.del<void>(`/system/kb/documents/${id}`)

/** 重新向量化：换 embedding 模型或调整切分参数后使用。 */
export const resetKbDoc = (id: number) => api.post<void>(`/system/kb/documents/${id}/reset`)

export const listKbChunks = (id: number) => api.get<KbChunkVO[]>(`/system/kb/documents/${id}/chunks`)

/**
 * Agent 侧接口不在 /api/v1 下，用 fetch 直连（vite 已把 /agent 代理到 8000）。
 * 返回结构与后端一致：{ code, msg, data }，非 0 视为失败。
 */
async function agentCall<T>(path: string, init?: RequestInit): Promise<T> {
  const token = localStorage.getItem('satoken') || ''
  const resp = await fetch(path, {
    ...init,
    headers: { 'Content-Type': 'application/json', satoken: token, ...(init?.headers || {}) },
  })
  const body = (await resp.json()) as { code: number; msg: string; data: T }
  if (body.code !== 0) {
    throw new Error(body.msg || 'Agent 服务返回失败')
  }
  return body.data
}

export const getKbStatus = () => agentCall<KbStatus>('/agent/kb/status')

/** 触发切分 + 向量化 + 回写，仅管理员（kb:manage）。 */
export const syncKb = () => agentCall<KbSyncResult>('/agent/kb/sync', { method: 'POST' })

import { api } from './http'

export interface LlmConfigVO {
  id: number
  providerName: string
  baseUrl: string
  apiKeyMasked: string
  apiKeySet: boolean
  modelName: string
  modelHeavy?: string
  timeoutSec: number
  isActive: number
  remark?: string
  updateTime?: string
}

export interface LlmConfigForm {
  id?: number
  providerName: string
  baseUrl: string
  apiKey: string
  modelName: string
  modelHeavy?: string
  timeoutSec: number
  isActive: number
  remark?: string
}

export interface LlmTestResult {
  success: boolean
  message: string
  latencyMs?: number
}

export const listLlmConfigs = () => api.get<LlmConfigVO[]>('/system/llm/configs')

export const createLlmConfig = (data: LlmConfigForm) =>
  api.post<LlmConfigVO>('/system/llm/configs', data)

export const updateLlmConfig = (id: number, data: LlmConfigForm) =>
  api.put<LlmConfigVO>(`/system/llm/configs/${id}`, data)

export const activateLlmConfig = (id: number) =>
  api.post<void>(`/system/llm/configs/${id}/activate`)

export const deleteLlmConfig = (id: number) => api.del<void>(`/system/llm/configs/${id}`)

/** 测试连接：用表单当前值试，不落库；编辑态不传 apiKey 时后端沿用已存密钥。 */
export const testLlmConnection = (data: LlmConfigForm) =>
  api.post<LlmTestResult>('/system/llm/test', data)

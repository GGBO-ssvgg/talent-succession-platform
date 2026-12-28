import { api } from './http'

export interface AgentEvent {
  event: 'thought' | 'tool' | 'delta' | 'render' | 'done' | 'error'
  data: Record<string, unknown>
}

/** 卡片描述符：类型白名单，前端按参数自行取数渲染。 */
export interface AgentView {
  type: 'employee_table'
  title: string
  total: number
  pageSize?: number
  params: Record<string, unknown>
}

export interface AgentEmployeeRow {
  id: number
  name: string
  employeeNo: string
  deptName?: string
  positionName?: string
  education?: string
  workYears?: number
  age?: number
  hireDate?: string
  status?: number
  latestPerf?: { year: number; score: number; rating: string } | null
  potential?: { year: number; score: number; level: string } | null
  skillCount?: number
}

export const fetchEmployeeView = (view: AgentView, page: number) =>
  api.get<{ total: number; records: AgentEmployeeRow[] }>('/agent/tools/employees', {
    ...view.params,
    view: 'true',
    page,
    pageSize: view.pageSize || 20,
  })

export interface AgentSession {
  sessionId: string
  title: string
  messageCount: number
  updateTime: string
}

export interface AgentMessage {
  id: number
  sessionId: string
  role: 'user' | 'assistant'
  content: string
  costMs?: number
  createTime?: string
}

/** 历史会话列表，按更新时间倒序。 */
export const listAgentSessions = () => api.get<AgentSession[]>('/agent/sessions')

/** 取某会话的完整消息，用于切换会话时回填界面。 */
export const listAgentMessages = (sessionId: string) =>
  api.get<AgentMessage[]>(`/agent/sessions/${sessionId}/messages`)

export const renameAgentSession = (sessionId: string, title: string) =>
  api.post<void>(`/agent/sessions/${sessionId}/rename`, { title })

export const deleteAgentSession = (sessionId: string) =>
  api.del<void>(`/agent/sessions/${sessionId}`)

export async function chatStream(
  message: string,
  sessionId: string,
  onEvent: (ev: AgentEvent) => void,
  signal?: AbortSignal,
  page?: string,
) {
  const token = localStorage.getItem('satoken') || ''
  const resp = await fetch('/agent/chat', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', satoken: token },
    body: JSON.stringify({ sessionId, message, context: page ? { page } : {} }),
    signal,
  })
  if (!resp.ok || !resp.body) {
    throw new Error(`Agent 服务异常（${resp.status}）`)
  }

  const reader = resp.body.getReader()
  const decoder = new TextDecoder('utf-8')
  let buffer = ''

  while (true) {
    const { done, value } = await reader.read()
    if (done) break
    buffer += decoder.decode(value, { stream: true })

    let index = buffer.indexOf('\n\n')
    while (index >= 0) {
      const frame = buffer.slice(0, index)
      buffer = buffer.slice(index + 2)
      const eventLine = frame.split('\n').find((l) => l.startsWith('event:'))
      const dataLine = frame.split('\n').find((l) => l.startsWith('data:'))
      if (eventLine && dataLine) {
        try {
          onEvent({
            event: eventLine.slice(6).trim() as AgentEvent['event'],
            data: JSON.parse(dataLine.slice(5).trim()),
          })
        } catch {
          // 忽略半包
        }
      }
      index = buffer.indexOf('\n\n')
    }
  }
}

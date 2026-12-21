import { authHeaders, request } from './http'

const AGENT_ID = 1001

export interface SessionItem {
  sessionId: string
  title: string
  agentId: number
  updateTime: string
}

export interface MessageItem {
  type: 'USER' | 'ASSISTANT'
  content: string
  params?: Record<string, unknown>
}

export interface StreamEvent {
  traceId: string
  seq: number
  event: 'text' | 'tool_result' | 'done' | 'error'
  data: Record<string, unknown>
}

export const createSession = () =>
  request<SessionItem>(`/ais/sessions?agentId=${AGENT_ID}`, { method: 'POST' })

export const listSessions = () => request<SessionItem[]>(`/ais/sessions?agentId=${AGENT_ID}`)

export const loadMessages = (sessionId: string) =>
  request<MessageItem[]>(`/ais/sessions/${sessionId}`)

export const deleteSession = (sessionId: string) =>
  request<void>(`/ais/sessions/${sessionId}`, { method: 'DELETE' })

export const stopChat = (sessionId: string) =>
  request<void>('/ais/chat/stop', {
    method: 'POST',
    body: JSON.stringify({ sessionId, agentId: AGENT_ID })
  })

export interface ChatPayload {
  question: string
  sessionId: string
}

/**
 * 逐帧解析 SSE。契约见 contracts/sse-event.schema.json。
 */
export async function streamChat(
  payload: ChatPayload,
  onEvent: (event: StreamEvent) => void,
  signal: AbortSignal
): Promise<void> {
  const response = await fetch('/api/ais/chat', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', ...authHeaders() },
    body: JSON.stringify({ ...payload, agentId: AGENT_ID }),
    signal
  })

  if (!response.ok || !response.body) {
    throw new Error(`对话服务不可用(${response.status})`)
  }

  const reader = response.body.getReader()
  const decoder = new TextDecoder('utf-8')
  let buffer = ''

  while (true) {
    const { value, done } = await reader.read()
    if (done) break
    buffer += decoder.decode(value, { stream: true })

    let boundary = buffer.indexOf('\n\n')
    while (boundary >= 0) {
      const frame = buffer.slice(0, boundary)
      buffer = buffer.slice(boundary + 2)
      for (const line of frame.split('\n')) {
        if (!line.startsWith('data: ')) continue
        try {
          onEvent(JSON.parse(line.slice(6)) as StreamEvent)
        } catch {
          // 忽略不完整帧，等待下一批数据
        }
      }
      boundary = buffer.indexOf('\n\n')
    }
  }
}
const BASE = import.meta.env.VITE_API_BASE ?? '/api'

export interface ApiResult<T> {
  code: number
  message: string
  data: T
}

export function authToken(): string {
  return localStorage.getItem('token') ?? ''
}

export function authHeaders(): Record<string, string> {
  const token = authToken()
  return token ? { Authorization: `Bearer ${token}` } : {}
}

export async function request<T>(path: string, init: RequestInit = {}): Promise<T> {
  const response = await fetch(`${BASE}${path}`, {
    ...init,
    headers: {
      'Content-Type': 'application/json',
      ...authHeaders(),
      ...(init.headers ?? {})
    }
  })

  const payload = (await response.json().catch(() => null)) as ApiResult<T> | null
  if (!response.ok || !payload || payload.code !== 200) {
    throw new Error(payload?.message ?? `请求失败(${response.status})`)
  }
  return payload.data
}
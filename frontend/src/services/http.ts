import { ApiError } from './api-error'
import type { ErrorEnvelope } from '@/typings/api'
import { readCookie } from '@/utils/cookies'

const API_BASE = import.meta.env.VITE_API_BASE ?? '/api/v1'

let csrfProvider: () => string | null = () => null

export function setCsrfProvider(provider: () => string | null) {
  csrfProvider = provider
}

async function parseError(response: Response): Promise<ApiError> {
  let code = 'INTERNAL_ERROR'
  let message = 'HTTP ' + response.status
  let requestId = response.headers.get('X-Request-Id') ?? ''
  let details: ErrorEnvelope['error']['details']
  try {
    const body = (await response.json()) as ErrorEnvelope
    code = body.error?.code ?? code
    message = body.error?.message ?? message
    requestId = body.error?.requestId ?? requestId
    details = body.error?.details
  } catch {
    // 非 JSON 失败通常来自代理或网关，保留 HTTP 状态作为兜底信号。
  }
  return new ApiError(response.status, code, message, requestId, details)
}

export async function request<T>(path: string, init: RequestInit = {}): Promise<T> {
  const method = (init.method ?? 'GET').toUpperCase()
  const headers = new Headers(init.headers)
  if (init.body !== undefined && !headers.has('Content-Type')) {
    headers.set('Content-Type', 'application/json')
  }
  if (!['GET', 'HEAD', 'OPTIONS'].includes(method)) {
    const token = csrfProvider() ?? readCookie('csrf_token')
    if (token) headers.set('X-CSRF-Token', token)
  }
  const requestId = crypto.randomUUID()
  headers.set('X-Request-Id', requestId)

  const response = await fetch(API_BASE + path, {
    ...init,
    method,
    headers,
    credentials: 'same-origin',
  })
  if (!response.ok) throw await parseError(response)
  if (response.status === 204) return undefined as T
  return (await response.json()) as T
}

export const http = {
  get: <T>(path: string) => request<T>(path),
  post: <T>(path: string, body?: unknown) =>
    request<T>(path, {
      method: 'POST',
      body: body === undefined ? undefined : JSON.stringify(body),
    }),
  delete: <T>(path: string) => request<T>(path, { method: 'DELETE' }),
}

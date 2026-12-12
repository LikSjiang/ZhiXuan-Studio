import { ApiError } from './api-error'
import type { ErrorEnvelope } from '@/typings/api'
import type { DownloadedFile } from '@/typings/workbench'
import { readCookie } from '@/utils/cookies'

const API_V1_BASE = import.meta.env.VITE_API_BASE ?? '/api/v1'
const API_V2_BASE = import.meta.env.VITE_API_V2_BASE ?? '/api/v2'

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

async function performDownload(baseUrl: string, path: string): Promise<DownloadedFile> {
  const response = await fetch(baseUrl + path, {
    method: 'GET',
    credentials: 'same-origin',
    headers: { 'X-Request-Id': crypto.randomUUID() },
  })
  if (!response.ok) throw await parseError(response)
  const disposition = response.headers.get('Content-Disposition') ?? ''
  const utf8Match = disposition.match(/filename\*=UTF-8''([^;]+)/i)
  const plainMatch = disposition.match(/filename="?([^";]+)"?/i)
  let filename = utf8Match?.[1] ? decodeURIComponent(utf8Match[1]) : plainMatch?.[1] ?? ''
  if (!filename) {
    const parts = path.split('/')
    filename = parts[parts.length - 1] || 'download'
  }
  return {
    blob: await response.blob(),
    filename,
    contentType: response.headers.get('Content-Type') ?? '',
  }
}

async function performRequest<T>(baseUrl: string, path: string, init: RequestInit = {}): Promise<T> {
  const method = (init.method ?? 'GET').toUpperCase()
  const headers = new Headers(init.headers)
  if (init.body !== undefined && !headers.has('Content-Type')) {
    headers.set('Content-Type', 'application/json')
  }
  if (!['GET', 'HEAD', 'OPTIONS'].includes(method)) {
    const token = readCookie('csrf_token')
    if (token) headers.set('X-CSRF-Token', token)
    if (!headers.has('Idempotency-Key')) headers.set('Idempotency-Key', crypto.randomUUID())
  }
  headers.set('X-Request-Id', crypto.randomUUID())

  const response = await fetch(baseUrl + path, {
    ...init,
    method,
    headers,
    credentials: 'same-origin',
  })
  if (!response.ok) throw await parseError(response)
  if (response.status === 204) return undefined as T
  return (await response.json()) as T
}

export interface HttpClient {
  request: <T>(path: string, init?: RequestInit) => Promise<T>
  get: <T>(path: string) => Promise<T>
  post: <T>(path: string, body?: unknown) => Promise<T>
  put: <T>(path: string, body?: unknown) => Promise<T>
  patch: <T>(path: string, body?: unknown) => Promise<T>
  delete: <T>(path: string) => Promise<T>
  download: (path: string) => Promise<DownloadedFile>
}

function createHttpClient(baseUrl: string): HttpClient {
  const request = <T>(path: string, init: RequestInit = {}) => performRequest<T>(baseUrl, path, init)
  return {
    request,
    get: <T>(path: string) => request<T>(path),
    post: <T>(path: string, body?: unknown) =>
      request<T>(path, {
        method: 'POST',
        body: body === undefined ? undefined : JSON.stringify(body),
      }),
    put: <T>(path: string, body?: unknown) =>
      request<T>(path, {
        method: 'PUT',
        body: body === undefined ? undefined : JSON.stringify(body),
      }),
    patch: <T>(path: string, body?: unknown) =>
      request<T>(path, {
        method: 'PATCH',
        body: body === undefined ? undefined : JSON.stringify(body),
      }),
    delete: <T>(path: string) => request<T>(path, { method: 'DELETE' }),
    download: (path: string) => performDownload(baseUrl, path),
  }
}

export const http = createHttpClient(API_V1_BASE)
export const httpV2 = createHttpClient(API_V2_BASE)

export function request<T>(path: string, init: RequestInit = {}): Promise<T> {
  return http.request<T>(path, init)
}

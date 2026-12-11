import { ApiError, NetworkError } from './errors'
import type { ErrorEnvelope } from '@/shared/api/errors'
import { readCookie } from '@/shared/utils/cookies'

const API_BASE = import.meta.env.VITE_API_BASE ?? '/api/v1'

export interface RequestOptions {
  idempotencyKey?: string | false
  signal?: AbortSignal
}

interface ErrorPayload {
  error?: {
    code?: string
    message?: string
    requestId?: string
    details?: ErrorEnvelope['error']['details']
    retryable?: boolean
  }
  conflict?: {
    objectType?: string
    objectId?: string
    serverVersion?: number
  }
}

async function parseError(response: Response): Promise<ApiError> {
  let payload: ErrorPayload = {}
  try {
    payload = (await response.json()) as ErrorPayload
  } catch {
    // The proxy may return a non-JSON error page.
  }
  return new ApiError(
    response.status,
    payload.error?.code ?? 'INTERNAL_ERROR',
    payload.error?.message ?? `HTTP ${response.status}`,
    payload.error?.requestId ?? response.headers.get('X-Request-Id') ?? '',
    payload.error?.details,
    payload.error?.retryable ?? false,
    payload.conflict
      ? {
          objectType: payload.conflict.objectType ?? '',
          objectId: payload.conflict.objectId ?? '',
          serverVersion: payload.conflict.serverVersion ?? 0,
        }
      : undefined,
  )
}

function buildHeaders(method: string, init: RequestInit, options: RequestOptions): Headers {
  const headers = new Headers(init.headers)
  const hasJsonBody = init.body !== undefined && !(init.body instanceof FormData)
  if (hasJsonBody && !headers.has('Content-Type')) headers.set('Content-Type', 'application/json')
  if (!['GET', 'HEAD', 'OPTIONS'].includes(method)) {
    const csrf = readCookie('csrf_token')
    if (csrf) headers.set('X-CSRF-Token', csrf)
    if (options.idempotencyKey !== false) {
      headers.set('Idempotency-Key', options.idempotencyKey ?? crypto.randomUUID())
    }
  }
  if (!headers.has('X-Request-Id')) headers.set('X-Request-Id', crypto.randomUUID())
  return headers
}

async function send(path: string, init: RequestInit = {}, options: RequestOptions = {}): Promise<Response> {
  const method = (init.method ?? 'GET').toUpperCase()
  let response: Response
  try {
    response = await fetch(API_BASE + path, {
      ...init,
      method,
      headers: buildHeaders(method, init, options),
      credentials: 'same-origin',
      signal: options.signal,
    })
  } catch (error) {
    if (error instanceof DOMException && error.name === 'AbortError') throw error
    throw new NetworkError()
  }
  if (!response.ok) throw await parseError(response)
  return response
}

export async function request<T>(path: string, init: RequestInit = {}, options: RequestOptions = {}): Promise<T> {
  const response = await send(path, init, options)
  if (response.status === 204) return undefined as T
  return (await response.json()) as T
}

export async function requestBlob(path: string, init: RequestInit = {}, options: RequestOptions = {}): Promise<Blob> {
  const response = await send(path, init, options)
  return response.blob()
}

export const http = {
  get: <T>(path: string, options?: RequestOptions) => request<T>(path, {}, options),
  post: <T>(path: string, body?: unknown, options?: RequestOptions) =>
    request<T>(path, { method: 'POST', body: body === undefined ? undefined : JSON.stringify(body) }, options),
  patch: <T>(path: string, body?: unknown, options?: RequestOptions) =>
    request<T>(path, { method: 'PATCH', body: body === undefined ? undefined : JSON.stringify(body) }, options),
  delete: <T>(path: string, options?: RequestOptions) => request<T>(path, { method: 'DELETE' }, options),
  postForm: <T>(path: string, form: FormData, options?: RequestOptions) =>
    request<T>(path, { method: 'POST', body: form }, options),
  download: (path: string, options?: RequestOptions) => requestBlob(path, {}, options),
}

// Re-export the error envelope typing for callers that only import the HTTP module.
export type { ErrorEnvelope }

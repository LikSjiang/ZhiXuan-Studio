export interface ValidationIssue {
  path: string
  reason: string
}

export interface ErrorEnvelope {
  error: {
    code: string
    message: string
    requestId: string
    details?: ValidationIssue[]
    retryable?: boolean
  }
}

export interface ConflictDetails {
  objectType: string
  objectId: string
  serverVersion: number
}

export class ApiError extends Error {
  constructor(
    readonly status: number,
    readonly code: string,
    message: string,
    readonly requestId = '',
    readonly details?: ValidationIssue[],
    readonly retryable = false,
    readonly conflict?: ConflictDetails,
  ) {
    super(message)
    this.name = 'ApiError'
  }
}

export class NetworkError extends Error {
  constructor(message = '无法连接服务器') {
    super(message)
    this.name = 'NetworkError'
  }
}

export function isApiError(value: unknown): value is ApiError {
  return value instanceof ApiError
}

export function isNetworkError(value: unknown): value is NetworkError {
  return value instanceof NetworkError
}

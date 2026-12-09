export type ErrorCode =
  | 'VALIDATION_ERROR'
  | 'UNAUTHENTICATED'
  | 'FORBIDDEN'
  | 'NOT_FOUND'
  | 'CSRF_TOKEN_MISMATCH'
  | 'VERSION_CONFLICT'
  | 'RATE_LIMITED'
  | 'INTERNAL_ERROR'

export interface ErrorEnvelope {
  error: {
    code: ErrorCode
    message: string
    requestId: string
    details?: { path: string; reason: string }[]
    retryable?: boolean
  }
}

export class ApiError extends Error {
  constructor(
    readonly status: number,
    readonly code: string,
    message: string,
    readonly requestId: string,
    readonly details?: { path: string; reason: string }[],
  ) {
    super(message)
    this.name = 'ApiError'
  }
}

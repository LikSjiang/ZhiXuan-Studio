export type ErrorCode =
  | 'VALIDATION_ERROR'
  | 'UNAUTHENTICATED'
  | 'FORBIDDEN'
  | 'NOT_FOUND'
  | 'CSRF_TOKEN_MISMATCH'
  | 'VERSION_CONFLICT'
  | 'RATE_LIMITED'
  | 'INTERNAL_ERROR'

export interface ValidationIssue {
  path: string
  reason: string
}

export interface ErrorEnvelope {
  error: {
    code: ErrorCode
    message: string
    requestId: string
    details?: ValidationIssue[]
    retryable?: boolean
  }
}

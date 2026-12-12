export type ErrorCode =
  | 'VALIDATION_ERROR'
  | 'UNAUTHENTICATED'
  | 'FORBIDDEN'
  | 'NOT_FOUND'
  | 'CSRF_TOKEN_MISMATCH'
  | 'VERSION_CONFLICT'
  | 'PROJECT_ARCHIVED'
  | 'IDEMPOTENCY_PAYLOAD_MISMATCH'
  | 'IDEMPOTENCY_IN_PROGRESS'
  | 'DOCUMENT_TOO_LARGE'
  | 'WORKBENCH_DOCUMENT_INVALID'
  | 'RATE_LIMITED'
  | 'INTERNAL_ERROR'

export interface ValidationIssue {
  path: string
  reason: string
}

export type ErrorDetails = ValidationIssue[] | Record<string, unknown>

export interface ErrorEnvelope {
  error: {
    code: ErrorCode
    message: string
    requestId: string
    details?: ErrorDetails
    retryable?: boolean
  }
}

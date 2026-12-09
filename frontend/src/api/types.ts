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

export interface Session {
  userId: string
  displayName: string
  csrfTokenHint: string
  expiresAt: string
  absoluteExpiresAt: string
}

export interface Device {
  deviceId: string
  name: string
  createdAt: string
  lastSeenAt: string
  current: boolean
  userAgent: string | null
}

export interface BookSummary {
  id: string
  workspaceId: string
  title: string
  status: 'active' | 'archived'
  version: number
  timelineRevision: number
  chapterCount: number
  wordCount: number
  updatedAt: string
}

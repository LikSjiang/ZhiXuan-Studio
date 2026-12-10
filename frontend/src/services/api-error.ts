import type { ValidationIssue } from '@/typings/api'

export class ApiError extends Error {
  constructor(
    readonly status: number,
    readonly code: string,
    message: string,
    readonly requestId: string,
    readonly details?: ValidationIssue[],
  ) {
    super(message)
    this.name = 'ApiError'
  }
}

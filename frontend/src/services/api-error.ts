import type { ErrorDetails } from '@/typings/api'

export class ApiError extends Error {
  constructor(
    readonly status: number,
    readonly code: string,
    message: string,
    readonly requestId: string,
    readonly details?: ErrorDetails,
  ) {
    super(message)
    this.name = 'ApiError'
  }
}

import { http } from '@/shared/api/http'
import type { SyncReceiptLike } from './types'

export interface OfflineManifestItem {
  kind: 'chapter' | 'document' | 'outline' | 'entity' | 'event' | 'holding' | 'rule' | 'foreshadow' | 'attachment'
  objectId: string
  version: number
  sizeBytes: number
  checksum: string
  downloadPath?: string
}

export interface OfflineOmission {
  kind: string
  reason: string
}

export interface OfflineManifest {
  bookId: string
  manifestVersion: string
  timelineRevision: number
  generatedAt?: string
  totalBytes: number
  items: OfflineManifestItem[]
  omissions: OfflineOmission[]
}

export interface PullResponse {
  changes: Array<{
    objectType: string
    objectId: string
    changeType: 'upsert' | 'delete'
    version: number
    payload?: unknown
    serverTime?: string
  }>
  nextCursor: string
  hasMore: boolean
}

export interface SyncOperationInput {
  mutationId: string
  objectType: string
  objectId: string
  operation: string
  baseVersion: number | null
  payload: unknown
  localSequence: number
}

export const syncApi = {
  manifest: (bookId: string) => http.get<OfflineManifest>(`/books/${bookId}/offline-manifest`),
  pull: (bookId: string, cursor: string | null, limit = 200) => {
    const query = new URLSearchParams({ limit: String(limit) })
    if (cursor) query.set('cursor', cursor)
    return http.get<PullResponse>(`/books/${bookId}/sync/pull?${query}`)
  },
  push: (bookId: string, operations: SyncOperationInput[]) =>
    http.post<SyncReceiptLike>(`/books/${bookId}/sync/push`, { operations }),
}

import { chapterApi } from '@/features/books/chapterApi'
import { syncApi } from './api'
import {
  applySyncReceipt,
  getDocumentRecord,
  listPendingMutations,
  persistPullChanges,
  readSyncCursor,
} from './db'
import type { ConflictRecord, PendingMutationRecord } from './types'

export interface PullSummary {
  pages: number
  changes: number
  cursor: string | null
}

export interface PushSummary {
  applied: number
  conflicted: number
  retryable: number
  rejected: number
  cursor: string
}

export async function pullBook(bookId: string): Promise<PullSummary> {
  let cursor = await readSyncCursor(bookId)
  let pages = 0
  let changes = 0
  let hasMore = true
  while (hasMore && pages < 100) {
    const page = await syncApi.pull(bookId, cursor)
    await persistPullChanges(bookId, page.changes, page.nextCursor)
    cursor = page.nextCursor
    changes += page.changes.length
    pages += 1
    hasMore = page.hasMore
  }
  return { pages, changes, cursor }
}

async function serverConflictPayload(mutation: PendingMutationRecord): Promise<{
  payload: unknown
  serverVersion: number | null
}> {
  if (mutation.objectType === 'document') {
    const payload = mutation.payload as { chapterId?: string }
    if (payload.chapterId) {
      const chapter = await chapterApi.get(mutation.bookId, payload.chapterId)
      return { payload: chapter.document.canonicalDoc, serverVersion: chapter.document.version }
    }
    const cached = await getDocumentRecord(mutation.objectId)
    return { payload: cached?.canonicalDoc ?? null, serverVersion: cached?.version ?? null }
  }
  return { payload: null, serverVersion: mutation.baseVersion }
}

export async function pushBook(bookId: string): Promise<PushSummary> {
  const pending = await listPendingMutations(bookId)
  if (pending.length === 0) {
    return { applied: 0, conflicted: 0, retryable: 0, rejected: 0, cursor: (await readSyncCursor(bookId)) ?? '' }
  }
  const receipt = await syncApi.push(
    bookId,
    pending.map((item) => ({
      mutationId: item.mutationId,
      objectType: item.objectType,
      objectId: item.objectId,
      operation: item.operation,
      baseVersion: item.baseVersion,
      payload: item.payload,
      localSequence: item.localSequence,
    })),
  )
  const pendingById = new Map(pending.map((item) => [item.mutationId, item]))
  const conflicts: ConflictRecord[] = []
  for (const conflict of receipt.conflicted) {
    const mutation = pendingById.get(conflict.mutationId)
    if (!mutation) continue
    const server = await serverConflictPayload(mutation)
    conflicts.push({
      id: conflict.conflictId,
      bookId,
      mutationId: mutation.mutationId,
      objectType: mutation.objectType,
      objectId: mutation.objectId,
      localPayload: mutation.payload,
      basePayload: null,
      serverPayload: server.payload,
      serverVersion: conflict.serverVersion ?? server.serverVersion,
      createdAt: new Date().toISOString(),
    })
  }
  await applySyncReceipt(bookId, receipt, pending, conflicts)
  return {
    applied: receipt.applied.length,
    conflicted: receipt.conflicted.length,
    retryable: receipt.retryable.length,
    rejected: receipt.rejected.length,
    cursor: receipt.nextCursor,
  }
}

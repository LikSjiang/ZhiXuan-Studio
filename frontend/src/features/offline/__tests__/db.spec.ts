import 'fake-indexeddb/auto'
import { beforeEach, describe, expect, it } from 'vitest'
import type { BookSummary, CanonicalDocument, ChapterSummary } from '@/features/books/types'
import { textToCanonical } from '@/features/editor/canonical'
import {
  applySyncReceipt,
  clearOfflineBook,
  commitOfflineSnapshot,
  getDocumentRecord,
  getOfflineBook,
  isBookOffline,
  listChapterRecords,
  listConflicts,
  listOutlineRecords,
  listPendingMutations,
  persistPullChanges,
  readSyncCursor,
  saveLocalDocument,
} from '../db'
import type { ConflictRecord, OfflineSnapshot, PendingMutationRecord } from '../types'

const bookId = 'book-offline-1'
const chapterId = 'chapter-1'
const documentId = 'document-1'

const book: BookSummary = {
  id: bookId,
  workspaceId: 'workspace-1',
  title: '离线测试书',
  description: '阶段 A 测试',
  coverAttachmentId: null,
  status: 'active',
  version: 1,
  timelineRevision: 5,
  chapterCount: 1,
  wordCount: 2,
  updatedAt: '2026-12-11T00:00:00Z',
}

const chapter: ChapterSummary = {
  id: chapterId,
  bookId,
  title: '第一章',
  positionKey: '1',
  version: 1,
  documentVersion: 1,
  wordCount: 2,
  deleted: false,
  updatedAt: '2026-12-11T00:00:00Z',
}

function canonical(text: string): CanonicalDocument {
  return textToCanonical(text)
}

function snapshot(): OfflineSnapshot {
  return {
    book,
    manifestVersion: 'manifest-1',
    timelineRevision: 5,
    totalBytes: 128,
    chapters: [chapter],
    documents: [
      {
        chapterId,
        documentId,
        version: 1,
        canonicalDoc: canonical('初稿'),
        updatedAt: '2026-12-11T00:00:00Z',
      },
    ],
    outlines: [
      {
        id: 'outline-1',
        bookId,
        parentId: null,
        type: 'overview',
        title: '总览',
        content: '故事总览',
        status: 'planned',
        pacingTags: [],
        chapterId: null,
        version: 1,
      },
    ],
  }
}

describe('离线 IndexedDB', () => {
  beforeEach(async () => {
    await clearOfflineBook(bookId)
  })

  it('整书快照在提交后才标记可离线', async () => {
    expect(await isBookOffline(bookId)).toBe(false)
    await commitOfflineSnapshot(snapshot())

    expect(await isBookOffline(bookId)).toBe(true)
    expect((await getOfflineBook(bookId))?.manifestVersion).toBe('manifest-1')
    expect(await listChapterRecords(bookId)).toHaveLength(1)
    expect((await getDocumentRecord(chapterId))?.version).toBe(1)
    expect(await listOutlineRecords(bookId)).toHaveLength(1)
  })

  it('拉取变化与游标在同一次持久化调用后可见', async () => {
    await commitOfflineSnapshot(snapshot())
    await persistPullChanges(
      bookId,
      [
        {
          objectType: 'document',
          objectId: chapterId,
          changeType: 'upsert',
          version: 2,
          payload: {
            documentId,
            version: 2,
            canonicalDoc: canonical('服务端更新'),
          },
        },
      ],
      'cursor-2',
    )

    expect((await getDocumentRecord(chapterId))?.version).toBe(2)
    expect(await readSyncCursor(bookId)).toBe('cursor-2')
  })

  it('删除变化会同时移除章节与正文', async () => {
    await commitOfflineSnapshot(snapshot())
    await persistPullChanges(
      bookId,
      [{ objectType: 'chapter', objectId: chapterId, changeType: 'delete', version: 2 }],
      'cursor-3',
    )

    expect(await listChapterRecords(bookId)).toHaveLength(0)
    expect(await getDocumentRecord(chapterId)).toBeUndefined()
    expect(await readSyncCursor(bookId)).toBe('cursor-3')
  })

  it('应用回执后移除待同步记录并推进本地版本', async () => {
    await commitOfflineSnapshot(snapshot())
    await saveLocalDocument({
      bookId,
      chapterId,
      documentId,
      serverVersion: 1,
      canonicalDoc: canonical('本地修改'),
      saveReason: 'manual',
    })

    const pending = await listPendingMutations(bookId)
    expect(pending).toHaveLength(1)
    expect(pending[0]?.baseVersion).toBe(1)

    await applySyncReceipt(
      bookId,
      {
        applied: [{ mutationId: pending[0]?.mutationId ?? '', objectId: documentId, version: 2 }],
        conflicted: [],
        retryable: [],
        rejected: [],
        nextCursor: 'cursor-4',
      },
      pending,
      [],
    )

    expect(await listPendingMutations(bookId)).toHaveLength(0)
    expect((await getDocumentRecord(chapterId))?.version).toBe(2)
    expect(await readSyncCursor(bookId)).toBe('cursor-4')
  })

  it('冲突回执保留冲突副本而不是覆盖本地内容', async () => {
    await commitOfflineSnapshot(snapshot())
    await saveLocalDocument({
      bookId,
      chapterId,
      documentId,
      serverVersion: 1,
      canonicalDoc: canonical('本地冲突内容'),
      saveReason: 'manual',
    })
    const pending = await listPendingMutations(bookId)
    const mutation = pending[0] as PendingMutationRecord
    const conflict: ConflictRecord = {
      id: 'conflict-1',
      bookId,
      mutationId: mutation.mutationId,
      objectType: 'document',
      objectId: documentId,
      localPayload: mutation.payload,
      basePayload: canonical('共同基线'),
      serverPayload: canonical('服务端当前内容'),
      serverVersion: 2,
      createdAt: '2026-12-11T00:00:00Z',
    }

    await applySyncReceipt(
      bookId,
      {
        applied: [],
        conflicted: [
          {
            mutationId: mutation.mutationId,
            objectId: documentId,
            conflictKind: 'version',
            serverVersion: 2,
            conflictId: conflict.id,
          },
        ],
        retryable: [],
        rejected: [],
        nextCursor: 'cursor-5',
      },
      pending,
      [conflict],
    )

    expect(await listPendingMutations(bookId)).toHaveLength(0)
    expect(await listConflicts(bookId)).toHaveLength(1)
    expect((await getDocumentRecord(chapterId))?.canonicalDoc.plainText).toBe('本地冲突内容')
  })
})

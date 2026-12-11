import { http } from '@/shared/api/http'
import type {
  Chapter,
  ChapterPage,
  CreateChapterInput,
  DocumentRevision,
  DocumentRevisionDetail,
  Preview,
  RecycleEntry,
  RecyclePage,
  RevisionPage,
  RevisionRestoreResult,
  SaveChapterInput,
  SaveResult,
  UpdateChapterInput,
} from './types'

function bookPath(bookId: string): string {
  return `/books/${bookId}`
}

function chapterPath(bookId: string, chapterId: string): string {
  return `${bookPath(bookId)}/chapters/${chapterId}`
}

export const chapterApi = {
  list: (bookId: string, options: { cursor?: string | null; limit?: number; includeDeleted?: boolean } = {}) => {
    const query = new URLSearchParams()
    if (options.cursor) query.set('cursor', options.cursor)
    query.set('limit', String(options.limit ?? 200))
    if (options.includeDeleted) query.set('includeDeleted', 'true')
    return http.get<ChapterPage>(`${bookPath(bookId)}/chapters?${query}`)
  },
  create: (bookId: string, input: CreateChapterInput) =>
    http.post<Chapter>(`${bookPath(bookId)}/chapters`, input),
  get: (bookId: string, chapterId: string) => http.get<Chapter>(chapterPath(bookId, chapterId)),
  rename: (bookId: string, chapterId: string, input: UpdateChapterInput) =>
    http.patch<Chapter>(chapterPath(bookId, chapterId), input),
  save: (bookId: string, chapterId: string, input: SaveChapterInput, idempotencyKey?: string) =>
    http.post<SaveResult>(`${chapterPath(bookId, chapterId)}/saves`, input, {
      idempotencyKey: idempotencyKey ?? crypto.randomUUID(),
    }),
  revisions: (bookId: string, chapterId: string, cursor?: string | null, limit = 50) => {
    const query = new URLSearchParams({ limit: String(limit) })
    if (cursor) query.set('cursor', cursor)
    return http.get<RevisionPage>(`${chapterPath(bookId, chapterId)}/revisions?${query}`)
  },
  revision: (bookId: string, chapterId: string, revisionId: string) =>
    http.get<DocumentRevisionDetail>(`${chapterPath(bookId, chapterId)}/revisions/${revisionId}`),
  pinRevision: (bookId: string, chapterId: string, revisionId: string, pinned: boolean) =>
    http.patch<DocumentRevision>(`${chapterPath(bookId, chapterId)}/revisions/${revisionId}`, { pinned }),
  restoreRevision: (bookId: string, chapterId: string, revisionId: string, expectedVersion: number, pinned = false) =>
    http.post<RevisionRestoreResult>(`${chapterPath(bookId, chapterId)}/revisions/${revisionId}/restore`, {
      confirmed: true,
      expectedVersion,
      pinned,
    }),
  previewDelete: (bookId: string, chapterId: string, baseTimelineRevision: number) =>
    http.post<Preview>(`${bookPath(bookId)}/chapter-delete-previews`, {
      chapterId,
      baseTimelineRevision,
    }),
  confirmDelete: (bookId: string, previewId: string, fingerprint: string) =>
    http.post<RecycleEntry>(`${bookPath(bookId)}/chapter-delete-previews/${previewId}/confirm`, {
      confirmed: true,
      fingerprint,
    }),
  recycle: (bookId: string, includeExpired = false) =>
    http.get<RecyclePage>(`${bookPath(bookId)}/recycle?includeExpired=${includeExpired ? 'true' : 'false'}`),
  restoreRecycle: (bookId: string, entryId: string, acknowledgedConflicts: string[] = []) =>
    http.post<Chapter>(`${bookPath(bookId)}/recycle/${entryId}/restore`, {
      confirmed: true,
      acknowledgedConflicts,
    }),
}

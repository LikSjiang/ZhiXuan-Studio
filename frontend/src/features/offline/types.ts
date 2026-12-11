import type {
  BookDetail,
  BookSummary,
  CanonicalDocument,
  Chapter,
  ChapterSummary,
  OutlineNode,
  SaveReason,
} from '@/features/books/types'

export type PendingObjectType = 'chapter' | 'document' | 'outlineNode'
export type PendingOperation = 'create' | 'update' | 'delete'

export interface OfflineBookRecord {
  id: string
  book: BookSummary | BookDetail
  downloadedAt: string
  manifestVersion: string
  timelineRevision: number
  totalBytes: number
}

export interface OfflineChapterRecord {
  id: string
  bookId: string
  chapter: ChapterSummary
}

export interface OfflineDocumentRecord {
  chapterId: string
  bookId: string
  documentId: string
  version: number
  canonicalDoc: CanonicalDocument
  updatedAt: string
}

export interface OfflineOutlineRecord {
  id: string
  bookId: string
  parentId: string | null
  type: OutlineNode['type']
  title: string
  content: string | null
  status: OutlineNode['status']
  pacingTags: string[]
  chapterId: string | null
  version: number
}

export interface PendingMutationRecord {
  mutationId: string
  bookId: string
  objectType: PendingObjectType
  objectId: string
  operation: PendingOperation
  baseVersion: number | null
  payload: unknown
  localSequence: number
  createdAt: string
}

export interface ConflictRecord {
  id: string
  bookId: string
  mutationId: string
  objectType: PendingObjectType
  objectId: string
  localPayload: unknown
  basePayload: CanonicalDocument | null
  serverPayload: unknown
  serverVersion: number | null
  createdAt: string
}

export interface CursorRecord {
  bookId: string
  cursor: string
  updatedAt: string
}

export interface MetadataRecord {
  key: string
  value: unknown
}

export interface OfflineSnapshot {
  book: BookSummary | BookDetail
  manifestVersion: string
  timelineRevision: number
  totalBytes: number
  chapters: ChapterSummary[]
  documents: Array<{
    chapterId: string
    documentId: string
    version: number
    canonicalDoc: CanonicalDocument
    updatedAt: string
  }>
  outlines: OfflineOutlineRecord[]
}

export interface LocalDocumentSave {
  bookId: string
  chapterId: string
  documentId: string
  serverVersion: number
  canonicalDoc: CanonicalDocument
  saveReason: SaveReason
}

export interface SyncChangeLike {
  objectType: string
  objectId: string
  changeType: 'upsert' | 'delete'
  version: number
  payload?: unknown
  serverTime?: string
}

export interface SyncReceiptLike {
  applied: Array<{ mutationId: string; objectId: string; version: number }>
  conflicted: Array<{
    mutationId: string
    objectId: string
    conflictKind: string
    serverVersion: number | null
    conflictId: string
  }>
  retryable: Array<{ mutationId: string; reason: string }>
  rejected: Array<{ mutationId: string; code: string; message: string }>
  nextCursor: string
}

export function chapterSummaryOf(chapter: Chapter): ChapterSummary {
  return {
    id: chapter.id,
    bookId: chapter.bookId,
    title: chapter.title,
    positionKey: chapter.positionKey,
    version: chapter.version,
    documentVersion: chapter.documentVersion,
    wordCount: chapter.wordCount,
    deleted: chapter.deleted,
    updatedAt: chapter.updatedAt,
  }
}

export function outlineRecordOf(node: OutlineNode, parentId: string | null = null): OfflineOutlineRecord {
  return {
    id: node.id,
    bookId: node.bookId,
    parentId,
    type: node.type,
    title: node.title,
    content: node.content,
    status: node.status,
    pacingTags: node.pacingTags ?? [],
    chapterId: node.chapterId,
    version: node.version,
  }
}

export function flattenOutline(nodes: OutlineNode[], parentId: string | null = null): OfflineOutlineRecord[] {
  return nodes.flatMap((node) => [
    outlineRecordOf(node, parentId),
    ...flattenOutline(node.children ?? [], node.id),
  ])
}

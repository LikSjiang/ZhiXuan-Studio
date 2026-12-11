export interface BookSummary {
  id: string
  workspaceId: string
  title: string
  description: string | null
  coverAttachmentId: string | null
  status: 'active' | 'archived'
  version: number
  timelineRevision: number
  chapterCount: number
  wordCount: number
  updatedAt: string
}

export interface BookDetail extends BookSummary {
  workspaceId: string
  dataSchemaVersion: number
  createdAt: string
  activeWorkspaceId: string
}

export interface CreateBookInput {
  title: string
  description?: string | null
}

export interface UpdateBookInput {
  baseVersion: number
  title?: string
  description?: string | null
  status?: 'active' | 'archived'
  coverAttachmentId?: null
}

export type CanonicalBlockType =
  | 'paragraph'
  | 'heading'
  | 'quote'
  | 'code'
  | 'list_item'
  | 'horizontal_rule'

export type CanonicalMark = 'strong' | 'em' | 'strike' | 'code'

export interface CanonicalBlock {
  type: CanonicalBlockType
  level?: number | null
  text: string
  marks?: CanonicalMark[]
}

export interface CanonicalDocument {
  format: 'zx-canonical'
  formatVersion: number
  plainText?: string
  blocks: CanonicalBlock[]
}

export interface DocumentContent {
  documentId: string
  version: number
  canonicalDoc: CanonicalDocument
}

export interface ChapterSummary {
  id: string
  bookId: string
  title: string
  positionKey: string
  version: number
  documentVersion: number | null
  wordCount: number
  deleted: boolean
  updatedAt: string
}

export interface Chapter extends ChapterSummary {
  document: DocumentContent
  outlineLinks: string[]
}

export interface ChapterPage {
  items: ChapterSummary[]
  nextCursor: string | null
}

export interface CreateChapterInput {
  title: string
  afterChapterId?: string | null
  baseTimelineRevision: number
}

export interface UpdateChapterInput {
  baseVersion: number
  title: string
}

export type SaveReason = 'autosave' | 'manual' | 'switch' | 'restore'

export interface SaveChapterInput {
  baseVersion: number
  canonicalDoc: CanonicalDocument
  saveReason: SaveReason
  clientSavedAt: string | null
}

export interface SaveResult {
  documentId: string
  version: number
  timelineRevision: number
  revisionId: string | null
}

export interface DocumentRevision {
  id: string
  documentId: string
  chapterId: string
  parentRevisionId: string | null
  createdAt: string
  pinned: boolean
  byteSize: number
  contentHash: string
  purgeAfter: string | null
  saveReason: SaveReason
}

export interface DocumentRevisionDetail extends DocumentRevision {
  canonicalDoc: CanonicalDocument
}

export interface RevisionPage {
  items: DocumentRevision[]
  nextCursor: string | null
  retentionDays: number
}

export interface RevisionRestoreResult {
  documentId: string
  version: number
  newRevisionId: string
  sourceRevisionId: string
}

export interface PreviewChange {
  kind: string
  objectType: string
  objectId: string
  before: unknown
  after: unknown
}

export interface PreviewIssue {
  severity: 'warning' | 'blocking'
  code: string
  message: string
  chapterId: string | null
  eventId: string | null
}

export interface Preview {
  previewId: string
  status: 'READY' | 'BLOCKED' | 'PENDING' | 'FAILED' | 'STALE'
  baseTimelineRevision: number
  fingerprint: string
  expiresAt: string | null
  changes: PreviewChange[]
  issues: PreviewIssue[]
}

export interface RecycleEntry {
  id: string
  bookId: string
  entityType: 'chapter' | 'outlineNode'
  entityId: string
  title: string
  deletedAt: string
  purgeAt: string
  restorable: boolean
}

export interface RecyclePage {
  items: RecycleEntry[]
  nextCursor: string | null
  retentionDays: number
}

export type OutlineNodeType = 'overview' | 'arc' | 'volume' | 'detail'
export type OutlineStatus = 'planned' | 'in_progress' | 'done' | 'dropped'

export interface OutlineNode {
  id: string
  bookId: string
  type: OutlineNodeType
  title: string
  content: string | null
  status: OutlineStatus
  pacingTags: string[]
  chapterId: string | null
  version: number
  children: OutlineNode[]
}

export interface OutlineTree {
  roots: OutlineNode[]
  bookVersion: number
}

export interface CreateOutlineInput {
  type: OutlineNodeType
  title: string
  parentId: string | null
  baseVersion: number
  status?: OutlineStatus
  pacingTags?: string[]
}

export interface UpdateOutlineInput {
  baseVersion: number
  title?: string
  content?: string | null
  parentId?: string | null
  status?: OutlineStatus
  pacingTags?: string[]
  chapterId?: string | null
}

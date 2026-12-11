import { openDB, type DBSchema, type IDBPDatabase, type IDBPTransaction, type StoreNames } from 'idb'
import type { ChapterSummary, DocumentContent, OutlineNode } from '@/features/books/types'
import type {
  ConflictRecord,
  CursorRecord,
  LocalDocumentSave,
  MetadataRecord,
  OfflineBookRecord,
  OfflineChapterRecord,
  OfflineDocumentRecord,
  OfflineOutlineRecord,
  OfflineSnapshot,
  PendingMutationRecord,
  SyncChangeLike,
  SyncReceiptLike,
} from './types'

interface StudioDBSchema extends DBSchema {
  books: {
    key: string
    value: OfflineBookRecord
  }
  chapters: {
    key: string
    value: OfflineChapterRecord
    indexes: { byBook: string }
  }
  documents: {
    key: string
    value: OfflineDocumentRecord
    indexes: { byBook: string }
  }
  outlines: {
    key: string
    value: OfflineOutlineRecord
    indexes: { byBook: string }
  }
  pending: {
    key: string
    value: PendingMutationRecord
    indexes: { byBook: string }
  }
  conflicts: {
    key: string
    value: ConflictRecord
    indexes: { byBook: string }
  }
  metadata: {
    key: string
    value: MetadataRecord
  }
  cursors: {
    key: string
    value: CursorRecord
  }
}

export const OFFLINE_DB_NAME = 'zhixuan-studio'
export const OFFLINE_DB_VERSION = 1

let databasePromise: Promise<IDBPDatabase<StudioDBSchema>> | null = null

function offlineMetadataKey(bookId: string): string {
  return `offline:${bookId}`
}

export function openOfflineDatabase(): Promise<IDBPDatabase<StudioDBSchema>> {
  if (!databasePromise) {
    databasePromise = openDB<StudioDBSchema>(OFFLINE_DB_NAME, OFFLINE_DB_VERSION, {
      upgrade(database) {
        database.createObjectStore('books', { keyPath: 'id' })
        const chapters = database.createObjectStore('chapters', { keyPath: 'id' })
        chapters.createIndex('byBook', 'bookId')
        const documents = database.createObjectStore('documents', { keyPath: 'chapterId' })
        documents.createIndex('byBook', 'bookId')
        const outlines = database.createObjectStore('outlines', { keyPath: 'id' })
        outlines.createIndex('byBook', 'bookId')
        const pending = database.createObjectStore('pending', { keyPath: 'mutationId' })
        pending.createIndex('byBook', 'bookId')
        const conflicts = database.createObjectStore('conflicts', { keyPath: 'id' })
        conflicts.createIndex('byBook', 'bookId')
        database.createObjectStore('metadata', { keyPath: 'key' })
        database.createObjectStore('cursors', { keyPath: 'bookId' })
      },
    })
  }
  return databasePromise
}

type IndexedWriteStore = 'chapters' | 'documents' | 'outlines'
type OfflineStoreName = StoreNames<StudioDBSchema>

async function clearIndexedStore(
  transaction: IDBPTransaction<StudioDBSchema, OfflineStoreName[], 'readwrite'>,
  storeName: IndexedWriteStore,
  bookId: string,
): Promise<void> {
  let cursor = await transaction.objectStore(storeName).index('byBook').openCursor(IDBKeyRange.only(bookId))
  while (cursor) {
    await cursor.delete()
    cursor = await cursor.continue()
  }
}

export async function getOfflineBook(bookId: string): Promise<OfflineBookRecord | undefined> {
  return (await openOfflineDatabase()).get('books', bookId)
}

export async function listOfflineBooks(): Promise<OfflineBookRecord[]> {
  return (await openOfflineDatabase()).getAll('books')
}

export async function getChapterRecord(chapterId: string): Promise<OfflineChapterRecord | undefined> {
  return (await openOfflineDatabase()).get('chapters', chapterId)
}

export async function listChapterRecords(bookId: string): Promise<OfflineChapterRecord[]> {
  const records = await (await openOfflineDatabase()).getAllFromIndex('chapters', 'byBook', bookId)
  return records.sort((left, right) => Number(left.chapter.positionKey) - Number(right.chapter.positionKey))
}

export async function getDocumentRecord(chapterId: string): Promise<OfflineDocumentRecord | undefined> {
  return (await openOfflineDatabase()).get('documents', chapterId)
}

export async function cacheChapterSnapshot(chapter: {
  id: string
  bookId: string
  title: string
  positionKey: string
  version: number
  documentVersion: number | null
  wordCount: number
  deleted: boolean
  updatedAt: string
  document: { documentId: string; version: number; canonicalDoc: import('@/features/books/types').CanonicalDocument }
}): Promise<void> {
  const database = await openOfflineDatabase()
  const transaction = database.transaction(['chapters', 'documents'], 'readwrite')
  const summary: ChapterSummary = {
    id: chapter.id,
    bookId: chapter.bookId,
    title: chapter.title,
    positionKey: chapter.positionKey,
    version: chapter.version,
    documentVersion: chapter.document.version,
    wordCount: chapter.wordCount,
    deleted: chapter.deleted,
    updatedAt: chapter.updatedAt,
  }
  await transaction.objectStore('chapters').put({ id: chapter.id, bookId: chapter.bookId, chapter: summary })
  await transaction.objectStore('documents').put({
    chapterId: chapter.id,
    bookId: chapter.bookId,
    documentId: chapter.document.documentId,
    version: chapter.document.version,
    canonicalDoc: chapter.document.canonicalDoc,
    updatedAt: chapter.updatedAt,
  })
  await transaction.done
}

export async function listOutlineRecords(bookId: string): Promise<OfflineOutlineRecord[]> {
  return (await openOfflineDatabase()).getAllFromIndex('outlines', 'byBook', bookId)
}

export async function commitOfflineSnapshot(snapshot: OfflineSnapshot): Promise<void> {
  const database = await openOfflineDatabase()
  const transaction = database.transaction(
    ['books', 'chapters', 'documents', 'outlines', 'metadata'],
    'readwrite',
  )
  await Promise.all([
    clearIndexedStore(transaction, 'chapters', snapshot.book.id),
    clearIndexedStore(transaction, 'documents', snapshot.book.id),
    clearIndexedStore(transaction, 'outlines', snapshot.book.id),
  ])
  const downloadedAt = new Date().toISOString()
  await transaction.objectStore('books').put({
    id: snapshot.book.id,
    book: snapshot.book,
    downloadedAt,
    manifestVersion: snapshot.manifestVersion,
    timelineRevision: snapshot.timelineRevision,
    totalBytes: snapshot.totalBytes,
  })
  for (const chapter of snapshot.chapters) {
    await transaction.objectStore('chapters').put({ id: chapter.id, bookId: snapshot.book.id, chapter })
  }
  for (const document of snapshot.documents) {
    await transaction.objectStore('documents').put({
      chapterId: document.chapterId,
      bookId: snapshot.book.id,
      documentId: document.documentId,
      version: document.version,
      canonicalDoc: document.canonicalDoc,
      updatedAt: document.updatedAt,
    })
  }
  for (const outline of snapshot.outlines) {
    await transaction.objectStore('outlines').put(outline)
  }
  await transaction.objectStore('metadata').put({
    key: offlineMetadataKey(snapshot.book.id),
    value: {
      ready: true,
      manifestVersion: snapshot.manifestVersion,
      timelineRevision: snapshot.timelineRevision,
      downloadedAt,
      totalBytes: snapshot.totalBytes,
    },
  })
  await transaction.done
}

export async function getOfflineMetadata(bookId: string): Promise<MetadataRecord | undefined> {
  return (await openOfflineDatabase()).get('metadata', offlineMetadataKey(bookId))
}

export async function isBookOffline(bookId: string): Promise<boolean> {
  const metadata = await getOfflineMetadata(bookId)
  return metadata !== undefined && (metadata.value as { ready?: boolean } | null)?.ready === true
}

function chapterSummary(payload: unknown): ChapterSummary | null {
  if (!payload || typeof payload !== 'object') return null
  const value = payload as Partial<ChapterSummary>
  if (!value.id || !value.bookId || !value.title || value.positionKey === undefined) return null
  return {
    id: value.id,
    bookId: value.bookId,
    title: value.title,
    positionKey: value.positionKey,
    version: value.version ?? 1,
    documentVersion: value.documentVersion ?? null,
    wordCount: value.wordCount ?? 0,
    deleted: value.deleted ?? false,
    updatedAt: value.updatedAt ?? new Date().toISOString(),
  }
}

function outlineRecord(payload: unknown): OfflineOutlineRecord | null {
  if (!payload || typeof payload !== 'object') return null
  const node = payload as Partial<OutlineNode> & { parentId?: string | null }
  if (!node.id || !node.bookId || !node.title || !node.type || !node.status) return null
  return {
    id: node.id,
    bookId: node.bookId,
    parentId: node.parentId ?? null,
    type: node.type,
    title: node.title,
    content: node.content ?? null,
    status: node.status,
    pacingTags: node.pacingTags ?? [],
    chapterId: node.chapterId ?? null,
    version: node.version ?? 1,
  }
}

export async function persistPullChanges(
  bookId: string,
  changes: SyncChangeLike[],
  nextCursor: string,
): Promise<void> {
  const database = await openOfflineDatabase()
  const transaction = database.transaction(['chapters', 'documents', 'outlines', 'cursors'], 'readwrite')
  for (const change of changes) {
    if (change.objectType === 'chapter') {
      if (change.changeType === 'delete') {
        await transaction.objectStore('chapters').delete(change.objectId)
        await transaction.objectStore('documents').delete(change.objectId)
      } else {
        const chapter = chapterSummary(change.payload)
        if (chapter) await transaction.objectStore('chapters').put({ id: chapter.id, bookId, chapter })
        const document = (change.payload as { document?: DocumentContent } | null)?.document
        if (document) {
          await transaction.objectStore('documents').put({
            chapterId: change.objectId,
            bookId,
            documentId: document.documentId,
            version: document.version,
            canonicalDoc: document.canonicalDoc,
            updatedAt: new Date().toISOString(),
          })
        }
      }
    } else if (change.objectType === 'document' && change.changeType === 'upsert') {
      const document = change.payload as DocumentContent | null
      if (document?.documentId && document.canonicalDoc) {
        const chapter = await transaction.objectStore('chapters').get(change.objectId)
        await transaction.objectStore('documents').put({
          chapterId: change.objectId,
          bookId,
          documentId: document.documentId,
          version: document.version,
          canonicalDoc: document.canonicalDoc,
          updatedAt: new Date().toISOString(),
        })
        if (chapter) {
          chapter.chapter.documentVersion = document.version
          await transaction.objectStore('chapters').put(chapter)
        }
      }
    } else if (change.objectType === 'outlineNode') {
      if (change.changeType === 'delete') {
        await transaction.objectStore('outlines').delete(change.objectId)
      } else {
        const outline = outlineRecord(change.payload)
        if (outline) await transaction.objectStore('outlines').put(outline)
      }
    }
  }
  await transaction.objectStore('cursors').put({ bookId, cursor: nextCursor, updatedAt: new Date().toISOString() })
  await transaction.done
}

export async function readSyncCursor(bookId: string): Promise<string | null> {
  return (await (await openOfflineDatabase()).get('cursors', bookId))?.cursor ?? null
}

export async function listPendingMutations(bookId: string): Promise<PendingMutationRecord[]> {
  const records = await (await openOfflineDatabase()).getAllFromIndex('pending', 'byBook', bookId)
  return records.sort((left, right) => left.localSequence - right.localSequence)
}

export async function nextLocalSequence(bookId: string): Promise<number> {
  const pending = await listPendingMutations(bookId)
  return (pending[pending.length - 1]?.localSequence ?? 0) + 1
}

export async function queueMutation(record: PendingMutationRecord): Promise<void> {
  await (await openOfflineDatabase()).put('pending', record)
}

export async function saveLocalDocument(save: LocalDocumentSave): Promise<void> {
  const database = await openOfflineDatabase()
  const transaction = database.transaction(['documents', 'pending'], 'readwrite')
  const existing = (await transaction.objectStore('pending').index('byBook').getAll(save.bookId)).filter(
    (item) => item.objectType === 'document' && item.objectId === save.documentId,
  )
  for (const item of existing) await transaction.objectStore('pending').delete(item.mutationId)
  const sequence = (await transaction.objectStore('pending').index('byBook').getAll(save.bookId)).reduce(
    (maximum, item) => Math.max(maximum, item.localSequence),
    0,
  ) + 1
  const mutation: PendingMutationRecord = {
    mutationId: crypto.randomUUID(),
    bookId: save.bookId,
    objectType: 'document',
    objectId: save.documentId,
    operation: 'update',
    baseVersion: save.serverVersion,
    payload: {
      chapterId: save.chapterId,
      baseVersion: save.serverVersion,
      canonicalDoc: save.canonicalDoc,
      saveReason: save.saveReason,
      clientSavedAt: new Date().toISOString(),
    },
    localSequence: sequence,
    createdAt: new Date().toISOString(),
  }
  await transaction.objectStore('documents').put({
    chapterId: save.chapterId,
    bookId: save.bookId,
    documentId: save.documentId,
    version: save.serverVersion,
    canonicalDoc: save.canonicalDoc,
    updatedAt: new Date().toISOString(),
  })
  await transaction.objectStore('pending').put(mutation)
  await transaction.done
}

export async function listConflicts(bookId: string): Promise<ConflictRecord[]> {
  return (await openOfflineDatabase()).getAllFromIndex('conflicts', 'byBook', bookId)
}

export async function getConflict(id: string): Promise<ConflictRecord | undefined> {
  return (await openOfflineDatabase()).get('conflicts', id)
}

export async function putConflict(conflict: ConflictRecord): Promise<void> {
  await (await openOfflineDatabase()).put('conflicts', conflict)
}

export async function deleteConflict(id: string): Promise<void> {
  await (await openOfflineDatabase()).delete('conflicts', id)
}

export async function applySyncReceipt(
  bookId: string,
  receipt: SyncReceiptLike,
  pending: PendingMutationRecord[],
  conflicts: ConflictRecord[],
): Promise<void> {
  const database = await openOfflineDatabase()
  const transaction = database.transaction(
    ['pending', 'conflicts', 'cursors', 'documents', 'chapters'],
    'readwrite',
  )
  const pendingById = new Map(pending.map((item) => [item.mutationId, item]))
  const removeIds = new Set([
    ...receipt.applied.map((item) => item.mutationId),
    ...receipt.conflicted.map((item) => item.mutationId),
    ...receipt.rejected.map((item) => item.mutationId),
  ])
  for (const mutationId of removeIds) {
    await transaction.objectStore('pending').delete(mutationId)
  }
  for (const conflict of conflicts) {
    const mutation = pendingById.get(conflict.mutationId)
    if (!mutation) continue
    await transaction.objectStore('conflicts').put(conflict)
  }
  for (const applied of receipt.applied) {
    const mutation = pendingById.get(applied.mutationId)
    if (!mutation) continue
    if (mutation.objectType === 'document') {
      const payload = mutation.payload as { chapterId?: string }
      const cached = payload.chapterId
        ? await transaction.objectStore('documents').get(payload.chapterId)
        : undefined
      if (cached) {
        cached.version = applied.version
        await transaction.objectStore('documents').put(cached)
      }
    } else if (mutation.objectType === 'chapter') {
      const chapter = await transaction.objectStore('chapters').get(mutation.objectId)
      if (chapter) {
        chapter.chapter.version = applied.version
        await transaction.objectStore('chapters').put(chapter)
      }
    }
  }
  await transaction.objectStore('cursors').put({
    bookId,
    cursor: receipt.nextCursor,
    updatedAt: new Date().toISOString(),
  })
  await transaction.done
}

export interface OfflineCapacity {
  quota: number | null
  usage: number | null
  available: number | null
  required: number
  sufficient: boolean
  bookTooLarge: boolean
}

export async function checkOfflineCapacity(totalBytes: number): Promise<OfflineCapacity> {
  const estimate = navigator.storage?.estimate ? await navigator.storage.estimate() : {}
  const quota = estimate.quota ?? null
  const usage = estimate.usage ?? null
  const available = quota === null || usage === null ? null : quota - usage
  const required = Math.ceil(totalBytes * 1.2)
  const bookTooLarge = totalBytes > 1024 * 1024 * 1024
  return {
    quota,
    usage,
    available,
    required,
    sufficient: !bookTooLarge && (available === null || available >= required),
    bookTooLarge,
  }
}

export async function clearOfflineBook(bookId: string): Promise<void> {
  const database = await openOfflineDatabase()
  const transaction = database.transaction(
    ['books', 'chapters', 'documents', 'outlines', 'metadata', 'cursors', 'pending', 'conflicts'],
    'readwrite',
  )
  await Promise.all([
    clearIndexedStore(transaction, 'chapters', bookId),
    clearIndexedStore(transaction, 'documents', bookId),
    clearIndexedStore(transaction, 'outlines', bookId),
  ])
  const pendingKeys = await transaction.objectStore('pending').index('byBook').getAllKeys(bookId)
  for (const key of pendingKeys) await transaction.objectStore('pending').delete(key)
  const conflictKeys = await transaction.objectStore('conflicts').index('byBook').getAllKeys(bookId)
  for (const key of conflictKeys) await transaction.objectStore('conflicts').delete(key)
  await transaction.objectStore('books').delete(bookId)
  await transaction.objectStore('metadata').delete(offlineMetadataKey(bookId))
  await transaction.objectStore('cursors').delete(bookId)
  await transaction.done
}

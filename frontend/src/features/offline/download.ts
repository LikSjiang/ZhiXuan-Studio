import { booksApi } from '@/features/books/api'
import { chapterApi } from '@/features/books/chapterApi'
import { outlineApi } from '@/features/books/outlineApi'
import type { BookDetail, CanonicalDocument, Chapter, OutlineTree } from '@/features/books/types'
import { sha256Hex } from '@/shared/utils/hash'
import { syncApi, type OfflineManifest, type OfflineManifestItem } from './api'
import { checkOfflineCapacity, commitOfflineSnapshot, type OfflineCapacity } from './db'
import { flattenOutline, type OfflineSnapshot } from './types'

export interface DownloadProgress {
  phase: 'manifest' | 'chapters' | 'outlines' | 'commit'
  completed: number
  total: number
  message: string
}

interface PreparedDownload {
  manifest: OfflineManifest
  capacity: OfflineCapacity
}

function chapterPayload(bookId: string, chapter: Chapter): string {
  return JSON.stringify({
    id: chapter.id,
    bookId,
    title: chapter.title,
    position: Number(chapter.positionKey),
    version: chapter.version,
    wordCount: chapter.wordCount,
    updatedAt: chapter.updatedAt,
  })
}

function outlinePayload(node: {
  id: string
  bookId: string
  parentId: string | null
  type: string
  title: string
  content: string | null
  status: string
  pacingTags: string[]
  chapterId: string | null
  version: number
}): string {
  return JSON.stringify({
    id: node.id,
    bookId: node.bookId,
    parentId: node.parentId,
    type: node.type,
    title: node.title,
    content: node.content,
    status: node.status,
    pacingTags: node.pacingTags,
    chapterId: node.chapterId,
    version: node.version,
  })
}

function verifyChecksum(item: OfflineManifestItem | undefined, checksum: string, description: string): void {
  if (!item) throw new Error(`离线清单缺少${description}`)
  if (item.checksum !== checksum) throw new Error(`${description}校验失败，已取消离线标记`)
}

async function mapWithConcurrency<T, R>(
  values: T[],
  limit: number,
  mapper: (value: T, index: number) => Promise<R>,
): Promise<R[]> {
  const results: R[] = new Array(values.length)
  let nextIndex = 0
  const workers = Array.from({ length: Math.min(limit, values.length) }, async () => {
    while (nextIndex < values.length) {
      const index = nextIndex++
      const value = values[index]
      if (value === undefined) continue
      results[index] = await mapper(value, index)
    }
  })
  await Promise.all(workers)
  return results
}

export async function prepareDownload(bookId: string): Promise<PreparedDownload> {
  const manifest = await syncApi.manifest(bookId)
  const capacity = await checkOfflineCapacity(manifest.totalBytes)
  if (capacity.bookTooLarge) throw new Error('单本离线书籍超过 1 GB 上限')
  if (!capacity.sufficient) throw new Error('浏览器可用空间不足，需要预留至少 20% 余量')
  return { manifest, capacity }
}

export async function downloadBookForOffline(
  bookId: string,
  prepared: PreparedDownload,
  onProgress: (progress: DownloadProgress) => void,
): Promise<OfflineSnapshot> {
  const { manifest } = prepared
  onProgress({ phase: 'manifest', completed: 0, total: 1, message: '清单已就绪，开始下载正文' })
  const chapterItems = manifest.items.filter((item) => item.kind === 'chapter')
  const documentItems = manifest.items.filter((item) => item.kind === 'document')
  const outlineItems = manifest.items.filter((item) => item.kind === 'outline')
  const documentByChapter = new Map<string, OfflineManifestItem>()
  for (const item of documentItems) {
    const chapterItem = chapterItems.find((chapter) => chapter.downloadPath === item.downloadPath)
    if (chapterItem) documentByChapter.set(chapterItem.objectId, item)
  }

  const chapters = await mapWithConcurrency(chapterItems, 4, async (item, index) => {
    const chapter = await chapterApi.get(bookId, item.objectId)
    const chapterChecksum = await sha256Hex(chapterPayload(bookId, chapter))
    verifyChecksum(item, chapterChecksum, `章节《${chapter.title}》`)
    const documentItem = documentByChapter.get(item.objectId)
    const documentChecksum = await sha256Hex(JSON.stringify(chapter.document.canonicalDoc))
    verifyChecksum(documentItem, documentChecksum, `《${chapter.title}》正文`)
    if (documentItem && documentItem.version !== chapter.document.version) {
      throw new Error(`《${chapter.title}》正文版本与清单不一致`)
    }
    onProgress({
      phase: 'chapters',
      completed: index + 1,
      total: chapterItems.length,
      message: `已校验 ${index + 1}/${chapterItems.length} 章`,
    })
    return chapter
  })

  onProgress({ phase: 'outlines', completed: 0, total: 1, message: '正在校验大纲' })
  const outlineTree = await outlineApi.tree(bookId)
  const outlines = flattenOutline(outlineTree.roots)
  const outlineById = new Map(outlines.map((node) => [node.id, node]))
  for (const item of outlineItems) {
    const outline = outlineById.get(item.objectId)
    if (!outline) throw new Error('离线清单中的大纲节点不存在')
    verifyChecksum(item, await sha256Hex(outlinePayload(outline)), `大纲《${outline.title}》`)
    if (outline.version !== item.version) throw new Error(`大纲《${outline.title}》版本与清单不一致`)
  }
  const book = await booksApi.get(bookId)
  const snapshot: OfflineSnapshot = {
    book,
    manifestVersion: manifest.manifestVersion,
    timelineRevision: manifest.timelineRevision,
    totalBytes: manifest.totalBytes,
    chapters: chapters.map((chapter) => ({
      id: chapter.id,
      bookId: chapter.bookId,
      title: chapter.title,
      positionKey: chapter.positionKey,
      version: chapter.version,
      documentVersion: chapter.document.version,
      wordCount: chapter.wordCount,
      deleted: chapter.deleted,
      updatedAt: chapter.updatedAt,
    })),
    documents: chapters.map((chapter) => ({
      chapterId: chapter.id,
      documentId: chapter.document.documentId,
      version: chapter.document.version,
      canonicalDoc: chapter.document.canonicalDoc,
      updatedAt: chapter.updatedAt,
    })),
    outlines,
  }
  onProgress({ phase: 'commit', completed: 0, total: 1, message: '正在写入本地数据库' })
  await commitOfflineSnapshot(snapshot)
  onProgress({ phase: 'commit', completed: 1, total: 1, message: '离线副本已可离线使用' })
  return snapshot
}

export function manifestOmissions(manifest: OfflineManifest): string[] {
  return manifest.omissions.map((item) => `${item.kind}: ${item.reason}`)
}

export type { BookDetail, CanonicalDocument, Chapter, OutlineTree }

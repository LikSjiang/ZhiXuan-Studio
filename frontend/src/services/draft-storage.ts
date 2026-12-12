import type { ConflictDraft } from '@/typings/workbench'

const DB_NAME = 'zhixuan-workbench'
const DB_VERSION = 1
const STORE_NAME = 'conflict-drafts'
const FALLBACK_KEY = 'zhixuan:conflict-drafts'

function openDb(): Promise<IDBDatabase> {
  return new Promise((resolve, reject) => {
    if (typeof indexedDB === 'undefined') {
      reject(new Error('IndexedDB unavailable'))
      return
    }
    const request = indexedDB.open(DB_NAME, DB_VERSION)
    request.onupgradeneeded = () => {
      const db = request.result
      if (!db.objectStoreNames.contains(STORE_NAME)) {
        const store = db.createObjectStore(STORE_NAME, { keyPath: 'id' })
        store.createIndex('projectId', 'projectId', { unique: false })
      }
    }
    request.onsuccess = () => resolve(request.result)
    request.onerror = () => reject(request.error ?? new Error('IndexedDB open failed'))
  })
}

function readFallback(): ConflictDraft[] {
  if (typeof localStorage === 'undefined') return []
  try {
    const value = localStorage.getItem(FALLBACK_KEY)
    return value ? (JSON.parse(value) as ConflictDraft[]) : []
  } catch {
    return []
  }
}

function writeFallback(drafts: ConflictDraft[]) {
  if (typeof localStorage === 'undefined') return
  try {
    localStorage.setItem(FALLBACK_KEY, JSON.stringify(drafts))
  } catch {
    // IndexedDB is the primary store; localStorage is only a best-effort fallback.
  }
}

export async function saveConflictDraft(draft: ConflictDraft): Promise<void> {
  try {
    const db = await openDb()
    await new Promise<void>((resolve, reject) => {
      const tx = db.transaction(STORE_NAME, 'readwrite')
      tx.objectStore(STORE_NAME).put(draft)
      tx.oncomplete = () => resolve()
      tx.onerror = () => reject(tx.error ?? new Error('IndexedDB write failed'))
    })
    db.close()
  } catch {
    const drafts = readFallback().filter((item) => item.id !== draft.id)
    drafts.unshift(draft)
    writeFallback(drafts.slice(0, 10))
  }
}

export async function getLatestConflictDraft(projectId: string): Promise<ConflictDraft | null> {
  try {
    const db = await openDb()
    const drafts = await new Promise<ConflictDraft[]>((resolve, reject) => {
      const tx = db.transaction(STORE_NAME, 'readonly')
      const request = tx.objectStore(STORE_NAME).index('projectId').getAll(projectId)
      request.onsuccess = () => resolve(request.result as ConflictDraft[])
      request.onerror = () => reject(request.error ?? new Error('IndexedDB read failed'))
    })
    db.close()
    return drafts.sort((a, b) => b.savedAt.localeCompare(a.savedAt))[0] ?? null
  } catch {
    return readFallback()
      .filter((item) => item.projectId === projectId)
      .sort((a, b) => b.savedAt.localeCompare(a.savedAt))[0] ?? null
  }
}

export function downloadDraft(draft: ConflictDraft) {
  const blob = new Blob(
    [
      JSON.stringify(
        {
          format: 'zhixuan-conflict-draft',
          formatVersion: 1,
          project: draft.projectTitle,
          baseRevision: draft.baseRevision,
          savedAt: draft.savedAt,
          document: draft.document,
        },
        null,
        2,
      ),
    ],
    { type: 'application/json;charset=utf-8' },
  )
  const url = URL.createObjectURL(blob)
  const anchor = document.createElement('a')
  anchor.href = url
  anchor.download = `${draft.projectTitle || '工作台'}-冲突草稿-${draft.savedAt.slice(0, 19).replace(/:/g, '-')}.json`
  anchor.click()
  URL.revokeObjectURL(url)
}

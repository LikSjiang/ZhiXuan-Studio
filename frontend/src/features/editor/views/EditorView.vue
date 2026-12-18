<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import { onBeforeRouteLeave, useRoute, useRouter } from 'vue-router'
import { EditorContent, useEditor } from '@tiptap/vue-3'
import StarterKit from '@tiptap/starter-kit'
import { isApiError, isNetworkError } from '@/shared/api/errors'
import { ROUTE_NAMES } from '@/shared/constants/routes'
import { useModalFocus } from '@/shared/composables/useModalFocus'
import { booksApi } from '@/features/books/api'
import { chapterApi } from '@/features/books/chapterApi'
import type {
  BookSummary,
  CanonicalDocument,
  Chapter,
  ChapterSummary,
  DocumentRevision,
  DocumentRevisionDetail,
  Preview,
  RecycleEntry,
  SaveReason,
} from '@/features/books/types'
import {
  canonicalAsText,
  canonicalToTiptap,
  canonicalWordCount,
  tiptapToCanonical,
} from '../canonical'
import { AutosaveScheduler } from '../autosave'
import { resolveConflictDocument } from '../conflict'
import { useBooksStore } from '@/features/books/store'
import {
  cacheChapterSnapshot,
  deleteConflict,
  getChapterRecord,
  getDocumentRecord,
  getOfflineBook,
  listChapterRecords,
  putConflict,
  saveLocalDocument,
} from '@/features/offline/db'
import { pullBook, pushBook } from '@/features/offline/sync'

type EditorStatus = 'idle' | 'dirty' | 'saving' | 'saved' | 'offline-saved' | 'error' | 'conflict'

interface ConflictState {
  local: CanonicalDocument
  base: CanonicalDocument
  server: CanonicalDocument
  serverVersion: number
}

const route = useRoute()
const router = useRouter()
const books = useBooksStore()
const bookId = String(route.params.bookId)

const book = ref<BookSummary | null>(null)
const chapters = ref<ChapterSummary[]>([])
const chapter = ref<Chapter | null>(null)
const activeChapterId = ref<string | null>(null)
const baselineDoc = ref<CanonicalDocument | null>(null)
const status = ref<EditorStatus>('idle')
const errorMessage = ref('')
const loading = ref(true)
const loadingChapter = ref(false)
const isOnline = ref(navigator.onLine)
const lastSavedAt = ref<string | null>(null)
const localWordCount = ref(0)
const newChapterTitle = ref('')
const creatingChapter = ref(false)
const titleDraft = ref('')
const renaming = ref(false)

const revisionsOpen = ref(false)
const revisions = ref<DocumentRevision[]>([])
const revisionDetail = ref<DocumentRevisionDetail | null>(null)
const revisionsLoading = ref(false)

const recycleOpen = ref(false)
const recycleEntries = ref<RecycleEntry[]>([])
const deletePreview = ref<Preview | null>(null)
const deleting = ref(false)

const conflictState = ref<ConflictState | null>(null)
const conflictRecordId = ref<string | null>(null)
const mergeText = ref('')
const resolvingConflict = ref(false)
const conflictDialog = ref<HTMLElement | null>(null)
const mergeTextarea = ref<HTMLTextAreaElement | null>(null)
const deleteDialog = ref<HTMLElement | null>(null)
const deleteCancelButton = ref<HTMLButtonElement | null>(null)
const modalOpen = computed(() => Boolean(conflictState.value || deletePreview.value))

const { handleKeydown: handleConflictModalKeydown } = useModalFocus(
  () => Boolean(conflictState.value),
  conflictDialog,
  { initialFocus: () => mergeTextarea.value },
)
const { handleKeydown: handleDeleteModalKeydown } = useModalFocus(
  () => Boolean(deletePreview.value),
  deleteDialog,
  {
    initialFocus: () => deleteCancelButton.value,
    onClose: closeDeletePreview,
  },
)

let savePromise: Promise<void> | null = null
let replacingDocument = false

const editor = useEditor({
  content: { type: 'doc', content: [{ type: 'paragraph' }] },
  editable: false,
  extensions: [
    StarterKit.configure({
      orderedList: false,
      link: false,
      underline: false,
      hardBreak: false,
      trailingNode: false,
    }),
  ],
  editorProps: {
    attributes: {
      class: 'tiptap',
      role: 'textbox',
      'aria-label': '正文编辑器',
      spellcheck: 'true',
    },
  },
  onUpdate: () => {
    if (!chapter.value || conflictState.value || loadingChapter.value || replacingDocument) return
    const document = tiptapToCanonical(editor.value?.getJSON() ?? {})
    if (baselineDoc.value && JSON.stringify(document) === JSON.stringify(baselineDoc.value)) return
    status.value = 'dirty'
    localWordCount.value = canonicalWordCount(document)
    scheduler.markDirty()
  },
})

const scheduler = new AutosaveScheduler((reason) => saveCurrent(reason as SaveReason), {
  idleMs: 1_000,
  maxWaitMs: 30_000,
})

const statusText = computed(() => {
  switch (status.value) {
    case 'dirty':
      return '未保存'
    case 'saving':
      return '保存中…'
    case 'saved':
      return '已保存'
    case 'offline-saved':
      return '已离线保存'
    case 'error':
      return '保存失败'
    case 'conflict':
      return '版本冲突'
    default:
      return isOnline.value ? '就绪' : '离线缓存'
  }
})

const statusTone = computed(() => {
  if (status.value === 'error' || status.value === 'conflict') return 'cinnabar'
  if (status.value === 'dirty' || status.value === 'offline-saved') return 'amber'
  return 'teal'
})

function countWords(document: CanonicalDocument): number {
  return canonicalWordCount(document)
}

async function replaceEditorDocument(document: CanonicalDocument): Promise<void> {
  replacingDocument = true
  editor.value?.commands.setContent(canonicalToTiptap(document), { emitUpdate: false })
  await nextTick()
  replacingDocument = false
}

async function loadBook() {
  try {
    book.value = await booksApi.get(bookId)
    books.select(bookId)
  } catch (error) {
    if (!isNetworkError(error)) throw error
    book.value = (await getOfflineBook(bookId))?.book ?? null
  }
}

async function loadChapters() {
  try {
    chapters.value = (await chapterApi.list(bookId, { limit: 500 })).items
  } catch (error) {
    if (!isNetworkError(error)) throw error
    chapters.value = (await listChapterRecords(bookId)).map((record) => record.chapter)
  }
}

async function loadChapter(chapterId: string) {
  loadingChapter.value = true
  errorMessage.value = ''
  conflictState.value = null
  conflictRecordId.value = null
  revisionDetail.value = null
  try {
    let value: Chapter
    try {
      value = await chapterApi.get(bookId, chapterId)
      isOnline.value = true
      void cacheChapterSnapshot(value).catch(() => undefined)
    } catch (error) {
      if (!isNetworkError(error)) throw error
      isOnline.value = false
      const summary = await getChapterRecord(chapterId)
      const document = await getDocumentRecord(chapterId)
      if (!summary || !document) throw new Error('本地没有这一章的离线副本')
      value = {
        ...summary.chapter,
        document: {
          documentId: document.documentId,
          version: document.version,
          canonicalDoc: document.canonicalDoc,
        },
        outlineLinks: [],
      }
    }
    chapter.value = value
    activeChapterId.value = value.id
    baselineDoc.value = value.document.canonicalDoc
    titleDraft.value = value.title
    localWordCount.value = value.wordCount
    lastSavedAt.value = value.updatedAt
    await replaceEditorDocument(value.document.canonicalDoc)
    editor.value?.setEditable(true)
    status.value = isOnline.value ? 'saved' : 'idle'
  } catch (error) {
    chapter.value = null
    activeChapterId.value = null
    editor.value?.setEditable(false)
    status.value = 'error'
    errorMessage.value = error instanceof Error ? error.message : '读取章节失败'
  } finally {
    loadingChapter.value = false
  }
}

async function selectChapter(chapterId: string, updateRoute = true) {
  if (chapterId === activeChapterId.value) return
  if (chapter.value && !conflictState.value) {
    try {
      if (scheduler.hasPendingChanges) await scheduler.flush('switch')
      else if (isOnline.value) await saveCurrent('switch')
    } catch {
      // 保存状态已经反映在界面上，仍允许作者切到目标章节查看内容。
    }
  }
  await loadChapter(chapterId)
  if (updateRoute) {
    await router.replace({ name: ROUTE_NAMES.editor, params: { bookId }, query: { chapterId } })
  }
}

async function persistOffline(document: CanonicalDocument, reason: SaveReason, message = '') {
  if (!chapter.value) return
  try {
    await saveLocalDocument({
      bookId,
      chapterId: chapter.value.id,
      documentId: chapter.value.document.documentId,
      serverVersion: chapter.value.document.version,
      canonicalDoc: document,
      saveReason: reason,
    })
    chapter.value.document.canonicalDoc = document
    chapter.value.wordCount = countWords(document)
    localWordCount.value = chapter.value.wordCount
    baselineDoc.value = document
    lastSavedAt.value = new Date().toISOString()
    status.value = 'offline-saved'
    errorMessage.value = message
  } catch (error) {
    status.value = 'error'
    errorMessage.value = error instanceof Error ? error.message : '离线保存失败'
  }
}

async function saveCurrent(reason: SaveReason): Promise<void> {
  if (!chapter.value || !editor.value || conflictState.value) return
  if (savePromise) return savePromise
  const current = chapter.value
  const document = tiptapToCanonical(editor.value.getJSON())
  const promise = (async () => {
    if (!isOnline.value) {
      await persistOffline(document, reason)
      return
    }
    status.value = 'saving'
    errorMessage.value = ''
    try {
      const result = await chapterApi.save(bookId, current.id, {
        baseVersion: current.document.version,
        canonicalDoc: document,
        saveReason: reason,
        clientSavedAt: new Date().toISOString(),
      })
      current.document.version = result.version
      current.document.canonicalDoc = document
      current.documentVersion = result.version
      current.wordCount = countWords(document)
      current.updatedAt = new Date().toISOString()
      if (book.value) book.value.timelineRevision = result.timelineRevision
      baselineDoc.value = document
      localWordCount.value = current.wordCount
      lastSavedAt.value = current.updatedAt
      status.value = 'saved'
      void cacheChapterSnapshot(current).catch(() => undefined)
      const summary = chapters.value.find((item) => item.id === current.id)
      if (summary) {
        summary.documentVersion = current.documentVersion
        summary.wordCount = current.wordCount
        summary.updatedAt = current.updatedAt
      }
    } catch (error) {
      if (isNetworkError(error)) {
        isOnline.value = false
        await persistOffline(document, reason, '网络已断开，修改已保存在本机待同步。')
      } else if (isApiError(error) && error.status === 409) {
        await enterConflict(document)
      } else {
        status.value = 'error'
        errorMessage.value = error instanceof Error ? error.message : '保存失败'
      }
    }
  })()
  savePromise = promise
  try {
    await promise
  } finally {
    savePromise = null
  }
}

async function manualSave() {
  if (!chapter.value || conflictState.value) return
  if (scheduler.hasPendingChanges) await scheduler.flush('manual')
  else await saveCurrent('manual')
}

async function enterConflict(localDocument: CanonicalDocument) {
  if (!chapter.value) return
  let serverChapter: Chapter | null = null
  try {
    serverChapter = await chapterApi.get(bookId, chapter.value.id)
  } catch {
    serverChapter = null
  }
  const serverDocument = serverChapter?.document.canonicalDoc ?? chapter.value.document.canonicalDoc
  const serverVersion = serverChapter?.document.version ?? chapter.value.document.version
  const base = baselineDoc.value ?? serverDocument
  conflictState.value = { local: localDocument, base, server: serverDocument, serverVersion }
  mergeText.value = canonicalAsText(localDocument)
  status.value = 'conflict'
  editor.value?.setEditable(false)
  const id = crypto.randomUUID()
  conflictRecordId.value = id
  try {
    await putConflict({
      id,
      bookId,
      mutationId: id,
      objectType: 'document',
      objectId: chapter.value.document.documentId,
      localPayload: localDocument,
      basePayload: base,
      serverPayload: serverDocument,
      serverVersion,
      createdAt: new Date().toISOString(),
    })
  } catch {
    // 当前页面的冲突面板仍可用于处理；持久化失败不应隐藏本地内容。
  }
}

async function clearConflict() {
  if (conflictRecordId.value) {
    try {
      await deleteConflict(conflictRecordId.value)
    } catch {
      // 冲突已解决，清理失败可在同步页面再次处理。
    }
  }
  conflictRecordId.value = null
  conflictState.value = null
  editor.value?.setEditable(true)
}

async function adoptServer() {
  if (!conflictState.value || !chapter.value) return
  const document = resolveConflictDocument(conflictState.value, 'server')
  chapter.value.document.canonicalDoc = document
  chapter.value.document.version = conflictState.value.serverVersion
  chapter.value.documentVersion = conflictState.value.serverVersion
  chapter.value.wordCount = countWords(document)
  baselineDoc.value = document
  localWordCount.value = chapter.value.wordCount
  await replaceEditorDocument(document)
  status.value = 'saved'
  await clearConflict()
  void cacheChapterSnapshot(chapter.value).catch(() => undefined)
}

async function saveResolvedDocument(document: CanonicalDocument) {
  if (!chapter.value) return
  resolvingConflict.value = true
  errorMessage.value = ''
  try {
    const latest = await chapterApi.get(bookId, chapter.value.id)
    const result = await chapterApi.save(bookId, chapter.value.id, {
      baseVersion: latest.document.version,
      canonicalDoc: document,
      saveReason: 'manual',
      clientSavedAt: new Date().toISOString(),
    })
    latest.document.canonicalDoc = document
    latest.document.version = result.version
    latest.documentVersion = result.version
    latest.wordCount = countWords(document)
    chapter.value = latest
    baselineDoc.value = document
    localWordCount.value = latest.wordCount
    lastSavedAt.value = new Date().toISOString()
    await replaceEditorDocument(document)
    status.value = 'saved'
    await clearConflict()
    void cacheChapterSnapshot(latest).catch(() => undefined)
  } catch (error) {
    if (isApiError(error) && error.status === 409) {
      errorMessage.value = '服务端内容再次变化，请重新选择采用服务端或手工合并。'
    } else {
      errorMessage.value = error instanceof Error ? error.message : '冲突处理失败'
    }
  } finally {
    resolvingConflict.value = false
  }
}

async function keepLocalConflict() {
  if (!conflictState.value) return
  await saveResolvedDocument(resolveConflictDocument(conflictState.value, 'local'))
}

async function saveManualMerge() {
  if (!conflictState.value) return
  await saveResolvedDocument(resolveConflictDocument(conflictState.value, 'manual', mergeText.value))
}

async function createChapter() {
  if (!newChapterTitle.value.trim() || !isOnline.value) return
  creatingChapter.value = true
  errorMessage.value = ''
  try {
    const created = await chapterApi.create(bookId, {
      title: newChapterTitle.value.trim(),
      afterChapterId: chapters.value.at(-1)?.id ?? null,
      baseTimelineRevision: book.value?.timelineRevision ?? 1,
    })
    newChapterTitle.value = ''
    await loadBook()
    await loadChapters()
    await selectChapter(created.id)
  } catch (error) {
    errorMessage.value = isApiError(error) ? error.message : '新增章节失败'
  } finally {
    creatingChapter.value = false
  }
}

async function renameChapter() {
  if (!chapter.value || !titleDraft.value.trim() || renaming.value) return
  renaming.value = true
  errorMessage.value = ''
  try {
    const renamed = await chapterApi.rename(bookId, chapter.value.id, {
      baseVersion: chapter.value.version,
      title: titleDraft.value.trim(),
    })
    chapter.value.title = renamed.title
    chapter.value.version = renamed.version
    const summary = chapters.value.find((item) => item.id === renamed.id)
    if (summary) summary.title = renamed.title
  } catch (error) {
    errorMessage.value = isApiError(error) ? error.message : '重命名失败'
  } finally {
    renaming.value = false
  }
}

async function beginDelete() {
  if (!chapter.value || !book.value) return
  errorMessage.value = ''
  try {
    if (scheduler.hasPendingChanges) await scheduler.flush('manual')
    deletePreview.value = await chapterApi.previewDelete(bookId, chapter.value.id, book.value.timelineRevision)
  } catch (error) {
    errorMessage.value = isApiError(error) ? error.message : '生成删除预览失败'
  }
}

function closeDeletePreview() {
  if (!deleting.value) deletePreview.value = null
}

async function confirmDelete() {
  if (!deletePreview.value || deletePreview.value.status !== 'READY' || !chapter.value) return
  deleting.value = true
  try {
    await chapterApi.confirmDelete(bookId, deletePreview.value.previewId, deletePreview.value.fingerprint)
    deletePreview.value = null
    chapter.value = null
    activeChapterId.value = null
    await loadBook()
    await loadChapters()
    const next = chapters.value[0]
    if (next) await loadChapter(next.id)
    else await router.replace({ name: ROUTE_NAMES.bookDetail, params: { bookId } })
  } catch (error) {
    errorMessage.value = isApiError(error) ? error.message : '删除失败'
  } finally {
    deleting.value = false
  }
}

async function loadRevisions() {
  if (!chapter.value) return
  revisionsLoading.value = true
  try {
    revisions.value = (await chapterApi.revisions(bookId, chapter.value.id)).items
  } catch {
    errorMessage.value = '读取历史版本失败'
  } finally {
    revisionsLoading.value = false
  }
}

async function toggleRevisions() {
  revisionsOpen.value = !revisionsOpen.value
  if (revisionsOpen.value) await loadRevisions()
}

async function viewRevision(revisionId: string) {
  if (!chapter.value) return
  try {
    revisionDetail.value = await chapterApi.revision(bookId, chapter.value.id, revisionId)
  } catch {
    errorMessage.value = '读取历史版本内容失败'
  }
}

async function togglePin(revision: DocumentRevision) {
  if (!chapter.value) return
  try {
    const updated = await chapterApi.pinRevision(bookId, chapter.value.id, revision.id, !revision.pinned)
    const index = revisions.value.findIndex((item) => item.id === updated.id)
    if (index >= 0) revisions.value[index] = updated
  } catch {
    errorMessage.value = '更新版本保留状态失败'
  }
}

async function restoreRevision(revision: DocumentRevisionDetail) {
  if (!chapter.value) return
  try {
    await chapterApi.restoreRevision(
      bookId,
      chapter.value.id,
      revision.id,
      chapter.value.document.version,
      revision.pinned,
    )
    revisionDetail.value = null
    await loadChapter(chapter.value.id)
    await loadRevisions()
  } catch (error) {
    errorMessage.value = isApiError(error) ? error.message : '恢复历史版本失败'
  }
}

async function toggleRecycle() {
  recycleOpen.value = !recycleOpen.value
  if (!recycleOpen.value) return
  try {
    recycleEntries.value = (await chapterApi.recycle(bookId)).items
  } catch {
    errorMessage.value = '读取回收站失败'
  }
}

async function restoreRecycleEntry(entry: RecycleEntry) {
  try {
    await chapterApi.restoreRecycle(bookId, entry.id)
    recycleEntries.value = (await chapterApi.recycle(bookId)).items
    await loadBook()
    await loadChapters()
  } catch (error) {
    errorMessage.value = isApiError(error) ? error.message : '恢复章节失败'
  }
}

function formatDateTime(value: string): string {
  return new Date(value).toLocaleString('zh-CN', { hour12: false })
}

async function handleOnline() {
  isOnline.value = true
  try {
    await pushBook(bookId)
    await pullBook(bookId)
    if (chapter.value && status.value === 'offline-saved') {
      await loadChapter(chapter.value.id)
    }
  } catch {
    // 待同步内容仍保留在本地队列，作者可在“离线与同步”页面查看详情。
  }
}

function handleOffline() {
  isOnline.value = false
  if (status.value === 'saved') status.value = 'idle'
}

function handleBeforeUnload(event: BeforeUnloadEvent) {
  if (!scheduler.hasPendingChanges) return
  event.preventDefault()
  event.returnValue = ''
}

onMounted(async () => {
  window.addEventListener('online', handleOnline)
  window.addEventListener('offline', handleOffline)
  window.addEventListener('beforeunload', handleBeforeUnload)
  try {
    await loadBook()
    await loadChapters()
    const requested = typeof route.query.chapterId === 'string' ? route.query.chapterId : null
    const selected = requested && chapters.value.some((item) => item.id === requested)
      ? requested
      : chapters.value[0]?.id
    if (selected) await loadChapter(selected)
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '加载编辑器失败'
  } finally {
    loading.value = false
  }
})

onBeforeRouteLeave(async () => {
  if (scheduler.hasPendingChanges && chapter.value && !conflictState.value) {
    await scheduler.flush('switch')
  }
  return true
})

onBeforeUnmount(() => {
  scheduler.dispose()
  window.removeEventListener('online', handleOnline)
  window.removeEventListener('offline', handleOffline)
  window.removeEventListener('beforeunload', handleBeforeUnload)
})
</script>

<template>
  <div class="editor-shell">
    <header class="editor-bar" :inert="modalOpen">
      <div class="title-area">
        <input
          v-if="chapter"
          v-model="titleDraft"
          class="chapter-title serif"
          maxlength="200"
          aria-label="章节标题"
          @keyup.enter="renameChapter"
        />
        <span v-else class="chapter-title muted serif">未选择章节</span>
        <button
          v-if="chapter && titleDraft.trim() !== chapter.title"
          class="btn ghost small"
          :disabled="renaming"
          @click="renameChapter"
        >
          重命名
        </button>
        <span class="tag" :class="statusTone"><span class="dot" />{{ statusText }}</span>
        <span v-if="lastSavedAt" class="muted tiny">{{ formatDateTime(lastSavedAt) }}</span>
      </div>
      <div class="bar-actions">
        <span class="muted small">{{ localWordCount.toLocaleString('zh-CN') }} 字</span>
        <button class="btn" :disabled="!chapter || status === 'saving' || !!conflictState" @click="manualSave">保存</button>
        <button class="btn ghost" :disabled="!chapter" @click="toggleRevisions">历史</button>
        <button class="btn ghost" :disabled="!chapter" @click="toggleRecycle">回收站</button>
        <button class="btn danger" :disabled="!chapter" @click="beginDelete">删除章节</button>
      </div>
    </header>

    <p v-if="errorMessage" class="alert editor-alert">{{ errorMessage }}</p>
    <p v-if="!isOnline && chapter" class="offline-banner">
      当前处于离线状态。正文会在本机保存，恢复网络后可在“离线与同步”页面推送。
    </p>

    <div class="editor-grid" :class="{ 'with-panel': revisionsOpen || recycleOpen }" :inert="modalOpen">
      <aside class="chapter-rail" aria-label="章节目录">
        <div class="rail-header">
          <strong>章节</strong>
          <span class="muted small">{{ chapters.length }}</span>
        </div>
        <form v-if="isOnline" class="new-chapter" @submit.prevent="createChapter">
          <input v-model="newChapterTitle" class="input" maxlength="200" placeholder="章节标题" />
          <button class="btn small" :disabled="creatingChapter || !newChapterTitle.trim()">新增章节</button>
        </form>
        <ol v-if="chapters.length" class="chapter-list">
          <li v-for="item in chapters" :key="item.id">
            <button
              class="chapter-link"
              :class="{ active: item.id === activeChapterId }"
              @click="selectChapter(item.id)"
            >
              <span class="chapter-name serif">{{ item.title }}</span>
              <span class="muted tiny">{{ item.wordCount }} 字</span>
            </button>
          </li>
        </ol>
        <p v-else class="muted small rail-empty">
          暂无章节{{ isOnline ? '，在上方新增。' : '，离线状态不能新增章节。' }}
        </p>
      </aside>

      <main class="writing-area">
        <div v-if="loading || loadingChapter" class="loading muted">正在读取章节…</div>
        <div v-else-if="!chapter" class="empty-state card">
          <h2 class="serif">开始写第一章</h2>
          <p class="muted">在左侧输入章节标题并新增，正文随后自动保存。</p>
        </div>
        <template v-else>
          <div class="format-bar" role="toolbar" aria-label="正文格式">
            <button
              class="format-btn"
              :class="{ active: editor?.isActive('paragraph') }"
              title="正文"
              @click="editor?.chain().focus().setParagraph().run()"
            >
              正文
            </button>
            <button
              class="format-btn"
              :class="{ active: editor?.isActive('heading', { level: 2 }) }"
              title="二级标题"
              @click="editor?.chain().focus().toggleHeading({ level: 2 }).run()"
            >
              H2
            </button>
            <button
              class="format-btn"
              :class="{ active: editor?.isActive('heading', { level: 3 }) }"
              title="三级标题"
              @click="editor?.chain().focus().toggleHeading({ level: 3 }).run()"
            >
              H3
            </button>
            <span class="divider" />
            <button class="format-btn bold" title="粗体" @click="editor?.chain().focus().toggleBold().run()">B</button>
            <button class="format-btn italic" title="斜体" @click="editor?.chain().focus().toggleItalic().run()">I</button>
            <button class="format-btn strike" title="删除线" @click="editor?.chain().focus().toggleStrike().run()">S</button>
            <button class="format-btn mono" title="行内代码" @click="editor?.chain().focus().toggleCode().run()">&lt;/&gt;</button>
            <span class="divider" />
            <button class="format-btn" title="引用" @click="editor?.chain().focus().toggleBlockquote().run()">引用</button>
            <button class="format-btn" title="无序列表" @click="editor?.chain().focus().toggleBulletList().run()">• 列表</button>
            <button class="format-btn" title="代码块" @click="editor?.chain().focus().toggleCodeBlock().run()">代码块</button>
            <button class="format-btn" title="分隔线" @click="editor?.chain().focus().setHorizontalRule().run()">分隔线</button>
            <span class="divider" />
            <button class="format-btn" title="撤销" @click="editor?.chain().focus().undo().run()">↶</button>
            <button class="format-btn" title="重做" @click="editor?.chain().focus().redo().run()">↷</button>
          </div>
          <article class="paper">
            <h1 class="document-title serif">{{ chapter.title }}</h1>
            <EditorContent v-if="editor" :editor="editor" />
          </article>
        </template>
      </main>

      <aside v-if="revisionsOpen" class="side-panel">
        <div class="side-head">
          <strong>历史版本</strong>
          <button class="btn ghost small" @click="revisionsOpen = false">关闭</button>
        </div>
        <div v-if="revisionDetail" class="revision-detail">
          <button class="btn ghost small" @click="revisionDetail = null">← 返回列表</button>
          <p class="muted small">{{ formatDateTime(revisionDetail.createdAt) }} · {{ revisionDetail.saveReason }}</p>
          <pre class="revision-text">{{ canonicalAsText(revisionDetail.canonicalDoc) }}</pre>
          <button class="btn primary small" @click="restoreRevision(revisionDetail)">恢复为新版本</button>
        </div>
        <template v-else>
          <p v-if="revisionsLoading" class="muted small">正在读取…</p>
          <ul v-else class="revision-list">
            <li v-for="revision in revisions" :key="revision.id">
              <button class="revision-main" @click="viewRevision(revision.id)">
                <span>{{ formatDateTime(revision.createdAt) }}</span>
                <span class="muted tiny">
                  {{ revision.saveReason }} · {{ revision.byteSize }} B
                  <span v-if="revision.pinned">· 已保留</span>
                </span>
              </button>
              <button class="btn ghost tiny" @click="togglePin(revision)">
                {{ revision.pinned ? '取消保留' : '保留' }}
              </button>
            </li>
          </ul>
          <p v-if="!revisions.length && !revisionsLoading" class="muted small">还没有历史版本。</p>
        </template>
      </aside>

      <aside v-if="recycleOpen" class="side-panel">
        <div class="side-head">
          <strong>回收站</strong>
          <button class="btn ghost small" @click="recycleOpen = false">关闭</button>
        </div>
        <ul v-if="recycleEntries.length" class="revision-list">
          <li v-for="entry in recycleEntries" :key="entry.id">
            <div class="revision-main static">
              <span class="serif">{{ entry.title }}</span>
              <span class="muted tiny">删除于 {{ formatDateTime(entry.deletedAt) }}</span>
              <span class="muted tiny">保留至 {{ formatDateTime(entry.purgeAt) }}</span>
            </div>
            <button class="btn small" :disabled="!entry.restorable" @click="restoreRecycleEntry(entry)">恢复</button>
          </li>
        </ul>
        <p v-else class="muted small">回收站为空。删除章节会保留 30 天。</p>
      </aside>
    </div>

    <div v-if="conflictState" class="modal-backdrop">
      <section
        ref="conflictDialog"
        class="modal card conflict-modal"
        role="dialog"
        aria-modal="true"
        aria-label="版本冲突处理"
        tabindex="-1"
        @keydown="handleConflictModalKeydown"
      >
        <header>
          <h2 class="serif">正文已在别处更新</h2>
          <p class="muted">本地内容没有被覆盖。请选择采用服务端、保留本地，或手工合并。</p>
        </header>
        <div class="conflict-grid">
          <div><h3>共同基线</h3><pre>{{ canonicalAsText(conflictState.base) }}</pre></div>
          <div><h3>服务端当前</h3><pre>{{ canonicalAsText(conflictState.server) }}</pre></div>
          <div><h3>本地版本</h3><pre>{{ canonicalAsText(conflictState.local) }}</pre></div>
        </div>
        <label class="field">
          <span>手工合并（保存为新的正文版本）</span>
          <textarea ref="mergeTextarea" v-model="mergeText" class="textarea" rows="8" />
        </label>
        <div class="modal-actions">
          <button class="btn" :disabled="resolvingConflict" @click="adoptServer">采用服务端</button>
          <button class="btn" :disabled="resolvingConflict" @click="keepLocalConflict">保留本地</button>
          <button class="btn primary" :disabled="resolvingConflict" @click="saveManualMerge">保存手工合并</button>
        </div>
        <p v-if="errorMessage" class="alert">{{ errorMessage }}</p>
      </section>
    </div>

    <div v-if="deletePreview" class="modal-backdrop" @click.self="closeDeletePreview">
      <section
        ref="deleteDialog"
        class="modal card delete-modal"
        role="dialog"
        aria-modal="true"
        aria-label="删除章节预览"
        tabindex="-1"
        @keydown="handleDeleteModalKeydown"
      >
        <h2 class="serif">删除章节影响预览</h2>
        <p class="muted">章节会进入回收站并保留 30 天。阶段 A 中事件与伏笔影响暂不计算。</p>
        <ul class="preview-list">
          <li v-for="change in deletePreview.changes" :key="change.objectId">
            {{ change.kind }} · {{ change.objectType }}
          </li>
          <li
            v-for="issue in deletePreview.issues"
            :key="issue.code + issue.message"
            :class="issue.severity"
          >
            {{ issue.severity }}: {{ issue.message }}
          </li>
        </ul>
        <p v-if="deletePreview.status !== 'READY'" class="alert">预览未就绪或存在阻断问题，不能删除。</p>
        <div class="modal-actions">
          <button ref="deleteCancelButton" class="btn ghost" type="button" @click="closeDeletePreview">取消</button>
          <button
            class="btn danger"
            :disabled="deleting || deletePreview.status !== 'READY'"
            @click="confirmDelete"
          >
            确认删除
          </button>
        </div>
      </section>
    </div>
  </div>
</template>

<style scoped>
.editor-shell {
  height: 100%;
  min-height: 0;
  display: flex;
  flex-direction: column;
  position: relative;
}
.editor-bar {
  min-height: 48px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-2);
  padding: 6px var(--space-2);
  border-bottom: 1px solid var(--rule-2);
  background: var(--paper-2);
}
.title-area,
.bar-actions {
  display: flex;
  align-items: center;
  gap: var(--space-1);
  min-width: 0;
}
.chapter-title {
  width: min(360px, 36vw);
  border: 1px solid transparent;
  border-radius: 7px;
  background: transparent;
  color: var(--ink);
  font: inherit;
  font-size: 17px;
  font-weight: 600;
  padding: 4px 7px;
}
.chapter-title:focus {
  border-color: var(--rule);
  outline: none;
  background: var(--paper-2);
}
.tag .dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: currentColor;
}
.small { font-size: 12px; }
.tiny { font-size: 11px; }
.editor-alert { margin: 0; border-radius: 0; }
.offline-banner {
  margin: 0;
  padding: 7px var(--space-2);
  color: var(--warning);
  background: var(--warning-bg);
  font-size: 12.5px;
}
.editor-grid {
  min-height: 0;
  flex: 1;
  display: grid;
  grid-template-columns: 228px minmax(0, 1fr);
}
.editor-grid.with-panel {
  grid-template-columns: 210px minmax(0, 1fr) 320px;
}
.chapter-rail {
  min-height: 0;
  overflow: auto;
  padding: var(--space-1);
  border-right: 1px solid var(--rule-2);
  background: var(--paper-2);
}
.rail-header,
.side-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-1);
  margin-bottom: var(--space-1);
}
.new-chapter {
  display: flex;
  gap: 5px;
  margin-bottom: var(--space-1);
}
.new-chapter .input {
  min-width: 0;
  width: 100%;
  height: 32px;
  font-size: 12.5px;
}
.chapter-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 2px;
}
.chapter-link {
  width: 100%;
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 1px;
  border: 0;
  border-radius: 7px;
  padding: 7px 8px;
  background: transparent;
  text-align: left;
}
.chapter-link:hover { background: var(--paper-3); }
.chapter-link.active {
  background: var(--primary-bg);
  color: var(--primary);
}
.chapter-name {
  max-width: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.rail-empty { padding: var(--space-1); }
.writing-area {
  min-width: 0;
  min-height: 0;
  overflow: auto;
  display: flex;
  flex-direction: column;
}
.loading { padding: var(--space-3); }
.empty-state {
  margin: var(--space-3) auto;
  padding: var(--space-3);
  width: min(640px, calc(100% - 48px));
}
.empty-state h2 { margin: 0 0 8px; }
.format-bar {
  position: sticky;
  top: 0;
  z-index: 2;
  min-height: 40px;
  display: flex;
  align-items: center;
  gap: 2px;
  padding: 5px var(--space-2);
  border-bottom: 1px solid var(--rule-2);
  background: color-mix(in srgb, var(--paper-2) 92%, transparent);
  backdrop-filter: blur(8px);
  flex-wrap: wrap;
}
.format-btn {
  height: 28px;
  min-width: 28px;
  padding: 0 7px;
  border: 0;
  border-radius: 6px;
  background: transparent;
  color: var(--ink-2);
  font-size: 12px;
}
.format-btn:hover,
.format-btn.active { background: var(--paper-3); color: var(--ink); }
.format-btn.bold { font-weight: 700; }
.format-btn.italic { font-style: italic; }
.format-btn.strike { text-decoration: line-through; }
.divider { width: 1px; height: 18px; background: var(--rule); margin: 0 4px; }
.paper {
  width: min(820px, calc(100% - 48px));
  margin: 0 auto;
  padding: 46px 16px 120px;
}
.document-title {
  margin: 0 0 28px;
  padding-bottom: 14px;
  border-bottom: 1px solid var(--rule-2);
  font-size: 27px;
  font-weight: 600;
}
.paper :deep(.tiptap) {
  min-height: 52vh;
  outline: none;
  font-family: var(--serif);
  font-size: 17px;
  line-height: 1.95;
}
.paper :deep(.tiptap p) { margin: 0 0 0.85em; }
.paper :deep(.tiptap h1),
.paper :deep(.tiptap h2),
.paper :deep(.tiptap h3) { line-height: 1.45; margin: 1.3em 0 0.55em; }
.paper :deep(.tiptap blockquote) {
  margin: 1em 0;
  padding-left: 16px;
  border-left: 3px solid var(--primary);
  color: var(--ink-2);
}
.paper :deep(.tiptap pre) {
  padding: 12px;
  border-radius: 8px;
  background: #1f2937;
  color: #e5e7eb;
  font-family: var(--mono);
  font-size: 13px;
  white-space: pre-wrap;
}
.paper :deep(.tiptap code) {
  padding: 1px 4px;
  border-radius: 4px;
  background: var(--paper-3);
  font-family: var(--mono);
  font-size: 0.88em;
}
.paper :deep(.tiptap hr) { border: 0; border-top: 1px solid var(--rule); margin: 2em 0; }
.side-panel {
  min-height: 0;
  overflow: auto;
  padding: var(--space-2);
  border-left: 1px solid var(--rule-2);
  background: var(--paper-2);
}
.revision-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 6px;
}
.revision-list li {
  display: flex;
  align-items: center;
  gap: 5px;
  border-bottom: 1px solid var(--rule-2);
  padding-bottom: 6px;
}
.revision-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 3px;
  border: 0;
  background: transparent;
  text-align: left;
  font-size: 12.5px;
}
.revision-main.static { padding: 5px 0; }
.revision-text {
  max-height: 42vh;
  overflow: auto;
  white-space: pre-wrap;
  padding: 10px;
  border-radius: 8px;
  background: var(--paper-3);
  font-family: var(--serif);
  font-size: 13px;
  line-height: 1.7;
}
.modal-backdrop {
  position: fixed;
  inset: 0;
  z-index: 50;
  display: grid;
  place-items: center;
  padding: var(--space-2);
  background: rgba(15, 23, 42, 0.45);
}
.modal {
  width: min(980px, 100%);
  max-height: calc(100vh - 32px);
  overflow: auto;
  padding: var(--space-3);
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
}
.modal h2 { margin: 0 0 6px; }
.conflict-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: var(--space-1);
}
.conflict-grid h3 { margin: 0 0 5px; font-size: 13px; color: var(--ink-2); }
.conflict-grid pre,
.revision-detail pre {
  min-height: 150px;
  max-height: 30vh;
  overflow: auto;
  margin: 0;
  padding: 10px;
  border: 1px solid var(--rule-2);
  border-radius: 8px;
  background: var(--paper-3);
  white-space: pre-wrap;
  font-family: var(--serif);
  font-size: 12.5px;
  line-height: 1.7;
}
.textarea {
  padding: 10px 12px;
  border: 1px solid var(--rule);
  border-radius: 8px;
  background: var(--paper-2);
  color: var(--ink);
  font: inherit;
  resize: vertical;
  outline: none;
}
.textarea:focus {
  border-color: var(--primary);
  box-shadow: 0 0 0 3px var(--focus-ring);
}
.modal-actions { display: flex; justify-content: flex-end; gap: var(--space-1); flex-wrap: wrap; }
.preview-list { margin: 0; padding-left: 20px; display: flex; flex-direction: column; gap: 5px; }
.preview-list .blocking { color: var(--danger); }
.delete-modal { width: min(620px, 100%); }
@media (max-width: 1080px) {
  .editor-grid.with-panel { grid-template-columns: 200px minmax(0, 1fr); }
  .side-panel { grid-column: 1 / -1; border-left: 0; border-top: 1px solid var(--rule-2); max-height: 340px; }
}
@media (max-width: 760px) {
  .editor-bar { align-items: flex-start; flex-direction: column; }
  .editor-grid,
  .editor-grid.with-panel { grid-template-columns: 1fr; }
  .chapter-rail { max-height: 220px; border-right: 0; border-bottom: 1px solid var(--rule-2); }
  .paper { width: calc(100% - 24px); padding-top: 28px; }
  .conflict-grid { grid-template-columns: 1fr; }
}
</style>

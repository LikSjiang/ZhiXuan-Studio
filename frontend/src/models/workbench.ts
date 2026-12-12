import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { ApiError } from '@/services/api-error'
import { downloadDraft, getLatestConflictDraft, saveConflictDraft } from '@/services/draft-storage'
import { workbenchService } from '@/services/workbench.service'
import type {
  ConflictDraft,
  ConflictState,
  ProjectSummary,
  SaveState,
  WorkbenchDocument,
  MasterOutline,
} from '@/typings/workbench'

const AUTOSAVE_DELAY = 800

function clone<T>(value: T): T {
  return JSON.parse(JSON.stringify(value)) as T
}

function sameDocument(left: WorkbenchDocument, right: WorkbenchDocument): boolean {
  return JSON.stringify(left) === JSON.stringify(right)
}

function currentRevisionFrom(details: ApiError['details'], fallback: number): number {
  if (details && !Array.isArray(details) && typeof details === 'object') {
    const value = (details as Record<string, unknown>).currentRevision
    if (typeof value === 'number' && Number.isFinite(value)) return value
  }
  return fallback
}

export const useWorkbenchStore = defineStore('workbench-v2', () => {
  const project = ref<ProjectSummary | null>(null)
  const document = ref<WorkbenchDocument | null>(null)
  const revision = ref(0)
  const updatedAt = ref<string | null>(null)
  const loading = ref(false)
  const loadError = ref('')
  const dirty = ref(false)
  const saveState = ref<SaveState>('idle')
  const saveError = ref('')
  const conflict = ref<ConflictState | null>(null)
  const conflictDraft = ref<ConflictDraft | null>(null)

  let timer: ReturnType<typeof setTimeout> | null = null
  let inFlight = false
  let queued = false

  const hasConflict = computed(() => conflict.value !== null && saveState.value === 'conflict')

  function clearTimer() {
    if (timer !== null) {
      clearTimeout(timer)
      timer = null
    }
  }

  async function load(projectId: string) {
    clearTimer()
    loading.value = true
    loadError.value = ''
    saveError.value = ''
    project.value = null
    document.value = null
    revision.value = 0
    updatedAt.value = null
    conflict.value = null
    conflictDraft.value = null
    saveState.value = 'idle'
    dirty.value = false
    try {
      const [projectResult, documentResult] = await Promise.all([
        workbenchService.getProject(projectId),
        workbenchService.getDocument(projectId),
      ])
      project.value = projectResult
      document.value = documentResult.document
      revision.value = documentResult.revision
      updatedAt.value = documentResult.updatedAt
      saveState.value = 'saved'
    } catch (caught) {
      loadError.value = caught instanceof Error ? caught.message : '工作台加载失败'
      throw caught
    } finally {
      loading.value = false
    }
  }

  function mutateDocument(mutator: (value: WorkbenchDocument) => void): boolean {
    if (!document.value || saveState.value === 'conflict') return false
    mutator(document.value)
    scheduleSave()
    return true
  }
  function updateMasterField(field: keyof MasterOutline, value: string) {
    if (!document.value) return
    document.value.master[field] = value
    scheduleSave()
  }

  function scheduleSave() {
    if (!document.value || !project.value || saveState.value === 'conflict') return
    dirty.value = true
    saveState.value = 'pending'
    saveError.value = ''
    clearTimer()
    timer = setTimeout(() => {
      timer = null
      void saveNow()
    }, AUTOSAVE_DELAY)
  }

  async function saveNow() {
    if (!project.value || !document.value || saveState.value === 'conflict') return
    if (inFlight) {
      queued = true
      return
    }
    clearTimer()
    inFlight = true
    queued = false
    saveState.value = 'saving'
    saveError.value = ''

    const snapshot = clone(document.value)
    const baseRevision = revision.value
    try {
      const saved = await workbenchService.saveDocument(project.value.id, {
        baseRevision,
        document: snapshot,
      })
      revision.value = saved.revision
      updatedAt.value = saved.updatedAt
      project.value = {
        ...project.value,
        revision: saved.revision,
        updatedAt: saved.updatedAt,
      }
      const changedDuringSave = queued || !sameDocument(snapshot, document.value)
      dirty.value = changedDuringSave
      saveState.value = changedDuringSave ? 'pending' : 'saved'
    } catch (caught) {
      if (caught instanceof ApiError && caught.code === 'VERSION_CONFLICT') {
        const savedAt = new Date().toISOString()
        const draft: ConflictDraft = {
          id: `${project.value.id}:${savedAt}`,
          projectId: project.value.id,
          projectTitle: project.value.title,
          baseRevision,
          document: clone(document.value),
          savedAt,
        }
        conflictDraft.value = draft
        try {
          await saveConflictDraft(draft)
        } catch {
          // Keep the in-memory draft so the conflict dialog can still download it.
        }
        conflict.value = {
          localRevision: baseRevision,
          serverRevision: currentRevisionFrom(caught.details, revision.value),
          savedAt,
        }
        dirty.value = true
        saveState.value = 'conflict'
        saveError.value = '服务器上已有更新版本，本地修改已保存为冲突草稿。'
      } else {
        dirty.value = true
        saveState.value = 'error'
        saveError.value = caught instanceof Error ? caught.message : '保存失败'
      }
    } finally {
      inFlight = false
    }

    if (saveState.value === 'pending') {
      clearTimer()
      await saveNow()
    } else if (queued && saveState.value !== 'conflict' && saveState.value !== 'error') {
      queued = false
      await saveNow()
    }
  }

  async function reloadServerVersion() {
    if (!project.value) return
    await load(project.value.id)
    conflict.value = null
    dirty.value = false
    saveState.value = 'saved'
  }

  async function exportConflictDraft() {
    if (!project.value) return
    const draft = conflictDraft.value ?? (await getLatestConflictDraft(project.value.id))
    if (draft) downloadDraft(draft)
  }

  function retrySave() {
    if (saveState.value === 'error') {
      void saveNow()
    }
  }

  async function flush() {
    if (dirty.value && saveState.value !== 'conflict') {
      await saveNow()
    }
  }

  function dispose() {
    clearTimer()
  }

  return {
    project,
    document,
    revision,
    updatedAt,
    loading,
    loadError,
    dirty,
    saveState,
    saveError,
    conflict,
    conflictDraft,
    hasConflict,
    load,
    mutateDocument,
    updateMasterField,
    saveNow,
    retrySave,
    reloadServerVersion,
    exportConflictDraft,
    flush,
    dispose,
  }
})

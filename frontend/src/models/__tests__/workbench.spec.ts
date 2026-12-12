import { beforeEach, afterEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { ApiError } from '@/services/api-error'
import { useWorkbenchStore } from '../workbench'
import type { ProjectSummary, WorkbenchDocument } from '@/typings/workbench'

const serviceMocks = vi.hoisted(() => ({
  getProject: vi.fn(),
  getDocument: vi.fn(),
  saveDocument: vi.fn(),
}))

vi.mock('@/services/workbench.service', () => ({
  workbenchService: serviceMocks,
}))

const project: ProjectSummary = {
  id: '11111111-1111-1111-1111-111111111111',
  workspaceId: '22222222-2222-2222-2222-222222222222',
  title: '霜刃问天录',
  authorName: '作者',
  status: 'active',
  revision: 1,
  schemaVersion: 1,
  createdAt: '2026-12-12T00:00:00Z',
  updatedAt: '2026-12-12T00:00:00Z',
}

function document(): WorkbenchDocument {
  return {
    meta: { schemaVersion: 1 },
    master: {
      logline: '',
      coreConflict: '',
      theme: '',
      ending: '',
      powerCurve: '',
    },
    world: [],
    powerSystem: {
      mainLine: { name: '境界体系', levels: [] },
      branches: [],
      resources: [],
    },
    characters: [],
    factions: [],
    locations: [],
    maps: [],
    eras: [],
    timeline: [],
    outline: { volumes: [] },
    foreshadowing: [],
    glossary: [],
    inbox: [],
    settings: {
      automaticChecks: true,
      rules: {},
      thresholds: {
        foreshadowOverdueChapters: 30,
        characterAbsenceChapters: 40,
      },
    },
  }
}

async function flushPromises() {
  await Promise.resolve()
  await Promise.resolve()
}

describe('workbench store', () => {
  beforeEach(async () => {
    setActivePinia(createPinia())
    vi.useFakeTimers()
    localStorage.clear()
    serviceMocks.getProject.mockReset().mockResolvedValue(project)
    serviceMocks.getDocument.mockReset().mockResolvedValue({
      projectId: project.id,
      revision: 1,
      schemaVersion: 1,
      document: document(),
      updatedAt: project.updatedAt,
    })
    serviceMocks.saveDocument.mockReset().mockResolvedValue({
      projectId: project.id,
      revision: 2,
      updatedAt: '2026-12-12T00:00:02Z',
    })
  })

  afterEach(() => {
    vi.useRealTimers()
  })

  it('loads the project document and updates save state', async () => {
    const store = useWorkbenchStore()
    await store.load(project.id)

    expect(store.project?.title).toBe('霜刃问天录')
    expect(store.revision).toBe(1)
    expect(store.saveState).toBe('saved')
  })

  it('debounces master changes and saves with baseRevision', async () => {
    const store = useWorkbenchStore()
    await store.load(project.id)

    store.updateMasterField('logline', '一个少年在灵潮末世寻找九剑。')
    expect(store.saveState).toBe('pending')
    expect(store.dirty).toBe(true)

    await vi.advanceTimersByTimeAsync(800)
    await flushPromises()

    expect(serviceMocks.saveDocument).toHaveBeenCalledWith(
      project.id,
      expect.objectContaining({
        baseRevision: 1,
        document: expect.objectContaining({
          master: expect.objectContaining({
            logline: '一个少年在灵潮末世寻找九剑。',
          }),
        }),
      }),
    )
    expect(store.revision).toBe(2)
    expect(store.saveState).toBe('saved')
    expect(store.dirty).toBe(false)
  })

  it('stores a conflict draft and exposes the server revision on 409', async () => {
    const store = useWorkbenchStore()
    await store.load(project.id)
    serviceMocks.saveDocument.mockRejectedValueOnce(
      new ApiError(409, 'VERSION_CONFLICT', 'Document revision conflict', 'req-1', {
        currentRevision: 5,
      }),
    )

    store.updateMasterField('logline', '本地冲突版本')
    await store.saveNow()

    expect(store.saveState).toBe('conflict')
    expect(store.hasConflict).toBe(true)
    expect(store.conflict?.localRevision).toBe(1)
    expect(store.conflict?.serverRevision).toBe(5)
    expect(localStorage.getItem('zhixuan:conflict-drafts')).toContain('本地冲突版本')
    store.dispose()
  })
})

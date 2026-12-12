export type ProjectStatus = 'active' | 'archived'
export type ProjectTemplate = 'fantasy_default' | 'blank'

export interface ProjectSummary {
  id: string
  workspaceId: string
  title: string
  authorName: string
  status: ProjectStatus
  revision: number
  schemaVersion: number
  createdAt: string
  updatedAt: string
}

export interface ProjectListResponse {
  items: ProjectSummary[]
}

export interface CreateProjectPayload {
  title: string
  authorName: string
  template: ProjectTemplate
}

export interface MasterOutline {
  logline: string
  coreConflict: string
  theme: string
  ending: string
  powerCurve: string
}

export type WorkbenchEntity = Record<string, unknown> & {
  id?: string
  name?: string
  title?: string
}

export interface WorkbenchDocument {
  meta: {
    schemaVersion: number
  }
  master: MasterOutline
  world: WorkbenchEntity[]
  powerSystem: {
    mainLine: {
      name: string
      levels: WorkbenchEntity[]
    }
    branches: WorkbenchEntity[]
    resources: WorkbenchEntity[]
  }
  characters: WorkbenchEntity[]
  factions: WorkbenchEntity[]
  locations: WorkbenchEntity[]
  maps: WorkbenchEntity[]
  eras: WorkbenchEntity[]
  timeline: WorkbenchEntity[]
  outline: {
    volumes: WorkbenchEntity[]
  }
  foreshadowing: WorkbenchEntity[]
  glossary: WorkbenchEntity[]
  inbox: WorkbenchEntity[]
  settings: {
    automaticChecks: boolean
    rules: Record<string, boolean>
    thresholds: {
      foreshadowOverdueChapters: number
      characterAbsenceChapters: number
    }
  }
  [key: string]: unknown
}

export interface WorkbenchDocumentEnvelope {
  projectId: string
  revision: number
  schemaVersion: number
  document: WorkbenchDocument
  updatedAt: string
}

export interface SaveWorkbenchDocumentPayload {
  baseRevision: number
  document: WorkbenchDocument
}

export interface SaveWorkbenchDocumentResponse {
  projectId: string
  revision: number
  updatedAt: string
}

export type WorkbenchSectionKey =
  | 'master'
  | 'world'
  | 'power'
  | 'characters'
  | 'factions'
  | 'locations'
  | 'map'
  | 'outline'
  | 'foreshadow'
  | 'timeline'
  | 'glossary'
  | 'inbox'
  | 'checks'
  | 'settings'

export type SaveState = 'idle' | 'pending' | 'saving' | 'saved' | 'error' | 'conflict'

export interface ConflictState {
  localRevision: number
  serverRevision: number
  savedAt: string
}

export interface ConflictDraft {
  id: string
  projectId: string
  projectTitle: string
  baseRevision: number
  document: WorkbenchDocument
  savedAt: string
}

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

export interface WorldRule extends WorkbenchEntity {
  id: string
  title: string
  category: string
  content: string
  tags: string[]
}

export interface PowerLevel extends WorkbenchEntity {
  id: string
  order: number
  name: string
  subStages: string[]
  lifespan: string
  signature: string
  bottleneck: string
  rarity: string
}

export interface PowerBranch extends WorkbenchEntity {
  id: string
  name: string
  mapping: string
}

export interface PowerResource extends WorkbenchEntity {
  id: string
  category: string
  tiers: string[]
  note: string
}

export interface PowerTrackEntry {
  chapterId: string
  levelId: string
  note: string
}

export interface CharacterRelation {
  targetId: string
  type: string
  intensity: number
  note: string
}

export interface Character extends WorkbenchEntity {
  id: string
  name: string
  aliases: string[]
  role: string
  factionId: string | null
  originPlaceId: string | null
  appearance: string
  personality: string
  goal: string
  secret: string
  powerTrack: PowerTrackEntry[]
  relations: CharacterRelation[]
  firstChapterId: string | null
  status: string
  tags: string[]
  notes: string
}

export interface Faction extends WorkbenchEntity {
  id: string
  name: string
  type: string
  tier: string
  leaderId: string | null
  seatPlaceId: string | null
  territoryPolygonId: string | null
  creed: string
  resources: string[]
  enemyIds: string[]
  notes: string
}

export interface LocationEntity extends WorkbenchEntity {
  id: string
  name: string
  type: string
  parentId: string | null
  mapId: string | null
  childMapId: string | null
  layerId: string | null
  x: number | null
  y: number | null
  scaleHint: string
  desc: string
  ownerFactionId: string | null
  eraIds: string[]
  revealChapterId: string | null
}

export interface MapLayer {
  id: string
  name: string
  visible: boolean
  locked: boolean
}

export interface MapPolygon {
  id: string
  layerId: string
  factionId?: string | null
  eraId?: string | null
  points?: unknown
}

export interface MapBackground {
  mode: 'generated' | 'image' | 'blank'
  assetId: string | null
}

export interface MapScale {
  width: number
  unit: 'li' | 'light_year' | 'ten_thousand_light_years'
}

export interface MapPath {
  id: string
  kind: 'trade' | 'spirit_vein' | 'march' | 'teleport' | 'ascension'
  from: string
  to: string
  waypoints: Array<[number, number]>
  layerId?: string | null
  eraId?: string | null
}

export interface WorkbenchMap extends WorkbenchEntity {
  id: string
  name: string
  parentId: string | null
  background: MapBackground
  scale: MapScale
  presentation3d?: {
    mode: 'auto' | 'globe' | 'star_disk' | 'star_sea' | 'disabled'
  }
  layers: MapLayer[]
  markers: string[]
  polygons: MapPolygon[]
  paths: MapPath[]
}

export interface OutlineChapter {
  id: string
  order: number
  title: string
  summary: string
  beats: string[]
  povCharacterId: string | null
  locationIds: string[]
  characterIds: string[]
  foreshadowingIds: string[]
  status: 'pending' | 'writing' | 'written' | 'revise'
  wordCount: number
  conflictLevel: number
  notes: string
}

export interface OutlineArc {
  id: string
  order: number
  title: string
  goal: string
  maxPowerLevelId: string | null
  chapters: OutlineChapter[]
}

export interface OutlineVolume {
  id: string
  order: number
  title: string
  goal: string
  antagonistId: string | null
  climax: string
  wordTarget: number
  arcs: OutlineArc[]
}

export interface EraEntity extends WorkbenchEntity {
  id: string
  name: string
  order: number
  span: string
  summary: string
}

export type ForeshadowingStatus = 'planted' | 'advanced' | 'paid_off' | 'abandoned'
export type ForeshadowingImportance = 'main' | 'sub' | 'ambient'

export interface Foreshadowing extends WorkbenchEntity {
  id: string
  title: string
  plantedChapterId: string | null
  advancedChapterIds: string[]
  plannedPayoffChapterId: string | null
  payoffChapterId: string | null
  status: ForeshadowingStatus
  importance: ForeshadowingImportance
  note: string
}

export interface TimelineEvent extends WorkbenchEntity {
  id: string
  title: string
  eraId: string | null
  storyTime: string
  desc: string
  relatedIds: string[]
  revealedInChapterId: string | null
  occursChapterId: string | null
}

export type ConsistencyIssueRule =
  | 'REFERENCE_INTEGRITY'
  | 'FORBIDDEN_VARIANT'
  | 'POWER_LEVEL_OVER_LIMIT'
  | 'POWER_LEVEL_REGRESSION'
  | 'TIMELINE_CONFLICT'
  | 'FORESHADOW_OVERDUE'
  | 'GEOGRAPHY_CONFLICT'
  | 'CHARACTER_ABSENCE'
  | 'FACTION_ISOLATION'

export interface ConsistencyIssue {
  rule: ConsistencyIssueRule
  severity: 'error' | 'warning'
  message: string
  entityType: string | null
  entityId: string | null
  chapterId: string | null
  path: string | null
}

export interface ConsistencyCheckRequest {
  document?: WorkbenchDocument
}

export interface ConsistencyCheckResponse {
  checkedAt: string
  revision: number
  issues: ConsistencyIssue[]
  errorCount: number
  warningCount: number
}

export type SnapshotReason = 'manual' | 'auto' | 'pre_restore' | 'pre_import'

export interface SnapshotSummary {
  id: string
  projectId: string
  projectRevision: number
  reason: SnapshotReason
  label: string
  byteSize: number
  createdAt: string
}

export interface SnapshotList {
  items: SnapshotSummary[]
}

export interface SnapshotDetail extends SnapshotSummary {
  document: WorkbenchDocument
}

export interface CreateSnapshotRequest {
  label?: string
}

export interface RestoreSnapshotRequest {
  baseRevision: number
}

export interface BackupProject {
  title: string
  authorName: string
}

export interface WorkbenchBackup {
  format: 'zhixuan-workbench-backup'
  formatVersion: 1
  exportedAt: string
  project: BackupProject
  digestSha256: string
  document: WorkbenchDocument
}

export interface ImportWarning {
  code: string
  message: string
  path: string | null
}

export interface EntityCounts {
  world: number
  powerLevels: number
  characters: number
  factions: number
  locations: number
  chapters: number
  foreshadowing: number
  glossary: number
}

export interface ImportPreview {
  valid: boolean
  sourceFormatVersion: number
  sourceDigest: string
  counts: EntityCounts
  warnings: ImportWarning[]
}

export interface DownloadedFile {
  blob: Blob
  filename: string
  contentType: string
}

export interface WorkbenchDocument {
  meta: {
    schemaVersion: number
  }
  master: MasterOutline
  world: WorldRule[]
  powerSystem: {
    mainLine: {
      name: string
      levels: PowerLevel[]
    }
    branches: PowerBranch[]
    resources: PowerResource[]
  }
  characters: Character[]
  factions: Faction[]
  locations: LocationEntity[]
  maps: WorkbenchMap[]
  eras: EraEntity[]
  timeline: TimelineEvent[]
  outline: {
    volumes: OutlineVolume[]
  }
  foreshadowing: Foreshadowing[]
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
  | 'backup'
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

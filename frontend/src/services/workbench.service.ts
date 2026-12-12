import { httpV2 } from './http'
import type {
  ConsistencyCheckRequest,
  ConsistencyCheckResponse,
  CreateProjectPayload,
  CreateSnapshotRequest,
  DownloadedFile,
  ImportPreview,
  ProjectListResponse,
  ProjectSummary,
  RestoreSnapshotRequest,
  SaveWorkbenchDocumentPayload,
  SaveWorkbenchDocumentResponse,
  SnapshotDetail,
  SnapshotList,
  SnapshotSummary,
  WorkbenchBackup,
  WorkbenchDocumentEnvelope,
} from '@/typings/workbench'

export const workbenchService = {
  listProjects: (includeArchived = false) =>
    httpV2.get<ProjectListResponse>(`/projects?includeArchived=${includeArchived}`),
  createProject: (payload: CreateProjectPayload) => httpV2.post<ProjectSummary>('/projects', payload),
  getProject: (projectId: string) => httpV2.get<ProjectSummary>(`/projects/${projectId}`),
  getDocument: (projectId: string) =>
    httpV2.get<WorkbenchDocumentEnvelope>(`/projects/${projectId}/document`),
  saveDocument: (projectId: string, payload: SaveWorkbenchDocumentPayload) =>
    httpV2.put<SaveWorkbenchDocumentResponse>(`/projects/${projectId}/document`, payload),
  runConsistencyChecks: (projectId: string, payload?: ConsistencyCheckRequest) =>
    httpV2.post<ConsistencyCheckResponse>(`/projects/${projectId}/consistency-checks`, payload),
  listSnapshots: (projectId: string, limit = 50, reason?: string) =>
    httpV2.get<SnapshotList>(
      `/projects/${projectId}/snapshots?limit=${limit}${reason ? `&reason=${reason}` : ''}`,
    ),
  createSnapshot: (projectId: string, payload: CreateSnapshotRequest = {}) =>
    httpV2.post<SnapshotSummary>(`/projects/${projectId}/snapshots`, payload),
  getSnapshot: (projectId: string, snapshotId: string) =>
    httpV2.get<SnapshotDetail>(`/projects/${projectId}/snapshots/${snapshotId}`),
  restoreSnapshot: (projectId: string, snapshotId: string, payload: RestoreSnapshotRequest) =>
    httpV2.post<SaveWorkbenchDocumentResponse>(
      `/projects/${projectId}/snapshots/${snapshotId}/restore`,
      payload,
    ),
  downloadJson: (projectId: string): Promise<DownloadedFile> =>
    httpV2.download(`/projects/${projectId}/exports/json`),
  downloadMarkdown: (projectId: string): Promise<DownloadedFile> =>
    httpV2.download(`/projects/${projectId}/exports/markdown`),
  downloadOutlineCsv: (projectId: string): Promise<DownloadedFile> =>
    httpV2.download(`/projects/${projectId}/exports/outline.csv`),
  downloadChapterPack: (
    projectId: string,
    chapterId: string,
    format: 'txt' | 'markdown',
  ): Promise<DownloadedFile> =>
    httpV2.download(
      `/projects/${projectId}/exports/chapter-packs/${encodeURIComponent(chapterId)}?format=${format}`,
    ),
  previewImport: (backup: WorkbenchBackup) =>
    httpV2.post<ImportPreview>('/project-imports/preview', backup),
  importProject: (backup: WorkbenchBackup) => httpV2.post<ProjectSummary>('/project-imports', backup),
}

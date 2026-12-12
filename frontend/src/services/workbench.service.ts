import { httpV2 } from './http'
import type {
  CreateProjectPayload,
  ProjectListResponse,
  ProjectSummary,
  SaveWorkbenchDocumentPayload,
  SaveWorkbenchDocumentResponse,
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
}

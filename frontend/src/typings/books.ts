export interface BookSummary {
  id: string
  workspaceId: string
  title: string
  status: 'active' | 'archived'
  version: number
  timelineRevision: number
  chapterCount: number
  wordCount: number
  updatedAt: string
}

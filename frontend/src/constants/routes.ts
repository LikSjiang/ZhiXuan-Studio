export const ROUTE_NAMES = {
  login: 'login',
  projects: 'projects',
  workspace: 'workspace',
  books: 'books',
  editor: 'editor',
  timeline: 'timeline',
  offline: 'offline',
  ai: 'ai',
  backup: 'backup',
  devices: 'devices',
} as const

export type RouteName = (typeof ROUTE_NAMES)[keyof typeof ROUTE_NAMES]

export type WorkspaceNavRouteName = Extract<
  RouteName,
  'editor' | 'timeline' | 'offline' | 'ai' | 'backup'
>

export interface WorkspaceNavItem {
  name: WorkspaceNavRouteName
  label: string
  icon: string
}

export const WORKSPACE_NAV_ITEMS: readonly WorkspaceNavItem[] = [
  { name: ROUTE_NAMES.editor, label: '正文', icon: '✎' },
  { name: ROUTE_NAMES.timeline, label: '时间线', icon: '◷' },
  { name: ROUTE_NAMES.offline, label: '离线与同步', icon: '⇅' },
  { name: ROUTE_NAMES.ai, label: 'AI 辅助', icon: '✦' },
  { name: ROUTE_NAMES.backup, label: '备份与恢复', icon: '⛨' },
]

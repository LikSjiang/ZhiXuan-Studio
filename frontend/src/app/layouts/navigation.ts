import { ROUTE_NAMES, type RouteName } from '@/shared/constants/routes'

export type WorkspaceNavRouteName = Extract<
  RouteName,
  'editor' | 'outline' | 'timeline' | 'offline' | 'ai' | 'backup'
>

export interface WorkspaceNavItem {
  name: WorkspaceNavRouteName
  label: string
  icon: string
}

export const WORKSPACE_NAV_ITEMS: readonly WorkspaceNavItem[] = [
  { name: ROUTE_NAMES.editor, label: '正文', icon: '✎' },
  { name: ROUTE_NAMES.outline, label: '大纲', icon: '☰' },
  { name: ROUTE_NAMES.timeline, label: '时间线', icon: '◷' },
  { name: ROUTE_NAMES.offline, label: '离线与同步', icon: '⇅' },
  { name: ROUTE_NAMES.ai, label: 'AI 辅助', icon: '✦' },
  { name: ROUTE_NAMES.backup, label: '备份与恢复', icon: '⛨' },
]

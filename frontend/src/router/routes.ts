import type { RouteRecordRaw } from 'vue-router'
import { ROUTE_NAMES } from '@/constants/routes'

export const routes: readonly RouteRecordRaw[] = [
  {
    path: '/login',
    name: ROUTE_NAMES.login,
    component: () => import('@/pages/login/index.vue'),
    meta: { public: true },
  },
  {
    path: '/',
    redirect: { name: ROUTE_NAMES.projects },
  },
  {
    path: '/projects',
    name: ROUTE_NAMES.projects,
    component: () => import('@/pages/projects-v2/index.vue'),
  },
  {
    path: '/workspace/:projectId/:section?',
    name: ROUTE_NAMES.workspace,
    component: () => import('@/pages/workspace-v2/index.vue'),
  },
  {
    path: '/legacy',
    component: () => import('@/components/layout/WorkspaceLayout.vue'),
    children: [
      {
        path: '',
        name: ROUTE_NAMES.books,
        component: () => import('@/pages/library/index.vue'),
      },
      {
        path: 'books/:bookId/editor',
        name: ROUTE_NAMES.editor,
        component: () => import('@/pages/editor/index.vue'),
      },
      {
        path: 'books/:bookId/timeline',
        name: ROUTE_NAMES.timeline,
        component: () => import('@/pages/timeline/index.vue'),
      },
      {
        path: 'books/:bookId/offline',
        name: ROUTE_NAMES.offline,
        component: () => import('@/pages/offline/index.vue'),
      },
      {
        path: 'books/:bookId/ai',
        name: ROUTE_NAMES.ai,
        component: () => import('@/pages/ai/index.vue'),
      },
      {
        path: 'books/:bookId/backup',
        name: ROUTE_NAMES.backup,
        component: () => import('@/pages/backup/index.vue'),
      },
      {
        path: 'settings/devices',
        name: ROUTE_NAMES.devices,
        component: () => import('@/pages/devices/index.vue'),
      },
    ],
  },
  { path: '/:pathMatch(.*)*', redirect: { name: ROUTE_NAMES.projects } },
]

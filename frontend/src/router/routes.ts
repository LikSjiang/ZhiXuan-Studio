import type { RouteRecordRaw } from 'vue-router'
import { ROUTE_NAMES } from '@/constants/routes'

export const routes: readonly RouteRecordRaw[] = [
  {
    path: '/login',
    name: ROUTE_NAMES.login,
    component: () => import('@/pages/LoginPage.vue'),
    meta: { public: true },
  },
  {
    path: '/',
    component: () => import('@/components/layout/WorkspaceLayout.vue'),
    children: [
      {
        path: '',
        name: ROUTE_NAMES.books,
        component: () => import('@/pages/LibraryPage.vue'),
      },
      {
        path: 'books/:bookId/editor',
        name: ROUTE_NAMES.editor,
        component: () => import('@/pages/EditorPage.vue'),
      },
      {
        path: 'books/:bookId/timeline',
        name: ROUTE_NAMES.timeline,
        component: () => import('@/pages/TimelinePage.vue'),
      },
      {
        path: 'books/:bookId/offline',
        name: ROUTE_NAMES.offline,
        component: () => import('@/pages/OfflinePage.vue'),
      },
      {
        path: 'books/:bookId/ai',
        name: ROUTE_NAMES.ai,
        component: () => import('@/pages/AiPage.vue'),
      },
      {
        path: 'books/:bookId/backup',
        name: ROUTE_NAMES.backup,
        component: () => import('@/pages/BackupPage.vue'),
      },
      {
        path: 'settings/devices',
        name: ROUTE_NAMES.devices,
        component: () => import('@/pages/DevicesPage.vue'),
      },
    ],
  },
  { path: '/:pathMatch(.*)*', redirect: { name: ROUTE_NAMES.books } },
]

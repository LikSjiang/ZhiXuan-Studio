import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router'
import { ROUTE_NAMES } from '@/shared/constants/routes'
import { useAuthGuard } from './guard'

const routes: RouteRecordRaw[] = [
  {
    path: '/login',
    name: ROUTE_NAMES.login,
    component: () => import('@/features/auth/views/LoginView.vue'),
    meta: { public: true },
  },
  {
    path: '/',
    component: () => import('@/app/layouts/WorkspaceLayout.vue'),
    children: [
      {
        path: '',
        name: ROUTE_NAMES.books,
        component: () => import('@/features/books/views/LibraryView.vue'),
      },
      {
        path: 'books/:bookId',
        name: ROUTE_NAMES.bookDetail,
        component: () => import('@/features/books/views/BookDetailView.vue'),
      },
      {
        path: 'books/:bookId/editor',
        name: ROUTE_NAMES.editor,
        component: () => import('@/features/editor/views/EditorView.vue'),
      },
      {
        path: 'books/:bookId/outline',
        name: ROUTE_NAMES.outline,
        component: () => import('@/features/outline/views/OutlineView.vue'),
      },
      {
        path: 'books/:bookId/timeline',
        name: ROUTE_NAMES.timeline,
        component: () => import('@/features/timeline/views/TimelineView.vue'),
      },
      {
        path: 'books/:bookId/offline',
        name: ROUTE_NAMES.offline,
        component: () => import('@/features/offline/views/OfflineView.vue'),
      },
      {
        path: 'books/:bookId/ai',
        name: ROUTE_NAMES.ai,
        component: () => import('@/features/ai/views/AiView.vue'),
      },
      {
        path: 'books/:bookId/backup',
        name: ROUTE_NAMES.backup,
        component: () => import('@/features/backup/views/BackupView.vue'),
      },
      {
        path: 'settings/devices',
        name: ROUTE_NAMES.devices,
        component: () => import('@/features/auth/views/DevicesView.vue'),
      },
    ],
  },
  { path: '/:pathMatch(.*)*', redirect: { name: ROUTE_NAMES.books } },
]

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes,
})

router.beforeEach(useAuthGuard())

export default router

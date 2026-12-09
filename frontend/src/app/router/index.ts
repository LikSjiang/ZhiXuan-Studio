import { createRouter, createWebHistory } from 'vue-router'
import { ApiError } from '@/shared/api/errors'
import { useAuthStore } from '@/features/auth/store'

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes: [
    {
      path: '/login',
      name: 'login',
      component: () => import('@/features/auth/views/LoginView.vue'),
      meta: { public: true },
    },
    {
      path: '/',
      component: () => import('@/app/layouts/WorkspaceLayout.vue'),
      children: [
        {
          path: '',
          name: 'books',
          component: () => import('@/features/books/views/LibraryView.vue'),
        },
        {
          path: 'books/:bookId/editor',
          name: 'editor',
          component: () => import('@/features/editor/views/EditorView.vue'),
        },
        {
          path: 'books/:bookId/timeline',
          name: 'timeline',
          component: () => import('@/features/timeline/views/TimelineView.vue'),
        },
        {
          path: 'books/:bookId/offline',
          name: 'offline',
          component: () => import('@/features/offline/views/OfflineView.vue'),
        },
        {
          path: 'books/:bookId/ai',
          name: 'ai',
          component: () => import('@/features/ai/views/AiView.vue'),
        },
        {
          path: 'books/:bookId/backup',
          name: 'backup',
          component: () => import('@/features/backup/views/BackupView.vue'),
        },
        {
          path: 'settings/devices',
          name: 'devices',
          component: () => import('@/features/auth/views/DevicesView.vue'),
        },
      ],
    },
    { path: '/:pathMatch(.*)*', redirect: { name: 'books' } },
  ],
})

router.beforeEach(async (to) => {
  const auth = useAuthStore()
  if (!auth.ready) {
    try {
      await auth.restore()
    } catch (error) {
      if (!(error instanceof ApiError)) throw error
    }
  }
  if (to.meta.public) {
    return auth.isAuthenticated && to.name === 'login' ? { name: 'books' } : true
  }
  if (!auth.isAuthenticated) {
    return { name: 'login', query: { redirect: to.fullPath } }
  }
  return true
})

export default router

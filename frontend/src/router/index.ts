import { createRouter, createWebHistory } from 'vue-router'
import { ApiError } from '@/api/types'
import { useAuthStore } from '@/stores/auth'

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes: [
    {
      path: '/login',
      name: 'login',
      component: () => import('@/pages/LoginPage.vue'),
      meta: { public: true },
    },
    {
      path: '/',
      component: () => import('@/pages/WorkspacePage.vue'),
      children: [
        {
          path: '',
          name: 'library',
          component: () => import('@/features/library/LibraryView.vue'),
        },
        {
          path: 'books/:bookId/editor',
          name: 'editor',
          component: () => import('@/features/editor/EditorView.vue'),
        },
        {
          path: 'books/:bookId/timeline',
          name: 'timeline',
          component: () => import('@/features/timeline/TimelineView.vue'),
        },
        {
          path: 'books/:bookId/offline',
          name: 'offline',
          component: () => import('@/features/offline/OfflineView.vue'),
        },
        {
          path: 'books/:bookId/ai',
          name: 'ai',
          component: () => import('@/features/ai/AiView.vue'),
        },
        {
          path: 'books/:bookId/backup',
          name: 'backup',
          component: () => import('@/features/backup/BackupView.vue'),
        },
        {
          path: 'settings/devices',
          name: 'devices',
          component: () => import('@/features/settings/DevicesView.vue'),
        },
      ],
    },
    { path: '/:pathMatch(.*)*', redirect: '/' },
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
    return auth.isAuthenticated && to.name === 'login' ? { name: 'library' } : true
  }
  if (!auth.isAuthenticated) {
    return { name: 'login', query: { redirect: to.fullPath } }
  }
  return true
})

export default router

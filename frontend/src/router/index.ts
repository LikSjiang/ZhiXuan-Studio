import { createRouter, createWebHistory } from 'vue-router'
import { useAuthGuard } from '@/hooks/useAuthGuard'
import { routes } from './routes'

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes,
})

router.beforeEach(useAuthGuard())

export default router

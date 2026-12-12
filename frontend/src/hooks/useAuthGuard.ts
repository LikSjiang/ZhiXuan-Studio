import type { NavigationGuard } from 'vue-router'
import { ApiError } from '@/services/api-error'
import { useAuthStore } from '@/models/auth'
import { ROUTE_NAMES } from '@/constants/routes'

export function useAuthGuard(): NavigationGuard {
  return async function authGuard(to) {
    const auth = useAuthStore()
    if (!auth.ready) {
      try {
        await auth.restore()
      } catch (error) {
        if (!(error instanceof ApiError)) throw error
      }
    }
    if (to.meta.public) {
      return auth.isAuthenticated && to.name === ROUTE_NAMES.login
        ? { name: ROUTE_NAMES.projects }
        : true
    }
    if (!auth.isAuthenticated) {
      return { name: ROUTE_NAMES.login, query: { redirect: to.fullPath } }
    }
    return true
  }
}

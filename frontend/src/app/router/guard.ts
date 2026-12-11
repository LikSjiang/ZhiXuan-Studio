import type { NavigationGuard } from 'vue-router'
import { useAuthStore } from '@/features/auth/store'
import { ROUTE_NAMES } from '@/shared/constants/routes'

export function useAuthGuard(): NavigationGuard {
  return async function authGuard(to) {
    const auth = useAuthStore()
    if (!auth.ready) {
      try {
        await auth.restore()
      } catch {
        // A transient restore failure must not trap the author on a blank route.
      }
    }
    if (to.meta.public) {
      return auth.isAuthenticated && to.name === ROUTE_NAMES.login
        ? { name: ROUTE_NAMES.books }
        : true
    }
    if (!auth.isAuthenticated) {
      return { name: ROUTE_NAMES.login, query: { redirect: to.fullPath } }
    }
    return true
  }
}

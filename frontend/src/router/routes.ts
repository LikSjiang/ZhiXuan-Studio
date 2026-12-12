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
    path: '/settings/devices',
    name: ROUTE_NAMES.devices,
    component: () => import('@/pages/settings-v2/devices/index.vue'),
  },
  { path: '/:pathMatch(.*)*', redirect: { name: ROUTE_NAMES.projects } },
]

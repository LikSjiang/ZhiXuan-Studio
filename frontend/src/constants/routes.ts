export const ROUTE_NAMES = {
  login: 'login',
  projects: 'projects',
  workspace: 'workspace',
  devices: 'devices',
} as const

export type RouteName = (typeof ROUTE_NAMES)[keyof typeof ROUTE_NAMES]

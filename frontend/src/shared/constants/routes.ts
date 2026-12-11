export const ROUTE_NAMES = {
  login: 'login',
  books: 'books',
  bookDetail: 'bookDetail',
  editor: 'editor',
  outline: 'outline',
  timeline: 'timeline',
  offline: 'offline',
  ai: 'ai',
  backup: 'backup',
  devices: 'devices',
} as const

export type RouteName = (typeof ROUTE_NAMES)[keyof typeof ROUTE_NAMES]

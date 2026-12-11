import { http } from '@/shared/api/http'
import type { Device, LoginPayload, Session } from './types'

export const authApi = {
  login: (payload: LoginPayload) =>
    http.post<Session>('/auth/login', payload, { idempotencyKey: false }),
  logout: () => http.post<void>('/auth/logout', undefined, { idempotencyKey: false }),
  session: () => http.get<Session>('/auth/session'),
  devices: () => http.get<{ items: Device[] }>('/auth/devices'),
  revokeDevice: (deviceId: string) => http.delete<void>('/auth/devices/' + deviceId),
}

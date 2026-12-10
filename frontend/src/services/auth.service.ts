import { http } from './http'
import type { LoginPayload, Device, Session } from '@/typings/auth'

export const authService = {
  login: (payload: LoginPayload) => http.post<Session>('/auth/login', payload),
  logout: () => http.post<void>('/auth/logout'),
  session: () => http.get<Session>('/auth/session'),
  devices: () => http.get<{ items: Device[] }>('/auth/devices'),
  revokeDevice: (deviceId: string) => http.delete<void>('/auth/devices/' + deviceId),
}

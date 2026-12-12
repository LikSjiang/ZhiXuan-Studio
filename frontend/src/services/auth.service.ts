import { httpV2 } from './http'
import type { LoginPayload, Device, Session } from '@/typings/auth'

export const authService = {
  login: (payload: LoginPayload) => httpV2.post<Session>('/auth/login', payload),
  logout: () => httpV2.post<void>('/auth/logout'),
  session: () => httpV2.get<Session>('/auth/session'),
  devices: () => httpV2.get<{ items: Device[] }>('/auth/devices'),
  revokeDevice: (deviceId: string) => httpV2.delete<void>('/auth/devices/' + deviceId),
}

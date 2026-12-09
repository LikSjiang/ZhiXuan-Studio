import { http } from '@/shared/api/http'
import type { Device, Session } from './types'

export interface LoginPayload {
  username: string
  password: string
  deviceName: string
}

export const authApi = {
  login: (payload: LoginPayload) => http.post<Session>('/auth/login', payload),
  logout: () => http.post<void>('/auth/logout'),
  session: () => http.get<Session>('/auth/session'),
  devices: () => http.get<{ items: Device[] }>('/auth/devices'),
  revokeDevice: (deviceId: string) => http.delete<void>('/auth/devices/' + deviceId),
}

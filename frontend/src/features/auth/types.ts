export interface Session {
  userId: string
  displayName: string
  csrfTokenHint: string
  expiresAt: string
  absoluteExpiresAt: string
}

export interface Device {
  deviceId: string
  name: string
  createdAt: string
  lastSeenAt: string
  current: boolean
  userAgent: string | null
}

export interface LoginPayload {
  username: string
  password: string
  deviceName: string
}

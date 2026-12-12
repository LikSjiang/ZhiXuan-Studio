export interface Session {
  authorId: string
  displayName: string
  deviceId: string
  csrfTokenHint: string
  idleExpiresAt: string
  absoluteExpiresAt: string
}

export interface Device {
  deviceId: string
  deviceName: string
  current: boolean
  userAgentSummary: string | null
  createdAt: string
  lastSeenAt: string
  idleExpiresAt: string
}

export interface LoginPayload {
  username: string
  password: string
  deviceName: string
}

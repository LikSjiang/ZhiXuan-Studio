import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { ApiError, NetworkError, isApiError } from '@/shared/api/errors'
import { AUTH_MARKER_STORAGE_KEY } from '@/shared/constants/storage'
import { authApi } from './api'
import type { Device, LoginPayload, Session } from './types'

interface AuthMarker {
  userId: string
  displayName: string
}

function readMarker(): AuthMarker | null {
  try {
    const raw = localStorage.getItem(AUTH_MARKER_STORAGE_KEY)
    return raw ? (JSON.parse(raw) as AuthMarker) : null
  } catch {
    return null
  }
}

export const useAuthStore = defineStore('auth', () => {
  const session = ref<Session | null>(null)
  const devices = ref<Device[]>([])
  const ready = ref(false)
  const offline = ref(false)
  const marker = ref<AuthMarker | null>(readMarker())
  const isAuthenticated = computed(() => session.value !== null || (offline.value && marker.value !== null))

  function remember(sessionValue: Session) {
    marker.value = { userId: sessionValue.userId, displayName: sessionValue.displayName }
    localStorage.setItem(AUTH_MARKER_STORAGE_KEY, JSON.stringify(marker.value))
  }

  function forget() {
    session.value = null
    devices.value = []
    offline.value = false
    marker.value = null
    localStorage.removeItem(AUTH_MARKER_STORAGE_KEY)
  }

  async function restore() {
    try {
      session.value = await authApi.session()
      offline.value = false
      remember(session.value)
    } catch (error) {
      if (error instanceof NetworkError && marker.value) {
        offline.value = true
        session.value = null
        return
      }
      if (isApiError(error) && error.status === 401) {
        session.value = null
        marker.value = null
        localStorage.removeItem(AUTH_MARKER_STORAGE_KEY)
        return
      }
      throw error
    } finally {
      ready.value = true
    }
  }

  async function login(payload: LoginPayload) {
    const value = await authApi.login(payload)
    session.value = value
    offline.value = false
    remember(value)
    return value
  }

  async function logout() {
    try {
      await authApi.logout()
    } catch (error) {
      if (!(error instanceof NetworkError) && !(isApiError(error) && error.status === 401)) throw error
    } finally {
      forget()
    }
  }

  async function loadDevices() {
    if (offline.value) throw new ApiError(0, 'OFFLINE', '离线状态下无法读取设备列表')
    devices.value = (await authApi.devices()).items
    return devices.value
  }

  async function revokeDevice(deviceId: string) {
    await authApi.revokeDevice(deviceId)
    const revokedCurrent = devices.value.some((device) => device.deviceId === deviceId && device.current)
    devices.value = devices.value.filter((device) => device.deviceId !== deviceId)
    if (revokedCurrent) forget()
  }

  return {
    session,
    devices,
    ready,
    offline,
    marker,
    isAuthenticated,
    restore,
    login,
    logout,
    loadDevices,
    revokeDevice,
  }
})

import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { authService } from '@/services/auth.service'
import { setCsrfProvider } from '@/services/http'
import { ApiError } from '@/services/api-error'
import type { Device, LoginPayload, Session } from '@/typings/auth'

export const useAuthStore = defineStore('auth', () => {
  const session = ref<Session | null>(null)
  const devices = ref<Device[]>([])
  const ready = ref(false)
  const isAuthenticated = computed(() => session.value !== null)

  setCsrfProvider(() => session.value?.csrfTokenHint ?? null)

  async function restore() {
    try {
      session.value = await authService.session()
    } catch (error) {
      if (!(error instanceof ApiError) || error.status !== 401) throw error
      session.value = null
    } finally {
      ready.value = true
    }
  }

  async function login(payload: LoginPayload) {
    session.value = await authService.login(payload)
    return session.value
  }

  async function logout() {
    try {
      await authService.logout()
    } finally {
      session.value = null
      devices.value = []
    }
  }

  async function loadDevices() {
    devices.value = (await authService.devices()).items
    return devices.value
  }

  async function revokeDevice(deviceId: string) {
    await authService.revokeDevice(deviceId)
    const revokedCurrent = devices.value.some(
      (device) => device.deviceId === deviceId && device.current,
    )
    devices.value = devices.value.filter((device) => device.deviceId !== deviceId)
    if (revokedCurrent) session.value = null
  }

  return {
    session,
    devices,
    ready,
    isAuthenticated,
    restore,
    login,
    logout,
    loadDevices,
    revokeDevice,
  }
})

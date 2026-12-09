import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { authApi, type LoginPayload } from './api'
import { setCsrfProvider } from '@/shared/api/http'
import { ApiError } from '@/shared/api/errors'
import type { Device, Session } from './types'

export const useAuthStore = defineStore('auth', () => {
  const session = ref<Session | null>(null)
  const devices = ref<Device[]>([])
  const ready = ref(false)
  const isAuthenticated = computed(() => session.value !== null)

  setCsrfProvider(() => session.value?.csrfTokenHint ?? null)

  async function restore() {
    try {
      session.value = await authApi.session()
    } catch (error) {
      if (!(error instanceof ApiError) || error.status !== 401) throw error
      session.value = null
    } finally {
      ready.value = true
    }
  }

  async function login(payload: LoginPayload) {
    session.value = await authApi.login(payload)
    return session.value
  }

  async function logout() {
    try {
      await authApi.logout()
    } finally {
      session.value = null
      devices.value = []
    }
  }

  async function loadDevices() {
    devices.value = (await authApi.devices()).items
    return devices.value
  }

  async function revokeDevice(deviceId: string) {
    await authApi.revokeDevice(deviceId)
    const revokedCurrent = devices.value.some((device) => device.deviceId === deviceId && device.current)
    devices.value = devices.value.filter((device) => device.deviceId !== deviceId)
    if (revokedCurrent) session.value = null
  }

  return { session, devices, ready, isAuthenticated, restore, login, logout, loadDevices, revokeDevice }
})

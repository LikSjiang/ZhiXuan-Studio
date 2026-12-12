<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ROUTE_NAMES } from '@/constants/routes'
import { useAuthStore } from '@/models/auth'

const auth = useAuthStore()
const router = useRouter()
const loading = ref(true)
const error = ref('')
const revokingId = ref<string | null>(null)

onMounted(async () => {
  try {
    await auth.loadDevices()
  } catch {
    error.value = '读取设备列表失败，请确认登录状态后重试。'
  } finally {
    loading.value = false
  }
})

async function signOut() {
  await auth.logout()
  await router.replace({ name: ROUTE_NAMES.login })
}

async function revoke(deviceId: string) {
  if (!window.confirm('撤销后该设备上的登录会立即失效，确定继续？')) return
  error.value = ''
  revokingId.value = deviceId
  try {
    await auth.revokeDevice(deviceId)
    if (!auth.isAuthenticated) await router.replace({ name: ROUTE_NAMES.login })
  } catch {
    error.value = '撤销失败，请稍后重试。'
  } finally {
    revokingId.value = null
  }
}

function formatDate(value: string) {
  return new Date(value).toLocaleString('zh-CN', {
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
  })
}
</script>

<template>
  <div class="devices-page">
    <header class="topbar">
      <RouterLink class="brand" :to="{ name: ROUTE_NAMES.projects }">
        <span class="seal serif">玄</span>
        <span><strong class="serif">知玄创作工作台</strong><small>登录设备与会话</small></span>
      </RouterLink>
      <span class="spacer" />
      <RouterLink class="btn" :to="{ name: ROUTE_NAMES.projects }">返回作品列表</RouterLink>
      <button class="btn" type="button" @click="signOut">退出</button>
    </header>

    <main class="content">
      <div class="heading">
        <div><p class="eyebrow">账户安全</p><h1 class="serif">登录设备</h1><p>撤销后，该设备已签发的会话 Cookie 会立即失效；当前设备也可以撤销。</p></div>
        <span class="session-count">{{ auth.devices.length }} 台设备</span>
      </div>
      <p v-if="error" class="error-banner">{{ error }}</p>
      <div v-if="loading" class="loading-card">正在读取设备列表…</div>
      <div v-else-if="auth.devices.length" class="device-list">
        <article v-for="device in auth.devices" :key="device.deviceId" class="device-card">
          <div class="device-main">
            <div class="device-title"><strong>{{ device.deviceName }}</strong><span v-if="device.current" class="current">当前设备</span></div>
            <p>最近活跃 {{ formatDate(device.lastSeenAt) }} · 登录于 {{ formatDate(device.createdAt) }}</p>
            <p v-if="device.userAgentSummary" class="user-agent">{{ device.userAgentSummary }}</p>
          </div>
          <button class="btn danger" type="button" :disabled="revokingId === device.deviceId" @click="revoke(device.deviceId)">
            {{ revokingId === device.deviceId ? '撤销中…' : '撤销设备' }}
          </button>
        </article>
      </div>
      <div v-else class="empty-card"><strong class="serif">没有可显示的设备</strong><p>重新登录后，当前设备会出现在这里。</p></div>
    </main>
  </div>
</template>

<style scoped>
.devices-page { min-height: 100%; background: var(--v2-paper); color: var(--v2-ink); }
.topbar { height: 58px; display: flex; align-items: center; gap: 12px; padding: 0 22px; border-bottom: 1px solid var(--v2-line-strong); background: var(--v2-paper-2); }
.brand { display: flex; align-items: center; gap: 10px; color: inherit; text-decoration: none; }.brand > span:last-child { display: grid; gap: 1px; }.brand strong { font-size: 15px; }.brand small { color: var(--v2-ink-3); font-size: 10px; }.seal { width: 32px; height: 32px; border-radius: 4px; background: var(--v2-cinnabar); color: #fff; font-size: 18px; font-weight: 700; line-height: 32px; text-align: center; }.spacer { flex: 1; }
.btn { min-height: 32px; padding: 0 11px; border: 1px solid var(--v2-line-strong); border-radius: 4px; background: var(--v2-paper-2); color: var(--v2-ink-2); font-size: 11px; text-decoration: none; }.btn.danger { border-color: #e0bdb6; color: var(--v2-cinnabar); }.btn:disabled { opacity: .45; }
.content { width: min(900px, calc(100% - 32px)); margin: 0 auto; padding: 42px 0 80px; }.heading { display: flex; align-items: flex-end; justify-content: space-between; gap: 20px; margin-bottom: 22px; }.eyebrow { margin: 0 0 6px; color: var(--v2-cinnabar); font-size: 10.5px; letter-spacing: 1.2px; }h1 { margin: 0; font-size: clamp(28px, 4vw, 38px); }.heading p:last-child { margin: 9px 0 0; color: var(--v2-ink-3); font-size: 12px; }.session-count { color: var(--v2-ink-3); font-size: 11px; }
.device-list { display: grid; gap: 9px; }.device-card { display: flex; align-items: center; justify-content: space-between; gap: 18px; padding: 15px; border: 1px solid var(--v2-line); border-radius: 6px; background: var(--v2-paper-2); }.device-main { min-width: 0; }.device-title { display: flex; align-items: center; gap: 8px; }.device-title strong { font-size: 13px; }.current { padding: 2px 7px; border-radius: 999px; background: #edf7f1; color: var(--v2-jade); font-size: 9px; }.device-main p { margin: 5px 0 0; color: var(--v2-ink-3); font-size: 10.5px; }.device-main .user-agent { overflow: hidden; max-width: 620px; text-overflow: ellipsis; white-space: nowrap; font-family: var(--mono); font-size: 9.5px; }.error-banner { padding: 9px 11px; border: 1px solid #e0bdb6; border-radius: 4px; background: #fff4f1; color: var(--v2-cinnabar); font-size: 11px; }.loading-card, .empty-card { padding: 32px; border: 1px dashed var(--v2-line-strong); border-radius: 6px; color: var(--v2-ink-3); text-align: center; font-size: 12px; }.empty-card p { margin: 5px 0 0; font-size: 10.5px; }
@media (max-width: 640px) { .topbar { padding-inline: 12px; }.brand small { display: none; }.content { padding-top: 26px; }.heading { align-items: flex-start; flex-direction: column; }.device-card { align-items: stretch; flex-direction: column; } }
</style>

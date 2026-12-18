<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ROUTE_NAMES } from '@/shared/constants/routes'
import { useAuthStore } from '../store'

const auth = useAuthStore()
const router = useRouter()
const loading = ref(true)
const error = ref('')

onMounted(async () => {
  try {
    await auth.loadDevices()
  } catch {
    error.value = '读取设备列表失败。'
  } finally {
    loading.value = false
  }
})

async function revoke(deviceId: string) {
  error.value = ''
  try {
    await auth.revokeDevice(deviceId)
    if (!auth.isAuthenticated) await router.replace({ name: ROUTE_NAMES.login })
  } catch {
    error.value = '撤销失败：请确认会话仍然有效后重试。'
  }
}

function formatDateTime(value: string): string {
  return new Date(value).toLocaleString('zh-CN', { hour12: false })
}
</script>

<template>
  <div class="view">
    <header>
      <h1 class="serif">登录设备</h1>
      <p class="muted">撤销后该设备已签发的 cookie 立即失效。当前设备也可以撤销。</p>
    </header>
    <p v-if="error" class="alert">{{ error }}</p>
    <p v-if="loading" class="muted">正在读取…</p>
    <div v-else class="list">
      <article v-for="device in auth.devices" :key="device.deviceId" class="card row">
        <div>
          <p class="name">
            {{ device.name }}
            <span v-if="device.current" class="tag teal">当前设备</span>
          </p>
          <p class="muted small">
            最近活跃 {{ formatDateTime(device.lastSeenAt) }} · 登录于
            {{ formatDateTime(device.createdAt) }}
          </p>
          <p v-if="device.userAgent" class="muted small mono clamp">{{ device.userAgent }}</p>
        </div>
        <button class="btn danger" type="button" :aria-label="`撤销设备 ${device.name}`" @click="revoke(device.deviceId)">撤销</button>
      </article>
      <p v-if="auth.devices.length === 0" class="muted">暂无登录设备。</p>
    </div>
  </div>
</template>

<style scoped>
.view {
  width: 100%;
  min-width: 0;
  max-width: 900px;
  padding: var(--space-3);
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
}
h1 {
  margin: 0;
  font-size: 22px;
  font-weight: 600;
}
.list {
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: var(--space-1);
}
.row {
  min-width: 0;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-2);
  padding: var(--space-2);
}
.row > div {
  min-width: 0;
  flex: 1;
}
.name {
  margin: 0 0 4px;
  display: flex;
  align-items: center;
  gap: var(--space-1);
  font-weight: 600;
}
.small {
  font-size: 12px;
}
.clamp {
  width: 100%;
  max-width: 620px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
p {
  margin: 0;
}
@media (max-width: 640px) {
  .view {
    padding: var(--space-2);
  }
  .row {
    align-items: stretch;
    flex-direction: column;
  }
  .row > .btn {
    align-self: flex-start;
  }
  .clamp {
    max-width: 100%;
    display: -webkit-box;
    -webkit-box-orient: vertical;
    -webkit-line-clamp: 2;
    white-space: normal;
    overflow-wrap: anywhere;
  }
}
</style>

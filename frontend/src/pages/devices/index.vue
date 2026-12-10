<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useAuthStore } from '@/models/auth'
import { ROUTE_NAMES } from '@/constants/routes'
import DeviceRow from './components/DeviceRow.vue'
import { DEVICE_LIST_CONFIG, DEVICES_PAGE_COPY } from './config'

const auth = useAuthStore()
const router = useRouter()
const loading = ref(true)
const error = ref('')

onMounted(async () => {
  try {
    await auth.loadDevices()
  } catch {
    error.value = DEVICES_PAGE_COPY.loadErrorText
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
    error.value = DEVICES_PAGE_COPY.revokeErrorText
  }
}
</script>

<template>
  <div class="view">
    <header>
      <h1 class="serif">{{ DEVICES_PAGE_COPY.title }}</h1>
      <p class="muted">{{ DEVICES_PAGE_COPY.description }}</p>
    </header>
    <p v-if="error" class="alert">{{ error }}</p>
    <p v-if="loading" class="muted">{{ DEVICES_PAGE_COPY.loadingText }}</p>
    <div v-else class="list">
      <DeviceRow
        v-for="device in auth.devices"
        :key="device.deviceId"
        :device="device"
        @revoke="revoke"
      />
      <p v-if="auth.devices.length === 0" class="muted">
        {{ DEVICE_LIST_CONFIG.emptyText }}
      </p>
    </div>
  </div>
</template>

<style scoped>
.view {
  padding: var(--space-3);
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
  max-width: 900px;
}
h1 {
  margin: 0;
  font-size: 22px;
  font-weight: 600;
}
.list {
  display: flex;
  flex-direction: column;
  gap: var(--space-1);
}
p {
  margin: 0;
}
</style>

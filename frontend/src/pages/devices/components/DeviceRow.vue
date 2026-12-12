<script setup lang="ts">
import type { Device } from '@/typings/auth'
import { DEVICE_LIST_CONFIG, formatDateTime } from '../config'

export interface DeviceRowProps {
  device: Device
}

export interface DeviceRowEmits {
  revoke: [deviceId: string]
}

const props = defineProps<DeviceRowProps>()
const emit = defineEmits<DeviceRowEmits>()
</script>

<template>
  <article class="card row">
    <div>
      <p class="name">
        {{ props.device.deviceName }}
        <span v-if="props.device.current" class="tag teal">
          {{ DEVICE_LIST_CONFIG.currentLabel }}
        </span>
      </p>
      <p class="muted small">
        最近活跃 {{ formatDateTime(props.device.lastSeenAt) }} · 登录于
        {{ formatDateTime(props.device.createdAt) }}
      </p>
      <p v-if="props.device.userAgentSummary" class="muted small mono clamp">
        {{ props.device.userAgentSummary }}
      </p>
    </div>
    <button class="btn danger" @click="emit('revoke', props.device.deviceId)">
      {{ DEVICE_LIST_CONFIG.revokeLabel }}
    </button>
  </article>
</template>

<style scoped>
.row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-2);
  padding: var(--space-2);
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
  max-width: 620px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
p {
  margin: 0;
}
</style>

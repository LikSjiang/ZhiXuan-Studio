<script setup lang="ts">
import type { PlaceholderPageConfig } from '@/typings/page'

export interface PagePlaceholderProps {
  config: PlaceholderPageConfig
  routePath: string
}

const props = defineProps<PagePlaceholderProps>()
</script>

<template>
  <div class="skeleton-page">
    <header class="flex flex-col gap-2">
      <h1 class="skeleton-title serif">{{ props.config.title }}</h1>
      <p class="m-0 text-muted">{{ props.config.description }}</p>
    </header>
    <div class="skeleton-panel">
      <span class="tag amber">{{ props.config.badge }}</span>
      <p class="m-0">
        当前路由：<span class="mono">{{ props.routePath }}</span>
      </p>
      <p class="m-0 text-muted">{{ props.config.footer }}</p>
    </div>
  </div>
</template>

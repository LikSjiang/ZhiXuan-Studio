<script setup lang="ts">
import type { PlaceholderPageConfig } from '@/typings/page'

export interface PagePlaceholderProps {
  config: PlaceholderPageConfig
  routePath: string
}

const props = defineProps<PagePlaceholderProps>()
</script>

<template>
  <div class="view">
    <header>
      <h1 class="serif">{{ props.config.title }}</h1>
      <p class="muted">{{ props.config.description }}</p>
    </header>
    <div class="card placeholder">
      <span class="tag amber">{{ props.config.badge }}</span>
      <p>
        当前路由：<span class="mono">{{ props.routePath }}</span>
      </p>
      <p class="muted">{{ props.config.footer }}</p>
    </div>
  </div>
</template>

<style scoped>
.view {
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
.placeholder {
  padding: var(--space-3);
  display: flex;
  flex-direction: column;
  gap: var(--space-1);
  align-items: flex-start;
}
p {
  margin: 0;
}
</style>

<script setup lang="ts">
import type { WorkbenchNavItem } from '../config/sections'

defineProps<{
  item: WorkbenchNavItem
  projectTitle: string
}>()
</script>

<template>
  <div class="placeholder-page">
    <p class="eyebrow">后续阶段</p>
    <div class="placeholder-card">
      <span class="glyph serif">{{ item.glyph }}</span>
      <div>
        <h1 class="serif">{{ item.label }}</h1>
        <p>{{ item.description }}</p>
        <p class="muted">
          《{{ projectTitle }}》的{{ item.label }}模块将在后续实施阶段接入。当前自动保存与版本冲突链路已经在总纲页可用。
        </p>
      </div>
    </div>
  </div>
</template>

<style scoped>
.placeholder-page {
  display: grid;
  gap: 14px;
}
.eyebrow {
  margin: 0;
  color: var(--v2-cinnabar);
  font-size: 10.5px;
  letter-spacing: 1.2px;
}
.placeholder-card {
  display: flex;
  align-items: flex-start;
  gap: 18px;
  max-width: 760px;
  padding: 24px;
  border: 1px solid var(--v2-line);
  border-radius: 7px;
  background: var(--v2-paper-2);
}
.glyph {
  width: 48px;
  height: 48px;
  flex: none;
  border-radius: 5px;
  background: var(--v2-ink);
  color: #fff;
  font-size: 22px;
  line-height: 48px;
  text-align: center;
}
h1 {
  margin: 0;
  color: var(--v2-ink);
  font-size: 25px;
}
p {
  margin: 8px 0 0;
  color: var(--v2-ink-2);
  font-size: 13px;
  line-height: 1.75;
}
.muted {
  color: var(--v2-ink-3);
  font-size: 12px;
}
</style>

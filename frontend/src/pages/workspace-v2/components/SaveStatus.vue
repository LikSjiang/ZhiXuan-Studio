<script setup lang="ts">
import { computed } from 'vue'
import type { SaveState } from '@/typings/workbench'

const props = defineProps<{
  state: SaveState
  message?: string
}>()

const label = computed(() => {
  switch (props.state) {
    case 'pending':
      return '待保存'
    case 'saving':
      return '保存中'
    case 'saved':
      return '已保存'
    case 'error':
      return '保存失败'
    case 'conflict':
      return '版本冲突'
    default:
      return '未修改'
  }
})
</script>

<template>
  <span class="save-status" :class="state" :title="message">
    <span class="dot" />
    <span>{{ label }}</span>
  </span>
</template>

<style scoped>
.save-status {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  min-height: 30px;
  padding: 0 10px;
  border: 1px solid var(--v2-line);
  border-radius: 999px;
  background: var(--v2-paper-2);
  color: var(--v2-ink-2);
  font-size: 12px;
  white-space: nowrap;
}
.dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: var(--v2-ink-3);
}
.saved .dot {
  background: var(--v2-jade);
}
.saving .dot,
.pending .dot {
  background: var(--v2-gold);
}
.error,
.conflict {
  border-color: color-mix(in srgb, var(--v2-cinnabar) 30%, var(--v2-line));
  background: #fbefec;
  color: var(--v2-cinnabar);
}
.error .dot,
.conflict .dot {
  background: var(--v2-cinnabar);
}
</style>

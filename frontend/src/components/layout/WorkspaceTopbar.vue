<script setup lang="ts">
import { ROUTE_NAMES } from '@/constants/routes'
import type { BookSummary } from '@/typings/books'

interface WorkspaceTopbarProps {
  books: readonly BookSummary[]
  selectedBookId: string | null
  displayName: string | null
}

interface WorkspaceTopbarEmits {
  selectBook: [bookId: string]
  signOut: []
}

const props = defineProps<WorkspaceTopbarProps>()
const emit = defineEmits<WorkspaceTopbarEmits>()

function handleBookChange(event: Event) {
  const target = event.target as HTMLSelectElement
  emit('selectBook', target.value)
}
</script>

<template>
  <header class="topbar">
    <div class="brand">
      <span class="brand-mark serif">知玄</span>
      <span class="brand-sub">创作工作台</span>
    </div>
    <label class="book-switch" title="切换书籍">
      <span class="muted small">书</span>
      <select :value="props.selectedBookId ?? ''" @change="handleBookChange">
        <option v-for="book in props.books" :key="book.id" :value="book.id">
          {{ book.title }}
        </option>
      </select>
    </label>
    <span class="spacer" />
    <span class="tag teal"><span class="dot" /> 本地部署</span>
    <RouterLink class="btn ghost" :to="{ name: ROUTE_NAMES.devices }">设备</RouterLink>
    <span class="avatar serif" :title="props.displayName ?? undefined">
      {{ props.displayName?.slice(0, 1) ?? '作' }}
    </span>
    <button class="btn ghost" @click="emit('signOut')">退出</button>
  </header>
</template>

<style scoped>
.topbar {
  height: 56px;
  display: flex;
  align-items: center;
  gap: var(--space-2);
  padding: 0 var(--space-2);
  border-bottom: 1px solid var(--rule);
  background: var(--paper-2);
}
.brand {
  display: flex;
  align-items: baseline;
  gap: var(--space-1);
  min-width: 152px;
}
.brand-mark {
  font-size: 20px;
  letter-spacing: 2px;
}
.brand-sub {
  color: var(--ink-3);
  font-size: 12px;
  letter-spacing: 1px;
}
.book-switch {
  display: flex;
  align-items: center;
  gap: var(--space-1);
  padding: 4px var(--space-1);
  border: 1px solid var(--rule);
  border-radius: 8px;
  background: var(--paper);
}
.book-switch select {
  max-width: 240px;
  border: 0;
  outline: none;
  background: transparent;
  font: inherit;
}
.spacer {
  flex: 1;
}
.tag .dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--teal);
}
.avatar {
  width: 32px;
  height: 32px;
  border-radius: 50%;
  display: grid;
  place-items: center;
  background: var(--ink);
  color: var(--paper-2);
  font-size: 15px;
}
.small {
  font-size: 12px;
}
</style>

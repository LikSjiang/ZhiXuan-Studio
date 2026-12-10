<script setup lang="ts">
import { ROUTE_NAMES } from '@/constants/routes'
import type { WorkspaceNavItem } from '@/constants/navigation'
import type { BookSummary } from '@/typings/books'

interface WorkspaceSidebarProps {
  items: readonly WorkspaceNavItem[]
  activeRouteName: string | null
  bookId: string | null
  currentBook: BookSummary | null
}

const props = defineProps<WorkspaceSidebarProps>()
</script>

<template>
  <nav class="rail" aria-label="工作台导航">
    <p class="rail-head">工作台</p>
    <RouterLink
      v-for="item in props.items"
      :key="item.name"
      class="nav-item"
      :class="{ active: props.activeRouteName === item.name }"
      :to="
        props.bookId
          ? { name: item.name, params: { bookId: props.bookId } }
          : { name: ROUTE_NAMES.books }
      "
    >
      <span class="nav-icon">{{ item.icon }}</span
      >{{ item.label }}
    </RouterLink>
    <div class="rail-foot">
      <p class="rail-head">当前书籍</p>
      <p class="book-title serif">{{ props.currentBook?.title ?? '尚未选择' }}</p>
      <p v-if="props.currentBook" class="muted small">
        {{ props.currentBook.chapterCount }} 章 ·
        {{ props.currentBook.wordCount.toLocaleString('zh-CN') }} 字
      </p>
      <RouterLink class="btn ghost small" :to="{ name: ROUTE_NAMES.books }">全部书籍</RouterLink>
    </div>
  </nav>
</template>

<style scoped>
.rail {
  min-height: 0;
  display: flex;
  flex-direction: column;
  gap: 2px;
  padding: var(--space-1);
  border-right: 1px solid var(--rule);
  background: var(--paper-2);
}
.rail-head {
  margin: 6px var(--space-1);
  font-size: 11px;
  letter-spacing: 1.2px;
  color: var(--ink-3);
}
.nav-item {
  display: flex;
  align-items: center;
  gap: var(--space-1);
  padding: var(--space-1);
  border-radius: 8px;
  color: var(--ink-2);
  text-decoration: none;
  font-size: 13.5px;
}
.nav-item:hover {
  background: var(--paper-3);
}
.nav-item.active {
  background: var(--primary);
  color: var(--text-inverse);
}
.nav-icon {
  width: 16px;
  text-align: center;
  opacity: 0.8;
}
.rail-foot {
  margin-top: auto;
  border-top: 1px solid var(--rule-2);
  padding-top: var(--space-1);
}
.book-title {
  margin: 4px var(--space-1);
  font-size: 15px;
}
.rail-foot p {
  margin-inline: var(--space-1);
}
.small {
  font-size: 12px;
}
</style>

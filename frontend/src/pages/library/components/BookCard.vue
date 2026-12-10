<script setup lang="ts">
import { ROUTE_NAMES } from '@/constants/routes'
import type { BookSummary } from '@/typings/books'
import { BOOK_STATUS_CONFIG } from '../config'

export interface BookCardProps {
  book: BookSummary
}

export interface BookCardEmits {
  select: [bookId: string]
}

const props = defineProps<BookCardProps>()
const emit = defineEmits<BookCardEmits>()
</script>

<template>
  <article class="card book" @click="emit('select', props.book.id)">
    <div class="head">
      <h2 class="serif">{{ props.book.title }}</h2>
      <span class="tag" :class="BOOK_STATUS_CONFIG[props.book.status].tone">
        {{ BOOK_STATUS_CONFIG[props.book.status].label }}
      </span>
    </div>
    <p class="muted">
      {{ props.book.chapterCount }} 章 · {{ props.book.wordCount.toLocaleString('zh-CN') }} 字
    </p>
    <p class="mono muted">v{{ props.book.version }} · 时间线 r{{ props.book.timelineRevision }}</p>
    <RouterLink class="btn" :to="{ name: ROUTE_NAMES.editor, params: { bookId: props.book.id } }">
      打开
    </RouterLink>
  </article>
</template>

<style scoped>
.book {
  padding: var(--space-2);
  display: flex;
  flex-direction: column;
  gap: var(--space-1);
  cursor: pointer;
}
.book:hover {
  border-color: var(--primary);
}
.head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: var(--space-1);
}
h2 {
  margin: 0;
  font-size: 18px;
  font-weight: 600;
}
p {
  margin: 0;
}
</style>

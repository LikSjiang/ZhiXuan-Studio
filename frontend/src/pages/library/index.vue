<script setup lang="ts">
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { useBooksStore } from '@/models/books'
import { ROUTE_NAMES } from '@/constants/routes'
import BookCard from './components/BookCard.vue'
import CreateBookForm from './components/CreateBookForm.vue'
import { LIBRARY_PAGE_COPY } from './config'

const books = useBooksStore()
const router = useRouter()
const title = ref('')
const creating = ref(false)
const error = ref('')

async function create() {
  if (!title.value.trim()) return
  creating.value = true
  error.value = ''
  try {
    const book = await books.create(title.value.trim())
    title.value = ''
    await router.push({ name: ROUTE_NAMES.editor, params: { bookId: book.id } })
  } catch {
    error.value = '创建书籍失败，请稍后重试。'
  } finally {
    creating.value = false
  }
}
</script>

<template>
  <div class="view">
    <header class="view-head">
      <div>
        <h1 class="serif">{{ LIBRARY_PAGE_COPY.title }}</h1>
        <p class="muted">{{ LIBRARY_PAGE_COPY.description }}</p>
      </div>
      <CreateBookForm v-model="title" :creating="creating" @submit="create" />
    </header>
    <p v-if="error" class="alert">{{ error }}</p>
    <div v-if="books.items.length" class="grid">
      <BookCard v-for="book in books.items" :key="book.id" :book="book" @select="books.select" />
    </div>
    <p v-else class="card empty muted">{{ LIBRARY_PAGE_COPY.emptyText }}</p>
  </div>
</template>

<style scoped>
.view {
  padding: var(--space-3);
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
}
.view-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-end;
  gap: var(--space-3);
  flex-wrap: wrap;
}
h1 {
  margin: 0;
  font-size: 24px;
  font-weight: 600;
}
.grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(240px, 1fr));
  gap: var(--space-2);
}
.empty {
  padding: var(--space-3);
}
p {
  margin: 0;
}
</style>

<script setup lang="ts">
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { useBooksStore } from '@/features/books/store'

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
    await router.push({ name: 'editor', params: { bookId: book.id } })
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
        <h1 class="serif">书库</h1>
        <p class="muted">每本书互相隔离；切换书籍不会混淆设定、时间线与备份。</p>
      </div>
      <form class="create" @submit.prevent="create">
        <input v-model="title" class="input" maxlength="200" placeholder="新书书名" />
        <button class="btn primary" :disabled="creating || !title.trim()">新建</button>
      </form>
    </header>
    <p v-if="error" class="alert">{{ error }}</p>
    <div v-if="books.items.length" class="grid">
      <article v-for="book in books.items" :key="book.id" class="card book" @click="books.select(book.id)">
        <div class="head">
          <h2 class="serif">{{ book.title }}</h2>
          <span class="tag" :class="book.status === 'active' ? 'teal' : ''">{{ book.status === 'active' ? '创作中' : '已归档' }}</span>
        </div>
        <p class="muted">{{ book.chapterCount }} 章 · {{ book.wordCount.toLocaleString('zh-CN') }} 字</p>
        <p class="mono muted">v{{ book.version }} · 时间线 r{{ book.timelineRevision }}</p>
        <RouterLink class="btn" :to="{ name: 'editor', params: { bookId: book.id } }">打开</RouterLink>
      </article>
    </div>
    <p v-else class="card empty muted">还没有书。输入书名新建一本。</p>
  </div>
</template>

<style scoped>
.view { padding: 28px 32px; display: flex; flex-direction: column; gap: 18px; }
.view-head { display: flex; justify-content: space-between; align-items: flex-end; gap: 20px; flex-wrap: wrap; }
h1 { margin: 0; font-size: 24px; font-weight: 600; }
.create { display: flex; gap: 8px; }
.grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(240px, 1fr)); gap: 14px; }
.book { padding: 18px; display: flex; flex-direction: column; gap: 6px; cursor: pointer; }
.book:hover { border-color: var(--ink-3); }
.head { display: flex; justify-content: space-between; align-items: center; gap: 8px; }
h2 { margin: 0; font-size: 18px; font-weight: 600; }
.empty { padding: 28px; }
p { margin: 0; }
</style>

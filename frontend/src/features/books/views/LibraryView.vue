<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ROUTE_NAMES } from '@/shared/constants/routes'
import { useBooksStore } from '../store'

type BookSort = 'updated-desc' | 'title-asc' | 'chapters-desc' | 'words-desc'

const books = useBooksStore()
const router = useRouter()
const title = ref('')
const description = ref('')
const creating = ref(false)
const error = ref('')
const query = ref('')
const sortBy = ref<BookSort>('updated-desc')

const hasFilters = computed(() => Boolean(query.value.trim()) || sortBy.value !== 'updated-desc')
const filteredBooks = computed(() => {
  const keyword = query.value.trim().toLowerCase()
  const filtered = books.items.filter((book) => {
    if (!keyword) return true
    return `${book.title} ${book.description ?? ''}`.toLowerCase().includes(keyword)
  })
  return [...filtered].sort((left, right) => {
    if (sortBy.value === 'title-asc') return left.title.localeCompare(right.title, 'zh-CN')
    if (sortBy.value === 'chapters-desc') return right.chapterCount - left.chapterCount
    if (sortBy.value === 'words-desc') return right.wordCount - left.wordCount
    return new Date(right.updatedAt).getTime() - new Date(left.updatedAt).getTime()
  })
})

onMounted(async () => {
  try {
    await books.load()
  } catch {
    error.value = '读取书库失败，请稍后重试。'
  }
})

async function create() {
  if (!title.value.trim()) return
  creating.value = true
  error.value = ''
  try {
    const book = await books.create({
      title: title.value.trim(),
      description: description.value.trim() || null,
    })
    title.value = ''
    description.value = ''
    await router.push({ name: ROUTE_NAMES.bookDetail, params: { bookId: book.id } })
  } catch {
    error.value = '创建书籍失败，请稍后重试。'
  } finally {
    creating.value = false
  }
}

async function toggleArchived() {
  error.value = ''
  try {
    await books.load()
  } catch {
    error.value = '刷新书库失败。'
  }
}

function clearFilters() {
  query.value = ''
  sortBy.value = 'updated-desc'
}
</script>

<template>
  <div class="view">
    <header class="view-head">
      <div>
        <h1 class="serif">书库</h1>
        <p class="muted">每本书拥有独立工作区、章节顺序与正文历史。</p>
      </div>
      <form class="create card" @submit.prevent="create">
        <div class="create-fields">
          <input v-model="title" class="input" maxlength="200" placeholder="新书名" required />
          <input v-model="description" class="input" maxlength="5000" placeholder="一句简介（可选）" />
        </div>
        <button class="btn primary" :disabled="creating || !title.trim()">
          {{ creating ? '正在创建…' : '新建书籍' }}
        </button>
      </form>
    </header>
    <div class="toolbar" role="search" aria-label="查找书籍">
      <input v-model="query" class="input search" type="search" aria-label="搜索书籍" placeholder="搜索书名或简介" />
      <select v-model="sortBy" class="input sort" aria-label="书籍排序方式">
        <option value="updated-desc">最近更新</option>
        <option value="title-asc">书名 A–Z</option>
        <option value="chapters-desc">章节最多</option>
        <option value="words-desc">字数最多</option>
      </select>
      <label class="check"><input v-model="books.includeArchived" type="checkbox" @change="toggleArchived" /> 显示归档书籍</label>
      <span class="muted small count">{{ filteredBooks.length }} / {{ books.items.length }} 本</span>
    </div>
    <p v-if="error" class="alert">{{ error }}</p>
    <p v-if="books.loading" class="muted">正在读取书库…</p>
    <template v-else-if="books.items.length">
      <div v-if="filteredBooks.length" class="grid">
        <article v-for="book in filteredBooks" :key="book.id" class="card book">
          <div class="book-head">
            <RouterLink
              class="book-title serif"
              :to="{ name: ROUTE_NAMES.bookDetail, params: { bookId: book.id } }"
            >
              {{ book.title }}
            </RouterLink>
            <span class="tag" :class="book.status === 'archived' ? 'amber' : 'teal'">
              {{ book.status === 'archived' ? '已归档' : '创作中' }}
            </span>
          </div>
          <p class="description muted">{{ book.description || '尚未填写简介。' }}</p>
          <p class="muted small">
            {{ book.chapterCount }} 章 · {{ book.wordCount.toLocaleString('zh-CN') }} 字 · v{{ book.version }}
          </p>
          <div class="actions">
            <RouterLink
              class="btn primary"
              :to="{ name: ROUTE_NAMES.editor, params: { bookId: book.id } }"
            >
              写作
            </RouterLink>
            <RouterLink
              class="btn"
              :to="{ name: ROUTE_NAMES.outline, params: { bookId: book.id } }"
            >
              大纲
            </RouterLink>
            <RouterLink
              class="btn ghost"
              :to="{ name: ROUTE_NAMES.bookDetail, params: { bookId: book.id } }"
            >
              详情
            </RouterLink>
          </div>
        </article>
      </div>
      <div v-else class="card empty no-results">
        <strong class="serif">没有匹配的书籍</strong>
        <p class="muted">调整关键词或清除筛选后再试。</p>
        <button v-if="hasFilters" class="btn" type="button" @click="clearFilters">清除筛选</button>
      </div>
    </template>
    <p v-else class="card empty muted">还没有书籍。先写下第一本书的名字吧。</p>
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
.create {
  display: flex;
  align-items: flex-end;
  gap: var(--space-1);
  padding: var(--space-1);
}
.create-fields {
  display: flex;
  gap: var(--space-1);
}
.create .input:first-child {
  width: 180px;
}
.create .input:last-child {
  width: 240px;
}
.toolbar {
  display: flex;
  align-items: center;
  gap: var(--space-1);
  flex-wrap: wrap;
}
.search {
  width: min(320px, 100%);
}
.sort {
  width: 150px;
}
.count {
  margin-left: auto;
}
.check {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  color: var(--ink-2);
  font-size: 13px;
}
.grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(260px, 1fr));
  gap: var(--space-2);
}
.book {
  padding: var(--space-2);
  display: flex;
  flex-direction: column;
  gap: var(--space-1);
}
.book-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: var(--space-1);
}
.book-title {
  font-size: 19px;
  font-weight: 600;
  text-decoration: none;
}
.book-title:hover {
  color: var(--primary);
}
.description {
  min-height: 42px;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
.actions {
  display: flex;
  gap: 6px;
  margin-top: 4px;
}
.small {
  font-size: 12px;
}
.empty {
  padding: var(--space-3);
}
.no-results {
  display: grid;
  justify-items: center;
  gap: var(--space-1);
  text-align: center;
}
.no-results strong {
  font-size: 20px;
}
p {
  margin: 0;
}
@media (max-width: 760px) {
  .create,
  .create-fields {
    width: 100%;
    flex-direction: column;
    align-items: stretch;
  }
  .create .input:first-child,
  .create .input:last-child {
    width: 100%;
  }
  .toolbar {
    align-items: stretch;
    flex-direction: column;
  }
  .search,
  .sort {
    width: 100%;
  }
  .count {
    margin-left: 0;
  }
}
</style>

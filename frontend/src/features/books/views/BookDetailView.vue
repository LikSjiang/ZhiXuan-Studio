<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ROUTE_NAMES } from '@/shared/constants/routes'
import { chapterApi } from '../chapterApi'
import { booksApi } from '../api'
import { useBooksStore } from '../store'
import type { BookDetail, ChapterSummary } from '../types'

const route = useRoute()
const router = useRouter()
const books = useBooksStore()
const bookId = String(route.params.bookId)
const book = ref<BookDetail | null>(null)
const chapters = ref<ChapterSummary[]>([])
const title = ref('')
const description = ref('')
const newChapterTitle = ref('')
const loading = ref(true)
const saving = ref(false)
const creatingChapter = ref(false)
const error = ref('')

async function load() {
  loading.value = true
  error.value = ''
  try {
    book.value = await booksApi.get(bookId)
    books.select(bookId)
    title.value = book.value.title
    description.value = book.value.description ?? ''
    chapters.value = (await chapterApi.list(bookId, { limit: 500 })).items
  } catch {
    error.value = '读取书籍详情失败。'
  } finally {
    loading.value = false
  }
}

async function saveBook() {
  if (!book.value || !title.value.trim()) return
  saving.value = true
  error.value = ''
  try {
    book.value = await booksApi.update(bookId, {
      baseVersion: book.value.version,
      title: title.value.trim(),
      description: description.value.trim() || null,
    })
    await books.reload()
  } catch {
    error.value = '保存失败，可能已有其他修改，请刷新后重试。'
  } finally {
    saving.value = false
  }
}

async function toggleArchive() {
  if (!book.value) return
  saving.value = true
  try {
    const status = book.value.status === 'active' ? 'archived' : 'active'
    book.value = await booksApi.update(bookId, { baseVersion: book.value.version, status })
    await books.reload()
  } catch {
    error.value = '更新归档状态失败。'
  } finally {
    saving.value = false
  }
}

async function createChapter() {
  if (!book.value || !newChapterTitle.value.trim()) return
  creatingChapter.value = true
  error.value = ''
  try {
    const chapter = await chapterApi.create(bookId, {
      title: newChapterTitle.value.trim(),
      afterChapterId: chapters.value.at(-1)?.id ?? null,
      baseTimelineRevision: book.value.timelineRevision,
    })
    newChapterTitle.value = ''
    await load()
    await router.push({ name: ROUTE_NAMES.editor, params: { bookId }, query: { chapterId: chapter.id } })
  } catch {
    error.value = '新增章节失败，请刷新后重试。'
  } finally {
    creatingChapter.value = false
  }
}

onMounted(load)
</script>

<template>
  <div class="view">
    <p v-if="loading" class="muted">正在读取…</p>
    <p v-else-if="error && !book" class="alert">{{ error }}</p>
    <template v-else-if="book">
      <header class="head">
        <div>
          <RouterLink class="back muted" :to="{ name: ROUTE_NAMES.books }">← 返回书库</RouterLink>
          <h1 class="serif">{{ book.title }}</h1>
          <p class="muted">
            {{ book.chapterCount }} 章 · {{ book.wordCount.toLocaleString('zh-CN') }} 字 · 更新于
            {{ new Date(book.updatedAt).toLocaleString('zh-CN', { hour12: false }) }}
          </p>
        </div>
        <div class="head-actions">
          <span class="tag" :class="book.status === 'archived' ? 'amber' : 'teal'">
            {{ book.status === 'archived' ? '已归档' : '创作中' }}
          </span>
          <RouterLink class="btn primary" :to="{ name: ROUTE_NAMES.editor, params: { bookId } }">打开编辑器</RouterLink>
          <RouterLink class="btn" :to="{ name: ROUTE_NAMES.outline, params: { bookId } }">大纲</RouterLink>
        </div>
      </header>
      <p v-if="error" class="alert">{{ error }}</p>
      <section class="card panel">
        <h2>书籍信息</h2>
        <div class="field">
          <label for="book-title">书名</label>
          <input id="book-title" v-model="title" class="input" maxlength="200" />
        </div>
        <div class="field">
          <label for="book-description">简介</label>
          <textarea id="book-description" v-model="description" class="textarea" maxlength="5000" rows="5" />
        </div>
        <div class="actions">
          <button class="btn primary" :disabled="saving" @click="saveBook">保存信息</button>
          <button class="btn" :disabled="saving" @click="toggleArchive">
            {{ book.status === 'active' ? '归档书籍' : '取消归档' }}
          </button>
        </div>
      </section>
      <section class="card panel">
        <div class="section-head">
          <h2>章节</h2>
          <form class="new-chapter" @submit.prevent="createChapter">
            <input v-model="newChapterTitle" class="input" maxlength="200" placeholder="新章节标题" />
            <button class="btn" :disabled="creatingChapter || !newChapterTitle.trim()">新增章节</button>
          </form>
        </div>
        <ol v-if="chapters.length" class="chapters">
          <li v-for="chapter in chapters" :key="chapter.id">
            <RouterLink
              :to="{ name: ROUTE_NAMES.editor, params: { bookId }, query: { chapterId: chapter.id } }"
            >
              <span class="serif">{{ chapter.title }}</span>
              <span class="muted small">{{ chapter.wordCount }} 字 · v{{ chapter.version }}</span>
            </RouterLink>
          </li>
        </ol>
        <p v-else class="muted">还没有章节。输入标题后点击“新增章节”。</p>
      </section>
    </template>
  </div>
</template>

<style scoped>
.view {
  padding: var(--space-3);
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
  max-width: 980px;
}
.head {
  display: flex;
  justify-content: space-between;
  align-items: flex-end;
  gap: var(--space-2);
  flex-wrap: wrap;
}
.back {
  font-size: 12px;
  text-decoration: none;
}
h1 {
  margin: 4px 0;
  font-size: 28px;
}
h2 {
  margin: 0;
  font-size: 17px;
}
.head-actions,
.actions,
.section-head,
.new-chapter {
  display: flex;
  align-items: center;
  gap: var(--space-1);
}
.section-head {
  justify-content: space-between;
  flex-wrap: wrap;
}
.panel {
  padding: var(--space-2);
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
}
.textarea {
  padding: 10px 12px;
  border: 1px solid var(--rule);
  border-radius: 8px;
  background: var(--paper-2);
  color: var(--ink);
  font: inherit;
  resize: vertical;
  outline: none;
}
.textarea:focus {
  border-color: var(--primary);
  box-shadow: 0 0 0 3px var(--focus-ring);
}
.new-chapter .input {
  width: 220px;
}
.chapters {
  margin: 0;
  padding-left: 22px;
  display: flex;
  flex-direction: column;
  gap: 6px;
}
.chapters a {
  display: flex;
  justify-content: space-between;
  gap: var(--space-2);
  text-decoration: none;
  padding: 7px 10px;
  border-radius: 7px;
}
.chapters a:hover {
  background: var(--paper-3);
}
.small {
  font-size: 12px;
}
p {
  margin: 0;
}
</style>

<script setup lang="ts">
import { computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '@/features/auth/store'
import { useBooksStore } from '@/features/books/store'

const auth = useAuthStore()
const books = useBooksStore()
const router = useRouter()
const route = useRoute()

const bookId = computed(() =>
  typeof route.params.bookId === 'string'
    ? route.params.bookId
    : (books.currentBookId ?? books.currentBook?.id ?? null),
)

onMounted(async () => {
  if (books.items.length === 0) await books.load()
  if (!route.params.bookId && books.currentBook && route.name === 'books') {
    await router.replace({ name: 'editor', params: { bookId: books.currentBook.id } })
  }
})

function switchBook(event: Event) {
  const id = (event.target as HTMLSelectElement).value
  books.select(id)
  router.push({ name: 'editor', params: { bookId: id } })
}

const navItems = computed(() => [
  { name: 'editor' as const, label: '正文', icon: '✎' },
  { name: 'timeline' as const, label: '时间线', icon: '◷' },
  { name: 'offline' as const, label: '离线与同步', icon: '⇅' },
  { name: 'ai' as const, label: 'AI 辅助', icon: '✦' },
  { name: 'backup' as const, label: '备份与恢复', icon: '⛨' },
])

async function signOut() {
  await auth.logout()
  await router.replace({ name: 'login' })
}
</script>

<template>
  <div class="shell">
    <header class="topbar">
      <div class="brand">
        <span class="brand-mark serif">知玄</span>
        <span class="brand-sub">创作工作台</span>
      </div>
      <label class="book-switch" title="切换书籍">
        <span class="muted small">书</span>
        <select :value="bookId ?? ''" @change="switchBook">
          <option v-for="book in books.items" :key="book.id" :value="book.id">{{ book.title }}</option>
        </select>
      </label>
      <span class="spacer" />
      <span class="tag teal"><span class="dot" /> 本地部署</span>
      <RouterLink class="btn ghost" :to="{ name: 'devices' }">设备</RouterLink>
      <span class="avatar serif" :title="auth.session?.displayName">{{ auth.session?.displayName?.slice(0, 1) ?? '作' }}</span>
      <button class="btn ghost" @click="signOut">退出</button>
    </header>

    <div class="body">
      <nav class="rail">
        <p class="rail-head">工作台</p>
        <RouterLink
          v-for="item in navItems"
          :key="item.name"
          class="nav-item"
          :class="{ active: route.name === item.name }"
          :to="bookId ? { name: item.name, params: { bookId } } : { name: 'books' }"
        >
          <span class="nav-icon">{{ item.icon }}</span>{{ item.label }}
        </RouterLink>
        <div class="rail-foot">
          <p class="rail-head">当前书籍</p>
          <p class="book-title serif">{{ books.currentBook?.title ?? '尚未选择' }}</p>
          <p class="muted small" v-if="books.currentBook">
            {{ books.currentBook.chapterCount }} 章 · {{ books.currentBook.wordCount.toLocaleString('zh-CN') }} 字
          </p>
          <RouterLink class="btn ghost small" :to="{ name: 'books' }">全部书籍</RouterLink>
        </div>
      </nav>

      <main class="main">
        <RouterView />
      </main>
    </div>
  </div>
</template>

<style scoped>
.shell { height: 100%; display: flex; flex-direction: column; }
.topbar {
  height: 54px; display: flex; align-items: center; gap: 14px;
  padding: 0 18px; border-bottom: 1px solid var(--rule); background: var(--paper-2);
}
.brand { display: flex; align-items: baseline; gap: 8px; min-width: 150px; }
.brand-mark { font-size: 20px; letter-spacing: 2px; }
.brand-sub { color: var(--ink-3); font-size: 11px; letter-spacing: 1px; }
.book-switch {
  display: flex; align-items: center; gap: 8px;
  padding: 4px 10px; border: 1px solid var(--rule); border-radius: 8px; background: var(--paper);
}
.book-switch select { border: 0; background: transparent; font: inherit; outline: none; max-width: 240px; }
.spacer { flex: 1; }
.tag .dot { width: 6px; height: 6px; border-radius: 50%; background: var(--teal); }
.avatar {
  width: 30px; height: 30px; border-radius: 50%; display: grid; place-items: center;
  background: var(--ink); color: var(--paper-2); font-size: 15px;
}
.body { flex: 1; min-height: 0; display: grid; grid-template-columns: 216px minmax(0, 1fr); }
.rail {
  border-right: 1px solid var(--rule); background: var(--paper-2);
  display: flex; flex-direction: column; gap: 2px; padding: 12px 10px; min-height: 0;
}
.rail-head { margin: 6px 8px; font-size: 11px; letter-spacing: 1.2px; color: var(--ink-3); }
.nav-item {
  display: flex; align-items: center; gap: 10px; padding: 8px 10px; border-radius: 8px;
  color: var(--ink-2); text-decoration: none; font-size: 13.5px;
}
.nav-item:hover { background: var(--paper-3); }
.nav-item.active { background: var(--ink); color: var(--paper-2); }
.nav-icon { width: 16px; text-align: center; opacity: 0.8; }
.rail-foot { margin-top: auto; border-top: 1px solid var(--rule-2); padding-top: 10px; }
.book-title { margin: 4px 8px; font-size: 15px; }
.small { font-size: 12px; }
.rail-foot p { margin-inline: 8px; }
.main { min-width: 0; overflow: auto; }
</style>

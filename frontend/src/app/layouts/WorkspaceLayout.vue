<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ROUTE_NAMES } from '@/shared/constants/routes'
import { WORKSPACE_NAV_ITEMS } from './navigation'
import { useAuthStore } from '@/features/auth/store'
import { useBooksStore } from '@/features/books/store'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const books = useBooksStore()
const loadError = ref('')
const navOpen = ref(false)

const activeBookId = computed(() => {
  const routeBookId = route.params.bookId
  if (typeof routeBookId === 'string' && routeBookId) return routeBookId
  return books.currentBookId ?? books.currentBook?.id ?? null
})

const activeRouteName = computed(() => (route.name ? String(route.name) : null))

onMounted(async () => {
  window.addEventListener('keydown', handleKeydown)
  try {
    await books.load()
  } catch {
    loadError.value = '读取书库失败，请确认后端已启动。'
  }
})

onBeforeUnmount(() => {
  window.removeEventListener('keydown', handleKeydown)
})

watch(
  () => route.fullPath,
  () => {
    navOpen.value = false
  },
)

function closeNav() {
  navOpen.value = false
}

function toggleNav() {
  navOpen.value = !navOpen.value
}

function handleKeydown(event: KeyboardEvent) {
  if (event.key === 'Escape' && navOpen.value) {
    event.preventDefault()
    closeNav()
  }
}

function handleBookChange(event: Event) {
  const target = event.target as HTMLSelectElement
  if (!target.value) return
  books.select(target.value)
  void router.push({ name: ROUTE_NAMES.editor, params: { bookId: target.value } })
}

async function signOut() {
  await auth.logout()
  await router.replace({ name: ROUTE_NAMES.login })
}
</script>

<template>
  <div class="h-full flex flex-col">
    <header class="topbar">
      <button
        class="btn ghost nav-toggle"
        type="button"
        :aria-label="navOpen ? '关闭导航' : '打开导航'"
        :aria-expanded="navOpen"
        aria-controls="workspace-rail"
        @click="toggleNav"
      >
        {{ navOpen ? '×' : '☰' }}
      </button>
      <div class="brand">
        <span class="brand-mark serif">知玄</span>
        <span class="brand-sub">创作工作台</span>
      </div>
      <label class="book-switch" title="切换书籍">
        <span class="muted small">书</span>
        <select :value="activeBookId ?? ''" aria-label="切换书籍" @change="handleBookChange">
          <option v-if="!books.items.length" value="">尚未选择书籍</option>
          <option v-for="book in books.items" :key="book.id" :value="book.id">
            {{ book.title }}
          </option>
        </select>
      </label>
      <span class="spacer" />
      <span class="tag teal"><span class="dot" /> 本地部署</span>
      <RouterLink class="btn ghost" :to="{ name: ROUTE_NAMES.devices }">设备</RouterLink>
      <span class="avatar serif" :title="auth.session?.displayName ?? auth.marker?.displayName ?? undefined">
        {{ (auth.session?.displayName ?? auth.marker?.displayName)?.slice(0, 1) ?? '作' }}
      </span>
      <button class="btn ghost" type="button" @click="signOut">退出</button>
    </header>
    <div v-if="navOpen" class="nav-scrim" aria-hidden="true" @click="closeNav" />
    <p v-if="loadError" class="alert layout-alert">{{ loadError }}</p>
    <div class="workspace-grid min-h-0 flex-1 grid grid-cols-[216px_1fr]">
      <nav id="workspace-rail" class="rail" :class="{ open: navOpen }" aria-label="工作台导航">
        <p class="rail-head">工作台</p>
        <RouterLink
          v-for="item in WORKSPACE_NAV_ITEMS"
          :key="item.name"
          class="nav-item"
          :class="{ active: activeRouteName === item.name }"
          :to="
            activeBookId
              ? { name: item.name, params: { bookId: activeBookId } }
              : { name: ROUTE_NAMES.books }
          "
          @click="closeNav"
        >
          <span class="nav-icon">{{ item.icon }}</span
          >{{ item.label }}
        </RouterLink>
        <div class="rail-foot">
          <p class="rail-head">当前书籍</p>
          <p class="book-title serif">{{ books.currentBook?.title ?? '尚未选择' }}</p>
          <p v-if="books.currentBook" class="muted small">
            {{ books.currentBook.chapterCount }} 章 ·
            {{ books.currentBook.wordCount.toLocaleString('zh-CN') }} 字
          </p>
          <RouterLink class="btn ghost small" :to="{ name: ROUTE_NAMES.books }" @click="closeNav">全部书籍</RouterLink>
        </div>
      </nav>
      <main class="min-w-0 overflow-auto">
        <RouterView />
      </main>
    </div>
  </div>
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
.book-switch:focus-within {
  border-color: var(--primary);
  box-shadow: 0 0 0 3px var(--focus-ring);
}
.book-switch select {
  max-width: 240px;
  border: 0;
  outline: none;
  background: transparent;
  font: inherit;
}
.book-switch select:focus-visible {
  outline: none;
}
.nav-toggle {
  display: none;
  flex: none;
  padding: 0;
}
.nav-scrim {
  display: none;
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
.layout-alert {
  margin: var(--space-1) var(--space-2) 0;
}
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
@media (max-width: 760px) {
  .topbar {
    gap: var(--space-1);
    padding: 0 var(--space-1);
  }
  .nav-toggle {
    width: 36px;
    height: 36px;
    display: inline-flex;
    align-items: center;
    justify-content: center;
  }
  .brand {
    min-width: 0;
    flex: none;
  }
  .brand-mark {
    font-size: 18px;
    letter-spacing: 1px;
  }
  .brand-sub,
  .topbar > .tag,
  .avatar,
  .spacer {
    display: none;
  }
  .book-switch {
    flex: 1;
    min-width: 0;
    gap: 4px;
    padding: 3px 6px;
  }
  .book-switch select {
    width: 100%;
    min-width: 0;
    max-width: none;
  }
  .topbar > .btn:not(.nav-toggle) {
    padding-inline: var(--space-1);
  }
  .workspace-grid,
  .grid {
    grid-template-columns: minmax(0, 1fr);
  }
  .rail {
    position: fixed;
    z-index: 40;
    top: 56px;
    bottom: 0;
    left: 0;
    width: min(270px, 84vw);
    display: flex;
    visibility: hidden;
    transform: translateX(-100%);
    box-shadow: 18px 0 36px rgba(15, 23, 42, 0.16);
    transition:
      transform 180ms ease,
      visibility 0s linear 180ms;
  }
  .rail.open {
    visibility: visible;
    transform: translateX(0);
    transition-delay: 0s;
  }
  .nav-scrim {
    position: fixed;
    z-index: 35;
    inset: 56px 0 0;
    display: block;
    background: rgba(15, 23, 42, 0.34);
  }
}
</style>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ROUTE_NAMES } from '@/shared/constants/routes'
import { useBooksStore } from '@/features/books/store'
import { isNetworkError } from '@/shared/api/errors'
import {
  checkOfflineCapacity,
  clearOfflineBook,
  getOfflineBook,
  getOfflineMetadata,
  isBookOffline,
  listConflicts,
  listPendingMutations,
  type OfflineCapacity,
} from '../db'
import {
  downloadBookForOffline,
  manifestOmissions,
  prepareDownload,
  type DownloadProgress,
} from '../download'
import { pullBook, pushBook } from '../sync'
import type {
  ConflictRecord,
  MetadataRecord,
  OfflineBookRecord,
  PendingMutationRecord,
} from '../types'
import type { OfflineManifest } from '../api'

const route = useRoute()
const books = useBooksStore()
const bookId = String(route.params.bookId)

const loading = ref(true)
const preparing = ref(false)
const downloading = ref(false)
const pulling = ref(false)
const pushing = ref(false)
const clearing = ref(false)
const offlineReady = ref(false)
const offlineBook = ref<OfflineBookRecord | null>(null)
const metadata = ref<MetadataRecord | null>(null)
const manifest = ref<OfflineManifest | null>(null)
const capacity = ref<OfflineCapacity | null>(null)
const prepared = ref<Awaited<ReturnType<typeof prepareDownload>> | null>(null)
const progress = ref<DownloadProgress | null>(null)
const pending = ref<PendingMutationRecord[]>([])
const conflicts = ref<ConflictRecord[]>([])
const error = ref('')
const notice = ref('')

const bookTitle = computed(
  () => books.currentBook?.title ?? offlineBook.value?.book.title ?? '当前书籍',
)
const omitted = computed(() => (manifest.value ? manifestOmissions(manifest.value) : []))

async function loadState() {
  loading.value = true
  error.value = ''
  try {
    if (books.items.length === 0) {
      try {
        await books.load()
      } catch {
        // Offline mode still works from the local IndexedDB copy.
      }
    }
    offlineReady.value = await isBookOffline(bookId)
    offlineBook.value = (await getOfflineBook(bookId)) ?? null
    metadata.value = (await getOfflineMetadata(bookId)) ?? null
    pending.value = await listPendingMutations(bookId)
    conflicts.value = await listConflicts(bookId)
  } catch (caught) {
    error.value = caught instanceof Error ? caught.message : '读取本地离线状态失败'
  } finally {
    loading.value = false
  }
}

async function prepare() {
  preparing.value = true
  error.value = ''
  notice.value = ''
  try {
    prepared.value = await prepareDownload(bookId)
    manifest.value = prepared.value.manifest
    capacity.value = prepared.value.capacity
    notice.value = '离线清单已校验，请确认空间与未包含内容后开始下载。'
  } catch (caught) {
    error.value = errorText(caught, '准备离线清单失败')
  } finally {
    preparing.value = false
  }
}

async function download() {
  if (!prepared.value) await prepare()
  if (!prepared.value) return
  downloading.value = true
  error.value = ''
  notice.value = ''
  try {
    await downloadBookForOffline(bookId, prepared.value, (value) => {
      progress.value = value
    })
    offlineReady.value = true
    notice.value = '整书离线副本已写入本地，并完成校验。'
    await loadState()
  } catch (caught) {
    error.value = errorText(caught, '下载离线副本失败')
    prepared.value = null
  } finally {
    downloading.value = false
  }
}

async function refreshCapacity() {
  if (!manifest.value) return
  capacity.value = await checkOfflineCapacity(manifest.value.totalBytes)
}

async function pull() {
  pulling.value = true
  error.value = ''
  notice.value = ''
  try {
    const summary = await pullBook(bookId)
    notice.value = `拉取完成：${summary.pages} 页，${summary.changes} 条变化，游标已持久化。`
    await loadState()
  } catch (caught) {
    error.value = errorText(caught, '拉取服务端变化失败')
  } finally {
    pulling.value = false
  }
}

async function push() {
  pushing.value = true
  error.value = ''
  notice.value = ''
  try {
    const summary = await pushBook(bookId)
    notice.value = `推送回执：已应用 ${summary.applied}，冲突 ${summary.conflicted}，可重试 ${summary.retryable}，拒绝 ${summary.rejected}。`
    await loadState()
  } catch (caught) {
    error.value = errorText(caught, '推送本地修改失败')
  } finally {
    pushing.value = false
  }
}

async function clearLocalCopy() {
  if (!window.confirm('确定删除本书的本地离线副本、待同步队列与冲突记录？服务端数据不会受影响。')) return
  clearing.value = true
  error.value = ''
  notice.value = ''
  try {
    await clearOfflineBook(bookId)
    prepared.value = null
    manifest.value = null
    capacity.value = null
    progress.value = null
    notice.value = '本地离线副本已删除。'
    await loadState()
  } catch (caught) {
    error.value = errorText(caught, '删除本地离线副本失败')
  } finally {
    clearing.value = false
  }
}

function conflictChapterId(conflict: ConflictRecord): string | null {
  const payload = conflict.localPayload as { chapterId?: string } | null
  return payload?.chapterId ?? null
}

function formatBytes(value: number | null | undefined): string {
  if (value === null || value === undefined) return '未知'
  if (value < 1024) return `${value} B`
  const units = ['KB', 'MB', 'GB', 'TB']
  let amount = value / 1024
  let index = 0
  while (amount >= 1024 && index < units.length - 1) {
    amount /= 1024
    index += 1
  }
  return `${amount.toFixed(amount >= 10 ? 1 : 2)} ${units[index]}`
}

function formatDateTime(value: string | null | undefined): string {
  return value ? new Date(value).toLocaleString('zh-CN', { hour12: false }) : '—'
}

function errorText(caught: unknown, fallback: string): string {
  if (isNetworkError(caught)) return '无法连接服务器；离线编辑仍可使用已下载副本。'
  return caught instanceof Error ? caught.message : fallback
}

onMounted(loadState)
</script>

<template>
  <div class="offline-view">
    <header class="head">
      <div>
        <h1 class="serif">离线与同步</h1>
        <p class="muted">《{{ bookTitle }}》· 阶段 A 仅下载书籍、章节、正文和大纲。</p>
      </div>
      <div class="head-actions">
        <span class="tag" :class="offlineReady ? 'teal' : 'amber'">
          {{ offlineReady ? '可离线使用' : '尚未下载' }}
        </span>
        <button class="btn" :disabled="pulling || pushing || !offlineReady" @click="pull">
          {{ pulling ? '拉取中…' : '拉取变化' }}
        </button>
        <button class="btn primary" :disabled="pushing || pending.length === 0" @click="push">
          {{ pushing ? '推送中…' : `推送本地修改 (${pending.length})` }}
        </button>
      </div>
    </header>

    <p v-if="error" class="alert">{{ error }}</p>
    <p v-if="notice" class="notice">{{ notice }}</p>
    <p v-if="loading" class="muted">正在读取本地状态…</p>

    <div v-else class="grid">
      <section class="card panel">
        <div class="panel-head">
          <h2>本地副本</h2>
          <span v-if="offlineBook" class="muted small">下载于 {{ formatDateTime(offlineBook.downloadedAt) }}</span>
        </div>
        <dl class="facts">
          <div><dt>清单版本</dt><dd class="mono">{{ metadata?.value && (metadata.value as { manifestVersion?: string }).manifestVersion || '—' }}</dd></div>
          <div><dt>占用空间</dt><dd>{{ formatBytes(offlineBook?.totalBytes) }}</dd></div>
          <div><dt>时间线修订</dt><dd>{{ offlineBook?.timelineRevision ?? '—' }}</dd></div>
          <div><dt>本地待同步</dt><dd>{{ pending.length }} 条</dd></div>
          <div><dt>未处理冲突</dt><dd :class="{ danger: conflicts.length > 0 }">{{ conflicts.length }} 条</dd></div>
        </dl>
        <p class="warn">本地数据未加密，任何能访问此浏览器配置的人都可以读取。请使用受信任的设备。</p>
        <div class="actions">
          <button class="btn" :disabled="preparing || downloading" @click="prepare">
            {{ preparing ? '校验清单中…' : '校验离线清单' }}
          </button>
          <button class="btn primary" :disabled="downloading" @click="download">
            {{ downloading ? '下载中…' : offlineReady ? '重新下载并校验' : '下载整书' }}
          </button>
          <button class="btn danger" :disabled="clearing" @click="clearLocalCopy">
            {{ clearing ? '删除中…' : '删除本地副本' }}
          </button>
        </div>
        <div v-if="progress" class="progress">
          <div class="progress-bar">
            <span :style="{ width: `${progress.total ? Math.round((progress.completed / progress.total) * 100) : 0}%` }" />
          </div>
          <p class="muted small">{{ progress.message }}</p>
        </div>
      </section>

      <section class="card panel">
        <div class="panel-head">
          <h2>下载清单</h2>
          <button v-if="manifest" class="btn ghost small" @click="refreshCapacity">重新估算空间</button>
        </div>
        <p v-if="!manifest" class="muted">
          先校验清单。服务器会列出可下载内容与暂缺能力，客户端只有全部校验成功后才标记“可离线”。
        </p>
        <template v-else>
          <dl class="facts">
            <div><dt>清单条目</dt><dd>{{ manifest.items.length }} 项</dd></div>
            <div><dt>预计大小</dt><dd>{{ formatBytes(manifest.totalBytes) }}</dd></div>
            <div><dt>需要预留</dt><dd>{{ formatBytes(capacity?.required) }}（含 20%）</dd></div>
            <div><dt>浏览器可用</dt><dd>{{ formatBytes(capacity?.available) }}</dd></div>
          </dl>
          <p v-if="capacity && !capacity.sufficient" class="alert">
            空间不足：单本上限 1 GB，且需预留 20% 余量。请清理浏览器存储后重试。
          </p>
          <div class="omissions">
            <h3>本轮不包含</h3>
            <ul>
              <li v-for="item in omitted" :key="item">{{ item }}</li>
              <li v-if="omitted.length === 0" class="muted">服务器未报告额外缺项。</li>
            </ul>
            <p class="muted small">
              界面中的“离线”对应后端 `sync` 模块；实体、事件、规则、伏笔与附件将在阶段 B/C 接入。
            </p>
          </div>
        </template>
      </section>
    </div>

    <section v-if="!loading" class="card panel">
      <div class="panel-head">
        <h2>冲突副本</h2>
        <span class="muted small">冲突不会自动覆盖；刷新、重登和重试后仍会保留。</span>
      </div>
      <div v-if="conflicts.length" class="conflict-list">
        <article v-for="conflict in conflicts" :key="conflict.id" class="conflict-row">
          <div>
            <p class="conflict-title">{{ conflict.objectType }} · 服务端 v{{ conflict.serverVersion ?? '未知' }}</p>
            <p class="muted small">创建于 {{ formatDateTime(conflict.createdAt) }}</p>
          </div>
          <RouterLink
            v-if="conflictChapterId(conflict)"
            class="btn"
            :to="{
              name: ROUTE_NAMES.editor,
              params: { bookId },
              query: { chapterId: conflictChapterId(conflict) },
            }"
          >
            打开正文处理
          </RouterLink>
          <span v-else class="tag amber">等待人工处理</span>
        </article>
      </div>
      <p v-else class="muted">没有未处理冲突。</p>
    </section>
  </div>
</template>

<style scoped>
.offline-view { padding: var(--space-3); display: flex; flex-direction: column; gap: var(--space-2); }
.head { display: flex; justify-content: space-between; align-items: flex-end; gap: var(--space-2); flex-wrap: wrap; }
h1 { margin: 0 0 4px; font-size: 24px; }
h2 { margin: 0; font-size: 17px; }
.head-actions, .actions { display: flex; align-items: center; gap: var(--space-1); flex-wrap: wrap; }
.grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(340px, 1fr)); gap: var(--space-2); align-items: start; }
.panel { padding: var(--space-2); display: flex; flex-direction: column; gap: var(--space-2); }
.panel-head { display: flex; align-items: center; justify-content: space-between; gap: var(--space-1); flex-wrap: wrap; }
.facts { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: var(--space-1) var(--space-2); margin: 0; }
.facts div { display: flex; justify-content: space-between; gap: var(--space-1); padding-bottom: 5px; border-bottom: 1px solid var(--rule-2); }
.facts dt { color: var(--ink-3); font-size: 12px; }
.facts dd { margin: 0; font-weight: 600; }
.warn { margin: 0; padding: 9px 11px; border: 1px solid var(--danger-border); border-radius: 8px; background: var(--danger-bg); color: var(--danger); font-size: 12.5px; }
.notice { margin: 0; padding: 9px 11px; border: 1px solid var(--rule); border-radius: 8px; background: var(--paper-2); color: var(--ink-2); font-size: 13px; }
.progress { display: flex; flex-direction: column; gap: 5px; }
.progress-bar { height: 7px; border-radius: 999px; overflow: hidden; background: var(--paper-3); }
.progress-bar span { display: block; height: 100%; background: var(--primary); transition: width 160ms ease; }
.omissions h3 { margin: 0 0 5px; font-size: 13px; }
.omissions ul { margin: 0 0 6px; padding-left: 20px; color: var(--ink-2); }
.conflict-list { display: flex; flex-direction: column; gap: var(--space-1); }
.conflict-row { display: flex; justify-content: space-between; align-items: center; gap: var(--space-2); padding: 10px; border: 1px solid var(--rule-2); border-radius: 8px; background: var(--paper); }
.conflict-title { margin: 0 0 2px; font-weight: 600; }
.danger { color: var(--danger); }
.small { font-size: 12px; }
p { margin: 0; }
</style>

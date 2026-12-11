<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { isApiError, isNetworkError } from '@/shared/api/errors'
import { chapterApi } from '@/features/books/chapterApi'
import { outlineApi } from '@/features/books/outlineApi'
import type {
  ChapterSummary,
  OutlineNode,
  OutlineNodeType,
  OutlineStatus,
  OutlineTree,
} from '@/features/books/types'
import { listOutlineRecords } from '@/features/offline/db'
import type { OfflineOutlineRecord } from '@/features/offline/types'

interface FlatNode {
  node: OutlineNode
  depth: number
}

const route = useRoute()
const bookId = String(route.params.bookId)
const tree = ref<OutlineTree | null>(null)
const chapters = ref<ChapterSummary[]>([])
const selected = ref<OutlineNode | null>(null)
const loading = ref(true)
const saving = ref(false)
const offline = ref(false)
const error = ref('')

const newType = ref<OutlineNodeType>('volume')
const newTitle = ref('')
const newParentId = ref('')

const editTitle = ref('')
const editContent = ref('')
const editStatus = ref<OutlineStatus>('planned')
const editParentId = ref('')
const editChapterId = ref('')
const editTags = ref('')

const TYPE_LABELS: Record<OutlineNodeType, string> = {
  overview: '总览',
  arc: '篇章',
  volume: '卷',
  detail: '细纲',
}

const STATUS_LABELS: Record<OutlineStatus, string> = {
  planned: '计划中',
  in_progress: '进行中',
  done: '已完成',
  dropped: '已搁置',
}

function flatten(nodes: OutlineNode[], depth = 0): FlatNode[] {
  return nodes.flatMap((node) => [{ node, depth }, ...flatten(node.children ?? [], depth + 1)])
}

const flatNodes = computed(() => (tree.value ? flatten(tree.value.roots) : []))

function recordToNode(record: OfflineOutlineRecord): OutlineNode {
  return {
    id: record.id,
    bookId: record.bookId,
    type: record.type,
    title: record.title,
    content: record.content,
    status: record.status,
    pacingTags: record.pacingTags,
    chapterId: record.chapterId,
    version: record.version,
    children: [],
  }
}

function offlineTree(records: OfflineOutlineRecord[]): OutlineTree {
  const nodes = new Map(records.map((record) => [record.id, recordToNode(record)]))
  const roots: OutlineNode[] = []
  for (const record of records) {
    const node = nodes.get(record.id)
    if (!node) continue
    const parent = record.parentId ? nodes.get(record.parentId) : undefined
    if (parent) parent.children.push(node)
    else roots.push(node)
  }
  return { roots, bookVersion: 1 }
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    tree.value = await outlineApi.tree(bookId)
    chapters.value = (await chapterApi.list(bookId, { limit: 500 })).items
    offline.value = false
  } catch (caught) {
    if (!isNetworkError(caught)) {
      error.value = isApiError(caught) ? caught.message : '读取大纲失败'
      loading.value = false
      return
    }
    offline.value = true
    tree.value = offlineTree(await listOutlineRecords(bookId))
    chapters.value = []
  }
  if (selected.value) {
    const found = flatNodes.value.find((item) => item.node.id === selected.value?.id)
    selected.value = found?.node ?? null
  }
  loading.value = false
}

function parentOf(nodeId: string): string {
  const index = flatNodes.value.findIndex((item) => item.node.id === nodeId)
  if (index <= 0) return ''
  for (let cursor = index - 1; cursor >= 0; cursor -= 1) {
    const candidate = flatNodes.value[cursor]
    if (candidate && candidate.node.children.some((child) => child.id === nodeId)) return candidate.node.id
  }
  return ''
}

function selectNode(node: OutlineNode) {
  selected.value = node
  editTitle.value = node.title
  editContent.value = node.content ?? ''
  editStatus.value = node.status
  editParentId.value = parentOf(node.id)
  editChapterId.value = node.chapterId ?? ''
  editTags.value = node.pacingTags.join(', ')
}

async function createNode() {
  if (!tree.value || !newTitle.value.trim() || offline.value) return
  saving.value = true
  error.value = ''
  try {
    await outlineApi.create(bookId, {
      type: newType.value,
      title: newTitle.value.trim(),
      parentId: newParentId.value || null,
      baseVersion: tree.value.bookVersion,
      status: 'planned',
      pacingTags: [],
    })
    newTitle.value = ''
    await load()
  } catch (caught) {
    error.value = isApiError(caught) ? caught.message : '新建大纲节点失败'
  } finally {
    saving.value = false
  }
}

async function saveNode() {
  if (!selected.value || offline.value) return
  saving.value = true
  error.value = ''
  try {
    const tags = editTags.value
      .split(/[,，]/)
      .map((tag) => tag.trim())
      .filter(Boolean)
      .slice(0, 20)
    await outlineApi.update(bookId, selected.value.id, {
      baseVersion: selected.value.version,
      title: editTitle.value.trim(),
      content: editContent.value || null,
      status: editStatus.value,
      parentId: editParentId.value ? editParentId.value : undefined,
      chapterId: editChapterId.value || null,
      pacingTags: tags,
    })
    await load()
  } catch (caught) {
    error.value = isApiError(caught) ? caught.message : '保存大纲失败'
  } finally {
    saving.value = false
  }
}

async function deleteNode(node: OutlineNode) {
  if (offline.value) return
  saving.value = true
  error.value = ''
  try {
    await outlineApi.remove(bookId, node.id, node.version)
    if (selected.value?.id === node.id) selected.value = null
    await load()
  } catch (caught) {
    error.value = isApiError(caught) ? caught.message : '删除大纲节点失败'
  } finally {
    saving.value = false
  }
}

function startChild(node: OutlineNode) {
  newParentId.value = node.id
  newType.value = 'detail'
}

onMounted(load)
</script>

<template>
  <div class="outline-view">
    <header class="head">
      <div>
        <h1 class="serif">分层大纲</h1>
        <p class="muted">总览、篇章、卷与细纲。移动父级时服务端会拒绝成环。</p>
      </div>
      <div class="head-actions">
        <span v-if="offline" class="tag amber">离线只读</span>
        <span v-if="tree" class="tag teal">书籍版本 v{{ tree.bookVersion }}</span>
        <RouterLink class="btn" :to="{ name: 'editor', params: { bookId } }">回到正文</RouterLink>
      </div>
    </header>
    <p v-if="error" class="alert">{{ error }}</p>
    <form v-if="!offline" class="card create" @submit.prevent="createNode">
      <select v-model="newParentId" class="input" aria-label="新节点父级">
        <option value="">作为根节点</option>
        <option v-for="item in flatNodes" :key="item.node.id" :value="item.node.id">
          {{ '—'.repeat(item.depth) }} {{ item.node.title }}
        </option>
      </select>
      <select v-model="newType" class="input" aria-label="新节点类型">
        <option v-for="(label, value) in TYPE_LABELS" :key="value" :value="value">{{ label }}</option>
      </select>
      <input v-model="newTitle" class="input grow" maxlength="200" placeholder="大纲节点标题" />
      <button class="btn primary" :disabled="saving || !newTitle.trim()">新建节点</button>
    </form>
    <div class="layout">
      <section class="card tree-panel">
        <p v-if="loading" class="muted">正在读取…</p>
        <ul v-else-if="flatNodes.length" class="tree">
          <li v-for="item in flatNodes" :key="item.node.id" :style="{ paddingLeft: `${item.depth * 22 + 10}px` }">
            <button class="node-row" :class="{ active: selected?.id === item.node.id }" @click="selectNode(item.node)">
              <span class="type-badge">{{ TYPE_LABELS[item.node.type] }}</span>
              <span class="node-title">{{ item.node.title }}</span>
              <span class="muted tiny">{{ STATUS_LABELS[item.node.status] }} · v{{ item.node.version }}</span>
            </button>
            <div v-if="!offline" class="node-actions">
              <button class="btn ghost tiny" @click="startChild(item.node)">加子节点</button>
              <button class="btn ghost tiny" @click="deleteNode(item.node)">删除</button>
            </div>
          </li>
        </ul>
        <p v-else class="muted">暂无大纲。先创建“总览”或“卷”。</p>
      </section>
      <section class="card edit-panel">
        <template v-if="selected">
          <div class="edit-head">
            <h2>编辑节点</h2>
            <span class="tag">{{ TYPE_LABELS[selected.type] }}</span>
          </div>
          <div class="field">
            <label for="outline-title">标题</label>
            <input id="outline-title" v-model="editTitle" class="input" maxlength="200" :disabled="offline" />
          </div>
          <div class="field">
            <label for="outline-content">内容</label>
            <textarea id="outline-content" v-model="editContent" class="textarea" rows="8" maxlength="100000" :disabled="offline" />
          </div>
          <div class="field-grid">
            <div class="field">
              <label for="outline-status">状态</label>
              <select id="outline-status" v-model="editStatus" class="input" :disabled="offline">
                <option v-for="(label, value) in STATUS_LABELS" :key="value" :value="value">{{ label }}</option>
              </select>
            </div>
            <div class="field">
              <label for="outline-parent">父级</label>
              <select id="outline-parent" v-model="editParentId" class="input" :disabled="offline">
                <option value="">保持当前父级</option>
                <option
                  v-for="item in flatNodes.filter((entry) => entry.node.id !== selected?.id)"
                  :key="item.node.id"
                  :value="item.node.id"
                >
                  {{ '—'.repeat(item.depth) }} {{ item.node.title }}
                </option>
              </select>
            </div>
          </div>
          <div class="field-grid">
            <div class="field">
              <label for="outline-chapter">关联章节</label>
              <select id="outline-chapter" v-model="editChapterId" class="input" :disabled="offline">
                <option value="">不关联</option>
                <option v-for="chapter in chapters" :key="chapter.id" :value="chapter.id">{{ chapter.title }}</option>
              </select>
            </div>
            <div class="field">
              <label for="outline-tags">节奏标签</label>
              <input id="outline-tags" v-model="editTags" class="input" placeholder="以逗号分隔" :disabled="offline" />
            </div>
          </div>
          <button v-if="!offline" class="btn primary" :disabled="saving || !editTitle.trim()" @click="saveNode">保存节点</button>
        </template>
        <p v-else class="muted">从左侧选择节点查看或编辑。</p>
      </section>
    </div>
  </div>
</template>

<style scoped>
.outline-view { padding: var(--space-3); display: flex; flex-direction: column; gap: var(--space-2); }
.head { display: flex; justify-content: space-between; align-items: flex-end; gap: var(--space-2); flex-wrap: wrap; }
h1 { margin: 0; font-size: 24px; }
.head-actions { display: flex; align-items: center; gap: var(--space-1); }
.create { display: flex; gap: var(--space-1); padding: var(--space-1); flex-wrap: wrap; }
.create select { width: 160px; }
.grow { flex: 1; min-width: 220px; }
.layout { display: grid; grid-template-columns: minmax(320px, 0.9fr) minmax(360px, 1.1fr); gap: var(--space-2); align-items: start; }
.tree-panel { padding: var(--space-1); max-height: calc(100vh - 240px); overflow: auto; }
.tree { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 3px; }
.tree li { display: flex; align-items: center; gap: 2px; }
.node-row { flex: 1; min-width: 0; display: flex; align-items: center; gap: 8px; border: 0; border-radius: 7px; padding: 8px; background: transparent; text-align: left; }
.node-row:hover, .node-row.active { background: var(--paper-3); }
.type-badge { font-size: 11px; color: var(--primary); background: var(--primary-bg); border-radius: 4px; padding: 1px 5px; }
.node-title { flex: 1; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; font-family: var(--serif); }
.node-actions { display: none; gap: 1px; }
.tree li:hover .node-actions { display: flex; }
.edit-panel { padding: var(--space-2); display: flex; flex-direction: column; gap: var(--space-2); }
.edit-head { display: flex; align-items: center; justify-content: space-between; }
.edit-head h2 { margin: 0; font-size: 18px; }
.field-grid { display: grid; grid-template-columns: 1fr 1fr; gap: var(--space-2); }
.textarea { padding: 10px 12px; border: 1px solid var(--rule); border-radius: 8px; background: var(--paper-2); color: var(--ink); font: inherit; resize: vertical; outline: none; }
.textarea:focus { border-color: var(--primary); box-shadow: 0 0 0 3px var(--focus-ring); }
.tiny { font-size: 11px; }
p { margin: 0; }
@media (max-width: 900px) { .layout { grid-template-columns: 1fr; } .tree-panel { max-height: 360px; } }
</style>

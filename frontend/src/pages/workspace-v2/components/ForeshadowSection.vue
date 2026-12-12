<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useWorkbenchStore } from '@/models/workbench'
import type {
  Foreshadowing,
  ForeshadowingImportance,
  ForeshadowingStatus,
  WorkbenchDocument,
} from '@/typings/workbench'
import { chaptersOf, entityId } from '../config/entity-utils'

const props = defineProps<{ document: WorkbenchDocument }>()
const workbench = useWorkbenchStore()
const selectedId = ref<string | null>(null)
const search = ref('')
const statusFilter = ref('all')

const statuses: Array<{ value: ForeshadowingStatus; label: string }> = [
  { value: 'planted', label: '待回收' },
  { value: 'advanced', label: '推进中' },
  { value: 'paid_off', label: '已回收' },
  { value: 'abandoned', label: '已放弃' },
]
const importances: Array<{ value: ForeshadowingImportance; label: string }> = [
  { value: 'main', label: '主线' },
  { value: 'sub', label: '支线' },
  { value: 'ambient', label: '氛围' },
]

const items = computed(() => props.document.foreshadowing)
const chapters = computed(() => chaptersOf(props.document))
const selected = computed(() => items.value.find((item) => item.id === selectedId.value) ?? null)
const maxChapterOrder = computed(() => chapters.value.length)
const overdueThreshold = computed(
  () => props.document.settings.thresholds.foreshadowOverdueChapters ?? 30,
)
const activeCount = computed(() => items.value.filter((item) => !isClosed(item)).length)
const paidCount = computed(() => items.value.filter((item) => item.status === 'paid_off').length)
const overdueCount = computed(() => items.value.filter(isOverdue).length)
const filtered = computed(() => {
  const keyword = search.value.trim().toLowerCase()
  return items.value.filter((item) => {
    const statusMatches = statusFilter.value === 'all' || item.status === statusFilter.value
    const keywordMatches = !keyword || `${item.title} ${item.note}`.toLowerCase().includes(keyword)
    return statusMatches && keywordMatches
  })
})

watch(
  () => items.value.map((item) => item.id),
  (ids) => {
    if (!selectedId.value || !ids.includes(selectedId.value)) selectedId.value = ids[0] ?? null
  },
  { immediate: true },
)

function chapterOrder(id: string | null) {
  if (!id) return 0
  return chapters.value.findIndex((chapter) => chapter.id === id) + 1
}

function chapterLabel(id: string | null) {
  return chapters.value.find((chapter) => chapter.id === id)?.label ?? '未指定'
}

function statusLabel(value: string) {
  return statuses.find((status) => status.value === value)?.label ?? value
}

function importanceLabel(value: string) {
  return importances.find((importance) => importance.value === value)?.label ?? value
}

function isClosed(item: Foreshadowing) {
  return item.status === 'paid_off' || item.status === 'abandoned'
}

function isOverdue(item: Foreshadowing) {
  if (isClosed(item)) return false
  const planned = chapterOrder(item.plannedPayoffChapterId)
  if (planned) return maxChapterOrder.value > planned
  const planted = chapterOrder(item.plantedChapterId)
  return Boolean(planted && maxChapterOrder.value - planted > overdueThreshold.value)
}

function createItem() {
  const item: Foreshadowing = {
    id: entityId('foreshadow'),
    title: '未命名伏笔',
    plantedChapterId: chapters.value[0]?.id ?? null,
    advancedChapterIds: [],
    plannedPayoffChapterId: null,
    payoffChapterId: null,
    status: 'planted',
    importance: 'sub',
    note: '',
  }
  workbench.mutateDocument((document) => document.foreshadowing.unshift(item))
  selectedId.value = item.id
}

function update(patch: Partial<Foreshadowing>) {
  if (!selected.value) return
  workbench.mutateDocument(() => Object.assign(selected.value as Foreshadowing, patch))
}

function toggleAdvanced(chapterId: string) {
  if (!selected.value) return
  const current = selected.value.advancedChapterIds ?? []
  update({
    advancedChapterIds: current.includes(chapterId)
      ? current.filter((id) => id !== chapterId)
      : [...current, chapterId],
  })
}

function markPaidOff() {
  if (!selected.value) return
  update({
    status: 'paid_off',
    payoffChapterId: selected.value.payoffChapterId ?? chapters.value.at(-1)?.id ?? null,
  })
}

function removeItem() {
  if (!selected.value) return
  if (!window.confirm(`删除伏笔「${selected.value.title}」？章纲引用会一并清理。`)) return
  const id = selected.value.id
  workbench.mutateDocument((document) => {
    document.foreshadowing = document.foreshadowing.filter((item) => item.id !== id)
    for (const volume of document.outline.volumes) {
      for (const arc of volume.arcs) {
        for (const chapter of arc.chapters) {
          chapter.foreshadowingIds = (chapter.foreshadowingIds ?? []).filter((value) => value !== id)
        }
      }
    }
  })
}
</script>

<template>
  <div class="foreshadow-page">
    <header class="page-head">
      <div>
        <p class="eyebrow">结构 · 伏笔</p>
        <h1 class="serif">埋下去，推一步，再记得收回来</h1>
        <p>{{ activeCount }} 条待回收 · {{ paidCount }} 条已回收 · {{ overdueCount }} 条可能超期</p>
      </div>
      <button class="btn primary" type="button" @click="createItem">+ 新建伏笔</button>
    </header>

    <div class="foreshadow-layout">
      <section class="list-panel">
        <div class="list-tools">
          <input v-model="search" aria-label="搜索伏笔" placeholder="搜索伏笔或备注" />
          <select v-model="statusFilter" aria-label="筛选伏笔状态">
            <option value="all">全部状态</option>
            <option v-for="status in statuses" :key="status.value" :value="status.value">{{ status.label }}</option>
          </select>
        </div>
        <p class="result-count">{{ filtered.length }} / {{ items.length }} 条伏笔</p>
        <div v-if="filtered.length" class="item-list">
          <button v-for="item in filtered" :key="item.id" class="item-card" :class="{ active: selectedId === item.id }" type="button" @click="selectedId = item.id">
            <span class="badge" :class="item.status">{{ statusLabel(item.status) }}</span>
            <strong class="serif">{{ item.title || '未命名伏笔' }}</strong>
            <span>{{ importanceLabel(item.importance) }} · {{ chapterLabel(item.plantedChapterId) }}</span>
            <span v-if="isOverdue(item)" class="overdue">可能超期</span>
          </button>
        </div>
        <div v-else class="empty-list"><strong class="serif">还没有伏笔</strong><p>先把一个需要后文回应的问题记下来。</p></div>
      </section>

      <section v-if="selected" class="editor-panel">
        <div class="editor-head">
          <div><p class="eyebrow">伏笔档案</p><h2 class="serif">{{ selected.title || '未命名伏笔' }}</h2></div>
          <button class="btn danger" type="button" @click="removeItem">删除</button>
        </div>
        <div v-if="isOverdue(selected)" class="warning-banner">
          已推进到第 {{ maxChapterOrder }} 章，超过计划回收位置或 {{ overdueThreshold }} 章阈值。提示不会阻止保存。
        </div>
        <div class="form-grid">
          <label class="field span-2"><span>伏笔标题</span><input :value="selected.title" @input="update({ title: ($event.target as HTMLInputElement).value })" /></label>
          <label class="field"><span>状态</span><select :value="selected.status" @change="update({ status: ($event.target as HTMLSelectElement).value as ForeshadowingStatus })"><option v-for="status in statuses" :key="status.value" :value="status.value">{{ status.label }}</option></select></label>
          <label class="field"><span>重要程度</span><select :value="selected.importance" @change="update({ importance: ($event.target as HTMLSelectElement).value as ForeshadowingImportance })"><option v-for="importance in importances" :key="importance.value" :value="importance.value">{{ importance.label }}</option></select></label>
          <label class="field"><span>埋设章节</span><select :value="selected.plantedChapterId ?? ''" @change="update({ plantedChapterId: ($event.target as HTMLSelectElement).value || null })"><option value="">未指定</option><option v-for="chapter in chapters" :key="chapter.id" :value="chapter.id">{{ chapter.label }}</option></select></label>
          <label class="field"><span>计划回收章节</span><select :value="selected.plannedPayoffChapterId ?? ''" @change="update({ plannedPayoffChapterId: ($event.target as HTMLSelectElement).value || null })"><option value="">未指定</option><option v-for="chapter in chapters" :key="chapter.id" :value="chapter.id">{{ chapter.label }}</option></select></label>
          <label class="field"><span>实际回收章节</span><select :value="selected.payoffChapterId ?? ''" @change="update({ payoffChapterId: ($event.target as HTMLSelectElement).value || null })"><option value="">尚未回收</option><option v-for="chapter in chapters" :key="chapter.id" :value="chapter.id">{{ chapter.label }}</option></select></label>
          <div class="inline-actions"><button class="btn primary" type="button" :disabled="selected.status === 'paid_off'" @click="markPaidOff">标记已回收</button></div>
          <label class="field span-2"><span>备注</span><textarea rows="5" :value="selected.note" placeholder="线索、误导、回收方式或必须避开的写法" @input="update({ note: ($event.target as HTMLTextAreaElement).value })" /></label>
        </div>

        <section class="advanced-section">
          <div>
            <p class="eyebrow">推进章节</p>
            <p class="muted">记录这条伏笔在哪些章节被再次提及或强化。</p>
          </div>
          <div class="check-grid">
            <label v-for="chapter in chapters" :key="chapter.id">
              <input type="checkbox" :checked="selected.advancedChapterIds?.includes(chapter.id)" @change="toggleAdvanced(chapter.id)" />
              {{ chapter.label }}
            </label>
            <span v-if="!chapters.length" class="muted">先建立章纲后才能关联推进章节。</span>
          </div>
        </section>
      </section>
      <section v-else class="empty-editor"><strong class="serif">选择一条伏笔</strong><p>或者先新建一条。</p></section>
    </div>
  </div>
</template>

<style scoped>
.foreshadow-page { display: grid; gap: 14px; }
.page-head, .editor-head { display: flex; align-items: flex-end; justify-content: space-between; gap: 16px; }
.eyebrow { margin: 0 0 5px; color: var(--v2-cinnabar); font-size: 10.5px; letter-spacing: 1.2px; }
h1 { margin: 0; color: var(--v2-ink); font-size: clamp(24px, 3vw, 32px); }
.page-head p, .muted { margin: 7px 0 0; color: var(--v2-ink-3); font-size: 11px; line-height: 1.65; }
.btn { min-height: 31px; padding: 0 10px; border: 1px solid var(--v2-line-strong); border-radius: 4px; background: var(--v2-paper-2); color: var(--v2-ink-2); font-size: 11px; }
.btn.primary { border-color: var(--v2-cinnabar); background: var(--v2-cinnabar); color: #fff; }
.btn.danger { border-color: #e0bdb6; color: var(--v2-cinnabar); }
.btn:disabled { opacity: .45; }
.foreshadow-layout { min-height: 640px; display: grid; grid-template-columns: minmax(270px, .8fr) minmax(0, 1.7fr); gap: 12px; }
.list-panel, .editor-panel, .empty-editor { min-width: 0; padding: 12px; border: 1px solid var(--v2-line); border-radius: 7px; background: var(--v2-paper-2); }
.list-tools { display: grid; grid-template-columns: 1fr auto; gap: 7px; }
input, select, textarea { width: 100%; border: 1px solid var(--v2-line-strong); border-radius: 4px; outline: none; background: #fff; color: var(--v2-ink); font: 11.5px/1.6 var(--sans); }
input, select { min-height: 32px; padding: 0 8px; }
textarea { resize: vertical; padding: 7px 8px; }
.result-count { margin: 9px 0 7px; color: var(--v2-ink-3); font-size: 10px; }
.item-list { display: grid; gap: 6px; max-height: calc(100vh - 260px); overflow: auto; }
.item-card { display: grid; grid-template-columns: auto 1fr; gap: 4px 7px; width: 100%; padding: 9px; border: 1px solid var(--v2-line); border-radius: 5px; background: var(--v2-paper); color: var(--v2-ink-2); text-align: left; }
.item-card strong { font-size: 13px; }
.item-card > span:not(.badge) { grid-column: 2; color: var(--v2-ink-3); font-size: 10px; }
.item-card.active { border-color: var(--v2-cinnabar); background: #fffaf4; }
.badge { align-self: start; padding: 1px 5px; border-radius: 999px; background: var(--v2-paper-3); font-size: 9px; }
.badge.paid_off { color: var(--v2-jade); }.badge.abandoned { color: var(--v2-ink-3); }.badge.advanced { color: var(--v2-gold); }.badge.planted { color: var(--v2-cinnabar); }
.overdue { color: var(--v2-cinnabar) !important; }
.editor-head { align-items: flex-start; padding-bottom: 10px; border-bottom: 1px solid var(--v2-line); }
.editor-head h2 { margin: 0; font-size: 20px; }
.warning-banner { margin-top: 10px; padding: 8px 10px; border: 1px solid #dfc8a1; border-radius: 4px; background: #fff8e8; color: #805b19; font-size: 10.5px; }
.form-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 9px; margin-top: 12px; }
.field { display: grid; gap: 4px; }.field > span { color: var(--v2-ink-3); font-size: 10.5px; }.span-2 { grid-column: span 2; }
.inline-actions { display: flex; align-items: end; }
.advanced-section { margin-top: 16px; padding-top: 13px; border-top: 1px solid var(--v2-line); }
.check-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 4px 10px; max-height: 190px; overflow: auto; margin-top: 9px; }
.check-grid label { display: flex; align-items: center; gap: 5px; color: var(--v2-ink-2); font-size: 10.5px; }.check-grid input { width: auto; min-height: auto; }
.empty-list, .empty-editor { min-height: 240px; display: grid; place-items: center; align-content: center; color: var(--v2-ink-3); text-align: center; }.empty-list p, .empty-editor p { margin: 0; font-size: 11px; }
@media (max-width: 960px) { .foreshadow-layout { grid-template-columns: 1fr; } .item-list { max-height: 300px; } }
@media (max-width: 620px) { .page-head { align-items: flex-start; flex-direction: column; } .form-grid, .check-grid { grid-template-columns: 1fr; } .span-2 { grid-column: span 1; } }
</style>

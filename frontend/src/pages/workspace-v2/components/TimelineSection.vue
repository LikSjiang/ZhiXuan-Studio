<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useWorkbenchStore } from '@/models/workbench'
import type { EraEntity, TimelineEvent, WorkbenchDocument } from '@/typings/workbench'
import { chaptersOf, entityId } from '../config/entity-utils'

const props = defineProps<{ document: WorkbenchDocument }>()
const workbench = useWorkbenchStore()
const selectedId = ref<string | null>(null)
const search = ref('')
const eraFilter = ref('all')

const chapters = computed(() => chaptersOf(props.document))
const eras = computed(() => [...props.document.eras].sort((a, b) => a.order - b.order))
const items = computed(() => props.document.timeline)
const sortedItems = computed(() => {
  const eraOrder = new Map(eras.value.map((era) => [era.id, era.order]))
  return [...items.value].sort((left, right) => {
    const eraDiff = (eraOrder.get(left.eraId ?? '') ?? 999) - (eraOrder.get(right.eraId ?? '') ?? 999)
    if (eraDiff) return eraDiff
    return `${left.storyTime ?? ''} ${left.title}`.localeCompare(`${right.storyTime ?? ''} ${right.title}`, 'zh-CN')
  })
})
const filtered = computed(() => {
  const keyword = search.value.trim().toLowerCase()
  return sortedItems.value.filter((item) => {
    const eraMatches = eraFilter.value === 'all' || item.eraId === eraFilter.value
    const keywordMatches = !keyword || `${item.title} ${item.storyTime} ${item.desc}`.toLowerCase().includes(keyword)
    return eraMatches && keywordMatches
  })
})
const selected = computed(() => items.value.find((item) => item.id === selectedId.value) ?? null)
const relatedOptions = computed(() => [
  { key: 'characters', label: '人物', items: props.document.characters },
  { key: 'factions', label: '势力', items: props.document.factions },
  { key: 'locations', label: '地点', items: props.document.locations },
  { key: 'maps', label: '地图', items: props.document.maps },
])

watch(
  () => items.value.map((item) => item.id),
  (ids) => {
    if (!selectedId.value || !ids.includes(selectedId.value)) selectedId.value = ids[0] ?? null
  },
  { immediate: true },
)

function eraLabel(id: string | null | undefined) {
  return eras.value.find((era) => era.id === id)?.name ?? '未指定纪元'
}

function chapterOrder(id: string | null) {
  return id ? chapters.value.findIndex((chapter) => chapter.id === id) + 1 : 0
}

function chapterLabel(id: string | null) {
  return chapters.value.find((chapter) => chapter.id === id)?.label ?? '未指定'
}

function relatedName(id: string) {
  for (const group of relatedOptions.value) {
    const item = group.items.find((entry) => entry.id === id)
    if (item && typeof item.name === 'string') return item.name
  }
  return id
}

function update(patch: Partial<TimelineEvent>) {
  if (!selected.value) return
  workbench.mutateDocument(() => Object.assign(selected.value as TimelineEvent, patch))
}

function createItem() {
  const item: TimelineEvent = {
    id: entityId('event'),
    title: '未命名事件',
    eraId: eras.value[0]?.id ?? null,
    storyTime: '',
    desc: '',
    relatedIds: [],
    revealedInChapterId: null,
    occursChapterId: null,
  }
  workbench.mutateDocument((document) => document.timeline.push(item))
  selectedId.value = item.id
}

function toggleRelated(id: string) {
  if (!selected.value) return
  const current = selected.value.relatedIds ?? []
  update({
    relatedIds: current.includes(id) ? current.filter((item) => item !== id) : [...current, id],
  })
}

function removeItem() {
  if (!selected.value) return
  if (!window.confirm(`删除时间线事件「${selected.value.title}」？`)) return
  const id = selected.value.id
  workbench.mutateDocument((document) => {
    document.timeline = document.timeline.filter((item) => item.id !== id)
  })
}
</script>

<template>
  <div class="timeline-page">
    <header class="page-head">
      <div>
        <p class="eyebrow">结构 · 时间线</p>
        <h1 class="serif">先记事件，再让章纲把它放到正确的位置</h1>
        <p>{{ items.length }} 个事件 · 按纪元与故事内时间排列 · 不自动改写正文</p>
      </div>
      <button class="btn primary" type="button" @click="createItem">+ 新建事件</button>
    </header>

    <div class="timeline-layout">
      <section class="timeline-panel">
        <div class="list-tools">
          <input v-model="search" aria-label="搜索时间线事件" placeholder="搜索事件或故事时间" />
          <select v-model="eraFilter" aria-label="筛选纪元">
            <option value="all">全部纪元</option>
            <option v-for="era in eras" :key="era.id" :value="era.id">{{ era.name }}</option>
          </select>
        </div>
        <div v-if="filtered.length" class="timeline-list">
          <button v-for="item in filtered" :key="item.id" class="event-row" :class="{ active: selectedId === item.id }" type="button" @click="selectedId = item.id">
            <span class="dot" />
            <span class="event-body">
              <span class="event-meta">{{ eraLabel(item.eraId) }} · {{ item.storyTime || '未填故事时间' }}</span>
              <strong class="serif">{{ item.title || '未命名事件' }}</strong>
              <span v-if="chapterOrder(item.occursChapterId) && chapterOrder(item.revealedInChapterId) && chapterOrder(item.revealedInChapterId) < chapterOrder(item.occursChapterId)" class="conflict">揭示早于发生</span>
            </span>
          </button>
        </div>
        <div v-else class="empty-panel"><strong class="serif">还没有时间线事件</strong><p>先记录一件改变世界或人物状态的事。</p></div>
      </section>

      <section v-if="selected" class="editor-panel">
        <div class="editor-head">
          <div><p class="eyebrow">事件档案</p><h2 class="serif">{{ selected.title || '未命名事件' }}</h2></div>
          <button class="btn danger" type="button" @click="removeItem">删除</button>
        </div>
        <div v-if="chapterOrder(selected.occursChapterId) && chapterOrder(selected.revealedInChapterId) && chapterOrder(selected.revealedInChapterId) < chapterOrder(selected.occursChapterId)" class="warning-banner">
          当前事件的“揭示章节”早于“发生章节”。如果这是刻意倒叙，可以保留；检查页会把它标记为时间线冲突提示。
        </div>
        <div class="form-grid">
          <label class="field span-2"><span>事件标题</span><input :value="selected.title" @input="update({ title: ($event.target as HTMLInputElement).value })" /></label>
          <label class="field"><span>所属纪元</span><select :value="selected.eraId ?? ''" @change="update({ eraId: ($event.target as HTMLSelectElement).value || null })"><option value="">未指定</option><option v-for="era in eras" :key="era.id" :value="era.id">{{ era.name }}</option></select></label>
          <label class="field"><span>故事内时间</span><input :value="selected.storyTime" placeholder="例如：灵潮历 302 年秋" @input="update({ storyTime: ($event.target as HTMLInputElement).value })" /></label>
          <label class="field"><span>发生章节</span><select :value="selected.occursChapterId ?? ''" @change="update({ occursChapterId: ($event.target as HTMLSelectElement).value || null })"><option value="">未指定</option><option v-for="chapter in chapters" :key="chapter.id" :value="chapter.id">{{ chapter.label }}</option></select></label>
          <label class="field"><span>揭示章节</span><select :value="selected.revealedInChapterId ?? ''" @change="update({ revealedInChapterId: ($event.target as HTMLSelectElement).value || null })"><option value="">未指定</option><option v-for="chapter in chapters" :key="chapter.id" :value="chapter.id">{{ chapter.label }}</option></select></label>
          <label class="field span-2"><span>事件描述</span><textarea rows="5" :value="selected.desc" placeholder="发生了什么、改变了谁或什么" @input="update({ desc: ($event.target as HTMLTextAreaElement).value })" /></label>
        </div>

        <section class="related-section">
          <div><p class="eyebrow">涉及对象</p><p class="muted">可关联人物、势力、地点和地图；引用 ID 会参与一致性检查。</p></div>
          <div v-for="group in relatedOptions" :key="group.key" class="related-group">
            <span class="related-label">{{ group.label }}</span>
            <div class="check-grid">
              <label v-for="item in group.items" :key="item.id">
                <input type="checkbox" :checked="selected.relatedIds?.includes(item.id)" @change="toggleRelated(item.id)" />
                {{ item.name || item.title || item.id }}
              </label>
            </div>
          </div>
          <div v-if="selected.relatedIds?.length" class="related-chips">
            <span v-for="id in selected.relatedIds" :key="id" class="chip">{{ relatedName(id) }}</span>
          </div>
        </section>
      </section>
      <section v-else class="empty-panel"><strong class="serif">选择一个事件</strong><p>或者先新建一个。</p></section>
    </div>
  </div>
</template>

<style scoped>
.timeline-page { display: grid; gap: 14px; }
.page-head, .editor-head { display: flex; align-items: flex-end; justify-content: space-between; gap: 16px; }
.eyebrow { margin: 0 0 5px; color: var(--v2-cinnabar); font-size: 10.5px; letter-spacing: 1.2px; }
h1 { margin: 0; color: var(--v2-ink); font-size: clamp(24px, 3vw, 32px); }
.page-head p, .muted { margin: 7px 0 0; color: var(--v2-ink-3); font-size: 11px; line-height: 1.65; }
.btn { min-height: 31px; padding: 0 10px; border: 1px solid var(--v2-line-strong); border-radius: 4px; background: var(--v2-paper-2); color: var(--v2-ink-2); font-size: 11px; }
.btn.primary { border-color: var(--v2-cinnabar); background: var(--v2-cinnabar); color: #fff; }
.btn.danger { border-color: #e0bdb6; color: var(--v2-cinnabar); }
.timeline-layout { min-height: 640px; display: grid; grid-template-columns: minmax(280px, .9fr) minmax(0, 1.7fr); gap: 12px; }
.timeline-panel, .editor-panel, .empty-panel { min-width: 0; padding: 12px; border: 1px solid var(--v2-line); border-radius: 7px; background: var(--v2-paper-2); }
.list-tools { display: grid; grid-template-columns: 1fr auto; gap: 7px; }
input, select, textarea { width: 100%; border: 1px solid var(--v2-line-strong); border-radius: 4px; outline: none; background: #fff; color: var(--v2-ink); font: 11.5px/1.6 var(--sans); }
input, select { min-height: 32px; padding: 0 8px; }
textarea { resize: vertical; padding: 7px 8px; }
.timeline-list { position: relative; display: grid; gap: 3px; max-height: calc(100vh - 230px); overflow: auto; margin-top: 13px; padding-left: 14px; }
.timeline-list::before { content: ''; position: absolute; top: 14px; bottom: 14px; left: 5px; width: 1px; background: var(--v2-line-strong); }
.event-row { position: relative; display: flex; gap: 9px; width: 100%; padding: 8px; border: 1px solid transparent; border-radius: 5px; background: transparent; color: var(--v2-ink-2); text-align: left; }
.event-row:hover, .event-row.active { border-color: var(--v2-line-strong); background: var(--v2-paper-3); }
.dot { z-index: 1; width: 8px; height: 8px; flex: none; margin: 4px 0 0 -13px; border: 2px solid var(--v2-paper-2); border-radius: 50%; background: var(--v2-cinnabar); box-shadow: 0 0 0 1px var(--v2-cinnabar); }
.event-body { display: grid; gap: 3px; min-width: 0; }.event-body strong { font-size: 13px; }.event-meta { color: var(--v2-ink-3); font-size: 10px; }.conflict { color: var(--v2-cinnabar); font-size: 10px; }
.editor-head { align-items: flex-start; padding-bottom: 10px; border-bottom: 1px solid var(--v2-line); }.editor-head h2 { margin: 0; font-size: 20px; }
.warning-banner { margin-top: 10px; padding: 8px 10px; border: 1px solid #dfc8a1; border-radius: 4px; background: #fff8e8; color: #805b19; font-size: 10.5px; line-height: 1.6; }
.form-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 9px; margin-top: 12px; }.field { display: grid; gap: 4px; }.field > span { color: var(--v2-ink-3); font-size: 10.5px; }.span-2 { grid-column: span 2; }
.related-section { margin-top: 16px; padding-top: 13px; border-top: 1px solid var(--v2-line); }.related-group { display: grid; grid-template-columns: 48px 1fr; gap: 8px; margin-top: 9px; }.related-label { color: var(--v2-ink-3); font-size: 10.5px; }
.check-grid { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 4px 9px; max-height: 100px; overflow: auto; }.check-grid label { display: flex; align-items: center; gap: 5px; color: var(--v2-ink-2); font-size: 10.5px; }.check-grid input { width: auto; min-height: auto; }
.related-chips { display: flex; flex-wrap: wrap; gap: 5px; margin-top: 10px; }.chip { padding: 2px 7px; border: 1px solid var(--v2-line-strong); border-radius: 999px; color: var(--v2-ink-2); font-size: 10px; }
.empty-panel { display: grid; min-height: 240px; place-items: center; align-content: center; color: var(--v2-ink-3); text-align: center; }.empty-panel p { margin: 0; font-size: 11px; }
@media (max-width: 960px) { .timeline-layout { grid-template-columns: 1fr; } .timeline-list { max-height: 330px; } }
@media (max-width: 620px) { .page-head { align-items: flex-start; flex-direction: column; } .form-grid, .check-grid { grid-template-columns: 1fr; } .span-2 { grid-column: span 1; } .related-group { grid-template-columns: 1fr; } }
</style>

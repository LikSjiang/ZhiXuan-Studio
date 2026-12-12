<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useWorkbenchStore } from '@/models/workbench'
import type {
  Character,
  LocationEntity,
  OutlineArc,
  OutlineChapter,
  OutlineVolume,
  WorkbenchDocument,
} from '@/typings/workbench'
import { entityId, splitList } from '../config/entity-utils'

const props = defineProps<{
  document: WorkbenchDocument
}>()

const workbench = useWorkbenchStore()
const selectedVolumeId = ref<string | null>(null)
const selectedArcId = ref<string | null>(null)
const selectedChapterId = ref<string | null>(null)
const chapterStatuses = [
  { value: 'pending', label: '待写' },
  { value: 'writing', label: '在写' },
  { value: 'written', label: '已写' },
  { value: 'revise', label: '待修' },
] as const

const volumes = computed(() => [...props.document.outline.volumes].sort((a, b) => a.order - b.order))
const selectedVolume = computed(
  () => volumes.value.find((volume) => volume.id === selectedVolumeId.value) ?? null,
)
const selectedArc = computed(
  () => selectedVolume.value?.arcs.find((arc) => arc.id === selectedArcId.value) ?? null,
)
const selectedChapter = computed(
  () => selectedArc.value?.chapters.find((chapter) => chapter.id === selectedChapterId.value) ?? null,
)
const characters = computed(() => props.document.characters)
const locations = computed(() => props.document.locations)
const levels = computed(() => props.document.powerSystem.mainLine.levels)
const foreshadowing = computed(() => props.document.foreshadowing)
const totalChapters = computed(() =>
  volumes.value.reduce((sum, volume) => sum + volume.arcs.reduce((count, arc) => count + arc.chapters.length, 0), 0),
)
const totalWords = computed(() =>
  volumes.value.reduce(
    (sum, volume) =>
      sum +
      volume.arcs.reduce(
        (arcSum, arc) => arcSum + arc.chapters.reduce((chapterSum, chapter) => chapterSum + (chapter.wordCount || 0), 0),
        0,
      ),
    0,
  ),
)

watch(
  () => volumes.value.map((volume) => volume.id),
  (ids) => {
    if (!selectedVolumeId.value || !ids.includes(selectedVolumeId.value)) selectedVolumeId.value = ids[0] ?? null
  },
  { immediate: true },
)

watch(
  selectedVolume,
  (volume) => {
    if (!volume) {
      selectedArcId.value = null
      return
    }
    if (!volume.arcs.some((arc) => arc.id === selectedArcId.value)) selectedArcId.value = volume.arcs[0]?.id ?? null
  },
  { immediate: true },
)

watch(
  selectedArc,
  (arc) => {
    if (!arc) {
      selectedChapterId.value = null
      return
    }
    if (!arc.chapters.some((chapter) => chapter.id === selectedChapterId.value)) {
      selectedChapterId.value = arc.chapters[0]?.id ?? null
    }
  },
  { immediate: true },
)

function selectVolume(volume: OutlineVolume) {
  selectedVolumeId.value = volume.id
  selectedArcId.value = volume.arcs[0]?.id ?? null
  selectedChapterId.value = volume.arcs[0]?.chapters[0]?.id ?? null
}

function selectArc(arc: OutlineArc) {
  selectedArcId.value = arc.id
  selectedChapterId.value = arc.chapters[0]?.id ?? null
}

function addVolume() {
  const volume: OutlineVolume = {
    id: entityId('volume'),
    order: volumes.value.length + 1,
    title: `第${volumes.value.length + 1}卷 未命名卷`,
    goal: '',
    antagonistId: null,
    climax: '',
    wordTarget: 0,
    arcs: [],
  }
  workbench.mutateDocument((document) => document.outline.volumes.push(volume))
  selectVolume(volume)
}

function addArc() {
  if (!selectedVolume.value) return
  const arc: OutlineArc = {
    id: entityId('arc'),
    order: selectedVolume.value.arcs.length + 1,
    title: `第${selectedVolume.value.arcs.length + 1}篇 未命名篇`,
    goal: '',
    maxPowerLevelId: null,
    chapters: [],
  }
  workbench.mutateDocument((document) => {
    document.outline.volumes.find((volume) => volume.id === selectedVolume.value?.id)?.arcs.push(arc)
  })
  selectedArcId.value = arc.id
  selectedChapterId.value = null
}

function addChapter() {
  if (!selectedVolume.value || !selectedArc.value) return
  const chapter: OutlineChapter = {
    id: entityId('chapter'),
    order: selectedArc.value.chapters.length + 1,
    title: '未命名章节',
    summary: '',
    beats: [],
    povCharacterId: null,
    locationIds: [],
    characterIds: [],
    foreshadowingIds: [],
    status: 'pending',
    wordCount: 0,
    conflictLevel: 0,
    notes: '',
  }
  workbench.mutateDocument((document) => {
    const volume = document.outline.volumes.find((item) => item.id === selectedVolume.value?.id)
    const arc = volume?.arcs.find((item) => item.id === selectedArc.value?.id)
    arc?.chapters.push(chapter)
  })
  selectedChapterId.value = chapter.id
}

function updateVolume(patch: Partial<OutlineVolume>) {
  if (!selectedVolume.value) return
  workbench.mutateDocument(() => Object.assign(selectedVolume.value as OutlineVolume, patch))
}

function updateArc(patch: Partial<OutlineArc>) {
  if (!selectedArc.value) return
  workbench.mutateDocument(() => Object.assign(selectedArc.value as OutlineArc, patch))
}

function updateChapter(patch: Partial<OutlineChapter>) {
  if (!selectedChapter.value) return
  workbench.mutateDocument(() => Object.assign(selectedChapter.value as OutlineChapter, patch))
}

function moveVolume(id: string, delta: number) {
  const sorted = [...volumes.value]
  const index = sorted.findIndex((volume) => volume.id === id)
  const target = index + delta
  if (index < 0 || target < 0 || target >= sorted.length) return
  ;[sorted[index], sorted[target]] = [sorted[target]!, sorted[index]!]
  workbench.mutateDocument(() => {
    sorted.forEach((volume, order) => {
      const stored = props.document.outline.volumes.find((item) => item.id === volume.id)
      if (stored) stored.order = order + 1
    })
  })
}

function moveArc(id: string, delta: number) {
  if (!selectedVolume.value) return
  const sorted = [...selectedVolume.value.arcs].sort((a, b) => a.order - b.order)
  const index = sorted.findIndex((arc) => arc.id === id)
  const target = index + delta
  if (index < 0 || target < 0 || target >= sorted.length) return
  ;[sorted[index], sorted[target]] = [sorted[target]!, sorted[index]!]
  workbench.mutateDocument(() => {
    sorted.forEach((arc, order) => {
      const stored = selectedVolume.value?.arcs.find((item) => item.id === arc.id)
      if (stored) stored.order = order + 1
    })
  })
}

function moveChapter(id: string, delta: number) {
  if (!selectedArc.value) return
  const sorted = [...selectedArc.value.chapters].sort((a, b) => a.order - b.order)
  const index = sorted.findIndex((chapter) => chapter.id === id)
  const target = index + delta
  if (index < 0 || target < 0 || target >= sorted.length) return
  ;[sorted[index], sorted[target]] = [sorted[target]!, sorted[index]!]
  workbench.mutateDocument(() => {
    sorted.forEach((chapter, order) => {
      const stored = selectedArc.value?.chapters.find((item) => item.id === chapter.id)
      if (stored) stored.order = order + 1
    })
  })
}

function cleanupChapterReferences(document: WorkbenchDocument, chapterIds: Set<string>) {
  document.characters.forEach((character) => {
    character.firstChapterId = character.firstChapterId && chapterIds.has(character.firstChapterId)
      ? null
      : character.firstChapterId
    character.powerTrack = (character.powerTrack ?? []).filter((track) => !chapterIds.has(track.chapterId))
  })
  document.locations.forEach((location) => {
    if (location.revealChapterId && chapterIds.has(location.revealChapterId)) location.revealChapterId = null
  })
  document.foreshadowing.forEach((item) => {
    const record = item as Record<string, unknown>
    if (typeof record.plantedChapterId === 'string' && chapterIds.has(record.plantedChapterId)) record.plantedChapterId = null
    if (typeof record.plannedPayoffChapterId === 'string' && chapterIds.has(record.plannedPayoffChapterId)) record.plannedPayoffChapterId = null
    if (typeof record.payoffChapterId === 'string' && chapterIds.has(record.payoffChapterId)) record.payoffChapterId = null
    if (Array.isArray(record.advancedChapterIds)) {
      record.advancedChapterIds = record.advancedChapterIds.filter((id) => typeof id !== 'string' || !chapterIds.has(id))
    }
  })
  document.timeline.forEach((item) => {
    const record = item as Record<string, unknown>
    if (typeof record.revealedInChapterId === 'string' && chapterIds.has(record.revealedInChapterId)) {
      record.revealedInChapterId = null
    }
  })
}

function removeVolume() {
  if (!selectedVolume.value) return
  if (!window.confirm(`删除「${selectedVolume.value.title}」及其全部篇纲和章纲？`)) return
  const volumeId = selectedVolume.value.id
  const ids = new Set(
    selectedVolume.value.arcs.flatMap((arc) => arc.chapters.map((chapter) => chapter.id)),
  )
  workbench.mutateDocument((document) => {
    cleanupChapterReferences(document, ids)
    document.outline.volumes = document.outline.volumes.filter((volume) => volume.id !== volumeId)
  })
}

function removeArc() {
  if (!selectedArc.value) return
  if (!window.confirm(`删除「${selectedArc.value.title}」及其章纲？`)) return
  const arcId = selectedArc.value.id
  const ids = new Set(selectedArc.value.chapters.map((chapter) => chapter.id))
  workbench.mutateDocument((document) => {
    cleanupChapterReferences(document, ids)
    const volume = document.outline.volumes.find((item) => item.id === selectedVolume.value?.id)
    if (volume) volume.arcs = volume.arcs.filter((arc) => arc.id !== arcId)
  })
}

function removeChapter() {
  if (!selectedChapter.value) return
  if (!window.confirm(`删除章纲「${selectedChapter.value.title}」？`)) return
  const chapterId = selectedChapter.value.id
  workbench.mutateDocument((document) => {
    cleanupChapterReferences(document, new Set([chapterId]))
    const volume = document.outline.volumes.find((item) => item.id === selectedVolume.value?.id)
    const arc = volume?.arcs.find((item) => item.id === selectedArc.value?.id)
    if (arc) arc.chapters = arc.chapters.filter((chapter) => chapter.id !== chapterId)
  })
}

function updateBeats(value: string) {
  updateChapter({ beats: splitList(value) })
}

function toggleChapterCharacter(character: Character) {
  if (!selectedChapter.value) return
  const current = selectedChapter.value.characterIds ?? []
  updateChapter({
    characterIds: current.includes(character.id)
      ? current.filter((id) => id !== character.id)
      : [...current, character.id],
  })
}

function toggleChapterLocation(location: LocationEntity) {
  if (!selectedChapter.value) return
  const current = selectedChapter.value.locationIds ?? []
  updateChapter({
    locationIds: current.includes(location.id)
      ? current.filter((id) => id !== location.id)
      : [...current, location.id],
  })
}

function toggleForeshadow(id: string) {
  if (!selectedChapter.value) return
  const current = selectedChapter.value.foreshadowingIds ?? []
  updateChapter({
    foreshadowingIds: current.includes(id) ? current.filter((item) => item !== id) : [...current, id],
  })
}

function statusLabel(value: string) {
  return chapterStatuses.find((status) => status.value === value)?.label ?? value
}
</script>

<template>
  <div class="outline-page">
    <header class="page-head">
      <div>
        <p class="eyebrow">结构 · 大纲</p>
        <h1 class="serif">把卷、篇、章排成一条可执行的路线</h1>
        <p>{{ volumes.length }} 卷 · {{ totalChapters }} 章纲 · {{ totalWords.toLocaleString('zh-CN') }} 字</p>
      </div>
      <button class="btn primary" type="button" @click="addVolume">+ 新建卷</button>
    </header>

    <div class="outline-layout">
      <aside class="tree-panel">
        <div v-if="volumes.length" class="tree">
          <section v-for="volume in volumes" :key="volume.id" class="volume-node">
            <button class="volume-title" :class="{ active: selectedVolumeId === volume.id }" type="button" @click="selectVolume(volume)">
              <span>卷 {{ volume.order }}</span>{{ volume.title }}
            </button>
            <div v-for="arc in [...volume.arcs].sort((a, b) => a.order - b.order)" :key="arc.id" class="arc-node">
              <button :class="{ active: selectedArcId === arc.id }" type="button" @click="selectArc(arc)">
                篇 {{ arc.order }} · {{ arc.title }}
              </button>
              <button v-for="chapter in [...arc.chapters].sort((a, b) => a.order - b.order)" :key="chapter.id" class="chapter-node" :class="{ active: selectedChapterId === chapter.id }" type="button" @click="selectedArcId = arc.id; selectedChapterId = chapter.id">
                {{ chapter.order }}. {{ chapter.title }}
                <span class="status" :class="chapter.status">{{ statusLabel(chapter.status) }}</span>
              </button>
            </div>
          </section>
        </div>
        <div v-else class="empty-tree"><strong class="serif">还没有大纲</strong><p>先新建第一卷。</p><button class="btn" type="button" @click="addVolume">新建第一卷</button></div>
      </aside>

      <section class="editor-panel">
        <template v-if="selectedVolume">
          <div class="section-head">
            <div><p class="eyebrow">卷纲</p><h2 class="serif">{{ selectedVolume.title }}</h2></div>
            <div class="head-actions"><button class="btn" type="button" @click="moveVolume(selectedVolume.id, -1)">↑</button><button class="btn" type="button" @click="moveVolume(selectedVolume.id, 1)">↓</button><button class="btn danger" type="button" @click="removeVolume">删除卷</button></div>
          </div>
          <div class="form-grid">
            <label class="field"><span>卷名</span><input :value="selectedVolume.title" @input="updateVolume({ title: ($event.target as HTMLInputElement).value })" /></label>
            <label class="field"><span>计划字数</span><input type="number" min="0" :value="selectedVolume.wordTarget" @input="updateVolume({ wordTarget: Number(($event.target as HTMLInputElement).value) })" /></label>
            <label class="field"><span>主要对手</span><select :value="selectedVolume.antagonistId ?? ''" @change="updateVolume({ antagonistId: ($event.target as HTMLSelectElement).value || null })"><option value="">未指定</option><option v-for="character in characters" :key="character.id" :value="character.id">{{ character.name }}</option></select></label>
            <label class="field"><span>卷目标</span><input :value="selectedVolume.goal" @input="updateVolume({ goal: ($event.target as HTMLInputElement).value })" /></label>
            <label class="field span-2"><span>卷高潮</span><textarea rows="2" :value="selectedVolume.climax" @input="updateVolume({ climax: ($event.target as HTMLTextAreaElement).value })" /></label>
          </div>

          <div class="section-head nested-head"><div><p class="eyebrow">篇纲</p><h2 class="serif">{{ selectedArc?.title ?? '请选择或新建一篇' }}</h2></div><button class="btn" type="button" @click="addArc">+ 新建篇</button></div>
          <template v-if="selectedArc">
            <div class="form-grid">
              <label class="field"><span>篇名</span><input :value="selectedArc.title" @input="updateArc({ title: ($event.target as HTMLInputElement).value })" /></label>
              <label class="field"><span>篇目标</span><input :value="selectedArc.goal" @input="updateArc({ goal: ($event.target as HTMLInputElement).value })" /></label>
              <label class="field"><span>本篇境界上限</span><select :value="selectedArc.maxPowerLevelId ?? ''" @change="updateArc({ maxPowerLevelId: ($event.target as HTMLSelectElement).value || null })"><option value="">不限制</option><option v-for="level in levels" :key="level.id" :value="level.id">{{ level.name }}</option></select></label>
              <div class="inline-actions"><button class="btn" type="button" @click="moveArc(selectedArc.id, -1)">↑</button><button class="btn" type="button" @click="moveArc(selectedArc.id, 1)">↓</button><button class="btn danger" type="button" @click="removeArc">删除篇</button></div>
            </div>

            <div class="section-head nested-head"><div><p class="eyebrow">章纲</p><h2 class="serif">{{ selectedChapter?.title ?? '请选择或新建一章' }}</h2></div><button class="btn primary" type="button" @click="addChapter">+ 新建章纲</button></div>
            <template v-if="selectedChapter">
              <div class="form-grid chapter-grid">
                <label class="field"><span>章节名</span><input :value="selectedChapter.title" @input="updateChapter({ title: ($event.target as HTMLInputElement).value })" /></label>
                <label class="field"><span>状态</span><select :value="selectedChapter.status" @change="updateChapter({ status: ($event.target as HTMLSelectElement).value as OutlineChapter['status'] })"><option v-for="status in chapterStatuses" :key="status.value" :value="status.value">{{ status.label }}</option></select></label>
                <label class="field"><span>视角人物</span><select :value="selectedChapter.povCharacterId ?? ''" @change="updateChapter({ povCharacterId: ($event.target as HTMLSelectElement).value || null })"><option value="">未指定</option><option v-for="character in characters" :key="character.id" :value="character.id">{{ character.name }}</option></select></label>
                <label class="field"><span>实际字数</span><input type="number" min="0" :value="selectedChapter.wordCount" @input="updateChapter({ wordCount: Number(($event.target as HTMLInputElement).value) })" /></label>
                <label class="field"><span>冲突强度（0–10）</span><input type="number" min="0" max="10" :value="selectedChapter.conflictLevel" @input="updateChapter({ conflictLevel: Number(($event.target as HTMLInputElement).value) })" /></label>
                <div class="inline-actions"><button class="btn" type="button" @click="moveChapter(selectedChapter.id, -1)">↑</button><button class="btn" type="button" @click="moveChapter(selectedChapter.id, 1)">↓</button><button class="btn danger" type="button" @click="removeChapter">删除章</button></div>
                <label class="field span-2"><span>一句话摘要</span><textarea rows="3" :value="selectedChapter.summary" @input="updateChapter({ summary: ($event.target as HTMLTextAreaElement).value })" /></label>
                <label class="field span-2"><span>节拍</span><input :value="(selectedChapter.beats ?? []).join('，')" placeholder="起，承，转，合" @input="updateBeats(($event.target as HTMLInputElement).value)" /></label>
                <label class="field span-2"><span>备注 / 避免事项</span><textarea rows="3" :value="selectedChapter.notes" @input="updateChapter({ notes: ($event.target as HTMLTextAreaElement).value })" /></label>
              </div>

              <div class="link-grid">
                <section class="link-card"><p class="eyebrow">出场人物</p><div class="check-list"><label v-for="character in characters" :key="character.id"><input type="checkbox" :checked="selectedChapter.characterIds?.includes(character.id)" @change="toggleChapterCharacter(character)" />{{ character.name }}</label><span v-if="!characters.length" class="muted">还没有人物。</span></div></section>
                <section class="link-card"><p class="eyebrow">场景地点</p><div class="check-list"><label v-for="location in locations" :key="location.id"><input type="checkbox" :checked="selectedChapter.locationIds?.includes(location.id)" @change="toggleChapterLocation(location)" />{{ location.name }}</label><span v-if="!locations.length" class="muted">还没有地点。</span></div></section>
                <section class="link-card"><p class="eyebrow">本章伏笔</p><div class="check-list"><label v-for="item in foreshadowing" :key="item.id"><input type="checkbox" :checked="selectedChapter.foreshadowingIds?.includes(item.id)" @change="toggleForeshadow(item.id)" />{{ item.title }}</label><span v-if="!foreshadowing.length" class="muted">还没有伏笔条目。</span></div></section>
              </div>
            </template>
            <div v-else class="empty-editor"><p>当前篇还没有章纲。</p><button class="btn" type="button" @click="addChapter">新增第一章</button></div>
          </template>
        </template>
      </section>
    </div>
  </div>
</template>

<style scoped>
.outline-page { display: grid; gap: 14px; }
.page-head { display: flex; align-items: flex-end; justify-content: space-between; gap: 18px; }
.eyebrow { margin: 0 0 5px; color: var(--v2-cinnabar); font-size: 10.5px; letter-spacing: 1.2px; }
h1 { margin: 0; color: var(--v2-ink); font-size: clamp(24px, 3vw, 32px); }
.page-head p { margin: 7px 0 0; color: var(--v2-ink-3); font-size: 12px; }
.btn { min-height: 31px; padding: 0 9px; border: 1px solid var(--v2-line-strong); border-radius: 4px; background: var(--v2-paper-2); color: var(--v2-ink-2); font-size: 11px; }
.btn.primary { border-color: var(--v2-cinnabar); background: var(--v2-cinnabar); color: #fff; }
.btn.danger { border-color: #e0bdb6; color: var(--v2-cinnabar); }
.outline-layout { min-height: 680px; display: grid; grid-template-columns: minmax(260px, .75fr) minmax(0, 1.7fr); gap: 12px; }
.tree-panel, .editor-panel { min-width: 0; padding: 12px; border: 1px solid var(--v2-line); border-radius: 7px; background: var(--v2-paper-2); }
.tree-panel { align-self: start; max-height: calc(100vh - 190px); overflow: auto; }
.volume-node { margin-bottom: 9px; }
.volume-title, .arc-node > button, .chapter-node { width: 100%; padding: 7px 8px; border: 1px solid transparent; border-radius: 4px; background: transparent; color: var(--v2-ink-2); text-align: left; font-size: 11.5px; }
.volume-title { font-family: var(--serif); font-size: 13px; font-weight: 600; }
.volume-title span { display: inline-block; margin-right: 6px; color: var(--v2-cinnabar); font-size: 10px; }
.arc-node { margin-left: 10px; padding-top: 3px; }
.arc-node > button { color: var(--v2-ink-3); }
.chapter-node { display: flex; align-items: center; justify-content: space-between; gap: 6px; margin-left: 12px; color: var(--v2-ink-2); }
.volume-title:hover, .arc-node > button:hover, .chapter-node:hover { background: var(--v2-paper-3); }
.volume-title.active, .arc-node > button.active, .chapter-node.active { border-color: var(--v2-line-strong); background: var(--v2-paper-3); color: var(--v2-ink); }
.status { padding: 1px 5px; border-radius: 999px; background: var(--v2-paper); color: var(--v2-ink-3); font-size: 9px; white-space: nowrap; }
.status.written { color: var(--v2-jade); }
.status.writing { color: var(--v2-gold); }
.status.revise { color: var(--v2-cinnabar); }
.empty-tree, .empty-editor { min-height: 220px; display: grid; place-items: center; align-content: center; gap: 8px; color: var(--v2-ink-3); text-align: center; }
.empty-tree p, .empty-editor p { margin: 0; font-size: 12px; }
.section-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 12px; padding-bottom: 9px; border-bottom: 1px solid var(--v2-line); }
.section-head h2 { margin: 0; font-size: 19px; }
.head-actions, .inline-actions { display: flex; align-items: center; gap: 5px; flex-wrap: wrap; }
.nested-head { margin-top: 16px; padding-top: 13px; }
.form-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 9px; margin-top: 11px; }
.field { display: grid; gap: 4px; }
.field > span { color: var(--v2-ink-3); font-size: 10.5px; }
input, select, textarea { width: 100%; border: 1px solid var(--v2-line-strong); border-radius: 4px; outline: none; background: #fff; color: var(--v2-ink); font: 11.5px/1.6 var(--sans); }
input, select { min-height: 32px; padding: 0 8px; }
textarea { resize: vertical; padding: 7px 8px; }
input:focus, select:focus, textarea:focus { border-color: var(--v2-cinnabar); box-shadow: 0 0 0 2px color-mix(in srgb, var(--v2-cinnabar) 12%, transparent); }
.span-2 { grid-column: span 2; }
.link-grid { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 8px; margin-top: 13px; }
.link-card { min-width: 0; padding: 10px; border: 1px solid var(--v2-line); border-radius: 5px; background: var(--v2-paper); }
.check-list { display: grid; gap: 4px; max-height: 150px; overflow: auto; }
.check-list label { display: flex; align-items: center; gap: 5px; color: var(--v2-ink-2); font-size: 10.5px; }
.check-list input { width: auto; min-height: auto; }
.muted { color: var(--v2-ink-3); font-size: 10.5px; }
@media (max-width: 1000px) { .outline-layout { grid-template-columns: 1fr; } .tree-panel { max-height: 300px; } .link-grid { grid-template-columns: 1fr; } }
@media (max-width: 620px) { .page-head { align-items: flex-start; flex-direction: column; } .form-grid { grid-template-columns: 1fr; } .span-2 { grid-column: span 1; } }
</style>

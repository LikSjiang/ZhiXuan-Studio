<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useWorkbenchStore } from '@/models/workbench'
import type { Faction, WorkbenchDocument } from '@/typings/workbench'
import { entityId, joinList, splitList } from '../config/entity-utils'

const props = defineProps<{
  document: WorkbenchDocument
}>()

const workbench = useWorkbenchStore()
const selectedId = ref<string | null>(null)
const search = ref('')
const typeFilter = ref('全部')
const factionTypes = ['宗门', '王朝', '世家', '妖族部落', '散修盟', '秘境遗族', '魔道', '其他']
const tiers = ['超一流', '一流', '二流', '三流', '隐世']

const factions = computed(() => props.document.factions)
const selected = computed(() => factions.value.find((faction) => faction.id === selectedId.value) ?? null)
const filtered = computed(() => {
  const keyword = search.value.trim().toLowerCase()
  return factions.value.filter((faction) => {
    const typeMatches = typeFilter.value === '全部' || faction.type === typeFilter.value
    const keywordMatches =
      !keyword ||
      `${faction.name} ${faction.type} ${faction.tier} ${faction.creed}`.toLowerCase().includes(keyword)
    return typeMatches && keywordMatches
  })
})
const members = computed(() =>
  selected.value
    ? props.document.characters.filter((character) => character.factionId === selected.value?.id)
    : [],
)
const ownedLocations = computed(() =>
  selected.value
    ? props.document.locations.filter((location) => location.ownerFactionId === selected.value?.id)
    : [],
)
const polygonOptions = computed(() =>
  props.document.maps.flatMap((map) =>
    (map.polygons ?? []).map((polygon) => {
      const owner = factions.value.find((faction) => faction.id === polygon.factionId)
      return {
        id: polygon.id,
        label: `${map.name} · ${owner?.name ?? '未归属疆域'}`,
      }
    }),
  ),
)

watch(
  () => factions.value.map((faction) => faction.id),
  (ids) => {
    if (!selectedId.value || !ids.includes(selectedId.value)) selectedId.value = ids[0] ?? null
  },
  { immediate: true },
)

function nameOf(list: Array<Record<string, unknown>>, id: string | null) {
  if (!id) return '—'
  const item = list.find((entry) => entry.id === id)
  return typeof item?.name === 'string' ? item.name : '—'
}

function createFaction() {
  const faction: Faction = {
    id: entityId('faction'),
    name: '未命名势力',
    type: '宗门',
    tier: '一流',
    leaderId: null,
    seatPlaceId: null,
    territoryPolygonId: null,
    creed: '',
    resources: [],
    enemyIds: [],
    notes: '',
  }
  workbench.mutateDocument((document) => {
    document.factions.unshift(faction)
  })
  selectedId.value = faction.id
}

function updateFaction(patch: Partial<Faction>) {
  if (!selected.value) return
  workbench.mutateDocument(() => {
    Object.assign(selected.value as Faction, patch)
  })
}

function setLeader(characterId: string) {
  if (!selected.value) return
  const factionId = selected.value.id
  workbench.mutateDocument((document) => {
    const faction = document.factions.find((item) => item.id === factionId)
    if (!faction) return
    faction.leaderId = characterId || null
    if (characterId) {
      const character = document.characters.find((item) => item.id === characterId)
      if (character) character.factionId = factionId
    }
  })
}

function setSeat(locationId: string) {
  if (!selected.value) return
  const factionId = selected.value.id
  workbench.mutateDocument((document) => {
    const faction = document.factions.find((item) => item.id === factionId)
    if (!faction) return
    faction.seatPlaceId = locationId || null
    if (locationId) {
      const location = document.locations.find((item) => item.id === locationId)
      if (location) location.ownerFactionId = factionId
    }
  })
}

function toggleEnemy(enemyId: string) {
  if (!selected.value) return
  const current = selected.value.enemyIds ?? []
  updateFaction({
    enemyIds: current.includes(enemyId)
      ? current.filter((id) => id !== enemyId)
      : [...current, enemyId],
  })
}

function removeFaction() {
  if (!selected.value) return
  if (!window.confirm(`删除势力「${selected.value.name}」？相关人物归属和地点归属会被清空。`)) return
  const factionId = selected.value.id
  workbench.mutateDocument((document) => {
    document.factions = document.factions.filter((faction) => faction.id !== factionId)
    document.characters.forEach((character) => {
      if (character.factionId === factionId) character.factionId = null
    })
    document.locations.forEach((location) => {
      if (location.ownerFactionId === factionId) location.ownerFactionId = null
    })
    document.factions.forEach((faction) => {
      faction.enemyIds = (faction.enemyIds ?? []).filter((id) => id !== factionId)
    })
    document.maps.forEach((map) => {
      map.polygons.forEach((polygon) => {
        if (polygon.factionId === factionId) polygon.factionId = null
      })
    })
  })
}
</script>

<template>
  <div class="faction-page">
    <header class="page-head">
      <div>
        <p class="eyebrow">设定 · 势力</p>
        <h1 class="serif">势力不是名字，是关系与地盘</h1>
        <p>把掌门、驻地、疆域、敌对势力和人物归属连在一起，地图与人物页会同步复用。</p>
      </div>
      <button class="btn primary" type="button" @click="createFaction">+ 新建势力</button>
    </header>

    <div class="faction-layout">
      <section class="list-panel">
        <div class="list-tools">
          <input v-model="search" aria-label="搜索势力" placeholder="搜索名称、类型或宗旨" />
          <select v-model="typeFilter" aria-label="筛选势力类型">
            <option>全部</option>
            <option v-for="type in factionTypes" :key="type">{{ type }}</option>
          </select>
        </div>
        <p class="result-count">{{ filtered.length }} / {{ factions.length }} 个势力</p>

        <div v-if="filtered.length" class="faction-list">
          <button
            v-for="faction in filtered"
            :key="faction.id"
            class="faction-card"
            :class="{ active: selectedId === faction.id }"
            type="button"
            @click="selectedId = faction.id"
          >
            <span class="faction-type">{{ faction.type }} · {{ faction.tier }}</span>
            <strong class="serif">{{ faction.name || '未命名势力' }}</strong>
            <span class="faction-leader">掌门：{{ nameOf(props.document.characters, faction.leaderId) }}</span>
            <span class="faction-seat">驻地：{{ nameOf(props.document.locations, faction.seatPlaceId) }}</span>
          </button>
        </div>
        <div v-else class="empty-list">
          <strong class="serif">还没有势力</strong>
          <p>先创建一个宗门或王朝，再慢慢补人物与地盘。</p>
          <button class="btn" type="button" @click="createFaction">新建第一个势力</button>
        </div>
      </section>

      <section v-if="selected" class="editor-panel">
        <div class="editor-head">
          <div>
            <p class="eyebrow">势力档案</p>
            <h2 class="serif">{{ selected.name || '未命名势力' }}</h2>
          </div>
          <button class="btn danger" type="button" @click="removeFaction">删除</button>
        </div>

        <div class="form-grid">
          <label class="field">
            <span>名称</span>
            <input
              :value="selected.name"
              @input="updateFaction({ name: ($event.target as HTMLInputElement).value })"
            />
          </label>
          <label class="field">
            <span>类型</span>
            <select
              :value="selected.type"
              @change="updateFaction({ type: ($event.target as HTMLSelectElement).value })"
            >
              <option v-for="type in factionTypes" :key="type">{{ type }}</option>
            </select>
          </label>
          <label class="field">
            <span>品级</span>
            <select
              :value="selected.tier"
              @change="updateFaction({ tier: ($event.target as HTMLSelectElement).value })"
            >
              <option v-for="tier in tiers" :key="tier">{{ tier }}</option>
            </select>
          </label>
          <label class="field">
            <span>掌门 / 首领</span>
            <select :value="selected.leaderId ?? ''" @change="setLeader(($event.target as HTMLSelectElement).value)">
              <option value="">未指定</option>
              <option v-for="character in props.document.characters" :key="character.id" :value="character.id">
                {{ character.name }}
              </option>
            </select>
          </label>
          <label class="field">
            <span>驻地</span>
            <select :value="selected.seatPlaceId ?? ''" @change="setSeat(($event.target as HTMLSelectElement).value)">
              <option value="">未指定</option>
              <option v-for="location in props.document.locations" :key="location.id" :value="location.id">
                {{ location.name }}
              </option>
            </select>
          </label>
          <label class="field">
            <span>疆域多边形</span>
            <select
              :value="selected.territoryPolygonId ?? ''"
              @change="updateFaction({ territoryPolygonId: ($event.target as HTMLSelectElement).value || null })"
            >
              <option value="">未指定</option>
              <option v-for="polygon in polygonOptions" :key="polygon.id" :value="polygon.id">
                {{ polygon.label }}
              </option>
            </select>
          </label>
          <label class="field span-2">
            <span>宗旨</span>
            <textarea
              rows="3"
              :value="selected.creed"
              @input="updateFaction({ creed: ($event.target as HTMLTextAreaElement).value })"
            />
          </label>
          <label class="field span-2">
            <span>资源</span>
            <input
              :value="joinList(selected.resources)"
              placeholder="用逗号分隔，例如：灵矿，丹房，剑冢"
              @input="updateFaction({ resources: splitList(($event.target as HTMLInputElement).value) })"
            />
          </label>
          <label class="field span-2">
            <span>备注</span>
            <textarea
              rows="3"
              :value="selected.notes"
              @input="updateFaction({ notes: ($event.target as HTMLTextAreaElement).value })"
            />
          </label>
        </div>

        <section class="subsection">
          <div class="subsection-head">
            <h3 class="serif">关联势力</h3>
            <span>选择敌对势力</span>
          </div>
          <div class="enemy-grid">
            <label v-for="faction in factions.filter((item) => item.id !== selected?.id)" :key="faction.id">
              <input
                type="checkbox"
                :checked="selected.enemyIds?.includes(faction.id)"
                @change="toggleEnemy(faction.id)"
              />
              {{ faction.name }}
            </label>
            <p v-if="factions.length < 2">至少再建一个势力，才能设置敌对关系。</p>
          </div>
        </section>

        <div class="link-grid">
          <section class="link-card">
            <p class="eyebrow">人物归属</p>
            <h3 class="serif">{{ members.length }} 人</h3>
            <div class="chip-list">
              <span v-for="character in members" :key="character.id" class="chip">{{ character.name }}</span>
              <span v-if="!members.length" class="muted">暂无人物归入本势力。</span>
            </div>
          </section>
          <section class="link-card">
            <p class="eyebrow">地点归属</p>
            <h3 class="serif">{{ ownedLocations.length }} 处</h3>
            <div class="chip-list">
              <span v-for="location in ownedLocations" :key="location.id" class="chip">{{ location.name }}</span>
              <span v-if="!ownedLocations.length" class="muted">暂无地点归入本势力。</span>
            </div>
          </section>
        </div>
      </section>

      <section v-else class="editor-panel blank-editor">
        <span class="blank-glyph serif">势</span>
        <h2 class="serif">选择一个势力开始编辑</h2>
        <p>关系、驻地和资源都可以逐步补充。</p>
      </section>
    </div>
  </div>
</template>

<style scoped>
.faction-page { display: grid; gap: 15px; }
.page-head { display: flex; align-items: flex-end; justify-content: space-between; gap: 18px; }
.eyebrow { margin: 0 0 5px; color: var(--v2-cinnabar); font-size: 10.5px; letter-spacing: 1.2px; }
h1 { margin: 0; color: var(--v2-ink); font-size: clamp(24px, 3vw, 32px); }
.page-head p { max-width: 740px; margin: 7px 0 0; color: var(--v2-ink-3); font-size: 12px; line-height: 1.7; }
.btn { min-height: 33px; padding: 0 11px; border: 1px solid var(--v2-line-strong); border-radius: 4px; background: var(--v2-paper-2); color: var(--v2-ink-2); font-size: 11px; }
.btn.primary { border-color: var(--v2-cinnabar); background: var(--v2-cinnabar); color: #fff; }
.btn.danger { border-color: #e0bdb6; color: var(--v2-cinnabar); }
.faction-layout { min-height: 600px; display: grid; grid-template-columns: minmax(250px, 0.78fr) minmax(0, 1.5fr); gap: 12px; }
.list-panel, .editor-panel { min-width: 0; padding: 13px; border: 1px solid var(--v2-line); border-radius: 7px; background: var(--v2-paper-2); }
.list-panel { align-self: start; }
.list-tools { display: grid; grid-template-columns: minmax(0, 1fr) 108px; gap: 7px; }
input, select, textarea { width: 100%; border: 1px solid var(--v2-line-strong); border-radius: 4px; outline: none; background: #fff; color: var(--v2-ink); font: 12px/1.6 var(--sans); }
input, select { min-height: 33px; padding: 0 8px; }
textarea { resize: vertical; padding: 8px 9px; }
input:focus, select:focus, textarea:focus { border-color: var(--v2-cinnabar); box-shadow: 0 0 0 2px color-mix(in srgb, var(--v2-cinnabar) 12%, transparent); }
.result-count { margin: 8px 1px; color: var(--v2-ink-3); font-size: 10.5px; }
.faction-list { display: grid; gap: 5px; }
.faction-card { display: grid; gap: 3px; padding: 10px; border: 1px solid transparent; border-radius: 4px; background: transparent; text-align: left; }
.faction-card:hover { background: var(--v2-paper-3); }
.faction-card.active { border-color: var(--v2-line-strong); background: var(--v2-paper-3); }
.faction-type { color: var(--v2-cinnabar); font-size: 10px; }
.faction-card strong { font-size: 15px; }
.faction-leader, .faction-seat { overflow: hidden; color: var(--v2-ink-3); font-size: 10.5px; text-overflow: ellipsis; white-space: nowrap; }
.empty-list, .blank-editor { min-height: 220px; display: grid; place-items: center; align-content: center; gap: 8px; padding: 22px; color: var(--v2-ink-3); text-align: center; }
.empty-list p, .blank-editor p { margin: 0; font-size: 12px; }
.blank-glyph { width: 48px; height: 48px; border-radius: 5px; background: var(--v2-paper-3); color: var(--v2-ink-2); font-size: 23px; line-height: 48px; }
.editor-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 12px; padding-bottom: 10px; border-bottom: 1px solid var(--v2-line); }
.editor-head h2 { margin: 0; font-size: 21px; }
.form-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 10px; margin-top: 13px; }
.field { display: grid; gap: 4px; }
.field > span { color: var(--v2-ink-3); font-size: 10.5px; }
.span-2 { grid-column: span 2; }
.subsection { margin-top: 14px; padding-top: 12px; border-top: 1px solid var(--v2-line); }
.subsection-head { display: flex; align-items: baseline; justify-content: space-between; gap: 10px; }
.subsection-head h3 { margin: 0; font-size: 15px; }
.subsection-head span { color: var(--v2-ink-3); font-size: 10.5px; }
.enemy-grid { display: flex; flex-wrap: wrap; gap: 8px 14px; margin-top: 9px; }
.enemy-grid label { display: inline-flex; align-items: center; gap: 5px; color: var(--v2-ink-2); font-size: 11px; }
.enemy-grid input { width: auto; min-height: auto; }
.enemy-grid p { width: 100%; margin: 0; color: var(--v2-ink-3); font-size: 11px; }
.link-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 9px; margin-top: 14px; }
.link-card { padding: 11px 12px; border: 1px solid var(--v2-line); border-radius: 5px; background: color-mix(in srgb, var(--v2-paper) 55%, #fff); }
.link-card h3 { margin: 0 0 7px; font-size: 17px; }
.chip-list { display: flex; flex-wrap: wrap; gap: 5px; }
.chip { padding: 2px 7px; border: 1px solid var(--v2-line-strong); border-radius: 999px; background: var(--v2-paper-2); color: var(--v2-ink-2); font-size: 10.5px; }
.muted { color: var(--v2-ink-3); font-size: 11px; }
@media (max-width: 1000px) { .faction-layout { grid-template-columns: 1fr; } }
@media (max-width: 680px) { .page-head { align-items: flex-start; flex-direction: column; } .form-grid, .link-grid { grid-template-columns: 1fr; } .span-2 { grid-column: span 1; } }
</style>

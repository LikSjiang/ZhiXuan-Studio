<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useWorkbenchStore } from '@/models/workbench'
import type { LocationEntity, MapLayer, WorkbenchDocument } from '@/typings/workbench'
import { chaptersOf, entityId } from '../config/entity-utils'

const props = defineProps<{
  document: WorkbenchDocument
}>()

const workbench = useWorkbenchStore()
const selectedId = ref<string | null>(null)
const search = ref('')
const typeFilter = ref('全部')
const mapFilter = ref('全部')

const locationTypes = [
  { value: 'city', label: '城池' },
  { value: 'sect', label: '宗门' },
  { value: 'secret_realm', label: '秘境' },
  { value: 'danger', label: '险地' },
  { value: 'pass', label: '关隘' },
  { value: 'teleport', label: '传送阵' },
  { value: 'battlefield', label: '战场遗迹' },
  { value: 'planet', label: '星球' },
  { value: 'star', label: '恒星' },
  { value: 'galaxy', label: '星系' },
  { value: 'other', label: '其他' },
]

const locations = computed(() => props.document.locations)
const selected = computed(() => locations.value.find((location) => location.id === selectedId.value) ?? null)
const selectedMap = computed(() =>
  props.document.maps.find((map) => map.id === selected.value?.mapId) ?? null,
)
const layerOptions = computed<MapLayer[]>(() => selectedMap.value?.layers ?? [])
const chapters = computed(() => chaptersOf(props.document))
const chapterUsage = computed(() =>
  selected.value ? chapters.value.filter((chapter) => chapter.locationIds.includes(selected.value!.id)) : [],
)
const parentOptions = computed(() => locations.value.filter((location) => location.id !== selected.value?.id))
const locationChildren = computed(() =>
  selected.value ? locations.value.filter((location) => location.parentId === selected.value?.id) : [],
)
const originCharacters = computed(() =>
  selected.value
    ? props.document.characters.filter((character) => character.originPlaceId === selected.value?.id)
    : [],
)
const filtered = computed(() => {
  const keyword = search.value.trim().toLowerCase()
  return locations.value.filter((location) => {
    const typeMatches = typeFilter.value === '全部' || location.type === typeFilter.value
    const mapMatches = mapFilter.value === '全部' || location.mapId === mapFilter.value
    const keywordMatches =
      !keyword || `${location.name} ${location.desc} ${location.scaleHint}`.toLowerCase().includes(keyword)
    return typeMatches && mapMatches && keywordMatches
  })
})

watch(
  () => locations.value.map((location) => location.id),
  (ids) => {
    if (!selectedId.value || !ids.includes(selectedId.value)) selectedId.value = ids[0] ?? null
  },
  { immediate: true },
)

function typeLabel(value: string) {
  return locationTypes.find((type) => type.value === value)?.label ?? value
}

function nameOf(list: Array<Record<string, unknown>>, id: string | null) {
  if (!id) return '—'
  const item = list.find((entry) => entry.id === id)
  return typeof item?.name === 'string' ? item.name : '—'
}

function addMarker(location: LocationEntity) {
  const map = props.document.maps.find((item) => item.id === location.mapId)
  if (map && !map.markers.includes(location.id)) map.markers.push(location.id)
}

function removeMarkerFromAll(locationId: string) {
  props.document.maps.forEach((map) => {
    map.markers = map.markers.filter((id) => id !== locationId)
  })
}

function createLocation() {
  const map = props.document.maps[0] ?? null
  const location: LocationEntity = {
    id: entityId('location'),
    name: '未命名地点',
    type: 'city',
    parentId: null,
    mapId: map?.id ?? null,
    childMapId: null,
    layerId: map?.layers[0]?.id ?? null,
    x: 0.5,
    y: 0.5,
    scaleHint: '',
    desc: '',
    ownerFactionId: null,
    eraIds: [],
    revealChapterId: null,
  }
  workbench.mutateDocument((document) => {
    document.locations.unshift(location)
    const targetMap = document.maps.find((item) => item.id === location.mapId)
    if (targetMap) targetMap.markers.push(location.id)
  })
  selectedId.value = location.id
}

function updateLocation(patch: Partial<LocationEntity>) {
  if (!selected.value) return
  workbench.mutateDocument(() => {
    Object.assign(selected.value as LocationEntity, patch)
  })
}

function setMap(mapId: string) {
  if (!selected.value) return
  const locationId = selected.value.id
  workbench.mutateDocument((document) => {
    const location = document.locations.find((item) => item.id === locationId)
    if (!location) return
    document.maps.forEach((map) => {
      map.markers = map.markers.filter((id) => id !== locationId)
    })
    location.mapId = mapId || null
    const map = document.maps.find((item) => item.id === mapId)
    location.layerId = map?.layers[0]?.id ?? null
    if (map) map.markers.push(locationId)
  })
}

function toggleEra(eraId: string) {
  if (!selected.value) return
  const current = selected.value.eraIds ?? []
  updateLocation({
    eraIds: current.includes(eraId) ? current.filter((id) => id !== eraId) : [...current, eraId],
  })
}

function removeLocation() {
  if (!selected.value) return
  if (!window.confirm(`删除地点「${selected.value.name}」？相关人物、势力和章纲引用会被清理。`)) return
  const locationId = selected.value.id
  workbench.mutateDocument((document) => {
    document.locations = document.locations.filter((location) => location.id !== locationId)
    document.locations.forEach((location) => {
      if (location.parentId === locationId) location.parentId = null
    })
    document.characters.forEach((character) => {
      if (character.originPlaceId === locationId) character.originPlaceId = null
    })
    document.factions.forEach((faction) => {
      if (faction.seatPlaceId === locationId) faction.seatPlaceId = null
    })
    document.maps.forEach((map) => {
      map.markers = map.markers.filter((id) => id !== locationId)
    })
    for (const volume of document.outline.volumes) {
      const arcs = Array.isArray(volume.arcs) ? volume.arcs : []
      for (const arc of arcs as Array<Record<string, unknown>>) {
        const chapterNodes = Array.isArray(arc.chapters) ? arc.chapters : []
        for (const chapter of chapterNodes as Array<Record<string, unknown>>) {
          if (Array.isArray(chapter.locationIds)) {
            chapter.locationIds = chapter.locationIds.filter((id) => id !== locationId)
          }
        }
      }
    }
  })
}

function updateCoordinate(field: 'x' | 'y', value: string) {
  const parsed = value === '' ? null : Number(value)
  updateLocation({ [field]: Number.isFinite(parsed) ? parsed : null } as Partial<LocationEntity>)
}
</script>

<template>
  <div class="location-page">
    <header class="page-head">
      <div>
        <p class="eyebrow">设定 · 地点</p>
        <h1 class="serif">地点要能落在地图上，也要被章节用到</h1>
        <p>地图、归属势力、上级地点、存在纪元和首次揭示章节共用同一份引用数据。</p>
      </div>
      <button class="btn primary" type="button" @click="createLocation">+ 新建地点</button>
    </header>

    <div class="location-layout">
      <section class="list-panel">
        <div class="list-tools">
          <input v-model="search" aria-label="搜索地点" placeholder="搜索地点或设定" />
          <select v-model="typeFilter" aria-label="筛选地点类型">
            <option>全部</option>
            <option v-for="type in locationTypes" :key="type.value" :value="type.value">{{ type.label }}</option>
          </select>
          <select v-model="mapFilter" aria-label="筛选所在地图">
            <option>全部</option>
            <option v-for="map in props.document.maps" :key="map.id" :value="map.id">{{ map.name }}</option>
          </select>
        </div>
        <p class="result-count">{{ filtered.length }} / {{ locations.length }} 个地点</p>

        <div v-if="filtered.length" class="location-list">
          <button
            v-for="location in filtered"
            :key="location.id"
            class="location-card"
            :class="{ active: selectedId === location.id }"
            type="button"
            @click="selectedId = location.id"
          >
            <span class="location-type">{{ typeLabel(location.type) }}</span>
            <strong class="serif">{{ location.name || '未命名地点' }}</strong>
            <span class="location-map">{{ nameOf(props.document.maps, location.mapId) }}</span>
            <span class="location-owner">{{ nameOf(props.document.factions, location.ownerFactionId) }}</span>
          </button>
        </div>
        <div v-else class="empty-list">
          <strong class="serif">还没有地点</strong>
          <p>先建立一个会出现在地图和章纲里的地点。</p>
          <button class="btn" type="button" @click="createLocation">新建第一个地点</button>
        </div>
      </section>

      <section v-if="selected" class="editor-panel">
        <div class="editor-head">
          <div>
            <p class="eyebrow">地点档案</p>
            <h2 class="serif">{{ selected.name || '未命名地点' }}</h2>
          </div>
          <button class="btn danger" type="button" @click="removeLocation">删除</button>
        </div>

        <div class="form-grid">
          <label class="field">
            <span>名称</span>
            <input
              :value="selected.name"
              @input="updateLocation({ name: ($event.target as HTMLInputElement).value })"
            />
          </label>
          <label class="field">
            <span>类型</span>
            <select :value="selected.type" @change="updateLocation({ type: ($event.target as HTMLSelectElement).value })">
              <option v-for="type in locationTypes" :key="type.value" :value="type.value">{{ type.label }}</option>
            </select>
          </label>
          <label class="field">
            <span>所在地图</span>
            <select :value="selected.mapId ?? ''" @change="setMap(($event.target as HTMLSelectElement).value)">
              <option value="">未放入地图</option>
              <option v-for="map in props.document.maps" :key="map.id" :value="map.id">{{ map.name }}</option>
            </select>
          </label>
          <label class="field">
            <span>地图图层</span>
            <select
              :value="selected.layerId ?? ''"
              :disabled="!layerOptions.length"
              @change="updateLocation({ layerId: ($event.target as HTMLSelectElement).value || null })"
            >
              <option value="">未指定</option>
              <option v-for="layer in layerOptions" :key="layer.id" :value="layer.id">{{ layer.name }}</option>
            </select>
          </label>
          <label class="field">
            <span>上级地点</span>
            <select
              :value="selected.parentId ?? ''"
              @change="updateLocation({ parentId: ($event.target as HTMLSelectElement).value || null })"
            >
              <option value="">无</option>
              <option v-for="location in parentOptions" :key="location.id" :value="location.id">{{ location.name }}</option>
            </select>
          </label>
          <label class="field">
            <span>下钻地图</span>
            <select
              :value="selected.childMapId ?? ''"
              @change="updateLocation({ childMapId: ($event.target as HTMLSelectElement).value || null })"
            >
              <option value="">无</option>
              <option v-for="map in props.document.maps" :key="map.id" :value="map.id">{{ map.name }}</option>
            </select>
          </label>
          <label class="field">
            <span>归属势力</span>
            <select
              :value="selected.ownerFactionId ?? ''"
              @change="updateLocation({ ownerFactionId: ($event.target as HTMLSelectElement).value || null })"
            >
              <option value="">无</option>
              <option v-for="faction in props.document.factions" :key="faction.id" :value="faction.id">{{ faction.name }}</option>
            </select>
          </label>
          <label class="field">
            <span>首次揭示章节</span>
            <select
              :value="selected.revealChapterId ?? ''"
              @change="updateLocation({ revealChapterId: ($event.target as HTMLSelectElement).value || null })"
            >
              <option value="">未填写</option>
              <option v-for="chapter in chapters" :key="chapter.id" :value="chapter.id">{{ chapter.label }}</option>
            </select>
          </label>
          <label class="field">
            <span>坐标 X（0–1）</span>
            <input type="number" min="0" max="1" step="0.001" :value="selected.x ?? ''" @input="updateCoordinate('x', ($event.target as HTMLInputElement).value)" />
          </label>
          <label class="field">
            <span>坐标 Y（0–1）</span>
            <input type="number" min="0" max="1" step="0.001" :value="selected.y ?? ''" @input="updateCoordinate('y', ($event.target as HTMLInputElement).value)" />
          </label>
          <label class="field">
            <span>尺度提示</span>
            <input
              :value="selected.scaleHint"
              placeholder="例如：城域，区域，跨洲"
              @input="updateLocation({ scaleHint: ($event.target as HTMLInputElement).value })"
            />
          </label>
          <label class="field span-2">
            <span>设定</span>
            <textarea
              rows="5"
              :value="selected.desc"
              @input="updateLocation({ desc: ($event.target as HTMLTextAreaElement).value })"
            />
          </label>
        </div>

        <section class="subsection">
          <div class="subsection-head">
            <h3 class="serif">存在纪元</h3>
            <span>为空表示不限制</span>
          </div>
          <div class="era-list">
            <label v-for="era in props.document.eras" :key="era.id">
              <input type="checkbox" :checked="selected.eraIds?.includes(era.id)" @change="toggleEra(era.id)" />
              {{ era.name }}
            </label>
            <p v-if="!props.document.eras.length">先在纪元模板或时间线中建立纪元。</p>
          </div>
        </section>

        <div class="link-grid">
          <section class="link-card">
            <p class="eyebrow">章纲引用</p>
            <h3 class="serif">{{ chapterUsage.length }} 章</h3>
            <div class="chip-list">
              <span v-for="chapter in chapterUsage" :key="chapter.id" class="chip">{{ chapter.label }}</span>
              <span v-if="!chapterUsage.length" class="muted">暂无章纲引用本地点。</span>
            </div>
          </section>
          <section class="link-card">
            <p class="eyebrow">人物关联</p>
            <h3 class="serif">{{ originCharacters.length }} 人</h3>
            <div class="chip-list">
              <span v-for="character in originCharacters" :key="character.id" class="chip">{{ character.name }}</span>
              <span v-if="!originCharacters.length" class="muted">暂无人物以此地为出身地。</span>
            </div>
          </section>
          <section class="link-card">
            <p class="eyebrow">下级地点</p>
            <h3 class="serif">{{ locationChildren.length }} 处</h3>
            <div class="chip-list">
              <span v-for="location in locationChildren" :key="location.id" class="chip">{{ location.name }}</span>
              <span v-if="!locationChildren.length" class="muted">暂无下级地点。</span>
            </div>
          </section>
          <section class="link-card">
            <p class="eyebrow">地图状态</p>
            <h3 class="serif">{{ selectedMap?.name ?? '未放入地图' }}</h3>
            <p class="muted">有地图和图层时，本地点会同步加入地图标记列表。</p>
          </section>
        </div>
      </section>

      <section v-else class="editor-panel blank-editor">
        <span class="blank-glyph serif">地</span>
        <h2 class="serif">选择一个地点开始编辑</h2>
        <p>地点会自动出现在地图标记和章纲引用里。</p>
      </section>
    </div>
  </div>
</template>

<style scoped>
.location-page { display: grid; gap: 15px; }
.page-head { display: flex; align-items: flex-end; justify-content: space-between; gap: 18px; }
.eyebrow { margin: 0 0 5px; color: var(--v2-cinnabar); font-size: 10.5px; letter-spacing: 1.2px; }
h1 { margin: 0; color: var(--v2-ink); font-size: clamp(24px, 3vw, 32px); }
.page-head p { max-width: 760px; margin: 7px 0 0; color: var(--v2-ink-3); font-size: 12px; line-height: 1.7; }
.btn { min-height: 33px; padding: 0 11px; border: 1px solid var(--v2-line-strong); border-radius: 4px; background: var(--v2-paper-2); color: var(--v2-ink-2); font-size: 11px; }
.btn.primary { border-color: var(--v2-cinnabar); background: var(--v2-cinnabar); color: #fff; }
.btn.danger { border-color: #e0bdb6; color: var(--v2-cinnabar); }
.location-layout { min-height: 600px; display: grid; grid-template-columns: minmax(260px, 0.8fr) minmax(0, 1.5fr); gap: 12px; }
.list-panel, .editor-panel { min-width: 0; padding: 13px; border: 1px solid var(--v2-line); border-radius: 7px; background: var(--v2-paper-2); }
.list-panel { align-self: start; }
.list-tools { display: grid; grid-template-columns: minmax(0, 1fr) 108px 108px; gap: 6px; }
input, select, textarea { width: 100%; border: 1px solid var(--v2-line-strong); border-radius: 4px; outline: none; background: #fff; color: var(--v2-ink); font: 12px/1.6 var(--sans); }
input, select { min-height: 33px; padding: 0 8px; }
textarea { resize: vertical; padding: 8px 9px; }
input:focus, select:focus, textarea:focus { border-color: var(--v2-cinnabar); box-shadow: 0 0 0 2px color-mix(in srgb, var(--v2-cinnabar) 12%, transparent); }
.result-count { margin: 8px 1px; color: var(--v2-ink-3); font-size: 10.5px; }
.location-list { display: grid; gap: 5px; }
.location-card { display: grid; gap: 3px; padding: 10px; border: 1px solid transparent; border-radius: 4px; background: transparent; text-align: left; }
.location-card:hover { background: var(--v2-paper-3); }
.location-card.active { border-color: var(--v2-line-strong); background: var(--v2-paper-3); }
.location-type { color: var(--v2-cinnabar); font-size: 10px; }
.location-card strong { font-size: 15px; }
.location-map, .location-owner { overflow: hidden; color: var(--v2-ink-3); font-size: 10.5px; text-overflow: ellipsis; white-space: nowrap; }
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
.era-list { display: flex; flex-wrap: wrap; gap: 8px 14px; margin-top: 9px; }
.era-list label { display: inline-flex; align-items: center; gap: 5px; color: var(--v2-ink-2); font-size: 11px; }
.era-list input { width: auto; min-height: auto; }
.era-list p { width: 100%; margin: 0; color: var(--v2-ink-3); font-size: 11px; }
.link-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 9px; margin-top: 14px; }
.link-card { padding: 11px 12px; border: 1px solid var(--v2-line); border-radius: 5px; background: color-mix(in srgb, var(--v2-paper) 55%, #fff); }
.link-card h3 { margin: 0 0 7px; font-size: 17px; }
.chip-list { display: flex; flex-wrap: wrap; gap: 5px; }
.chip { padding: 2px 7px; border: 1px solid var(--v2-line-strong); border-radius: 999px; background: var(--v2-paper-2); color: var(--v2-ink-2); font-size: 10.5px; }
.muted { color: var(--v2-ink-3); font-size: 11px; }
@media (max-width: 1040px) { .location-layout { grid-template-columns: 1fr; } }
@media (max-width: 680px) { .page-head { align-items: flex-start; flex-direction: column; } .form-grid, .link-grid { grid-template-columns: 1fr; } .span-2 { grid-column: span 1; } .list-tools { grid-template-columns: 1fr; } }
</style>

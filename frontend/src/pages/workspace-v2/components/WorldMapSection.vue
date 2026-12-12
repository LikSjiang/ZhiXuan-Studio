<script setup lang="ts">
import { computed, defineAsyncComponent, ref } from 'vue'
import { useWorkbenchStore } from '@/models/workbench'
import type {
  LocationEntity,
  MapPath,
  MapPolygon,
  WorkbenchDocument,
  WorkbenchMap,
} from '@/typings/workbench'
import { chaptersOf, entityId } from '../config/entity-utils'

const WorldMap3D = defineAsyncComponent(() => import('./WorldMap3D.vue'))

interface MapPortal3D {
  id: string
  x: number
  y: number
  label: string
  targetMapId: string
  targetLocationId: string
}

const props = defineProps<{
  document: WorkbenchDocument
}>()

const workbench = useWorkbenchStore()
const svgRef = ref<SVGSVGElement | null>(null)
const mapId = ref(props.document.maps[0]?.id ?? '')
const selectedLocationId = ref<string | null>(null)
const tool = ref<'select' | 'add' | 'polygon' | 'path' | 'measure'>('select')
const dragUnlocked = ref(false)
const eraId = ref('')
const progressChapterId = ref('')
const fogMode = ref<'hide' | 'fog'>('hide')
const selectedFactionId = ref('')
const pathKind = ref<MapPath['kind']>('trade')
const viewX = ref(0)
const viewY = ref(0)
const viewWidth = ref(1000)
const viewHeight = ref(600)
const draftPolygon = ref<Array<[number, number]>>([])
const pathStartId = ref<string | null>(null)
const measurePoints = ref<Array<[number, number]>>([])
const storedViewMode = typeof localStorage === 'undefined' ? '' : localStorage.getItem('zhixuan:map-view-mode') ?? ''
const initialMap = props.document.maps[0]
const viewMode = ref<'2d' | '3d'>(
  storedViewMode === '3d' && initialMap?.presentation3d?.mode !== 'disabled' ? '3d' : '2d',
)
const map3dFallback = ref('')
const dragging = ref<null | {
  type: 'pan' | 'marker'
  pointerX: number
  pointerY: number
  viewX: number
  viewY: number
  locationId?: string
}>(null)

const map = computed<WorkbenchMap | null>(
  () => props.document.maps.find((item) => item.id === mapId.value) ?? props.document.maps[0] ?? null,
)
const locations = computed(() =>
  map.value ? props.document.locations.filter((location) => location.mapId === map.value?.id) : [],
)
const visibleLocations = computed(() =>
  locations.value.filter(
    (location) =>
      (!eraId.value || !location.eraIds?.length || location.eraIds.includes(eraId.value)) &&
      layerVisible(location.layerId),
  ),
)
const threeAvailable = computed(() => map.value?.presentation3d?.mode !== 'disabled')
const locationStates = computed(() => {
  const states: Record<string, 'visible' | 'fog' | 'hidden'> = {}
  for (const location of visibleLocations.value) states[location.id] = fogState(location)
  return states
})
const crossMapPortals = computed<MapPortal3D[]>(() => {
  if (!map.value) return []
  const result: MapPortal3D[] = []
  for (const sourceMap of props.document.maps) {
    for (const path of sourceMap.paths ?? []) {
      if (path.kind !== 'ascension') continue
      if (eraId.value && path.eraId && path.eraId !== eraId.value) continue
      if (path.layerId && sourceMap.layers.find((layer) => layer.id === path.layerId)?.visible === false) continue
      const from = props.document.locations.find((location) => location.id === path.from)
      const to = props.document.locations.find((location) => location.id === path.to)
      if (!from || !to || !from.mapId || !to.mapId || from.mapId === to.mapId) continue
      if (from.mapId === map.value.id && to.mapId !== map.value.id) {
        const targetMap = props.document.maps.find((item) => item.id === to.mapId)
        result.push({
          id: `${path.id}:out`,
          x: from.x ?? 0.5,
          y: from.y ?? 0.5,
          label: `通往 ${targetMap?.name ?? '异地'} · ${to.name}`,
          targetMapId: to.mapId,
          targetLocationId: to.id,
        })
      } else if (to.mapId === map.value.id && from.mapId !== map.value.id) {
        const targetMap = props.document.maps.find((item) => item.id === from.mapId)
        result.push({
          id: `${path.id}:in`,
          x: to.x ?? 0.5,
          y: to.y ?? 0.5,
          label: `来自 ${targetMap?.name ?? '异地'} · ${from.name}`,
          targetMapId: from.mapId,
          targetLocationId: from.id,
        })
      }
    }
  }
  return result
})
const selectedLocation = computed(
  () => props.document.locations.find((location) => location.id === selectedLocationId.value) ?? null,
)
const chapters = computed(() => chaptersOf(props.document))
const progressOrder = computed(
  () => chapters.value.findIndex((chapter) => chapter.id === progressChapterId.value) + 1,
)
const parentMap = computed(() =>
  map.value?.parentId ? props.document.maps.find((item) => item.id === map.value?.parentId) ?? null : null,
)
const childMaps = computed(() =>
  map.value ? props.document.maps.filter((item) => item.parentId === map.value?.id) : [],
)
const mapOptions = computed(() => {
  const rows: Array<{ id: string; label: string }> = []
  const seen = new Set<string>()
  const walk = (parentId: string | null, depth: number) => {
    const children = props.document.maps.filter((item) =>
      parentId ? item.parentId === parentId : !item.parentId || !props.document.maps.some((map) => map.id === item.parentId),
    )
    for (const child of children) {
      if (seen.has(child.id)) continue
      seen.add(child.id)
      rows.push({ id: child.id, label: `${'　'.repeat(depth)}${depth ? '└ ' : ''}${child.name}` })
      walk(child.id, depth + 1)
    }
  }
  walk(null, 0)
  props.document.maps.forEach((item) => {
    if (!seen.has(item.id)) rows.push({ id: item.id, label: item.name })
  })
  return rows
})
const visiblePolygons = computed(() =>
  (map.value?.polygons ?? []).filter(
    (polygon) =>
      layerVisible(polygon.layerId) && (!eraId.value || !polygon.eraId || polygon.eraId === eraId.value),
  ),
)
const visiblePaths = computed(() =>
  (map.value?.paths ?? []).filter(
    (path) => layerVisible(path.layerId) && (!eraId.value || !path.eraId || path.eraId === eraId.value),
  ),
)
const markerScale = computed(() => viewWidth.value / 1000)

function layerVisible(layerId: string | null | undefined) {
  if (!layerId) return true
  return map.value?.layers.find((layer) => layer.id === layerId)?.visible ?? true
}

function toggleLayer(layerId: string) {
  workbench.mutateDocument(() => {
    const layer = map.value?.layers.find((item) => item.id === layerId)
    if (layer) layer.visible = !layer.visible
  })
}

function selectMap(id: string) {
  mapId.value = id
  selectedLocationId.value = null
  draftPolygon.value = []
  pathStartId.value = null
  measurePoints.value = []
  resetView()
  const nextMap = props.document.maps.find((item) => item.id === id)
  if (nextMap?.presentation3d?.mode === 'disabled' && viewMode.value === '3d') {
    viewMode.value = '2d'
    map3dFallback.value = '该地图已关闭 3D 展示，已切回 2D。'
  }
}

function setViewMode(mode: '2d' | '3d') {
  if (mode === '3d' && !threeAvailable.value) {
    map3dFallback.value = '该地图在设置中关闭了 3D 展示，保留 2D 编辑。'
    return
  }
  viewMode.value = mode
  if (typeof localStorage !== 'undefined') localStorage.setItem('zhixuan:map-view-mode', mode)
}

function handle3dUnavailable(message: string) {
  map3dFallback.value = message
  viewMode.value = '2d'
  if (typeof localStorage !== 'undefined') localStorage.setItem('zhixuan:map-view-mode', '2d')
}

function handle3dPortal(portal: MapPortal3D) {
  selectMap(portal.targetMapId)
  selectedLocationId.value = portal.targetLocationId
}

function handle3dDrill(locationId: string) {
  const location = props.document.locations.find((item) => item.id === locationId)
  if (location?.childMapId) selectMap(location.childMapId)
}

function resetView() {
  viewX.value = 0
  viewY.value = 0
  viewWidth.value = 1000
  viewHeight.value = 600
}

function clamp(value: number, min: number, max: number) {
  return Math.min(max, Math.max(min, value))
}

function pointFromEvent(event: PointerEvent | WheelEvent) {
  const svg = svgRef.value
  if (!svg) return { x: 0, y: 0, nx: 0, ny: 0, px: 0, py: 0 }
  const rect = svg.getBoundingClientRect()
  const px = clamp((event.clientX - rect.left) / rect.width, 0, 1)
  const py = clamp((event.clientY - rect.top) / rect.height, 0, 1)
  const x = viewX.value + px * viewWidth.value
  const y = viewY.value + py * viewHeight.value
  return { x, y, nx: x / 1000, ny: y / 600, px, py }
}

function handleWheel(event: WheelEvent) {
  event.preventDefault()
  const point = pointFromEvent(event)
  const factor = event.deltaY > 0 ? 1.12 : 0.89
  const nextWidth = clamp(viewWidth.value * factor, 180, 1000)
  const nextHeight = nextWidth * 0.6
  viewX.value = clamp(point.x - point.px * nextWidth, 0, 1000 - nextWidth)
  viewY.value = clamp(point.y - point.py * nextHeight, 0, 600 - nextHeight)
  viewWidth.value = nextWidth
  viewHeight.value = nextHeight
}

function handlePointerDown(event: PointerEvent) {
  if (tool.value !== 'select') return
  const point = pointFromEvent(event)
  dragging.value = {
    type: 'pan',
    pointerX: point.px,
    pointerY: point.py,
    viewX: viewX.value,
    viewY: viewY.value,
  }
  svgRef.value?.setPointerCapture(event.pointerId)
}

function handlePointerMove(event: PointerEvent) {
  if (!dragging.value) return
  const point = pointFromEvent(event)
  if (dragging.value.type === 'pan') {
    const dx = (point.px - dragging.value.pointerX) * viewWidth.value
    const dy = (point.py - dragging.value.pointerY) * viewHeight.value
    viewX.value = clamp(dragging.value.viewX - dx, 0, 1000 - viewWidth.value)
    viewY.value = clamp(dragging.value.viewY - dy, 0, 600 - viewHeight.value)
  } else if (dragging.value.locationId) {
    const location = props.document.locations.find((item) => item.id === dragging.value?.locationId)
    if (location) {
      workbench.mutateDocument(() => {
        location.x = clamp(point.nx, 0, 1)
        location.y = clamp(point.ny, 0, 1)
      })
    }
  }
}

function handlePointerUp(event: PointerEvent) {
  dragging.value = null
  if (svgRef.value?.hasPointerCapture(event.pointerId)) svgRef.value.releasePointerCapture(event.pointerId)
}

function handleCanvasClick(event: MouseEvent) {
  const pointer = pointFromEvent(event as unknown as PointerEvent)
  if (tool.value === 'add') {
    addLocation(pointer.nx, pointer.ny)
  } else if (tool.value === 'polygon') {
    draftPolygon.value.push([pointer.nx, pointer.ny])
  } else if (tool.value === 'measure' && measurePoints.value.length < 2) {
    measurePoints.value.push([pointer.nx, pointer.ny])
  }
}

function addLocation(x: number, y: number) {
  if (!map.value) return
  const location: LocationEntity = {
    id: entityId('location'),
    name: '新地点',
    type: 'other',
    parentId: null,
    mapId: map.value.id,
    childMapId: null,
    layerId: map.value.layers.find((layer) => layer.name.includes('地点'))?.id ?? map.value.layers[0]?.id ?? null,
    x,
    y,
    scaleHint: '',
    desc: '',
    ownerFactionId: null,
    eraIds: [],
    revealChapterId: null,
  }
  workbench.mutateDocument((document) => {
    document.locations.unshift(location)
    const currentMap = document.maps.find((item) => item.id === map.value?.id)
    if (currentMap && !currentMap.markers.includes(location.id)) currentMap.markers.push(location.id)
  })
  selectedLocationId.value = location.id
  tool.value = 'select'
}

function selectMarker(location: LocationEntity) {
  selectedLocationId.value = location.id
  if (tool.value === 'path') {
    if (!pathStartId.value) {
      pathStartId.value = location.id
    } else if (pathStartId.value !== location.id) {
      createPath(pathStartId.value, location.id)
      pathStartId.value = null
    }
  }
}

function startMarkerDrag(event: PointerEvent, location: LocationEntity) {
  if (tool.value !== 'select') return
  selectedLocationId.value = location.id
  if (!dragUnlocked.value) return
  const point = pointFromEvent(event)
  dragging.value = {
    type: 'marker',
    locationId: location.id,
    pointerX: point.px,
    pointerY: point.py,
    viewX: viewX.value,
    viewY: viewY.value,
  }
  svgRef.value?.setPointerCapture(event.pointerId)
}

function createPath(from: string, to: string) {
  if (!map.value) return
  const path: MapPath = {
    id: entityId('path'),
    kind: pathKind.value,
    from,
    to,
    waypoints: [],
    layerId: map.value.layers.find((layer) => layer.name.includes('路线') || layer.name.includes('航线'))?.id ?? null,
    eraId: eraId.value || null,
  }
  workbench.mutateDocument(() => {
    map.value?.paths.push(path)
  })
}

function finishPolygon() {
  if (!map.value || draftPolygon.value.length < 3) return
  const polygon: MapPolygon = {
    id: entityId('polygon'),
    layerId: map.value.layers.find((layer) => layer.name.includes('疆域'))?.id ?? map.value.layers[0]?.id ?? 'lyr_power',
    points: [...draftPolygon.value],
    factionId: selectedFactionId.value || null,
    eraId: eraId.value || null,
  }
  workbench.mutateDocument(() => {
    map.value?.polygons.push(polygon)
  })
  draftPolygon.value = []
}

function markerColor(location: LocationEntity) {
  const index = props.document.factions.findIndex((faction) => faction.id === location.ownerFactionId)
  return ['#a63b2e', '#3f6b5c', '#3c5a78', '#a8842c', '#6b4a6e'][index >= 0 ? index % 5 : 0]!
}

function markerGlyph(type: string) {
  return { city: '城', sect: '宗', secret_realm: '秘', danger: '险', pass: '关', teleport: '阵', battlefield: '战', planet: '星', star: '恒', galaxy: '系' }[type] ?? '地'
}

function fogState(location: LocationEntity): 'visible' | 'fog' | 'hidden' {
  if (!progressChapterId.value || !location.revealChapterId) return 'visible'
  const revealOrder = chapters.value.findIndex((chapter) => chapter.id === location.revealChapterId) + 1
  if (!revealOrder || revealOrder <= progressOrder.value) return 'visible'
  return fogMode.value === 'hide' ? 'hidden' : 'fog'
}

function polygonPoints(polygon: MapPolygon) {
  return (Array.isArray(polygon.points) ? polygon.points : [])
    .map((point) => (Array.isArray(point) ? `${Number(point[0]) * 1000},${Number(point[1]) * 600}` : ''))
    .join(' ')
}

function pathEndpoint(id: string) {
  return props.document.locations.find((location) => location.id === id) ?? null
}

function pathLine(path: MapPath) {
  const from = pathEndpoint(path.from)
  const to = pathEndpoint(path.to)
  if (!from || !to || from.mapId !== map.value?.id || to.mapId !== map.value?.id) return null
  return { x1: (from.x ?? 0) * 1000, y1: (from.y ?? 0) * 600, x2: (to.x ?? 0) * 1000, y2: (to.y ?? 0) * 600 }
}

function measureDistance() {
  if (measurePoints.value.length < 2 || !map.value) return 0
  const [a, b] = measurePoints.value
  return Math.hypot((a?.[0] ?? 0) - (b?.[0] ?? 0), (a?.[1] ?? 0) - (b?.[1] ?? 0)) * map.value.scale.width
}

function unitLabel(unit: string) {
  return { li: '里', light_year: '光年', ten_thousand_light_years: '万光年' }[unit] ?? unit
}

function updateSelected(patch: Partial<LocationEntity>) {
  if (!selectedLocation.value) return
  workbench.mutateDocument(() => {
    Object.assign(selectedLocation.value as LocationEntity, patch)
  })
}

function addChildMap() {
  if (!map.value) return
  const child: WorkbenchMap = {
    id: entityId('map'),
    name: '新地图',
    parentId: map.value.id,
    background: { mode: 'generated', assetId: null },
    scale: { width: Math.max(1, Math.round(map.value.scale.width / 10)), unit: 'li' },
    presentation3d: { mode: 'auto' },
    layers: map.value.layers.map((layer) => ({ ...layer })),
    markers: [],
    polygons: [],
    paths: [],
  }
  workbench.mutateDocument((document) => document.maps.push(child))
  selectMap(child.id)
}
</script>

<template>
  <div v-if="map" class="map-page">
    <header class="page-head">
      <div>
        <p class="eyebrow">结构 · 世界地图</p>
        <h1 class="serif">{{ map.name }}</h1>
        <p>{{ map.scale.width.toLocaleString('zh-CN') }} {{ unitLabel(map.scale.unit) }} · {{ locations.length }} 个地点 · {{ map.polygons.length }} 块疆域</p>
      </div>
      <button class="btn primary" type="button" :disabled="viewMode === '3d'" @click="addChildMap">+ 下级地图</button>
    </header>

    <div class="toolbar">
      <div class="view-mode">
        <button :class="{ active: viewMode === '2d' }" type="button" @click="setViewMode('2d')">2D 编辑</button>
        <button :class="{ active: viewMode === '3d' }" type="button" :disabled="!threeAvailable" @click="setViewMode('3d')">3D 漫游</button>
      </div>
      <div v-if="viewMode === '2d'" class="segmented">
        <button v-for="item in [{v:'select',t:'选择/平移'},{v:'add',t:'添加地点'},{v:'polygon',t:'画疆域'},{v:'path',t:'连线'},{v:'measure',t:'量距'}]" :key="item.v" :class="{ active: tool === item.v }" type="button" @click="tool = item.v as typeof tool">{{ item.t }}</button>
      </div>
      <select :value="mapId" aria-label="选择地图" @change="selectMap(($event.target as HTMLSelectElement).value)">
        <option v-for="option in mapOptions" :key="option.id" :value="option.id">{{ option.label }}</option>
      </select>
      <button v-if="parentMap" class="btn" type="button" @click="selectMap(parentMap.id)">↑ {{ parentMap.name }}</button>
      <button v-if="childMaps.length" class="btn" type="button" @click="selectMap(childMaps[0]!.id)">↓ {{ childMaps[0]!.name }}</button>
      <select v-model="eraId" aria-label="纪元">
        <option value="">全部纪元</option>
        <option v-for="era in props.document.eras" :key="era.id" :value="era.id">{{ era.name }}</option>
      </select>
      <select v-model="progressChapterId" aria-label="写作进度">
        <option value="">不限制进度</option>
        <option v-for="chapter in chapters" :key="chapter.id" :value="chapter.id">{{ chapter.label }}</option>
      </select>
      <select v-model="fogMode" aria-label="迷雾模式">
        <option value="hide">隐藏未揭示</option>
        <option value="fog">显示为雾块</option>
      </select>
      <label v-if="viewMode === '2d'" class="check"><input v-model="dragUnlocked" type="checkbox" /> 解锁拖拽</label>
      <button v-if="viewMode === '2d'" class="btn" type="button" @click="resetView">回到全图</button>
    </div>

    <div v-if="map3dFallback" class="fallback-banner">{{ map3dFallback }}</div>

    <div class="layer-row">
      <span>图层</span>
      <label v-for="layer in map.layers" :key="layer.id"><input type="checkbox" :disabled="viewMode === '3d'" :checked="layer.visible" @change="toggleLayer(layer.id)" /> {{ layer.name }}</label>
      <span class="spacer" />
      <label v-if="tool === 'polygon'">势力
        <select v-model="selectedFactionId">
          <option value="">未归属</option>
          <option v-for="faction in props.document.factions" :key="faction.id" :value="faction.id">{{ faction.name }}</option>
        </select>
      </label>
      <button v-if="tool === 'polygon'" class="btn" type="button" :disabled="draftPolygon.length < 3" @click="finishPolygon">完成疆域（{{ draftPolygon.length }} 点）</button>
      <label v-if="tool === 'path'">路径类型
        <select v-model="pathKind">
          <option value="trade">商路</option>
          <option value="spirit_vein">灵脉</option>
          <option value="march">行军</option>
          <option value="teleport">传送</option>
          <option value="ascension">飞升/跨图</option>
        </select>
      </label>
      <span v-if="tool === 'measure' && measurePoints.length === 2" class="measure">约 {{ measureDistance().toLocaleString('zh-CN', { maximumFractionDigits: 2 }) }} {{ unitLabel(map.scale.unit) }}</span>
    </div>

    <WorldMap3D
      v-if="viewMode === '3d' && threeAvailable"
      :map="map"
      :document="props.document"
      :locations="visibleLocations"
      :selected-location-id="selectedLocationId"
      :location-states="locationStates"
      :paths="visiblePaths"
      :polygons="visiblePolygons"
      :portals="crossMapPortals"
      @select="selectedLocationId = $event"
      @drill="handle3dDrill"
      @portal="handle3dPortal"
      @unavailable="handle3dUnavailable"
    />
    <div v-else class="map-wrap">
      <svg ref="svgRef" :viewBox="`${viewX} ${viewY} ${viewWidth} ${viewHeight}`" preserveAspectRatio="xMidYMid meet" @wheel="handleWheel" @pointerdown="handlePointerDown" @pointermove="handlePointerMove" @pointerup="handlePointerUp" @pointercancel="handlePointerUp" @click="handleCanvasClick">
        <defs>
          <pattern id="paper-grid" width="40" height="40" patternUnits="userSpaceOnUse"><path d="M 40 0 L 0 0 0 40" fill="none" stroke="#d8cfc0" stroke-width="1" opacity=".55" /></pattern>
          <radialGradient id="land-glow"><stop offset="0" stop-color="#f4ead8" /><stop offset="1" stop-color="#e4d8c4" /></radialGradient>
        </defs>
        <rect width="1000" height="600" fill="url(#land-glow)" />
        <rect width="1000" height="600" fill="url(#paper-grid)" />
        <g v-for="polygon in visiblePolygons" :key="polygon.id">
          <polygon :points="polygonPoints(polygon)" :fill="markerColor({ ownerFactionId: polygon.factionId ?? null } as LocationEntity)" fill-opacity=".16" :stroke="markerColor({ ownerFactionId: polygon.factionId ?? null } as LocationEntity)" stroke-width="1.4" />
        </g>
        <g v-for="path in visiblePaths" :key="path.id">
          <line v-if="pathLine(path)" :x1="pathLine(path)!.x1" :y1="pathLine(path)!.y1" :x2="pathLine(path)!.x2" :y2="pathLine(path)!.y2" fill="none" stroke="#6f6458" :stroke-dasharray="path.kind === 'trade' ? '7 5' : path.kind === 'teleport' ? '2 5' : undefined" stroke-width="1.6" />
        </g>
        <polyline v-if="draftPolygon.length" :points="draftPolygon.map((point) => `${point[0] * 1000},${point[1] * 600}`).join(' ')" fill="none" stroke="#a63b2e" stroke-dasharray="5 4" stroke-width="2" />
        <line v-if="measurePoints.length === 2" :x1="(measurePoints[0]?.[0] ?? 0) * 1000" :y1="(measurePoints[0]?.[1] ?? 0) * 600" :x2="(measurePoints[1]?.[0] ?? 0) * 1000" :y2="(measurePoints[1]?.[1] ?? 0) * 600" stroke="#3f6b5c" stroke-width="2" />
        <g v-for="location in visibleLocations" :key="location.id" v-show="fogState(location) !== 'hidden'" class="marker" :class="{ selected: selectedLocationId === location.id }" @pointerdown.stop="startMarkerDrag($event, location)" @click.stop="selectMarker(location)">
          <circle :cx="(location.x ?? 0) * 1000" :cy="(location.y ?? 0) * 600" :r="12 * markerScale" :fill="fogState(location) === 'fog' ? '#8c8274' : markerColor(location)" :opacity="fogState(location) === 'fog' ? .72 : 1" stroke="#fff" :stroke-width="2 * markerScale" />
          <text :x="(location.x ?? 0) * 1000" :y="(location.y ?? 0) * 600 + 4 * markerScale" text-anchor="middle" :font-size="9 * markerScale" fill="#fff" pointer-events="none">{{ fogState(location) === 'fog' ? '？' : markerGlyph(location.type) }}</text>
          <text :x="(location.x ?? 0) * 1000 + 16 * markerScale" :y="(location.y ?? 0) * 600 + 4 * markerScale" :font-size="11 * markerScale" fill="#2d261f" pointer-events="none">{{ location.name }}</text>
        </g>
      </svg>
      <div class="hud">{{ map.name }} · {{ map.scale.width.toLocaleString('zh-CN') }} {{ unitLabel(map.scale.unit) }} · {{ Math.round((1000 / viewWidth) * 100) }}%</div>
    </div>

    <div class="bottom-grid">
      <section v-if="selectedLocation" class="detail-card">
        <div class="detail-head"><div><p class="eyebrow">地点详情</p><h2 class="serif">{{ selectedLocation.name }}</h2></div><span class="tag">{{ selectedLocation.type }}</span></div>
        <div class="detail-grid">
          <label class="field"><span>名称</span><input :disabled="viewMode === '3d'" :value="selectedLocation.name" @input="updateSelected({ name: ($event.target as HTMLInputElement).value })" /></label>
          <label class="field"><span>归属势力</span><select :disabled="viewMode === '3d'" :value="selectedLocation.ownerFactionId ?? ''" @change="updateSelected({ ownerFactionId: ($event.target as HTMLSelectElement).value || null })"><option value="">无</option><option v-for="faction in props.document.factions" :key="faction.id" :value="faction.id">{{ faction.name }}</option></select></label>
          <label class="field"><span>首次揭示章节</span><select :disabled="viewMode === '3d'" :value="selectedLocation.revealChapterId ?? ''" @change="updateSelected({ revealChapterId: ($event.target as HTMLSelectElement).value || null })"><option value="">未填写</option><option v-for="chapter in chapters" :key="chapter.id" :value="chapter.id">{{ chapter.label }}</option></select></label>
          <label class="field"><span>下钻地图</span><select :disabled="viewMode === '3d'" :value="selectedLocation.childMapId ?? ''" @change="updateSelected({ childMapId: ($event.target as HTMLSelectElement).value || null })"><option value="">无</option><option v-for="item in props.document.maps" :key="item.id" :value="item.id">{{ item.name }}</option></select></label>
          <label class="field span-2"><span>设定</span><textarea rows="3" :disabled="viewMode === '3d'" :value="selectedLocation.desc" @input="updateSelected({ desc: ($event.target as HTMLTextAreaElement).value })" /></label>
        </div>
        <div class="coords">坐标：{{ (selectedLocation.x ?? 0).toFixed(3) }}, {{ (selectedLocation.y ?? 0).toFixed(3) }}</div>
      </section>
      <section class="map-settings">
        <p class="eyebrow">地图设置</p>
        <label class="field"><span>地图名称</span><input :disabled="viewMode === '3d'" :value="map.name" @input="workbench.mutateDocument(() => { if (map) map.name = ($event.target as HTMLInputElement).value })" /></label>
        <label class="field"><span>全图宽度</span><input type="number" min="1" :disabled="viewMode === '3d'" :value="map.scale.width" @input="workbench.mutateDocument(() => { const value = Number(($event.target as HTMLInputElement).value); if (map && value > 0) map.scale.width = value })" /></label>
        <label class="field"><span>单位</span><select :disabled="viewMode === '3d'" :value="map.scale.unit" @change="workbench.mutateDocument(() => { if (map) map.scale.unit = ($event.target as HTMLSelectElement).value as WorkbenchMap['scale']['unit'] })"><option value="li">里</option><option value="light_year">光年</option><option value="ten_thousand_light_years">万光年</option></select></label>
        <label class="field"><span>3D 形态</span><select :disabled="viewMode === '3d'" :value="map.presentation3d?.mode ?? 'auto'" @change="workbench.mutateDocument(() => { if (map) map.presentation3d = { mode: ($event.target as HTMLSelectElement).value as NonNullable<WorkbenchMap['presentation3d']>['mode'] } })"><option value="auto">按单位自动</option><option value="globe">球体</option><option value="star_disk">星域盘</option><option value="star_sea">宇宙星海</option><option value="disabled">关闭 3D</option></select></label>
        <p class="muted">地图树、主角所在地图和章纲引用共用地点 ID。跨图通道会按两端地点自动寻找所属地图。</p>
      </section>
    </div>
  </div>
  <div v-else class="empty-map"><span class="serif">图</span><h2 class="serif">还没有地图</h2><p>创建项目时使用玄幻默认模板会自带主世界地图。</p></div>
</template>

<style scoped>
.map-page { display: grid; gap: 11px; }
.page-head { display: flex; align-items: flex-end; justify-content: space-between; gap: 18px; }
.eyebrow { margin: 0 0 5px; color: var(--v2-cinnabar); font-size: 10.5px; letter-spacing: 1.2px; }
h1 { margin: 0; color: var(--v2-ink); font-size: clamp(24px, 3vw, 32px); }
.page-head p { margin: 6px 0 0; color: var(--v2-ink-3); font-size: 12px; }
.btn, .toolbar button { min-height: 31px; padding: 0 9px; border: 1px solid var(--v2-line-strong); border-radius: 4px; background: var(--v2-paper-2); color: var(--v2-ink-2); font-size: 11px; }
.btn.primary { border-color: var(--v2-cinnabar); background: var(--v2-cinnabar); color: #fff; }
.toolbar, .layer-row { display: flex; align-items: center; gap: 7px; flex-wrap: wrap; padding: 8px 10px; border: 1px solid var(--v2-line); border-radius: 5px; background: var(--v2-paper-2); }
.view-mode { display: flex; gap: 2px; padding: 2px; border: 1px solid var(--v2-line); border-radius: 4px; background: var(--v2-paper); }
.view-mode button { min-height: 27px; border-color: transparent; background: transparent; }
.view-mode button.active { background: var(--v2-ink); color: #fff; }
.view-mode button:disabled { opacity: .4; }
.segmented { display: flex; gap: 2px; padding: 2px; border: 1px solid var(--v2-line); border-radius: 4px; background: var(--v2-paper); }
.segmented button { min-height: 27px; border-color: transparent; background: transparent; }
.segmented button.active { background: var(--v2-ink); color: #fff; }
select, input, textarea { min-height: 31px; padding: 0 7px; border: 1px solid var(--v2-line-strong); border-radius: 4px; outline: none; background: #fff; color: var(--v2-ink); font: 11px/1.5 var(--sans); }
select { max-width: 190px; }
textarea { width: 100%; resize: vertical; padding: 7px 8px; }
.check { display: inline-flex; align-items: center; gap: 4px; color: var(--v2-ink-3); font-size: 10.5px; }
.check input, .layer-row input { width: auto; min-height: auto; }
.layer-row > span { color: var(--v2-ink-3); font-size: 10.5px; }
.layer-row label { display: inline-flex; align-items: center; gap: 4px; color: var(--v2-ink-2); font-size: 10.5px; }
.spacer { flex: 1; }
.measure { color: var(--v2-jade); font-size: 11px; }
.fallback-banner { padding: 7px 10px; border: 1px solid #dfc8a1; border-radius: 4px; background: #fff8e8; color: #805b19; font-size: 10.5px; }
.map-wrap { position: relative; overflow: hidden; border: 1px solid var(--v2-line-strong); border-radius: 7px; background: #e7dfce; }
svg { display: block; width: 100%; height: min(62vh, 680px); min-height: 420px; cursor: crosshair; touch-action: none; user-select: none; }
.marker { cursor: pointer; }
.marker.selected circle { stroke: var(--v2-cinnabar); stroke-width: 4; }
.hud { position: absolute; left: 12px; bottom: 12px; padding: 6px 9px; border: 1px solid rgba(255,255,255,.45); border-radius: 4px; background: rgba(31,27,22,.8); color: #fff; font-size: 10.5px; }
.bottom-grid { display: grid; grid-template-columns: minmax(0, 1.35fr) minmax(230px, .65fr); gap: 9px; }
.detail-card, .map-settings { padding: 12px; border: 1px solid var(--v2-line); border-radius: 6px; background: var(--v2-paper-2); }
.detail-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 10px; padding-bottom: 8px; border-bottom: 1px solid var(--v2-line); }
.detail-head h2 { margin: 0; font-size: 18px; }
.tag { padding: 2px 7px; border-radius: 999px; background: var(--v2-paper-3); color: var(--v2-ink-3); font-size: 10px; }
.detail-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 8px; margin-top: 10px; }
.field { display: grid; gap: 4px; margin-bottom: 8px; }
.field > span { color: var(--v2-ink-3); font-size: 10.5px; }
.span-2 { grid-column: span 2; }
.coords { color: var(--v2-ink-3); font-size: 10.5px; }
.muted { color: var(--v2-ink-3); font-size: 10.5px; line-height: 1.6; }
.empty-map { min-height: 420px; display: grid; place-items: center; align-content: center; gap: 8px; color: var(--v2-ink-3); text-align: center; }
.empty-map span { width: 50px; height: 50px; border-radius: 5px; background: var(--v2-paper-3); color: var(--v2-ink-2); font-size: 24px; line-height: 50px; }
.empty-map h2 { margin: 0; color: var(--v2-ink); }
.empty-map p { margin: 0; font-size: 12px; }
@media (max-width: 900px) { .bottom-grid { grid-template-columns: 1fr; } .page-head { align-items: flex-start; flex-direction: column; } }
@media (max-width: 620px) { .detail-grid { grid-template-columns: 1fr; } .span-2 { grid-column: span 1; } }
</style>

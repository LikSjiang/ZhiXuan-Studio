<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import type * as ThreeTypes from 'three'
import type { OrbitControls as OrbitControlsType } from 'three/addons/controls/OrbitControls.js'
import type {
  CSS2DObject as CSS2DObjectType,
  CSS2DRenderer as CSS2DRendererType,
} from 'three/addons/renderers/CSS2DRenderer.js'
import { resolveMap3DShape } from '../config/map-3d'
import type {
  LocationEntity,
  MapPath,
  MapPolygon,
  WorkbenchDocument,
  WorkbenchMap,
} from '@/typings/workbench'

export interface MapPortal3D {
  id: string
  x: number
  y: number
  label: string
  targetMapId: string
  targetLocationId: string
}

const props = defineProps<{
  map: WorkbenchMap
  document: WorkbenchDocument
  locations: LocationEntity[]
  selectedLocationId: string | null
  locationStates: Record<string, 'visible' | 'fog' | 'hidden'>
  paths: MapPath[]
  polygons: MapPolygon[]
  portals: MapPortal3D[]
}>()

const emit = defineEmits<{
  select: [locationId: string]
  drill: [locationId: string]
  portal: [portal: MapPortal3D]
  unavailable: [message: string]
}>()

const containerRef = ref<HTMLDivElement | null>(null)
const stageVisible = ref(false)
const statusMessage = ref('加载 3D 场景…')
const shapeMode = computed(() =>
  resolveMap3DShape(props.map.scale.unit, props.map.presentation3d?.mode),
)
const shapeLabel = computed(() => ({
  globe: '球体',
  star_disk: '星域盘',
  star_sea: '宇宙星海',
}[shapeMode.value]))

let threeModule: typeof import('three') | null = null
let css2dModule: typeof import('three/addons/renderers/CSS2DRenderer.js') | null = null
let scene: ThreeTypes.Scene | null = null
let camera: ThreeTypes.PerspectiveCamera | null = null
let renderer: ThreeTypes.WebGLRenderer | null = null
let labelRenderer: CSS2DRendererType | null = null
let controls: OrbitControlsType | null = null
let sceneRoot: ThreeTypes.Group | null = null
let resizeObserver: ResizeObserver | null = null
let animationFrame = 0
let rebuildTimer: ReturnType<typeof setTimeout> | null = null
let contextLostHandler: ((event: Event) => void) | null = null
let disposed = false
let lastMapId = ''
let globeLabels: CSS2DObjectType[] = []

function supportsWebGL() {
  try {
    const canvas = document.createElement('canvas')
    return Boolean(window.WebGLRenderingContext && (canvas.getContext('webgl2') || canvas.getContext('webgl')))
  } catch {
    return false
  }
}

function failFallback(message: string) {
  if (disposed) return
  statusMessage.value = message
  emit('unavailable', message)
}

async function initialize() {
  await nextTick()
  if (!containerRef.value || !supportsWebGL()) {
    failFallback('当前浏览器不支持 WebGL，已回退到 2D 地图。')
    return
  }
  const memory = (navigator as Navigator & { deviceMemory?: number }).deviceMemory
  if (memory !== undefined && memory > 0 && memory <= 1) {
    failFallback('检测到低内存设备，已回退到 2D 地图。')
    return
  }
  try {
    const [three, orbit, css2d] = await Promise.all([
      import('three'),
      import('three/addons/controls/OrbitControls.js'),
      import('three/addons/renderers/CSS2DRenderer.js'),
    ])
    if (disposed || !containerRef.value) return
    threeModule = three
    css2dModule = css2d
    const THREE = three
    scene = new THREE.Scene()
    scene.add(new THREE.AmbientLight(0xc6d6d0, 2.1))
    const keyLight = new THREE.DirectionalLight(0xffe2ae, 3.8)
    keyLight.position.set(8, 12, 10)
    scene.add(keyLight)
    const rimLight = new THREE.PointLight(0x77a9b0, 16, 40)
    rimLight.position.set(-8, 4, -8)
    scene.add(rimLight)
    camera = new THREE.PerspectiveCamera(38, 1, 0.1, 500)
    camera.position.set(10, 8, 12)
    renderer = new THREE.WebGLRenderer({ antialias: true, alpha: true, powerPreference: 'high-performance' })
    renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2))
    renderer.outputColorSpace = THREE.SRGBColorSpace
    renderer.domElement.className = 'map-3d-canvas'
    renderer.domElement.setAttribute('aria-label', `${props.map.name} 3D 只读漫游画布`)
    containerRef.value.appendChild(renderer.domElement)

    labelRenderer = new css2d.CSS2DRenderer()
    labelRenderer.domElement.className = 'map-3d-labels'
    containerRef.value.appendChild(labelRenderer.domElement)
    controls = new orbit.OrbitControls(camera, renderer.domElement)
    controls.enableDamping = true
    controls.dampingFactor = 0.07
    controls.enablePan = true
    controls.minDistance = 6
    controls.maxDistance = 65
    controls.autoRotate = shapeMode.value !== 'globe'
    controls.autoRotateSpeed = 0.35
    const zoomControls = controls as OrbitControlsType & { zoomToCursor?: boolean }
    zoomControls.zoomToCursor = true

    contextLostHandler = (event: Event) => {
      event.preventDefault()
      failFallback('WebGL 上下文已丢失，已回退到 2D 地图。')
    }
    renderer.domElement.addEventListener('webglcontextlost', contextLostHandler, false)
    resizeObserver = new ResizeObserver(resize)
    resizeObserver.observe(containerRef.value)
    resize()
    statusMessage.value = ''
    scheduleRebuild(true)
    animate()
  } catch (error) {
    failFallback(error instanceof Error ? `3D 初始化失败：${error.message}` : '3D 初始化失败，已回退到 2D。')
  }
}

function resize() {
  if (!containerRef.value || !camera || !renderer || !labelRenderer) return
  const width = Math.max(1, containerRef.value.clientWidth)
  const height = Math.max(1, containerRef.value.clientHeight)
  camera.aspect = width / height
  camera.updateProjectionMatrix()
  renderer.setSize(width, height, false)
  labelRenderer.setSize(width, height)
}

function animate() {
  if (disposed || !renderer || !scene || !camera) return
  animationFrame = requestAnimationFrame(animate)
  controls?.update()
  updateGlobeLabelVisibility()
  renderer.render(scene, camera)
  labelRenderer?.render(scene, camera)
}

function scheduleRebuild(resetCamera = false) {
  if (!scene || !threeModule) return
  stageVisible.value = false
  if (rebuildTimer) clearTimeout(rebuildTimer)
  rebuildTimer = setTimeout(() => {
    rebuildTimer = null
    buildScene()
    if (resetCamera || lastMapId !== props.map.id) frameCamera()
    lastMapId = props.map.id
    stageVisible.value = true
  }, 140)
}

function frameCamera() {
  if (!camera || !controls) return
  const shape = shapeMode.value
  if (shape === 'globe') camera.position.set(10, 8, 12)
  else if (shape === 'star_disk') camera.position.set(0, 13, 13)
  else camera.position.set(0, 16, 18)
  controls.target.set(0, 0, 0)
  controls.autoRotate = shape !== 'globe'
  controls.update()
}

function buildScene() {
  if (!threeModule || !scene) return
  const THREE = threeModule
  clearRoot()
  sceneRoot = new THREE.Group()
  scene.add(sceneRoot)
  const shape = shapeMode.value
  if (shape === 'globe') buildGlobe()
  else if (shape === 'star_disk') buildStarDisk()
  else buildStarSea()
  buildPolygons(shape)
  buildPaths(shape)
  buildLocations(shape)
  buildPortals(shape)
}

function buildGlobe() {
  const THREE = threeModule
  if (!THREE || !sceneRoot) return
  const globe = new THREE.Mesh(
    new THREE.SphereGeometry(5, 64, 40),
    new THREE.MeshStandardMaterial({
      map: createGlobeTexture(),
      color: 0xffffff,
      roughness: 0.86,
      metalness: 0.08,
    }),
  )
  sceneRoot.add(globe)
  const atmosphere = new THREE.Mesh(
    new THREE.SphereGeometry(5.34, 48, 32),
    new THREE.MeshBasicMaterial({
      color: 0x77a9b0,
      transparent: true,
      opacity: 0.08,
      side: THREE.BackSide,
      depthWrite: false,
    }),
  )
  sceneRoot.add(atmosphere)
  const wire = new THREE.LineSegments(
    new THREE.WireframeGeometry(new THREE.SphereGeometry(5.015, 28, 18)),
    new THREE.LineBasicMaterial({ color: 0x8ea9a3, transparent: true, opacity: 0.15 }),
  )
  sceneRoot.add(wire)
  const ringMaterial = new THREE.LineBasicMaterial({ color: 0xd5b56f, transparent: true, opacity: 0.24 })
  for (const latitude of [-45, 0, 45]) {
    const points: ThreeTypes.Vector3[] = []
    const lat = (latitude * Math.PI) / 180
    for (let index = 0; index <= 96; index++) {
      const lon = (index / 96) * Math.PI * 2
      points.push(new THREE.Vector3(
        Math.cos(lon) * Math.cos(lat) * 5.03,
        Math.sin(lat) * 5.03,
        Math.sin(lon) * Math.cos(lat) * 5.03,
      ))
    }
    sceneRoot.add(new THREE.Line(new THREE.BufferGeometry().setFromPoints(points), ringMaterial))
  }
  const random = seededRandom(73)
  const positions: number[] = []
  for (let index = 0; index < 900; index++) {
    const radius = 16 + random() * 32
    const theta = random() * Math.PI * 2
    const phi = Math.acos(2 * random() - 1)
    positions.push(
      radius * Math.sin(phi) * Math.cos(theta),
      radius * Math.cos(phi),
      radius * Math.sin(phi) * Math.sin(theta),
    )
  }
  const starGeometry = new THREE.BufferGeometry()
  starGeometry.setAttribute('position', new THREE.Float32BufferAttribute(positions, 3))
  sceneRoot.add(new THREE.Points(starGeometry, new THREE.PointsMaterial({
    color: 0xe9dfc9,
    size: 0.06,
    transparent: true,
    opacity: 0.58,
    sizeAttenuation: true,
  })))
}

function createGlobeTexture() {
  const THREE = threeModule
  const canvas = document.createElement('canvas')
  canvas.width = 1024
  canvas.height = 512
  const context = canvas.getContext('2d')
  if (!context) return null
  const gradient = context.createLinearGradient(0, 0, 0, canvas.height)
  gradient.addColorStop(0, '#102732')
  gradient.addColorStop(0.5, '#244a4c')
  gradient.addColorStop(1, '#102832')
  context.fillStyle = gradient
  context.fillRect(0, 0, canvas.width, canvas.height)
  const random = seededRandom(1947)
  for (let continent = 0; continent < 15; continent++) {
    const centerX = random() * canvas.width
    const centerY = 80 + random() * (canvas.height - 160)
    const radiusX = 35 + random() * 110
    const radiusY = 18 + random() * 55
    context.beginPath()
    context.fillStyle = continent % 3 === 0 ? 'rgba(148, 144, 101, .30)' : 'rgba(101, 133, 106, .28)'
    for (let point = 0; point <= 22; point++) {
      const angle = (point / 22) * Math.PI * 2
      const wobble = 0.72 + random() * 0.38
      const x = centerX + Math.cos(angle) * radiusX * wobble
      const y = centerY + Math.sin(angle) * radiusY * wobble
      if (point === 0) context.moveTo(x, y)
      else context.lineTo(x, y)
    }
    context.closePath()
    context.fill()
  }
  context.strokeStyle = 'rgba(213, 181, 111, .16)'
  context.lineWidth = 1
  for (let longitude = 0; longitude <= 16; longitude++) {
    const x = (longitude / 16) * canvas.width
    context.beginPath()
    context.moveTo(x, 0)
    context.lineTo(x, canvas.height)
    context.stroke()
  }
  for (let latitude = 1; latitude < 8; latitude++) {
    const y = (latitude / 8) * canvas.height
    context.beginPath()
    context.moveTo(0, y)
    context.lineTo(canvas.width, y)
    context.stroke()
  }
  if (!THREE) return null
  const texture = new THREE.CanvasTexture(canvas)
  texture.colorSpace = THREE.SRGBColorSpace
  texture.wrapS = THREE.RepeatWrapping
  texture.needsUpdate = true
  return texture
}

function buildStarDisk() {
  const THREE = threeModule
  if (!THREE || !sceneRoot) return
  const disk = new THREE.Mesh(
    new THREE.CircleGeometry(6.5, 96),
    new THREE.MeshStandardMaterial({
      color: 0x172d35,
      emissive: 0x102127,
      emissiveIntensity: 0.8,
      transparent: true,
      opacity: 0.9,
      side: THREE.DoubleSide,
      roughness: 0.68,
    }),
  )
  disk.rotation.x = -Math.PI / 2
  sceneRoot.add(disk)
  const ringColors = [0x7fb2aa, 0xc9a45e, 0x6e8792]
  for (let ring = 1; ring <= 4; ring++) {
    const points: ThreeTypes.Vector3[] = []
    const radius = ring * 1.45
    for (let index = 0; index <= 128; index++) {
      const angle = (index / 128) * Math.PI * 2
      points.push(new THREE.Vector3(Math.cos(angle) * radius, 0.035 + ring * 0.002, Math.sin(angle) * radius))
    }
    sceneRoot.add(new THREE.Line(
      new THREE.BufferGeometry().setFromPoints(points),
      new THREE.LineBasicMaterial({ color: ringColors[ring % ringColors.length], transparent: true, opacity: 0.34 }),
    ))
  }
  const core = new THREE.Mesh(
    new THREE.SphereGeometry(0.48, 24, 24),
    new THREE.MeshStandardMaterial({ color: 0xffd58a, emissive: 0xffb84d, emissiveIntensity: 2.2 }),
  )
  core.position.y = 0.32
  sceneRoot.add(core)
  const light = new THREE.PointLight(0xffc66d, 12, 18)
  light.position.set(0, 1.5, 0)
  sceneRoot.add(light)
  addSparkField(550, 13, 2.2)
}

function buildStarSea() {
  const THREE = threeModule
  if (!THREE || !sceneRoot) return
  addSparkField(1700, 34, 14)
  const random = seededRandom(318)
  const cloudPositions: number[] = []
  const cloudColors: number[] = []
  const palette = [new THREE.Color(0x6f9fb8), new THREE.Color(0xa58ab8), new THREE.Color(0x67a58f), new THREE.Color(0xb6925d)]
  for (let index = 0; index < 900; index++) {
    const angle = random() * Math.PI * 2
    const radius = 2 + random() * 15
    const swirl = angle * 2.4 + radius * 0.25
    cloudPositions.push(
      Math.cos(swirl) * radius + (random() - 0.5) * 0.8,
      (random() - 0.5) * 2.4 + Math.sin(radius * 0.5) * 0.8,
      Math.sin(swirl) * radius * 0.55 + (random() - 0.5) * 1.1,
    )
    const color = palette[Math.floor(random() * palette.length)] ?? palette[0]
    cloudColors.push(color!.r, color!.g, color!.b)
  }
  const cloudGeometry = new THREE.BufferGeometry()
  cloudGeometry.setAttribute('position', new THREE.Float32BufferAttribute(cloudPositions, 3))
  cloudGeometry.setAttribute('color', new THREE.Float32BufferAttribute(cloudColors, 3))
  const cloud = new THREE.Points(cloudGeometry, new THREE.PointsMaterial({
    size: 0.32,
    vertexColors: true,
    transparent: true,
    opacity: 0.45,
    blending: THREE.AdditiveBlending,
    depthWrite: false,
  }))
  cloud.rotation.x = -0.18
  sceneRoot.add(cloud)
  const glow = new THREE.PointLight(0x759fc0, 8, 40)
  glow.position.set(-5, 4, 2)
  sceneRoot.add(glow)
}

function addSparkField(count: number, spread: number, height: number) {
  const THREE = threeModule
  if (!THREE || !sceneRoot) return
  const random = seededRandom(count + spread * 13)
  const positions: number[] = []
  for (let index = 0; index < count; index++) {
    positions.push(
      (random() - 0.5) * spread * 2,
      (random() - 0.5) * height,
      (random() - 0.5) * spread * 2,
    )
  }
  const geometry = new THREE.BufferGeometry()
  geometry.setAttribute('position', new THREE.Float32BufferAttribute(positions, 3))
  sceneRoot.add(new THREE.Points(geometry, new THREE.PointsMaterial({
    color: 0xece4d3,
    size: spread > 20 ? 0.08 : 0.11,
    transparent: true,
    opacity: 0.56,
    sizeAttenuation: true,
    depthWrite: false,
  })))
}

function seededRandom(seed: number) {
  let value = seed >>> 0
  return () => {
    value = (value * 1664525 + 1013904223) >>> 0
    return value / 0x100000000
  }
}

function buildPolygons(shape: 'globe' | 'star_disk' | 'star_sea') {
  const THREE = threeModule
  if (!THREE || !sceneRoot) return
  for (const polygon of props.polygons) {
    const points = Array.isArray(polygon.points)
      ? polygon.points.filter((point): point is [number, number] => Array.isArray(point) && point.length >= 2)
      : []
    if (points.length < 3) continue
    const color = factionColor(polygon.factionId ?? null)
    const positions = points.map(([x, y]) => positionFor(shape, x, y, 0.045))
    const material = new THREE.LineBasicMaterial({ color, transparent: true, opacity: 0.72 })
    const line = new THREE.LineLoop(new THREE.BufferGeometry().setFromPoints(positions), material)
    line.userData.readOnly = true
    sceneRoot.add(line)
  }
}

function buildPaths(shape: 'globe' | 'star_disk' | 'star_sea') {
  const THREE = threeModule
  if (!THREE || !sceneRoot) return
  for (const path of props.paths) {
    const from = endpoint(path.from)
    const to = endpoint(path.to)
    if (!from || !to || from.mapId !== props.map.id || to.mapId !== props.map.id) continue
    const start = positionFor(shape, from.x ?? 0, from.y ?? 0, 0.08)
    const end = positionFor(shape, to.x ?? 0, to.y ?? 0, 0.08)
    let curvePoints: ThreeTypes.Vector3[]
    if (shape === 'globe') {
      curvePoints = sampleGreatCircle(start, end, 32, 5.25)
    } else {
      const mid = start.clone().add(end).multiplyScalar(0.5)
      const lift = shape === 'star_sea' ? 1.1 : 0.7
      mid.y += Math.max(lift, start.distanceTo(end) * 0.12)
      const curve = new THREE.QuadraticBezierCurve3(start, mid, end)
      curvePoints = curve.getPoints(36)
    }
    const color = path.kind === 'ascension' ? 0xd4a44e : path.kind === 'spirit_vein' ? 0x69a894 : 0x9f8d74
    const line = new THREE.Line(
      new THREE.BufferGeometry().setFromPoints(curvePoints),
      new THREE.LineDashedMaterial({
        color,
        transparent: true,
        opacity: path.kind === 'teleport' ? 0.42 : 0.6,
        dashSize: path.kind === 'teleport' ? 0.08 : 0.28,
        gapSize: path.kind === 'teleport' ? 0.18 : 0.16,
      }),
    )
    line.computeLineDistances()
    sceneRoot.add(line)
  }
}

function buildLocations(shape: 'globe' | 'star_disk' | 'star_sea') {
  const THREE = threeModule
  if (!THREE || !sceneRoot) return
  for (const location of props.locations) {
    const state = props.locationStates[location.id] ?? 'visible'
    if (state === 'hidden') continue
    const fogged = state === 'fog'
    const color = fogged ? 0x80786c : factionColor(location.ownerFactionId)
    const position = positionFor(shape, location.x ?? 0.5, location.y ?? 0.5, 0.14)
    const marker = new THREE.Mesh(
      new THREE.SphereGeometry(location.id === props.selectedLocationId ? 0.16 : 0.12, 16, 16),
      new THREE.MeshStandardMaterial({
        color,
        emissive: fogged ? 0x29251f : color,
        emissiveIntensity: fogged ? 0.2 : 0.85,
        transparent: true,
        opacity: fogged ? 0.45 : 1,
      }),
    )
    marker.position.copy(position)
    marker.userData.locationId = location.id
    marker.userData.globePosition = position.clone()
    marker.userData.readOnly = true
    sceneRoot.add(marker)
    if (location.id === props.selectedLocationId) {
      const ring = new THREE.Mesh(
        new THREE.RingGeometry(0.2, 0.27, 32),
        new THREE.MeshBasicMaterial({ color: 0xd76a4f, transparent: true, opacity: 0.95, side: THREE.DoubleSide }),
      )
      ring.position.copy(position)
      ring.lookAt(camera?.position ?? new THREE.Vector3())
      sceneRoot.add(ring)
    }
    const label = makeLabel(
      fogged ? '未揭示地点' : location.name,
      `map-3d-label${fogged ? ' fogged' : ''}${location.id === props.selectedLocationId ? ' selected' : ''}`,
      () => emit('select', location.id),
      location.childMapId ? () => emit('drill', location.id) : undefined,
    )
    label.position.copy(position)
    sceneRoot.add(label)
    if (shape === 'globe') {
      label.userData.globePosition = position.clone()
      globeLabels.push(label)
    }
  }
}

function buildPortals(shape: 'globe' | 'star_disk' | 'star_sea') {
  const THREE = threeModule
  if (!THREE || !sceneRoot) return
  for (const portal of props.portals) {
    const position = positionFor(shape, portal.x, portal.y, 0.22)
    const marker = new THREE.Mesh(
      new THREE.OctahedronGeometry(0.2, 0),
      new THREE.MeshStandardMaterial({ color: 0xe0b35d, emissive: 0xd79231, emissiveIntensity: 1.3 }),
    )
    marker.position.copy(position)
    marker.userData.readOnly = true
    sceneRoot.add(marker)
    const label = makeLabel(portal.label, 'map-3d-label portal', () => emit('portal', portal))
    label.position.copy(position)
    sceneRoot.add(label)
    if (shape === 'globe') {
      label.userData.globePosition = position.clone()
      globeLabels.push(label)
    }
  }
}

function endpoint(id: string) {
  return props.document.locations.find((location) => location.id === id) ?? null
}

function positionFor(shape: 'globe' | 'star_disk' | 'star_sea', x: number, y: number, lift: number) {
  const THREE = threeModule
  if (!THREE) throw new Error('Three.js is not ready')
  if (shape === 'globe') {
    const radius = 5.08 + lift
    const longitude = (x - 0.5) * Math.PI * 2
    const latitude = (0.5 - y) * Math.PI
    return new THREE.Vector3(
      Math.cos(latitude) * Math.cos(longitude) * radius,
      Math.sin(latitude) * radius,
      Math.cos(latitude) * Math.sin(longitude) * radius,
    )
  }
  if (shape === 'star_disk') {
    return new THREE.Vector3((x - 0.5) * 12, lift, (y - 0.5) * 12)
  }
  return new THREE.Vector3((x - 0.5) * 20, Math.sin(x * Math.PI) * 0.5 + lift, (y - 0.5) * 18)
}

function sampleGreatCircle(start: ThreeTypes.Vector3, end: ThreeTypes.Vector3, steps: number, radius: number) {
  const THREE = threeModule
  if (!THREE) return []
  const points: ThreeTypes.Vector3[] = []
  const from = start.clone().normalize()
  const to = end.clone().normalize()
  const angle = from.angleTo(to)
  for (let index = 0; index <= steps; index++) {
    const ratio = index / steps
    const point = new THREE.Vector3()
    if (angle < 0.0001) point.copy(from)
    else {
      const sinAngle = Math.sin(angle)
      point.copy(from).multiplyScalar(Math.sin((1 - ratio) * angle) / sinAngle)
        .add(to.clone().multiplyScalar(Math.sin(ratio * angle) / sinAngle))
    }
    const lift = 1 + Math.sin(Math.PI * ratio) * 0.06
    points.push(point.normalize().multiplyScalar(radius * lift))
  }
  return points
}

function factionColor(factionId: string | null) {
  if (!factionId) return 0xa63b2e
  const index = props.document.factions.findIndex((faction) => faction.id === factionId)
  return [0xa63b2e, 0x3f6b5c, 0x3c5a78, 0xa8842c, 0x6b4a6e][Math.max(0, index) % 5] ?? 0xa63b2e
}

function makeLabel(text: string, className: string, action: () => void, drill?: () => void) {
  const element = document.createElement('div')
  element.className = className
  const textElement = document.createElement('span')
  textElement.textContent = text
  element.appendChild(textElement)
  element.addEventListener('click', (event) => {
    event.stopPropagation()
    action()
  })
  if (drill) {
    const button = document.createElement('button')
    button.type = 'button'
    button.textContent = '下钻'
    button.addEventListener('click', (event) => {
      event.stopPropagation()
      drill()
    })
    element.appendChild(button)
  }
  if (!css2dModule) throw new Error('CSS2DRenderer is not ready')
  return new css2dModule.CSS2DObject(element)
}

function updateGlobeLabelVisibility() {
  if (!camera || shapeMode.value !== 'globe') {
    for (const label of globeLabels) label.visible = true
    return
  }
  for (const label of globeLabels) {
    const position = label.userData.globePosition as ThreeTypes.Vector3 | undefined
    if (!position) continue
    const normal = position.clone().normalize()
    const toCamera = camera.position.clone().sub(position).normalize()
    label.visible = normal.dot(toCamera) > -0.03
  }
}

function clearRoot() {
  if (!scene || !sceneRoot) return
  scene.remove(sceneRoot)
  sceneRoot.traverse((object) => {
    const maybeElement = object as ThreeTypes.Object3D & { element?: HTMLElement }
    maybeElement.element?.remove()
    const maybeGeometry = object as ThreeTypes.Object3D & { geometry?: ThreeTypes.BufferGeometry }
    maybeGeometry.geometry?.dispose()
    const material = (object as ThreeTypes.Mesh).material
    if (Array.isArray(material)) material.forEach(disposeMaterial)
    else if (material) disposeMaterial(material)
  })
  sceneRoot = null
  globeLabels = []
}

function disposeMaterial(material: ThreeTypes.Material) {
  const textured = material as ThreeTypes.Material & { map?: ThreeTypes.Texture }
  textured.map?.dispose()
  material.dispose()
}

function dispose() {
  disposed = true
  if (animationFrame) cancelAnimationFrame(animationFrame)
  if (rebuildTimer) clearTimeout(rebuildTimer)
  resizeObserver?.disconnect()
  resizeObserver = null
  if (renderer && contextLostHandler) {
    renderer.domElement.removeEventListener('webglcontextlost', contextLostHandler)
  }
  controls?.dispose()
  controls = null
  clearRoot()
  renderer?.forceContextLoss()
  renderer?.dispose()
  renderer?.domElement.remove()
  renderer = null
  labelRenderer?.domElement.remove()
  labelRenderer = null
  scene = null
  camera = null
  threeModule = null
  css2dModule = null
}

let lastSceneKey = ''

watch(
  () => ({
    mapId: props.map.id,
    unit: props.map.scale.unit,
    mode: props.map.presentation3d?.mode,
    locations: props.locations,
    states: props.locationStates,
    paths: props.paths,
    polygons: props.polygons,
    portals: props.portals,
    selected: props.selectedLocationId,
  }),
  (value) => {
    const key = `${value.mapId}|${value.unit}|${value.mode}`
    const resetCamera = key !== lastSceneKey
    lastSceneKey = key
    scheduleRebuild(resetCamera)
  },
  { deep: true },
)

onMounted(() => {
  void initialize()
})

onBeforeUnmount(dispose)
</script>

<template>
  <div class="map-3d-wrap">
    <div ref="containerRef" class="map-3d-stage" :class="{ ready: stageVisible }" />
    <div class="map-3d-hud">
      <strong>{{ shapeLabel }} · 3D 只读漫游</strong>
      <span>拖动旋转 · 滚轮缩放 · 标签可点击</span>
    </div>
    <div v-if="statusMessage" class="map-3d-status">{{ statusMessage }}</div>
  </div>
</template>

<style>
.map-3d-wrap {
  position: relative;
  overflow: hidden;
  min-height: 420px;
  height: min(62vh, 680px);
  border: 1px solid var(--v2-line-strong);
  border-radius: 7px;
  background:
    radial-gradient(circle at 50% 40%, rgba(88, 121, 124, .24), transparent 45%),
    radial-gradient(circle at 70% 70%, rgba(163, 115, 62, .15), transparent 35%),
    #0e1d24;
}

.map-3d-stage {
  position: absolute;
  inset: 0;
  opacity: 0;
  transition: opacity .35s ease;
}

.map-3d-stage.ready {
  opacity: 1;
}

.map-3d-canvas,
.map-3d-labels {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
}

.map-3d-canvas {
  display: block;
  cursor: grab;
}

.map-3d-canvas:active {
  cursor: grabbing;
}

.map-3d-labels {
  overflow: hidden;
  pointer-events: none;
}

.map-3d-label {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 3px 7px;
  border: 1px solid rgba(231, 220, 199, .38);
  border-radius: 3px;
  background: rgba(16, 29, 35, .78);
  color: #f0e6d3;
  font: 10px/1.4 var(--sans);
  white-space: nowrap;
  cursor: pointer;
  pointer-events: auto;
  transform: translateY(-8px);
  box-shadow: 0 2px 10px rgba(0, 0, 0, .2);
}

.map-3d-label:hover,
.map-3d-label.selected {
  border-color: #d7aa59;
  background: rgba(49, 43, 31, .9);
}

.map-3d-label.fogged {
  border-style: dashed;
  color: rgba(240, 230, 211, .55);
}

.map-3d-label.portal {
  border-color: rgba(215, 168, 83, .72);
  color: #f2cf91;
}

.map-3d-label button {
  padding: 0 4px;
  border: 0;
  border-left: 1px solid rgba(231, 220, 199, .28);
  background: transparent;
  color: #e6bb71;
  font: 9px/1.4 var(--sans);
  cursor: pointer;
}

.map-3d-hud {
  position: absolute;
  right: 12px;
  bottom: 12px;
  display: grid;
  gap: 2px;
  padding: 6px 9px;
  border: 1px solid rgba(255, 255, 255, .18);
  border-radius: 4px;
  background: rgba(8, 17, 22, .78);
  color: #f0e6d3;
  font-size: 10px;
  pointer-events: none;
}

.map-3d-hud span {
  color: rgba(240, 230, 211, .58);
  font-size: 9px;
}

.map-3d-status {
  position: absolute;
  top: 50%;
  left: 50%;
  transform: translate(-50%, -50%);
  padding: 8px 12px;
  border: 1px solid rgba(231, 220, 199, .22);
  border-radius: 4px;
  background: rgba(8, 17, 22, .8);
  color: #f0e6d3;
  font-size: 11px;
}
</style>

<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { onBeforeRouteLeave, useRoute, useRouter } from 'vue-router'
import { ROUTE_NAMES } from '@/constants/routes'
import { useAuthStore } from '@/models/auth'
import { useWorkbenchStore } from '@/models/workbench'
import BackupSection from './components/BackupSection.vue'
import CharactersSection from './components/CharactersSection.vue'
import ChecksSection from './components/ChecksSection.vue'
import ConflictDialog from './components/ConflictDialog.vue'
import FactionsSection from './components/FactionsSection.vue'
import ForeshadowSection from './components/ForeshadowSection.vue'
import LocationsSection from './components/LocationsSection.vue'
import MasterSection from './components/MasterSection.vue'
import OutlineSection from './components/OutlineSection.vue'
import PowerSection from './components/PowerSection.vue'
import SectionPlaceholder from './components/SectionPlaceholder.vue'
import SettingsSection from './components/SettingsSection.vue'
import TimelineSection from './components/TimelineSection.vue'
import WorkbenchInspector from './components/WorkbenchInspector.vue'
import WorkbenchSidebar from './components/WorkbenchSidebar.vue'
import WorkbenchTopbar from './components/WorkbenchTopbar.vue'
import WorldMapSection from './components/WorldMapSection.vue'
import WorldSection from './components/WorldSection.vue'
import { normalizeSection, sectionMeta } from './config/sections'
import type { MasterOutline } from '@/typings/workbench'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const workbench = useWorkbenchStore()
const navOpen = ref(false)
const inspectorOpen = ref(false)
const conflictOpen = ref(false)

const projectId = computed(() => String(route.params.projectId ?? ''))
const section = computed(() => normalizeSection(route.params.section))
const activeSection = computed(() => sectionMeta(section.value))

watch(
  projectId,
  (id) => {
    if (id) void workbench.load(id)
  },
  { immediate: true },
)

watch(
  () => workbench.hasConflict,
  (value) => {
    if (value) conflictOpen.value = true
  },
)

function beforeUnload(event: BeforeUnloadEvent) {
  if (workbench.dirty && workbench.saveState !== 'conflict') {
    event.preventDefault()
    event.returnValue = ''
  }
}

window.addEventListener('beforeunload', beforeUnload)

onBeforeRouteLeave(async () => {
  workbench.dispose()
  if (workbench.dirty && workbench.saveState !== 'conflict') {
    await workbench.saveNow()
  }
  return true
})

onBeforeUnmount(() => {
  window.removeEventListener('beforeunload', beforeUnload)
  workbench.dispose()
})

function updateMaster(field: keyof MasterOutline, value: string) {
  workbench.updateMasterField(field, value)
}

async function backToProjects() {
  await router.push({ name: ROUTE_NAMES.projects })
}

async function signOut() {
  if (workbench.dirty && workbench.saveState !== 'conflict') {
    await workbench.saveNow()
  }
  await auth.logout()
  await router.replace({ name: ROUTE_NAMES.login })
}

async function reloadConflict() {
  await workbench.reloadServerVersion()
  conflictOpen.value = false
}
</script>

<template>
  <div class="workbench-shell">
    <template v-if="workbench.project">
      <WorkbenchTopbar
        :project="workbench.project"
        :save-state="workbench.saveState"
        :save-error="workbench.saveError"
        :dirty="workbench.dirty"
        :nav-open="navOpen"
        :inspector-open="inspectorOpen"
        @back="backToProjects"
        @save="workbench.saveNow"
        @toggle-nav="navOpen = !navOpen"
        @toggle-inspector="inspectorOpen = !inspectorOpen"
        @sign-out="signOut"
      />

      <div class="workbench-grid">
        <WorkbenchSidebar
          :project-id="workbench.project.id"
          :project-title="workbench.project.title"
          :active-section="section"
          :open="navOpen"
          @navigate="navOpen = false"
        />

        <main class="canvas" @click="navOpen = false">
          <div v-if="workbench.loading" class="loading-state">
            <span class="loading-seal serif">玄</span>
            <p>正在打开工作台…</p>
          </div>
          <div v-else-if="workbench.loadError" class="error-state">
            <p class="eyebrow">无法打开</p>
            <h1 class="serif">工作台加载失败</h1>
            <p>{{ workbench.loadError }}</p>
            <button class="btn primary" type="button" @click="backToProjects">返回作品列表</button>
          </div>
          <MasterSection
            v-if="section === 'master' && workbench.document"
            :project="workbench.project"
            :document="workbench.document"
            @update="updateMaster"
          />
          <WorldSection
            v-else-if="section === 'world' && workbench.document"
            :document="workbench.document"
          />
          <PowerSection
            v-else-if="section === 'power' && workbench.document"
            :document="workbench.document"
          />
          <CharactersSection
            v-else-if="section === 'characters' && workbench.document"
            :document="workbench.document"
          />
          <FactionsSection
            v-else-if="section === 'factions' && workbench.document"
            :document="workbench.document"
          />
          <LocationsSection
            v-else-if="section === 'locations' && workbench.document"
            :document="workbench.document"
          />
          <WorldMapSection
            v-else-if="section === 'map' && workbench.document"
            :document="workbench.document"
          />
          <OutlineSection
            v-else-if="section === 'outline' && workbench.document"
            :document="workbench.document"
          />
          <ForeshadowSection
            v-else-if="section === 'foreshadow' && workbench.document"
            :document="workbench.document"
          />
          <TimelineSection
            v-else-if="section === 'timeline' && workbench.document"
            :document="workbench.document"
          />
          <ChecksSection
            v-else-if="section === 'checks' && workbench.document"
            :document="workbench.document"
          />
          <BackupSection
            v-else-if="section === 'backup' && workbench.document"
            :document="workbench.document"
          />
          <SettingsSection
            v-else-if="section === 'settings' && workbench.document"
            :document="workbench.document"
          />
          <SectionPlaceholder
            v-else
            :item="activeSection"
            :project-title="workbench.project.title"
          />
        </main>

        <WorkbenchInspector
          :project="workbench.project"
          :revision="workbench.revision"
          :updated-at="workbench.updatedAt"
          :save-state="workbench.saveState"
          :save-error="workbench.saveError"
          :conflict="workbench.conflict"
          :open="inspectorOpen"
          @retry="workbench.retrySave"
          @resolve-conflict="conflictOpen = true"
        />
      </div>

      <ConflictDialog
        :open="conflictOpen"
        :conflict="workbench.conflict"
        @close="conflictOpen = false"
        @download="workbench.exportConflictDraft"
        @reload="reloadConflict"
      />
    </template>

    <div v-else class="loading-state full">
      <span class="loading-seal serif">玄</span>
      <p>{{ workbench.loadError || '正在读取作品…' }}</p>
    </div>
  </div>
</template>

<style scoped>
.workbench-shell {
  --v2-paper: #f4f0e8;
  --v2-paper-2: #fbf8f2;
  --v2-paper-3: #ece5da;
  --v2-paper-4: #e2d8c8;
  --v2-ink: #211c17;
  --v2-ink-2: #51483e;
  --v2-ink-3: #8b8072;
  --v2-line: #ddd3c5;
  --v2-line-strong: #cbbfae;
  --v2-cinnabar: #a63b2e;
  --v2-jade: #3f6b5c;
  --v2-gold: #a8842c;
  height: 100%;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
  background: var(--v2-paper);
  color: var(--v2-ink);
}
.workbench-grid {
  min-height: 0;
  flex: 1;
  display: grid;
  grid-template-columns: 196px minmax(0, 1fr) 300px;
}
.canvas {
  min-width: 0;
  overflow: auto;
  padding: 20px 22px 48px;
  background:
    radial-gradient(900px 420px at 8% 0%, rgba(255, 255, 255, 0.72), transparent 68%),
    var(--v2-paper);
}
.loading-state,
.error-state {
  min-height: 280px;
  display: grid;
  place-items: center;
  align-content: center;
  gap: 12px;
  color: var(--v2-ink-3);
  text-align: center;
}
.loading-state.full {
  min-height: 100vh;
}
.loading-seal {
  width: 44px;
  height: 44px;
  border-radius: 5px;
  background: var(--v2-cinnabar);
  color: #fff;
  font-size: 23px;
  line-height: 44px;
}
.error-state {
  justify-items: start;
  max-width: 620px;
  margin: 50px auto;
  padding: 24px;
  border: 1px solid var(--v2-line);
  border-radius: 7px;
  background: var(--v2-paper-2);
  text-align: left;
}
.eyebrow {
  margin: 0;
  color: var(--v2-cinnabar);
  font-size: 10.5px;
  letter-spacing: 1.2px;
}
.error-state h1 {
  margin: 0;
  color: var(--v2-ink);
  font-size: 27px;
}
.error-state p {
  margin: 0;
}
.btn {
  min-height: 34px;
  padding: 0 13px;
  border-radius: 4px;
  font-size: 12px;
}
.btn.primary {
  border: 1px solid var(--v2-cinnabar);
  background: var(--v2-cinnabar);
  color: #fff;
}
@media (max-width: 1200px) {
  .workbench-grid {
    grid-template-columns: 190px minmax(0, 1fr);
  }
}
@media (max-width: 900px) {
  .workbench-grid {
    grid-template-columns: minmax(0, 1fr);
  }
  .canvas {
    padding: 16px 14px 42px;
  }
}
</style>

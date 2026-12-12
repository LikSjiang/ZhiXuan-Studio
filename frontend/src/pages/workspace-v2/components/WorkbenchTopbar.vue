<script setup lang="ts">
import { ROUTE_NAMES } from '@/constants/routes'
import SaveStatus from './SaveStatus.vue'
import type { ProjectSummary, SaveState } from '@/typings/workbench'

const props = defineProps<{
  project: ProjectSummary
  saveState: SaveState
  saveError: string
  dirty: boolean
  navOpen: boolean
  inspectorOpen: boolean
}>()

const emit = defineEmits<{
  back: []
  save: []
  toggleNav: []
  toggleInspector: []
  signOut: []
}>()
</script>

<template>
  <header class="topbar">
    <button class="icon-button nav-toggle" type="button" title="打开导航" @click="emit('toggleNav')">
      {{ props.navOpen ? '×' : '☰' }}
    </button>
    <button class="brand" type="button" title="返回作品列表" @click="emit('back')">
      <span class="seal serif">玄</span>
      <span class="brand-copy">
        <strong class="serif">{{ props.project.title }}</strong>
        <small>设定与结构工作台 · 修订 {{ props.project.revision }}</small>
      </span>
    </button>

    <span class="spacer" />

    <SaveStatus :state="props.saveState" :message="props.saveError" />
    <button
      v-if="props.dirty && props.saveState !== 'conflict'"
      class="btn text-button"
      type="button"
      :disabled="props.saveState === 'saving'"
      @click="emit('save')"
    >
      {{ props.saveState === 'saving' ? '保存中' : '立即保存' }}
    </button>
    <RouterLink class="btn text-button desktop-only" :to="{ name: ROUTE_NAMES.devices }">
      设备
    </RouterLink>
    <button
      class="icon-button mobile-only"
      type="button"
      title="打开检查面板"
      @click="emit('toggleInspector')"
    >
      {{ props.inspectorOpen ? '×' : '告' }}
    </button>
    <button class="btn text-button" type="button" @click="emit('signOut')">退出</button>
  </header>
</template>

<style scoped>
.topbar {
  height: 58px;
  display: flex;
  align-items: center;
  gap: 9px;
  padding: 0 14px;
  border-bottom: 1px solid var(--v2-line-strong);
  background: color-mix(in srgb, var(--v2-paper-2) 94%, transparent);
  backdrop-filter: blur(12px);
}
.brand {
  min-width: 0;
  display: inline-flex;
  align-items: center;
  gap: 10px;
  padding: 0;
  border: 0;
  background: transparent;
  text-align: left;
  cursor: pointer;
}
.seal {
  width: 32px;
  height: 32px;
  flex: none;
  border-radius: 4px;
  background: var(--v2-cinnabar);
  color: #fff;
  font-size: 18px;
  font-weight: 700;
  line-height: 32px;
  text-align: center;
}
.brand-copy {
  min-width: 0;
  display: grid;
  gap: 1px;
}
.brand-copy strong {
  overflow: hidden;
  max-width: min(36vw, 420px);
  color: var(--v2-ink);
  font-size: 15px;
  font-weight: 700;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.brand-copy small {
  color: var(--v2-ink-3);
  font-size: 10.5px;
  white-space: nowrap;
}
.spacer {
  flex: 1;
}
.text-button {
  min-height: 30px;
  padding: 0 10px;
  border: 1px solid var(--v2-line);
  border-radius: 4px;
  background: var(--v2-paper-2);
  color: var(--v2-ink-2);
  font-size: 12px;
  text-decoration: none;
}
.text-button:hover {
  border-color: var(--v2-ink-3);
  color: var(--v2-ink);
}
.text-button:disabled {
  opacity: 0.55;
  cursor: wait;
}
.icon-button {
  width: 31px;
  height: 31px;
  border: 1px solid var(--v2-line);
  border-radius: 4px;
  background: var(--v2-paper-2);
  color: var(--v2-ink-2);
  font-size: 13px;
}
.nav-toggle,
.inspector-toggle {
  display: none;
}
@media (max-width: 1200px) {
  .inspector-toggle {
    display: inline-grid;
    place-items: center;
  }
}
@media (max-width: 900px) {
  .nav-toggle {
    display: inline-grid;
    place-items: center;
  }
  .desktop-only {
    display: none;
  }
  .brand-copy small {
    display: none;
  }
}
@media (max-width: 580px) {
  .topbar {
    padding-inline: 8px;
    gap: 6px;
  }
  .brand-copy strong {
    max-width: 32vw;
  }
  .text-button {
    padding-inline: 7px;
  }
}
</style>

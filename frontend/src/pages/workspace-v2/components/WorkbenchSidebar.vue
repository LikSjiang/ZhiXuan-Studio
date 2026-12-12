<script setup lang="ts">
import { ROUTE_NAMES } from '@/constants/routes'
import { WORKBENCH_NAV_GROUPS } from '../config/sections'
import type { WorkbenchSectionKey } from '@/typings/workbench'

defineProps<{
  projectId: string
  projectTitle: string
  activeSection: WorkbenchSectionKey
  open: boolean
}>()

defineEmits<{
  navigate: []
}>()
</script>

<template>
  <aside class="sidebar" :class="{ open }">
    <div class="project-block">
      <span class="project-label">当前作品</span>
      <strong class="project-title serif">{{ projectTitle }}</strong>
    </div>

    <nav aria-label="工作台导航" class="nav-groups">
      <section v-for="group in WORKBENCH_NAV_GROUPS" :key="group.label" class="nav-group">
        <p class="group-label">{{ group.label }}</p>
        <RouterLink
          v-for="item in group.items"
          :key="item.key"
          class="nav-item"
          :class="{ active: activeSection === item.key }"
          :to="{ name: ROUTE_NAMES.workspace, params: { projectId, section: item.key } }"
          @click="$emit('navigate')"
        >
          <span class="glyph">{{ item.glyph }}</span>
          <span class="label">{{ item.label }}</span>
        </RouterLink>
      </section>
    </nav>

    <div class="sidebar-footer">
      <RouterLink class="footer-link" :to="{ name: ROUTE_NAMES.projects }">← 返回作品列表</RouterLink>
      <RouterLink class="footer-link" :to="{ name: ROUTE_NAMES.devices }">登录设备</RouterLink>
    </div>
  </aside>
</template>

<style scoped>
.sidebar {
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: auto;
  padding: 14px 10px 18px;
  border-right: 1px solid var(--v2-line);
  background: color-mix(in srgb, var(--v2-paper) 92%, var(--v2-paper-3));
}
.project-block {
  margin: 0 4px 14px;
  padding: 11px 10px;
  border: 1px solid var(--v2-line);
  border-radius: 6px;
  background: var(--v2-paper-2);
}
.project-label,
.group-label {
  display: block;
  margin: 0 0 5px;
  color: var(--v2-ink-3);
  font-size: 10.5px;
  letter-spacing: 1px;
}
.project-title {
  display: block;
  overflow: hidden;
  color: var(--v2-ink);
  font-size: 15px;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.nav-groups {
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.nav-group {
  display: flex;
  flex-direction: column;
  gap: 2px;
}
.group-label {
  margin: 0 9px 3px;
}
.nav-item {
  display: flex;
  align-items: center;
  gap: 9px;
  min-height: 34px;
  padding: 6px 8px;
  border-radius: 4px;
  color: var(--v2-ink-2);
  font-size: 13px;
  text-decoration: none;
}
.nav-item:hover {
  background: var(--v2-paper-3);
}
.nav-item.active {
  background: var(--v2-ink);
  color: #fff;
}
.glyph {
  width: 21px;
  height: 21px;
  flex: none;
  border-radius: 3px;
  background: var(--v2-paper-4);
  color: var(--v2-ink-2);
  font-family: var(--serif);
  font-size: 12px;
  font-weight: 700;
  line-height: 21px;
  text-align: center;
}
.nav-item.active .glyph {
  background: var(--v2-cinnabar);
  color: #fff;
}
.label {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.sidebar-footer {
  display: grid;
  gap: 8px;
  margin-top: auto;
  padding: 16px 8px 0;
  border-top: 1px solid var(--v2-line);
}
.footer-link {
  color: var(--v2-ink-3);
  font-size: 12px;
  text-decoration: none;
}
.footer-link:hover {
  color: var(--v2-cinnabar);
}
@media (max-width: 900px) {
  .sidebar {
    position: fixed;
    z-index: 30;
    top: 58px;
    bottom: 0;
    left: 0;
    width: min(270px, 84vw);
    transform: translateX(-100%);
    box-shadow: 20px 0 36px rgba(31, 27, 22, 0.14);
    transition: transform 180ms ease;
  }
  .sidebar.open {
    transform: translateX(0);
  }
}
</style>

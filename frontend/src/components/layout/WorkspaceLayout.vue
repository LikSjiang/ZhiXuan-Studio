<script setup lang="ts">
import { onMounted } from 'vue'
import { useRoute } from 'vue-router'
import WorkspaceSidebar from './WorkspaceSidebar.vue'
import WorkspaceTopbar from './WorkspaceTopbar.vue'
import { WORKSPACE_NAV_ITEMS } from '@/constants/navigation'
import { useWorkspace } from '@/hooks/useWorkspace'

const route = useRoute()
const { auth, books, activeBookId, initialize, selectBook, signOut } = useWorkspace()

onMounted(() => {
  void initialize()
})
</script>

<template>
  <div class="shell">
    <WorkspaceTopbar
      :books="books.items"
      :selected-book-id="activeBookId"
      :display-name="auth.session?.displayName ?? null"
      @select-book="selectBook"
      @sign-out="signOut"
    />
    <div class="body">
      <WorkspaceSidebar
        :items="WORKSPACE_NAV_ITEMS"
        :active-route-name="route.name ? String(route.name) : null"
        :book-id="activeBookId"
        :current-book="books.currentBook"
      />
      <main class="main">
        <RouterView />
      </main>
    </div>
  </div>
</template>

<style scoped>
.shell {
  height: 100%;
  display: flex;
  flex-direction: column;
}
.body {
  flex: 1;
  min-height: 0;
  display: grid;
  grid-template-columns: 216px minmax(0, 1fr);
}
.main {
  min-width: 0;
  overflow: auto;
}
</style>

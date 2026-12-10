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
  <div class="h-full flex flex-col">
    <WorkspaceTopbar
      :books="books.items"
      :selected-book-id="activeBookId"
      :display-name="auth.session?.displayName ?? null"
      @select-book="selectBook"
      @sign-out="signOut"
    />
    <div class="min-h-0 flex-1 grid grid-cols-[216px_1fr]">
      <WorkspaceSidebar
        :items="WORKSPACE_NAV_ITEMS"
        :active-route-name="route.name ? String(route.name) : null"
        :book-id="activeBookId"
        :current-book="books.currentBook"
      />
      <main class="min-w-0 overflow-auto">
        <RouterView />
      </main>
    </div>
  </div>
</template>

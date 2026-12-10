<script setup lang="ts">
import { useRoute } from 'vue-router'
import { EDITOR_CONTENT_CONFIG, EDITOR_PAGE_COPY } from './config'

const route = useRoute()
</script>

<template>
  <div class="editor">
    <div class="bar">
      <span class="state"><span class="dot" /> {{ EDITOR_PAGE_COPY.statusText }}</span>
      <span class="muted small">{{ EDITOR_PAGE_COPY.routeLabel }} {{ route.params.bookId }}</span>
    </div>
    <article class="doc">
      <h1 class="serif" contenteditable="true">{{ EDITOR_CONTENT_CONFIG.defaultTitle }}</h1>
      <p class="muted small">{{ EDITOR_CONTENT_CONFIG.hint }}</p>
      <div class="body" contenteditable="true">
        <p>{{ EDITOR_CONTENT_CONFIG.defaultBody }}</p>
      </div>
    </article>
  </div>
</template>

<style scoped>
.editor {
  height: 100%;
  display: flex;
  flex-direction: column;
}
.bar {
  height: 44px;
  display: flex;
  align-items: center;
  gap: var(--space-2);
  padding: 0 var(--space-2);
  border-bottom: 1px solid var(--rule-2);
  background: var(--paper-2);
}
.state {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  font-size: 12.5px;
  color: var(--ink-2);
}
.state .dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: var(--teal);
}
.small {
  font-size: 12px;
}
.doc {
  max-width: 760px;
  margin: 0 auto;
  padding: 48px 40px 96px;
}
.doc h1 {
  font-size: 26px;
  font-weight: 600;
  margin: 0 0 18px;
  outline: none;
}
.body {
  font-family: var(--serif);
  font-size: 17px;
  line-height: 1.95;
  outline: none;
  white-space: pre-wrap;
}
</style>

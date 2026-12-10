<script setup lang="ts">
import { useRoute } from 'vue-router'

const route = useRoute()
</script>

<template>
  <div class="editor">
    <div class="bar">
      <span class="state"><span class="dot" /> 骨架 · 正文编辑器待接入</span>
      <span class="muted small">书籍 {{ route.params.bookId }}</span>
    </div>
    <article class="doc">
      <h1 class="serif" contenteditable="true">第三章　玄桥试剑</h1>
      <p class="muted small">
        在此输入正文。自动本地保存、版本历史与回收站将在阶段 A 接入（IndexedDB + 服务端版本）。
      </p>
      <div class="body" contenteditable="true">
        <p>
          风从鸣沙口灌进来，吹得灯焰斜斜地倒向西边。玄桥上的剑鸣先是细得像一根线，而后骤然绷紧——
        </p>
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
  gap: 14px;
  padding: 0 18px;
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

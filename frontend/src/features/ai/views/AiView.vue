<script setup lang="ts">
import { useRoute } from 'vue-router'

const route = useRoute()
</script>

<template>
  <div class="placeholder">
    <header>
      <h1 class="serif">AI 辅助</h1>
      <p class="muted">显式触发、资料范围确认、来源清单与候选差异审阅。</p>
    </header>
    <section class="card panel">
      <span class="tag amber">阶段 C 接入</span>
      <p>当前路由：<span class="mono">{{ route.fullPath }}</span></p>
      <p class="muted">阶段 A 不调用任何 AI 服务，也不会把正文发送给外部提供方。</p>
    </section>
  </div>
</template>

<style scoped>
.placeholder {
  padding: var(--space-3);
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
  max-width: 900px;
}
h1 {
  margin: 0;
  font-size: 24px;
}
.panel {
  padding: var(--space-2);
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: var(--space-1);
}
p {
  margin: 0;
}
</style>

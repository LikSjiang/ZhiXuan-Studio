<script setup lang="ts">
import { useRoute } from 'vue-router'

const route = useRoute()
</script>

<template>
  <div class="placeholder">
    <header>
      <h1 class="serif">时间线与时点查询</h1>
      <p class="muted">按章内顺序查看事件，在任意时点读取人物、库存与关系状态。</p>
    </header>
    <section class="card panel">
      <span class="tag amber">阶段 B 接入</span>
      <p>当前路由：<span class="mono">{{ route.fullPath }}</span></p>
      <p class="muted">时间线事件、实体状态和规则计算尚未进入阶段 A；本页不会读取或写入数据。</p>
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

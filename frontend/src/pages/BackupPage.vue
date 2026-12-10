<script setup lang="ts">
import { useRoute } from 'vue-router'

const route = useRoute()
</script>

<template>
  <div class="view">
    <header>
      <h1 class="serif">备份与恢复</h1>
      <p class="muted">全工作区一致性快照、加密包下载/邮件状态、隔离恢复与切换确认。</p>
    </header>
    <div class="card placeholder">
      <span class="tag amber">骨架已就位</span>
      <p>
        当前路由：<span class="mono">{{ route.fullPath }}</span>
      </p>
      <p class="muted">
        功能契约见 <span class="mono">docs/api/openapi.yaml</span>；本页将在阶段 A/B/C 逐步实现。
      </p>
    </div>
  </div>
</template>

<style scoped>
.view {
  padding: 28px 32px;
  display: flex;
  flex-direction: column;
  gap: 18px;
}
h1 {
  margin: 0;
  font-size: 22px;
  font-weight: 600;
}
.placeholder {
  padding: 24px;
  display: flex;
  flex-direction: column;
  gap: 10px;
  align-items: flex-start;
}
p {
  margin: 0;
}
</style>

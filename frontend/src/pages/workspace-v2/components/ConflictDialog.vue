<script setup lang="ts">
import type { ConflictState } from '@/typings/workbench'

defineProps<{
  open: boolean
  conflict: ConflictState | null
}>()

const emit = defineEmits<{
  download: []
  reload: []
  close: []
}>()
</script>

<template>
  <Teleport to="body">
    <div v-if="open && conflict" class="overlay" role="presentation">
      <section class="dialog" role="dialog" aria-modal="true" aria-labelledby="conflict-title">
        <p class="eyebrow">版本冲突</p>
        <h2 id="conflict-title" class="serif">服务器上已有新的修订</h2>
        <p class="lead">
          本地基于第 {{ conflict.localRevision }} 版修改，但服务器已经到第
          {{ conflict.serverRevision }} 版。系统没有覆盖任何一方。
        </p>
        <div class="compare">
          <div>
            <span>本地修订</span>
            <strong>{{ conflict.localRevision }}</strong>
          </div>
          <span class="arrow">→</span>
          <div>
            <span>服务器修订</span>
            <strong>{{ conflict.serverRevision }}</strong>
          </div>
        </div>
        <div class="notice">
          当前本地内容已保存为浏览器冲突草稿。建议先下载备份，再加载服务器版本重新处理。
        </div>
        <div class="actions">
          <button class="btn secondary" type="button" @click="emit('close')">稍后处理</button>
          <button class="btn secondary" type="button" @click="emit('download')">
            下载本地草稿
          </button>
          <button class="btn primary" type="button" @click="emit('reload')">
            重新加载服务器版本
          </button>
        </div>
      </section>
    </div>
  </Teleport>
</template>

<style scoped>
.overlay {
  position: fixed;
  z-index: 100;
  inset: 0;
  display: grid;
  place-items: center;
  padding: 24px;
  background: rgba(25, 21, 17, 0.42);
  backdrop-filter: blur(4px);
}
.dialog {
  --v2-paper: #f4f0e8;
  --v2-paper-2: #fbf8f2;
  --v2-paper-3: #ece5da;
  --v2-ink: #211c17;
  --v2-ink-2: #51483e;
  --v2-ink-3: #8b8072;
  --v2-line: #ddd3c5;
  --v2-line-strong: #cbbfae;
  --v2-cinnabar: #a63b2e;
  width: min(540px, 94vw);
  padding: 24px;
  border: 1px solid var(--v2-line-strong);
  border-radius: 8px;
  background: var(--v2-paper-2);
  box-shadow: 0 26px 80px rgba(31, 27, 22, 0.28);
}
.eyebrow {
  margin: 0 0 6px;
  color: var(--v2-cinnabar);
  font-size: 10.5px;
  letter-spacing: 1.2px;
}
h2 {
  margin: 0;
  color: var(--v2-ink);
  font-size: 25px;
}
.lead {
  margin: 10px 0 0;
  color: var(--v2-ink-2);
  font-size: 13px;
  line-height: 1.75;
}
.compare {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 20px;
  margin: 18px 0;
  padding: 14px;
  border: 1px solid var(--v2-line);
  border-radius: 6px;
  background: var(--v2-paper);
}
.compare div {
  display: grid;
  gap: 2px;
  text-align: center;
}
.compare span {
  color: var(--v2-ink-3);
  font-size: 11px;
}
.compare strong {
  color: var(--v2-ink);
  font-family: var(--serif);
  font-size: 27px;
}
.arrow {
  font-size: 20px !important;
}
.notice {
  padding: 10px 12px;
  border-left: 3px solid var(--v2-cinnabar);
  background: #fbefec;
  color: var(--v2-ink-2);
  font-size: 12px;
  line-height: 1.7;
}
.actions {
  display: flex;
  flex-wrap: wrap;
  justify-content: flex-end;
  gap: 8px;
  margin-top: 18px;
}
.btn {
  min-height: 34px;
  padding: 0 13px;
  border-radius: 4px;
  font-size: 12px;
}
.btn.secondary {
  border: 1px solid var(--v2-line-strong);
  background: var(--v2-paper-2);
  color: var(--v2-ink-2);
}
.btn.primary {
  border: 1px solid var(--v2-cinnabar);
  background: var(--v2-cinnabar);
  color: #fff;
}
@media (max-width: 520px) {
  .dialog {
    padding: 20px;
  }
  .actions {
    display: grid;
    grid-template-columns: 1fr;
  }
}
</style>

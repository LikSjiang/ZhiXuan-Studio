<script setup lang="ts">
import { computed } from 'vue'
import type { ConflictState, ProjectSummary, SaveState } from '@/typings/workbench'

const props = defineProps<{
  project: ProjectSummary
  revision: number
  updatedAt: string | null
  saveState: SaveState
  saveError: string
  conflict: ConflictState | null
  open: boolean
}>()

const emit = defineEmits<{
  retry: []
  resolveConflict: []
}>()

const updatedLabel = computed(() =>
  props.updatedAt
    ? new Date(props.updatedAt).toLocaleString('zh-CN', { hour12: false })
    : '尚未保存',
)
</script>

<template>
  <aside class="inspector" :class="{ open }">
    <section class="panel">
      <p class="eyebrow">当前状态</p>
      <dl class="meta-list">
        <div>
          <dt>修订版本</dt>
          <dd>{{ props.revision }}</dd>
        </div>
        <div>
          <dt>最近保存</dt>
          <dd>{{ updatedLabel }}</dd>
        </div>
        <div>
          <dt>作者</dt>
          <dd>{{ props.project.authorName || '未填写' }}</dd>
        </div>
        <div>
          <dt>作品状态</dt>
          <dd>{{ props.project.status === 'active' ? '创作中' : '已归档' }}</dd>
        </div>
      </dl>
    </section>

    <section v-if="props.conflict" class="panel conflict-panel">
      <p class="eyebrow">需要处理</p>
      <h3>服务器版本已更新</h3>
      <p>
        本地修订 {{ props.conflict.localRevision }}，服务器修订
        {{ props.conflict.serverRevision }}。本地修改已保存为冲突草稿。
      </p>
      <button class="inspector-button danger" type="button" @click="emit('resolveConflict')">
        处理版本冲突
      </button>
    </section>

    <section v-else-if="props.saveState === 'error'" class="panel error-panel">
      <p class="eyebrow">保存异常</p>
      <p>{{ props.saveError || '无法保存当前修改。' }}</p>
      <button class="inspector-button" type="button" @click="emit('retry')">重试保存</button>
    </section>

    <section class="panel tips-panel">
      <p class="eyebrow">工作方式</p>
      <h3>设定先长出来，再慢慢变完整</h3>
      <p>
        总纲支持自动保存。其他模块会在后续阶段依次接入；当前修改会保留修订版本，不会静默覆盖服务器内容。
      </p>
    </section>

    <section class="panel keyboard-panel">
      <p class="eyebrow">提示</p>
      <p><kbd>Ctrl</kbd> + <kbd>K</kbd> 快速录入将在后续模块阶段接入。</p>
    </section>
  </aside>
</template>

<style scoped>
.inspector {
  min-height: 0;
  overflow: auto;
  padding: 14px 14px 24px;
  border-left: 1px solid var(--v2-line);
  background: color-mix(in srgb, var(--v2-paper-2) 88%, var(--v2-paper));
}
.panel {
  margin-bottom: 12px;
  padding: 13px 14px;
  border: 1px solid var(--v2-line);
  border-radius: 6px;
  background: var(--v2-paper-2);
}
.eyebrow {
  margin: 0 0 8px;
  color: var(--v2-ink-3);
  font-size: 10.5px;
  letter-spacing: 1.1px;
}
h3 {
  margin: 0 0 7px;
  color: var(--v2-ink);
  font-family: var(--serif);
  font-size: 14px;
}
p {
  margin: 0;
  color: var(--v2-ink-2);
  font-size: 12px;
  line-height: 1.7;
}
.meta-list {
  display: grid;
  gap: 9px;
  margin: 0;
}
.meta-list div {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
}
.meta-list dt {
  color: var(--v2-ink-3);
  font-size: 11px;
}
.meta-list dd {
  margin: 0;
  color: var(--v2-ink);
  font-size: 12px;
  text-align: right;
}
.conflict-panel,
.error-panel {
  border-color: color-mix(in srgb, var(--v2-cinnabar) 34%, var(--v2-line));
  background: #fbefec;
}
.inspector-button {
  width: 100%;
  min-height: 32px;
  margin-top: 10px;
  border: 1px solid var(--v2-line-strong);
  border-radius: 4px;
  background: var(--v2-paper-2);
  color: var(--v2-ink);
  font-size: 12px;
}
.inspector-button.danger {
  border-color: var(--v2-cinnabar);
  background: var(--v2-cinnabar);
  color: #fff;
}
.tips-panel {
  background:
    linear-gradient(145deg, color-mix(in srgb, var(--v2-jade) 8%, transparent), transparent 60%),
    var(--v2-paper-2);
}
kbd {
  padding: 1px 5px;
  border: 1px solid var(--v2-line-strong);
  border-bottom-width: 2px;
  border-radius: 3px;
  background: #fff;
  color: var(--v2-ink-2);
  font-family: var(--sans);
  font-size: 10px;
}
@media (max-width: 1200px) {
  .inspector {
    display: none;
  }
  .inspector.open {
    position: fixed;
    z-index: 35;
    top: 58px;
    right: 0;
    bottom: 0;
    display: block;
    width: min(340px, 90vw);
    box-shadow: -20px 0 38px rgba(31, 27, 22, 0.16);
  }
}
</style>

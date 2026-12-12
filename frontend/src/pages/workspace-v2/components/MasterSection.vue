<script setup lang="ts">
import type { MasterOutline, ProjectSummary, WorkbenchDocument } from '@/typings/workbench'

const props = defineProps<{
  project: ProjectSummary
  document: WorkbenchDocument
}>()

const emit = defineEmits<{
  update: [field: keyof MasterOutline, value: string]
}>()

function value(field: keyof MasterOutline): string {
  return props.document.master[field] ?? ''
}

function handleInput(field: keyof MasterOutline, event: Event) {
  emit('update', field, (event.target as HTMLTextAreaElement).value)
}
</script>

<template>
  <div class="master-page">
    <div class="page-heading">
      <div>
        <p class="eyebrow">结构 · 总纲</p>
        <h1 class="serif">先把故事的骨架立住</h1>
        <p class="subtle">修改会自动保存；版本冲突时不会静默覆盖服务器内容。</p>
      </div>
      <span class="autosave-note">自动保存已开启</span>
    </div>

    <div class="master-grid">
      <section class="paper-card identity-card">
        <p class="card-label">作品信息</p>
        <div class="identity-row">
          <span>书名</span>
          <strong class="serif">{{ props.project.title }}</strong>
        </div>
        <div class="identity-row">
          <span>作者</span>
          <strong>{{ props.project.authorName || '未填写' }}</strong>
        </div>
        <div class="identity-row">
          <span>修订</span>
          <strong>第 {{ props.project.revision }} 版</strong>
        </div>
      </section>

      <section class="paper-card writing-hint">
        <p class="card-label">从这里开始</p>
        <ul>
          <li>先写一句话故事，确认主角、目标与阻力。</li>
          <li>再补核心冲突，想清楚谁在阻止主角。</li>
          <li>最后定结局方向，允许写作过程中调整。</li>
        </ul>
        <p class="hint-note">总纲只服务结构，不替代作家助手里的正文。</p>
      </section>
      <section class="paper-card span-2">
        <p class="card-label">核心</p>
        <label class="field">
          <span>一句话故事</span>
          <textarea
            :value="value('logline')"
            placeholder="用一句话说清主角、目标与阻力。"
            @input="handleInput('logline', $event)"
          />
        </label>
        <label class="field">
          <span>核心冲突</span>
          <textarea
            :value="value('coreConflict')"
            placeholder="谁想要什么，谁在阻止，代价是什么？"
            @input="handleInput('coreConflict', $event)"
          />
        </label>
        <label class="field compact-field">
          <span>主题</span>
          <textarea
            :value="value('theme')"
            placeholder="这本书真正想追问的问题。"
            @input="handleInput('theme', $event)"
          />
        </label>
      </section>

      <section class="paper-card">
        <p class="card-label">结局预设</p>
        <label class="field">
          <span>结局方向</span>
          <textarea
            class="tall"
            :value="value('ending')"
            placeholder="结局可以随写作调整，但先定一个方向。"
            @input="handleInput('ending', $event)"
          />
        </label>
      </section>

      <section class="paper-card">
        <p class="card-label">境界推进</p>
        <label class="field">
          <span>主角境界随卷推进的期望</span>
          <textarea
            class="tall"
            :value="value('powerCurve')"
            placeholder="例如：第一卷炼气到金丹；第二卷金丹到元婴。"
            @input="handleInput('powerCurve', $event)"
          />
        </label>
      </section>
    </div>
  </div>
</template>

<style scoped>
.master-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.page-heading {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 20px;
}
.eyebrow {
  margin: 0 0 5px;
  color: var(--v2-cinnabar);
  font-size: 10.5px;
  letter-spacing: 1.2px;
}
h1 {
  margin: 0;
  color: var(--v2-ink);
  font-size: clamp(22px, 2.3vw, 29px);
  font-weight: 700;
  letter-spacing: 0.4px;
}
.subtle {
  margin: 6px 0 0;
  color: var(--v2-ink-3);
  font-size: 12px;
}
.autosave-note {
  flex: none;
  margin-top: 6px;
  padding: 4px 8px;
  border: 1px solid #b9cfc6;
  border-radius: 999px;
  background: #f0f6f3;
  color: var(--v2-jade);
  font-size: 11px;
}
.master-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}
.paper-card {
  min-width: 0;
  padding: 15px 16px;
  border: 1px solid var(--v2-line);
  border-radius: 7px;
  background: color-mix(in srgb, var(--v2-paper-2) 92%, #fff);
  box-shadow: 0 1px 0 rgba(255, 255, 255, 0.8) inset;
}
.span-2 {
  grid-column: span 2;
}
.card-label {
  margin: 0 0 12px;
  padding-bottom: 7px;
  border-bottom: 1px solid var(--v2-line);
  color: var(--v2-ink-2);
  font-family: var(--serif);
  font-size: 13px;
  font-weight: 700;
}
.identity-card {
  display: flex;
  flex-direction: column;
}
.identity-row {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
  padding: 8px 0;
  border-bottom: 1px dashed var(--v2-line);
  font-size: 12px;
}
.identity-row:last-child {
  border-bottom: 0;
}
.identity-row span {
  color: var(--v2-ink-3);
}
.identity-row strong {
  color: var(--v2-ink);
  font-weight: 600;
  text-align: right;
}
.writing-hint {
  background:
    linear-gradient(145deg, color-mix(in srgb, var(--v2-jade) 9%, transparent), transparent 65%),
    var(--v2-paper-2);
}
.writing-hint ul {
  display: grid;
  gap: 8px;
  margin: 0;
  padding-left: 18px;
  color: var(--v2-ink-2);
  font-size: 12px;
  line-height: 1.65;
}
.hint-note {
  margin: 12px 0 0;
  padding-top: 10px;
  border-top: 1px dashed var(--v2-line);
  color: var(--v2-ink-3);
  font-size: 11px;
}.field {
  display: grid;
  gap: 6px;
  margin-bottom: 12px;
}
.field:last-child {
  margin-bottom: 0;
}
.field > span {
  color: var(--v2-ink-3);
  font-size: 11.5px;
}
textarea {
  width: 100%;
  min-height: 78px;
  resize: vertical;
  padding: 9px 10px;
  border: 1px solid var(--v2-line-strong);
  border-radius: 4px;
  outline: none;
  background: #fff;
  color: var(--v2-ink);
  font: 13px/1.65 var(--sans);
  transition:
    border-color 150ms ease,
    box-shadow 150ms ease;
}
textarea:focus {
  border-color: var(--v2-cinnabar);
  box-shadow: 0 0 0 2px color-mix(in srgb, var(--v2-cinnabar) 12%, transparent);
}
textarea.tall {
  min-height: 128px;
}
.compact-field textarea {
  min-height: 58px;
}
@media (max-width: 980px) {
  .master-grid {
    grid-template-columns: 1fr;
  }
  .span-2 {
    grid-column: span 1;
  }
}
@media (max-width: 580px) {
  .page-heading {
    flex-direction: column;
    gap: 10px;
  }
  .paper-card {
    padding: 13px;
  }
}
</style>

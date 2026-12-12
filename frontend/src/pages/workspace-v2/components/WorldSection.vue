<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useWorkbenchStore } from '@/models/workbench'
import type { WorkbenchDocument, WorldRule } from '@/typings/workbench'
import { entityId, joinList, splitList } from '../config/entity-utils'

const props = defineProps<{
  document: WorkbenchDocument
}>()

const workbench = useWorkbenchStore()
const selectedId = ref<string | null>(null)
const search = ref('')
const category = ref('全部')

const categories = ['天地规则', '灵气资源', '种族异兽', '历史纪事', '势力格局', '其他']
const rules = computed(() => props.document.world)
const selected = computed(() => rules.value.find((rule) => rule.id === selectedId.value) ?? null)
const filtered = computed(() => {
  const keyword = search.value.trim().toLowerCase()
  return rules.value.filter((rule) => {
    const categoryMatches = category.value === '全部' || rule.category === category.value
    const keywordMatches =
      !keyword ||
      `${rule.title} ${rule.content} ${rule.category}`.toLowerCase().includes(keyword)
    return categoryMatches && keywordMatches
  })
})

watch(
  () => rules.value.map((rule) => rule.id),
  (ids) => {
    if (!selectedId.value || !ids.includes(selectedId.value)) selectedId.value = ids[0] ?? null
  },
  { immediate: true },
)

function createRule() {
  const rule: WorldRule = {
    id: entityId('world'),
    title: '未命名设定',
    category: category.value === '全部' ? '天地规则' : category.value,
    content: '',
    tags: [],
  }
  workbench.mutateDocument((document) => {
    document.world.unshift(rule)
  })
  selectedId.value = rule.id
}

function updateRule(patch: Partial<WorldRule>) {
  if (!selected.value) return
  workbench.mutateDocument(() => {
    Object.assign(selected.value as WorldRule, patch)
  })
}

function updateTags(value: string) {
  updateRule({ tags: splitList(value) })
}

function removeRule() {
  if (!selected.value) return
  if (!window.confirm(`删除设定「${selected.value.title}」？`)) return
  const id = selected.value.id
  workbench.mutateDocument((document) => {
    document.world = document.world.filter((rule) => rule.id !== id)
  })
}
</script>

<template>
  <div class="library-page">
    <header class="page-head">
      <div>
        <p class="eyebrow">设定 · 世界观</p>
        <h1 class="serif">让世界的规则先站得住</h1>
        <p>天地规则、灵气资源、种族异兽与历史纪事，都可以先记一句，之后再补完整。</p>
      </div>
      <button class="btn primary" type="button" @click="createRule">+ 新建设定</button>
    </header>

    <div class="library-layout">
      <section class="list-panel">
        <div class="list-tools">
          <input v-model="search" aria-label="搜索世界观" placeholder="搜索标题或内容" />
          <select v-model="category" aria-label="筛选分类">
            <option>全部</option>
            <option v-for="item in categories" :key="item">{{ item }}</option>
          </select>
        </div>
        <p class="result-count">{{ filtered.length }} / {{ rules.length }} 条</p>

        <div v-if="filtered.length" class="rule-list">
          <button
            v-for="rule in filtered"
            :key="rule.id"
            class="rule-card"
            :class="{ active: selectedId === rule.id }"
            type="button"
            @click="selectedId = rule.id"
          >
            <span class="rule-category">{{ rule.category || '未分类' }}</span>
            <strong class="serif">{{ rule.title || '未命名设定' }}</strong>
            <span class="rule-preview">{{ rule.content || '还没有内容' }}</span>
            <span v-if="rule.tags?.length" class="rule-tags">{{ joinList(rule.tags) }}</span>
          </button>
        </div>
        <div v-else class="empty-list">
          <strong class="serif">这里还空着</strong>
          <p>先记下一条只有名字的设定也可以。</p>
          <button class="btn" type="button" @click="createRule">新建第一条</button>
        </div>
      </section>

      <section v-if="selected" class="editor-panel">
        <div class="editor-head">
          <div>
            <p class="eyebrow">设定详情</p>
            <h2 class="serif">{{ selected.title || '未命名设定' }}</h2>
          </div>
          <button class="btn danger" type="button" @click="removeRule">删除</button>
        </div>

        <div class="form-grid">
          <label class="field">
            <span>标题</span>
            <input
              :value="selected.title"
              maxlength="200"
              @input="updateRule({ title: ($event.target as HTMLInputElement).value })"
            />
          </label>
          <label class="field">
            <span>分类</span>
            <select
              :value="selected.category"
              @change="updateRule({ category: ($event.target as HTMLSelectElement).value })"
            >
              <option v-for="item in categories" :key="item">{{ item }}</option>
            </select>
          </label>
          <label class="field span-2">
            <span>内容</span>
            <textarea
              :value="selected.content"
              rows="12"
              placeholder="写下这条规则、资源、种族或历史事件的边界与例外。"
              @input="updateRule({ content: ($event.target as HTMLTextAreaElement).value })"
            />
          </label>
          <label class="field span-2">
            <span>标签</span>
            <input
              :value="joinList(selected.tags)"
              placeholder="用逗号分隔，例如：灵气，禁忌，主线"
              @input="updateTags(($event.target as HTMLInputElement).value)"
            />
          </label>
        </div>

        <div class="editor-note">
          <span>自动保存</span>
          修改会在 800ms 后提交；若其他设备先更新，当前内容会保留为冲突草稿。
        </div>
      </section>

      <section v-else class="editor-panel blank-editor">
        <span class="blank-glyph serif">界</span>
        <h2 class="serif">选择一条设定开始编辑</h2>
        <p>也可以直接新建一条空壳，先把名字记下来。</p>
      </section>
    </div>
  </div>
</template>

<style scoped>
.library-page {
  display: grid;
  gap: 15px;
}
.page-head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 18px;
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
  font-size: clamp(24px, 3vw, 32px);
}
.page-head p {
  max-width: 720px;
  margin: 7px 0 0;
  color: var(--v2-ink-3);
  font-size: 12px;
  line-height: 1.7;
}
.btn {
  min-height: 34px;
  padding: 0 12px;
  border: 1px solid var(--v2-line-strong);
  border-radius: 4px;
  background: var(--v2-paper-2);
  color: var(--v2-ink-2);
  font-size: 12px;
}
.btn.primary {
  border-color: var(--v2-cinnabar);
  background: var(--v2-cinnabar);
  color: #fff;
}
.btn.danger {
  color: var(--v2-cinnabar);
  border-color: #e0bdb6;
}
.library-layout {
  min-height: 560px;
  display: grid;
  grid-template-columns: minmax(250px, 0.8fr) minmax(0, 1.35fr);
  gap: 12px;
}
.list-panel,
.editor-panel {
  min-width: 0;
  padding: 13px;
  border: 1px solid var(--v2-line);
  border-radius: 7px;
  background: var(--v2-paper-2);
}
.list-panel {
  align-self: start;
}
.list-tools {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 118px;
  gap: 7px;
}
input,
select,
textarea {
  width: 100%;
  border: 1px solid var(--v2-line-strong);
  border-radius: 4px;
  outline: none;
  background: #fff;
  color: var(--v2-ink);
  font: 12px/1.6 var(--sans);
}
input,
select {
  min-height: 34px;
  padding: 0 9px;
}
textarea {
  resize: vertical;
  padding: 9px 10px;
}
input:focus,
select:focus,
textarea:focus {
  border-color: var(--v2-cinnabar);
  box-shadow: 0 0 0 2px color-mix(in srgb, var(--v2-cinnabar) 12%, transparent);
}
.result-count {
  margin: 8px 1px;
  color: var(--v2-ink-3);
  font-size: 10.5px;
}
.rule-list {
  display: grid;
  gap: 5px;
}
.rule-card {
  display: grid;
  gap: 4px;
  padding: 10px 11px;
  border: 1px solid transparent;
  border-radius: 4px;
  background: transparent;
  text-align: left;
  cursor: pointer;
}
.rule-card:hover {
  background: var(--v2-paper-3);
}
.rule-card.active {
  border-color: var(--v2-line-strong);
  background: var(--v2-paper-3);
}
.rule-category {
  color: var(--v2-cinnabar);
  font-size: 10px;
}
.rule-card strong {
  font-size: 14px;
}
.rule-preview {
  overflow: hidden;
  color: var(--v2-ink-3);
  font-size: 11px;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.rule-tags {
  color: var(--v2-jade);
  font-size: 10px;
}
.empty-list,
.blank-editor {
  min-height: 220px;
  display: grid;
  place-items: center;
  align-content: center;
  gap: 8px;
  padding: 22px;
  color: var(--v2-ink-3);
  text-align: center;
}
.empty-list p,
.blank-editor p {
  margin: 0;
  font-size: 12px;
}
.blank-glyph {
  width: 48px;
  height: 48px;
  border-radius: 5px;
  background: var(--v2-paper-3);
  color: var(--v2-ink-2);
  font-size: 23px;
  line-height: 48px;
}
.editor-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  padding-bottom: 10px;
  border-bottom: 1px solid var(--v2-line);
}
.editor-head h2 {
  margin: 0;
  font-size: 21px;
}
.form-grid {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 170px;
  gap: 12px;
  margin-top: 14px;
}
.field {
  display: grid;
  gap: 5px;
}
.field > span {
  color: var(--v2-ink-3);
  font-size: 11px;
}
.span-2 {
  grid-column: span 2;
}
.editor-note {
  margin-top: 14px;
  padding: 9px 10px;
  border-left: 3px solid var(--v2-jade);
  background: #f0f6f3;
  color: var(--v2-ink-3);
  font-size: 10.5px;
  line-height: 1.6;
}
.editor-note span {
  margin-right: 6px;
  color: var(--v2-jade);
  font-weight: 600;
}
@media (max-width: 980px) {
  .library-layout {
    grid-template-columns: 1fr;
  }
}
@media (max-width: 580px) {
  .page-head {
    align-items: flex-start;
    flex-direction: column;
  }
  .form-grid {
    grid-template-columns: 1fr;
  }
  .span-2 {
    grid-column: span 1;
  }
}
</style>

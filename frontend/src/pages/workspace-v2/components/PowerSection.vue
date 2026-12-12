<script setup lang="ts">
import { computed, ref } from 'vue'
import { useWorkbenchStore } from '@/models/workbench'
import type {
  PowerBranch,
  PowerLevel,
  PowerResource,
  WorkbenchDocument,
} from '@/typings/workbench'
import { entityId, joinList, splitList } from '../config/entity-utils'

const props = defineProps<{
  document: WorkbenchDocument
}>()

const workbench = useWorkbenchStore()
const tab = ref<'main' | 'branch' | 'resource'>('main')
const power = computed(() => props.document.powerSystem)
const levels = computed(() =>
  [...power.value.mainLine.levels].sort((left, right) => left.order - right.order),
)

function updateMainName(value: string) {
  workbench.mutateDocument((document) => {
    document.powerSystem.mainLine.name = value
  })
}

function addLevel() {
  const level: PowerLevel = {
    id: entityId('level'),
    order: levels.value.length + 1,
    name: '新境界',
    subStages: [],
    lifespan: '',
    signature: '',
    bottleneck: '',
    rarity: '',
  }
  workbench.mutateDocument((document) => {
    document.powerSystem.mainLine.levels.push(level)
  })
}

function updateLevel(id: string, patch: Partial<PowerLevel>) {
  workbench.mutateDocument((document) => {
    const level = document.powerSystem.mainLine.levels.find((item) => item.id === id)
    if (level) Object.assign(level, patch)
  })
}

function removeLevel(id: string) {
  const level = levels.value.find((item) => item.id === id)
  if (!level || !window.confirm(`删除境界「${level.name}」？`)) return
  workbench.mutateDocument((document) => {
    document.powerSystem.mainLine.levels = document.powerSystem.mainLine.levels.filter(
      (item) => item.id !== id,
    )
  })
}

function moveLevel(id: string, delta: number) {
  const sorted = levels.value
  const index = sorted.findIndex((item) => item.id === id)
  const target = index + delta
  if (index < 0 || target < 0 || target >= sorted.length) return
  const next = [...sorted]
  ;[next[index], next[target]] = [next[target]!, next[index]!]
  workbench.mutateDocument((document) => {
    const byId = new Map(document.powerSystem.mainLine.levels.map((item) => [item.id, item]))
    next.forEach((level, orderIndex) => {
      const stored = byId.get(level.id)
      if (stored) stored.order = orderIndex + 1
    })
  })
}

function addBranch() {
  const branch: PowerBranch = {
    id: entityId('branch'),
    name: '新旁支',
    mapping: '',
  }
  workbench.mutateDocument((document) => {
    document.powerSystem.branches.push(branch)
  })
}

function updateBranch(id: string, patch: Partial<PowerBranch>) {
  workbench.mutateDocument((document) => {
    const branch = document.powerSystem.branches.find((item) => item.id === id)
    if (branch) Object.assign(branch, patch)
  })
}

function removeBranch(id: string) {
  const branch = power.value.branches.find((item) => item.id === id)
  if (!branch || !window.confirm(`删除旁支「${branch.name}」？`)) return
  workbench.mutateDocument((document) => {
    document.powerSystem.branches = document.powerSystem.branches.filter((item) => item.id !== id)
  })
}

function addResource() {
  const resource: PowerResource = {
    id: entityId('resource'),
    category: '丹药',
    tiers: [],
    note: '',
  }
  workbench.mutateDocument((document) => {
    document.powerSystem.resources.push(resource)
  })
}

function updateResource(id: string, patch: Partial<PowerResource>) {
  workbench.mutateDocument((document) => {
    const resource = document.powerSystem.resources.find((item) => item.id === id)
    if (resource) Object.assign(resource, patch)
  })
}

function removeResource(id: string) {
  const resource = power.value.resources.find((item) => item.id === id)
  if (!resource || !window.confirm(`删除资源体系「${resource.category}」？`)) return
  workbench.mutateDocument((document) => {
    document.powerSystem.resources = document.powerSystem.resources.filter((item) => item.id !== id)
  })
}
</script>

<template>
  <div class="power-page">
    <header class="page-head">
      <div>
        <p class="eyebrow">设定 · 修炼体系</p>
        <h1 class="serif">境界不是数字，是故事的秩序</h1>
        <p>先用 ID 关联境界，再在人物轨迹和章纲里引用，改名不会破坏关系。</p>
      </div>
      <div class="main-name">
        <label>主体系名称</label>
        <input :value="power.mainLine.name" @input="updateMainName(($event.target as HTMLInputElement).value)" />
      </div>
    </header>

    <div class="tabs" role="tablist" aria-label="修炼体系分类">
      <button :class="{ active: tab === 'main' }" type="button" @click="tab = 'main'">
        主境界 <span>{{ levels.length }}</span>
      </button>
      <button :class="{ active: tab === 'branch' }" type="button" @click="tab = 'branch'">
        旁支体系 <span>{{ power.branches.length }}</span>
      </button>
      <button :class="{ active: tab === 'resource' }" type="button" @click="tab = 'resource'">
        资源品阶 <span>{{ power.resources.length }}</span>
      </button>
    </div>

    <section v-if="tab === 'main'" class="tab-panel">
      <div class="section-head">
        <div>
          <h2 class="serif">主境界阶梯</h2>
          <p>从低到高排列，人物的当前境界由境界轨迹最后一条决定。</p>
        </div>
        <button class="btn primary" type="button" @click="addLevel">+ 新增境界</button>
      </div>

      <div v-if="levels.length" class="level-list">
        <article v-for="(level, index) in levels" :key="level.id" class="level-card">
          <div class="order">{{ level.order }}</div>
          <div class="level-body">
            <div class="level-top">
              <label class="inline-name">
                <span>境界名</span>
                <input
                  :value="level.name"
                  @input="updateLevel(level.id, { name: ($event.target as HTMLInputElement).value })"
                />
              </label>
              <div class="order-actions">
                <button type="button" :disabled="index === 0" title="上移" @click="moveLevel(level.id, -1)">↑</button>
                <button type="button" :disabled="index === levels.length - 1" title="下移" @click="moveLevel(level.id, 1)">↓</button>
                <button class="danger-text" type="button" @click="removeLevel(level.id)">删除</button>
              </div>
            </div>
            <div class="form-grid">
              <label class="field">
                <span>小阶段</span>
                <input
                  :value="joinList(level.subStages)"
                  placeholder="一层，三层，九层"
                  @input="updateLevel(level.id, { subStages: splitList(($event.target as HTMLInputElement).value) })"
                />
              </label>
              <label class="field">
                <span>寿元</span>
                <input
                  :value="level.lifespan"
                  @input="updateLevel(level.id, { lifespan: ($event.target as HTMLInputElement).value })"
                />
              </label>
              <label class="field">
                <span>标志能力</span>
                <input
                  :value="level.signature"
                  @input="updateLevel(level.id, { signature: ($event.target as HTMLInputElement).value })"
                />
              </label>
              <label class="field">
                <span>瓶颈</span>
                <input
                  :value="level.bottleneck"
                  @input="updateLevel(level.id, { bottleneck: ($event.target as HTMLInputElement).value })"
                />
              </label>
              <label class="field span-2">
                <span>稀有度 / 数量</span>
                <input
                  :value="level.rarity"
                  @input="updateLevel(level.id, { rarity: ($event.target as HTMLInputElement).value })"
                />
              </label>
            </div>
          </div>
        </article>
      </div>
      <div v-else class="empty-panel">
        <strong class="serif">还没有境界</strong>
        <p>先建立炼气、筑基、金丹这样的基础阶梯。</p>
        <button class="btn" type="button" @click="addLevel">新增第一个境界</button>
      </div>
    </section>

    <section v-else-if="tab === 'branch'" class="tab-panel">
      <div class="section-head">
        <div>
          <h2 class="serif">旁支体系</h2>
          <p>体修、魂修、剑意等体系与主境界的映射关系。</p>
        </div>
        <button class="btn primary" type="button" @click="addBranch">+ 新增旁支</button>
      </div>
      <div class="branch-grid">
        <article v-for="branch in power.branches" :key="branch.id" class="paper-card">
          <div class="card-head">
            <input
              :value="branch.name"
              aria-label="旁支名称"
              @input="updateBranch(branch.id, { name: ($event.target as HTMLInputElement).value })"
            />
            <button class="danger-text" type="button" @click="removeBranch(branch.id)">删除</button>
          </div>
          <label class="field">
            <span>与主境界的映射</span>
            <textarea
              rows="4"
              :value="branch.mapping"
              placeholder="例如：淬体九重 ≈ 炼气至筑基"
              @input="updateBranch(branch.id, { mapping: ($event.target as HTMLTextAreaElement).value })"
            />
          </label>
        </article>
      </div>
      <div v-if="!power.branches.length" class="empty-panel compact">
        <p>还没有旁支体系。</p>
        <button class="btn" type="button" @click="addBranch">新增旁支</button>
      </div>
    </section>

    <section v-else class="tab-panel">
      <div class="section-head">
        <div>
          <h2 class="serif">资源品阶</h2>
          <p>统一丹药、法宝、功法、灵根等品阶，避免前后称谓漂移。</p>
        </div>
        <button class="btn primary" type="button" @click="addResource">+ 新增资源体系</button>
      </div>
      <div class="branch-grid">
        <article v-for="resource in power.resources" :key="resource.id" class="paper-card">
          <div class="card-head">
            <input
              :value="resource.category"
              aria-label="资源分类"
              @input="updateResource(resource.id, { category: ($event.target as HTMLInputElement).value })"
            />
            <button class="danger-text" type="button" @click="removeResource(resource.id)">删除</button>
          </div>
          <label class="field">
            <span>品阶</span>
            <input
              :value="joinList(resource.tiers)"
              placeholder="一品，二品，三品"
              @input="updateResource(resource.id, { tiers: splitList(($event.target as HTMLInputElement).value) })"
            />
          </label>
          <label class="field">
            <span>备注</span>
            <textarea
              rows="3"
              :value="resource.note"
              @input="updateResource(resource.id, { note: ($event.target as HTMLTextAreaElement).value })"
            />
          </label>
        </article>
      </div>
      <div v-if="!power.resources.length" class="empty-panel compact">
        <p>还没有资源体系。</p>
        <button class="btn" type="button" @click="addResource">新增资源体系</button>
      </div>
    </section>
  </div>
</template>

<style scoped>
.power-page {
  display: grid;
  gap: 14px;
}
.page-head {
  display: flex;
  align-items: flex-end;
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
  font-size: clamp(24px, 3vw, 32px);
}
.page-head p,
.section-head p {
  margin: 7px 0 0;
  color: var(--v2-ink-3);
  font-size: 12px;
  line-height: 1.7;
}
.main-name {
  width: 230px;
  display: grid;
  gap: 5px;
}
.main-name label,
.field > span {
  color: var(--v2-ink-3);
  font-size: 10.5px;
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
input {
  min-height: 34px;
  padding: 0 9px;
}
textarea {
  resize: vertical;
  padding: 8px 9px;
}
input:focus,
select:focus,
textarea:focus {
  border-color: var(--v2-cinnabar);
  box-shadow: 0 0 0 2px color-mix(in srgb, var(--v2-cinnabar) 12%, transparent);
}
.tabs {
  display: flex;
  gap: 4px;
  padding-bottom: 8px;
  border-bottom: 1px solid var(--v2-line);
}
.tabs button {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 7px 11px;
  border: 1px solid transparent;
  border-radius: 4px;
  background: transparent;
  color: var(--v2-ink-2);
  font-size: 12px;
}
.tabs button.active {
  border-color: var(--v2-line-strong);
  background: var(--v2-paper-2);
  color: var(--v2-ink);
}
.tabs span {
  color: var(--v2-ink-3);
  font-size: 10px;
}
.tab-panel,
.paper-card {
  min-width: 0;
  padding: 15px;
  border: 1px solid var(--v2-line);
  border-radius: 7px;
  background: var(--v2-paper-2);
}
.section-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 14px;
  padding-bottom: 10px;
  border-bottom: 1px solid var(--v2-line);
}
.section-head h2 {
  margin: 0;
  font-size: 19px;
}
.btn {
  min-height: 33px;
  padding: 0 11px;
  border: 1px solid var(--v2-line-strong);
  border-radius: 4px;
  background: var(--v2-paper-2);
  color: var(--v2-ink-2);
  font-size: 11px;
}
.btn.primary {
  border-color: var(--v2-cinnabar);
  background: var(--v2-cinnabar);
  color: #fff;
}
.level-list {
  display: grid;
  gap: 8px;
  margin-top: 12px;
}
.level-card {
  display: flex;
  gap: 12px;
  padding: 12px;
  border: 1px solid var(--v2-line);
  border-radius: 5px;
  background: color-mix(in srgb, var(--v2-paper) 55%, #fff);
}
.order {
  width: 30px;
  height: 30px;
  flex: none;
  border-radius: 50%;
  background: var(--v2-ink);
  color: #fff;
  font-family: var(--serif);
  font-size: 14px;
  line-height: 30px;
  text-align: center;
}
.level-body {
  min-width: 0;
  flex: 1;
}
.level-top {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 12px;
}
.inline-name {
  display: grid;
  gap: 4px;
  width: min(320px, 55%);
}
.inline-name span {
  color: var(--v2-ink-3);
  font-size: 10.5px;
}
.order-actions {
  display: flex;
  align-items: center;
  gap: 5px;
}
.order-actions button,
.danger-text {
  min-height: 28px;
  padding: 0 8px;
  border: 1px solid var(--v2-line);
  border-radius: 4px;
  background: var(--v2-paper-2);
  color: var(--v2-ink-3);
  font-size: 11px;
}
.order-actions button:disabled {
  opacity: 0.4;
}
.danger-text {
  border-color: transparent;
  color: var(--v2-cinnabar);
}
.form-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 9px;
  margin-top: 9px;
}
.field {
  display: grid;
  gap: 4px;
}
.span-2 {
  grid-column: span 2;
}
.branch-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(250px, 1fr));
  gap: 9px;
  margin-top: 12px;
}
.card-head {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 10px;
}
.card-head input {
  flex: 1;
  font-family: var(--serif);
  font-weight: 600;
}
.empty-panel {
  min-height: 240px;
  display: grid;
  place-items: center;
  align-content: center;
  gap: 8px;
  color: var(--v2-ink-3);
  text-align: center;
}
.empty-panel.compact {
  min-height: 150px;
}
.empty-panel p {
  margin: 0;
  font-size: 12px;
}
@media (max-width: 820px) {
  .page-head {
    align-items: flex-start;
    flex-direction: column;
  }
  .main-name {
    width: 100%;
  }
  .level-card {
    align-items: flex-start;
  }
  .level-top {
    align-items: stretch;
    flex-direction: column;
  }
  .inline-name {
    width: 100%;
  }
}
@media (max-width: 560px) {
  .form-grid {
    grid-template-columns: 1fr;
  }
  .span-2 {
    grid-column: span 1;
  }
}
</style>

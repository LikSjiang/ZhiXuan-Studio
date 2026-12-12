<script setup lang="ts">
import { useWorkbenchStore } from '@/models/workbench'
import type { WorkbenchDocument } from '@/typings/workbench'

const props = defineProps<{ document: WorkbenchDocument }>()
const workbench = useWorkbenchStore()

const rules = [
  { key: 'referenceIntegrity', label: '引用完整性', desc: '人物、地点、章节、地图等引用是否存在。' },
  { key: 'forbiddenVariant', label: '专名禁用写法', desc: '扫描术语表登记的错写形式。' },
  { key: 'powerLevelOverLimit', label: '境界超出篇纲上限', desc: '按篇纲上限检查人物当前境界。' },
  { key: 'powerLevelRegression', label: '境界轨迹倒退', desc: '按章节顺序检查境界是否回落。' },
  { key: 'timelineConflict', label: '时间线冲突', desc: '揭示章节早于故事内发生章节。' },
  { key: 'foreshadowOverdue', label: '伏笔超期', desc: '超过计划回收章或配置阈值。' },
  { key: 'geographyConflict', label: '地理归属矛盾', desc: '地点落在其他势力疆域内。' },
  { key: 'characterAbsence', label: '重要角色出场断档', desc: '重要角色连续多章没有出场。' },
  { key: 'factionIsolation', label: '势力孤岛', desc: '势力缺少首领或驻地。' },
]

function toggleRule(key: string) {
  workbench.mutateDocument((document) => {
    document.settings.rules[key] = document.settings.rules[key] === false
  })
}

function setAutomaticChecks(value: boolean) {
  workbench.mutateDocument((document) => {
    document.settings.automaticChecks = value
  })
}

function setThreshold(key: 'foreshadowOverdueChapters' | 'characterAbsenceChapters', value: number) {
  workbench.mutateDocument((document) => {
    document.settings.thresholds[key] = Math.max(1, value || 1)
  })
}
</script>

<template>
  <div class="settings-page">
    <header class="page-head">
      <div><p class="eyebrow">工具 · 设置</p><h1 class="serif">把检查调成适合你的尺度</h1><p>规则只生成提示，不会阻止保存；关闭规则后检查页不再返回对应结果。</p></div>
      <div class="save-note">文档设置随当前作品自动保存</div>
    </header>

    <div class="settings-grid">
      <section class="settings-card">
        <div class="card-head"><div><p class="eyebrow">总开关</p><h2 class="serif">自动检查</h2></div><label class="switch"><input type="checkbox" :checked="document.settings.automaticChecks" @change="setAutomaticChecks(($event.target as HTMLInputElement).checked)" /><span /></label></div>
        <p class="muted">自动检查用于写作时的轻量提示；手动运行检查不受此开关限制。</p>
      </section>

      <section class="settings-card">
        <div class="card-head"><div><p class="eyebrow">阈值</p><h2 class="serif">提醒距离</h2></div></div>
        <div class="threshold-grid">
          <label class="field"><span>伏笔超过多少章未回收</span><input type="number" min="1" :value="document.settings.thresholds.foreshadowOverdueChapters" @input="setThreshold('foreshadowOverdueChapters', Number(($event.target as HTMLInputElement).value))" /></label>
          <label class="field"><span>重要角色连续多少章未出场</span><input type="number" min="1" :value="document.settings.thresholds.characterAbsenceChapters" @input="setThreshold('characterAbsenceChapters', Number(($event.target as HTMLInputElement).value))" /></label>
        </div>
      </section>

      <section class="settings-card rules-card">
        <div class="card-head"><div><p class="eyebrow">规则清单</p><h2 class="serif">检查项</h2></div><span class="muted">{{ rules.length }} 条规则</span></div>
        <div class="rule-grid">
          <label v-for="rule in rules" :key="rule.key" class="rule-item">
            <input type="checkbox" :checked="document.settings.rules[rule.key] !== false" @change="toggleRule(rule.key)" />
            <span><strong>{{ rule.label }}</strong><small>{{ rule.desc }}</small></span>
          </label>
        </div>
      </section>

      <section class="settings-card note-card">
        <p class="eyebrow">原则</p>
        <h2 class="serif">提示不是判决</h2>
        <p>倒叙、故意误导、未回收的长线伏笔都可能是有意设计。检查结果只帮助你定位，不自动改写正文或大纲。</p>
      </section>
    </div>
  </div>
</template>

<style scoped>
.settings-page { display: grid; gap: 14px; }
.page-head { display: flex; align-items: flex-end; justify-content: space-between; gap: 16px; }
.eyebrow { margin: 0 0 5px; color: var(--v2-cinnabar); font-size: 10.5px; letter-spacing: 1.2px; }
h1 { margin: 0; color: var(--v2-ink); font-size: clamp(24px, 3vw, 32px); }
.page-head p { margin: 7px 0 0; color: var(--v2-ink-3); font-size: 12px; }
.save-note { color: var(--v2-ink-3); font-size: 10.5px; }
.settings-grid { display: grid; grid-template-columns: minmax(0, 1fr) minmax(260px, .7fr); gap: 11px; align-items: start; }
.settings-card { padding: 15px; border: 1px solid var(--v2-line); border-radius: 7px; background: var(--v2-paper-2); }.rules-card { grid-row: span 2; }.note-card { background: var(--v2-paper); }
.card-head { display: flex; align-items: center; justify-content: space-between; gap: 12px; padding-bottom: 10px; border-bottom: 1px solid var(--v2-line); }.card-head h2 { margin: 0; font-size: 19px; }.muted { color: var(--v2-ink-3); font-size: 10.5px; }.settings-card > .muted { margin: 12px 0 0; line-height: 1.7; }
.switch { position: relative; display: inline-flex; width: 38px; height: 21px; }.switch input { position: absolute; opacity: 0; }.switch span { width: 38px; height: 21px; border-radius: 999px; background: var(--v2-line-strong); transition: .2s; }.switch span::after { content: ''; position: absolute; top: 3px; left: 3px; width: 15px; height: 15px; border-radius: 50%; background: #fff; transition: .2s; }.switch input:checked + span { background: var(--v2-jade); }.switch input:checked + span::after { transform: translateX(17px); }
.threshold-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 9px; margin-top: 12px; }.field { display: grid; gap: 4px; }.field > span { color: var(--v2-ink-3); font-size: 10.5px; }input { width: 100%; min-height: 32px; padding: 0 8px; border: 1px solid var(--v2-line-strong); border-radius: 4px; outline: none; background: #fff; color: var(--v2-ink); font: 11.5px/1.6 var(--sans); }
.rule-grid { display: grid; gap: 3px; margin-top: 10px; }.rule-item { display: grid; grid-template-columns: auto 1fr; gap: 7px; align-items: start; padding: 8px 0; border-bottom: 1px solid var(--v2-line); }.rule-item input { width: auto; min-height: auto; margin-top: 2px; }.rule-item span { display: grid; gap: 2px; }.rule-item strong { color: var(--v2-ink-2); font-size: 11px; }.rule-item small { color: var(--v2-ink-3); font-size: 9.5px; }.note-card > p:last-child { margin: 10px 0 0; color: var(--v2-ink-2); font-size: 11px; line-height: 1.8; }
@media (max-width: 800px) { .settings-grid { grid-template-columns: 1fr; }.rules-card { grid-row: auto; } }
@media (max-width: 620px) { .page-head { align-items: flex-start; flex-direction: column; }.threshold-grid { grid-template-columns: 1fr; } }
</style>

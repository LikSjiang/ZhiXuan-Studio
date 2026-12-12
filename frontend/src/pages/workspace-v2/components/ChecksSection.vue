<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { workbenchService } from '@/services/workbench.service'
import { useWorkbenchStore } from '@/models/workbench'
import type {
  ConsistencyCheckResponse,
  ConsistencyIssue,
  ConsistencyIssueRule,
  WorkbenchDocument,
} from '@/typings/workbench'
import { chaptersOf } from '../config/entity-utils'

const props = defineProps<{ document: WorkbenchDocument }>()
const workbench = useWorkbenchStore()
const router = useRouter()
const result = ref<ConsistencyCheckResponse | null>(null)
const running = ref(false)
const error = ref('')
const severityFilter = ref<'all' | 'error' | 'warning'>('all')
const search = ref('')

const ruleMeta: Record<ConsistencyIssueRule, { label: string; target: string }> = {
  REFERENCE_INTEGRITY: { label: '引用完整性', target: '' },
  FORBIDDEN_VARIANT: { label: '专名禁用写法', target: 'glossary' },
  POWER_LEVEL_OVER_LIMIT: { label: '境界超出篇纲上限', target: 'outline' },
  POWER_LEVEL_REGRESSION: { label: '境界轨迹倒退', target: 'characters' },
  TIMELINE_CONFLICT: { label: '时间线冲突', target: 'timeline' },
  FORESHADOW_OVERDUE: { label: '伏笔超期', target: 'foreshadow' },
  GEOGRAPHY_CONFLICT: { label: '地理归属矛盾', target: 'map' },
  CHARACTER_ABSENCE: { label: '重要角色出场断档', target: 'characters' },
  FACTION_ISOLATION: { label: '势力孤岛', target: 'factions' },
}

const ruleEntries = computed(() =>
  (Object.keys(ruleMeta) as ConsistencyIssueRule[]).map((rule) => ({
    rule,
    ...ruleMeta[rule],
    enabled: props.document.settings.rules[toSettingKey(rule)] !== false,
  })),
)
const issues = computed(() => result.value?.issues ?? [])
const filteredIssues = computed(() => {
  const keyword = search.value.trim().toLowerCase()
  return issues.value.filter((issue) => {
    const severityMatches = severityFilter.value === 'all' || issue.severity === severityFilter.value
    const keywordMatches = !keyword || `${issue.message} ${issue.rule} ${entityName(issue)}`.toLowerCase().includes(keyword)
    return severityMatches && keywordMatches
  })
})
const errorCount = computed(() => result.value?.errorCount ?? 0)
const warningCount = computed(() => result.value?.warningCount ?? 0)

onMounted(() => {
  void runChecks()
})

async function runChecks() {
  if (!workbench.project) return
  running.value = true
  error.value = ''
  try {
    await workbench.flush()
    result.value = await workbenchService.runConsistencyChecks(workbench.project.id)
  } catch (caught) {
    error.value = caught instanceof Error ? caught.message : '一致性检查失败'
  } finally {
    running.value = false
  }
}

function toSettingKey(rule: ConsistencyIssueRule) {
  return {
    REFERENCE_INTEGRITY: 'referenceIntegrity',
    FORBIDDEN_VARIANT: 'forbiddenVariant',
    POWER_LEVEL_OVER_LIMIT: 'powerLevelOverLimit',
    POWER_LEVEL_REGRESSION: 'powerLevelRegression',
    TIMELINE_CONFLICT: 'timelineConflict',
    FORESHADOW_OVERDUE: 'foreshadowOverdue',
    GEOGRAPHY_CONFLICT: 'geographyConflict',
    CHARACTER_ABSENCE: 'characterAbsence',
    FACTION_ISOLATION: 'factionIsolation',
  }[rule]
}

function entityName(issue: ConsistencyIssue) {
  if (!issue.entityId) return issue.entityType ?? ''
  const all = [
    ...props.document.characters,
    ...props.document.factions,
    ...props.document.locations,
    ...props.document.maps,
    ...props.document.timeline,
    ...props.document.foreshadowing,
    ...chaptersOf(props.document).map((chapter) => ({ id: chapter.id, name: chapter.title })),
  ]
  return all.find((item) => item.id === issue.entityId)?.name ?? issue.entityId
}

function labelFor(issue: ConsistencyIssue) {
  return ruleMeta[issue.rule]?.label ?? issue.rule
}

function targetFor(issue: ConsistencyIssue) {
  if (issue.entityType === 'map') return 'map'
  if (issue.entityType === 'timeline') return 'timeline'
  if (issue.entityType === 'foreshadowing') return 'foreshadow'
  if (issue.entityType === 'faction') return 'factions'
  if (issue.entityType === 'character') return 'characters'
  if (issue.entityType === 'location') return 'locations'
  return ruleMeta[issue.rule]?.target ?? ''
}

function openIssue(issue: ConsistencyIssue) {
  if (!workbench.project) return
  const target = targetFor(issue)
  if (target) void router.push(`/workspace/${workbench.project.id}/${target}`)
}
</script>

<template>
  <div class="checks-page">
    <header class="page-head">
      <div>
        <p class="eyebrow">工具 · 一致性校验</p>
        <h1 class="serif">让提醒来找你，而不是靠记忆守全书</h1>
        <p>保存后的文档由服务端计算；提示不会阻止半成品继续保存。</p>
      </div>
      <button class="btn primary" type="button" :disabled="running" @click="runChecks">{{ running ? '检查中…' : '重新检查' }}</button>
    </header>

    <div v-if="error" class="error-banner">{{ error }}</div>
    <div class="summary-grid">
      <section class="summary-card"><span>错误</span><strong>{{ errorCount }}</strong><p>结构性引用问题，优先修复。</p></section>
      <section class="summary-card"><span>提醒</span><strong>{{ warningCount }}</strong><p>作者可判断是否保留的创作提示。</p></section>
      <section class="summary-card"><span>最近检查</span><strong class="time">{{ result ? new Date(result.checkedAt).toLocaleTimeString('zh-CN', { hour: '2-digit', minute: '2-digit' }) : '—' }}</strong><p>检查基于当前已保存修订。</p></section>
    </div>

    <div class="checks-layout">
      <section class="issues-panel">
        <div class="list-tools">
          <input v-model="search" aria-label="搜索检查结果" placeholder="搜索规则、实体或提示" />
          <select v-model="severityFilter" aria-label="筛选检查级别">
            <option value="all">全部级别</option>
            <option value="error">只看错误</option>
            <option value="warning">只看提醒</option>
          </select>
          <button class="btn" type="button" @click="runChecks">刷新</button>
        </div>
        <p class="result-count">{{ filteredIssues.length }} / {{ issues.length }} 条结果</p>
        <div v-if="filteredIssues.length" class="issue-list">
          <article v-for="(issue, index) in filteredIssues" :key="`${issue.rule}-${issue.entityId}-${index}`" class="issue-row" :class="issue.severity">
            <span class="severity">{{ issue.severity === 'error' ? '错误' : '提醒' }}</span>
            <div class="issue-body">
              <div class="issue-title"><strong>{{ labelFor(issue) }}</strong><span v-if="entityName(issue)" class="entity">{{ entityName(issue) }}</span></div>
              <p>{{ issue.message }}</p>
              <code v-if="issue.path">{{ issue.path }}</code>
            </div>
            <button v-if="targetFor(issue)" class="btn locate" type="button" @click="openIssue(issue)">定位</button>
          </article>
        </div>
        <div v-else class="empty-panel"><strong class="serif">没有匹配的检查结果</strong><p>可以调整筛选，或重新运行检查。</p></div>
      </section>

      <aside class="rules-panel">
        <div class="rules-head"><p class="eyebrow">检查范围</p><button class="text-btn" type="button" @click="router.push(`/workspace/${workbench.project?.id}/settings`)">规则设置 →</button></div>
        <div class="rule-list">
          <div v-for="rule in ruleEntries" :key="rule.rule" class="rule-row">
            <span class="rule-dot" :class="{ off: !rule.enabled }" />
            <span>{{ rule.label }}</span>
            <small>{{ rule.enabled ? '已启用' : '已关闭' }}</small>
          </div>
        </div>
        <p class="rule-note">只检查当前作品。伏笔阈值：{{ document.settings.thresholds.foreshadowOverdueChapters }} 章；角色出场阈值：{{ document.settings.thresholds.characterAbsenceChapters }} 章。</p>
      </aside>
    </div>
  </div>
</template>

<style scoped>
.checks-page { display: grid; gap: 14px; }
.page-head { display: flex; align-items: flex-end; justify-content: space-between; gap: 16px; }
.eyebrow { margin: 0 0 5px; color: var(--v2-cinnabar); font-size: 10.5px; letter-spacing: 1.2px; }
h1 { margin: 0; color: var(--v2-ink); font-size: clamp(24px, 3vw, 32px); }
.page-head p { margin: 7px 0 0; color: var(--v2-ink-3); font-size: 12px; }
.btn { min-height: 31px; padding: 0 10px; border: 1px solid var(--v2-line-strong); border-radius: 4px; background: var(--v2-paper-2); color: var(--v2-ink-2); font-size: 11px; }
.btn.primary { border-color: var(--v2-cinnabar); background: var(--v2-cinnabar); color: #fff; }.btn:disabled { opacity: .5; }
.error-banner { padding: 9px 11px; border: 1px solid #e0bdb6; border-radius: 4px; background: #fff4f1; color: var(--v2-cinnabar); font-size: 11px; }
.summary-grid { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 10px; }
.summary-card { padding: 13px; border: 1px solid var(--v2-line); border-radius: 6px; background: var(--v2-paper-2); }.summary-card span { color: var(--v2-ink-3); font-size: 10.5px; }.summary-card strong { display: block; margin-top: 4px; color: var(--v2-ink); font: 28px/1.2 var(--serif); }.summary-card strong.time { font: 20px/1.5 var(--serif); }.summary-card p { margin: 4px 0 0; color: var(--v2-ink-3); font-size: 10px; }
.checks-layout { display: grid; grid-template-columns: minmax(0, 1.7fr) minmax(240px, .65fr); gap: 12px; align-items: start; }
.issues-panel, .rules-panel { min-width: 0; padding: 12px; border: 1px solid var(--v2-line); border-radius: 7px; background: var(--v2-paper-2); }
.list-tools { display: grid; grid-template-columns: 1fr auto auto; gap: 7px; }
input, select { width: 100%; min-height: 32px; padding: 0 8px; border: 1px solid var(--v2-line-strong); border-radius: 4px; outline: none; background: #fff; color: var(--v2-ink); font: 11.5px/1.6 var(--sans); }
.result-count { margin: 9px 0 7px; color: var(--v2-ink-3); font-size: 10px; }
.issue-list { display: grid; gap: 7px; }.issue-row { display: grid; grid-template-columns: auto 1fr auto; gap: 9px; align-items: start; padding: 10px; border: 1px solid var(--v2-line); border-left-width: 3px; border-radius: 5px; background: var(--v2-paper); }.issue-row.error { border-left-color: var(--v2-cinnabar); }.issue-row.warning { border-left-color: var(--v2-gold); }.severity { padding: 2px 5px; border-radius: 3px; background: var(--v2-paper-3); color: var(--v2-ink-3); font-size: 9px; white-space: nowrap; }.issue-row.error .severity { color: var(--v2-cinnabar); }.issue-row.warning .severity { color: #80601d; }.issue-body { min-width: 0; }.issue-title { display: flex; align-items: center; gap: 7px; flex-wrap: wrap; }.issue-title strong { font-size: 12px; color: var(--v2-ink); }.entity { color: var(--v2-ink-3); font-size: 10px; }.issue-body p { margin: 4px 0; color: var(--v2-ink-2); font-size: 11px; line-height: 1.65; }.issue-body code { color: var(--v2-ink-3); font-size: 9px; word-break: break-all; }.locate { align-self: center; white-space: nowrap; }
.empty-panel { display: grid; min-height: 220px; place-items: center; align-content: center; color: var(--v2-ink-3); text-align: center; }.empty-panel p { margin: 0; font-size: 11px; }
.rules-head { display: flex; align-items: center; justify-content: space-between; gap: 8px; }.text-btn { border: 0; background: none; color: var(--v2-cinnabar); font-size: 10.5px; }.rule-list { display: grid; gap: 2px; margin-top: 8px; }.rule-row { display: grid; grid-template-columns: auto 1fr auto; gap: 7px; align-items: center; padding: 7px 0; border-bottom: 1px solid var(--v2-line); color: var(--v2-ink-2); font-size: 10.5px; }.rule-row small { color: var(--v2-ink-3); font-size: 9px; }.rule-dot { width: 7px; height: 7px; border-radius: 50%; background: var(--v2-jade); }.rule-dot.off { background: var(--v2-line-strong); }.rule-note { margin: 12px 0 0; color: var(--v2-ink-3); font-size: 10px; line-height: 1.7; }
@media (max-width: 950px) { .checks-layout { grid-template-columns: 1fr; } .rules-panel { order: -1; } }
@media (max-width: 620px) { .page-head { align-items: flex-start; flex-direction: column; } .summary-grid { grid-template-columns: 1fr; } .list-tools { grid-template-columns: 1fr; } .issue-row { grid-template-columns: auto 1fr; } .locate { grid-column: 2; justify-self: start; } }
</style>

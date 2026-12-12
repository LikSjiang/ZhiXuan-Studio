<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { useWorkbenchStore } from '@/models/workbench'
import { workbenchService } from '@/services/workbench.service'
import { saveDownloadedFile } from '@/utils/download'
import { chaptersOf } from '../config/entity-utils'
import type {
  ImportPreview,
  SnapshotSummary,
  WorkbenchBackup,
  WorkbenchDocument,
} from '@/typings/workbench'

const props = defineProps<{ document: WorkbenchDocument }>()
const workbench = useWorkbenchStore()
const router = useRouter()
const snapshots = ref<SnapshotSummary[]>([])
const snapshotLoading = ref(false)
const snapshotBusy = ref(false)
const snapshotLabel = ref('')
const snapshotError = ref('')
const status = ref('')
const selectedChapterId = ref('')
const chapterFormat = ref<'txt' | 'markdown'>('txt')
const exporting = ref('')
const backup = ref<WorkbenchBackup | null>(null)
const importPreview = ref<ImportPreview | null>(null)
const importError = ref('')
const importBusy = ref(false)
const fileInput = ref<HTMLInputElement | null>(null)

const chapters = computed(() => chaptersOf(props.document))
const selectedChapter = computed(
  () => chapters.value.find((chapter) => chapter.id === selectedChapterId.value) ?? null,
)

watch(
  () => chapters.value.map((chapter) => chapter.id),
  (ids) => {
    if (!selectedChapterId.value || !ids.includes(selectedChapterId.value)) {
      selectedChapterId.value = ids[0] ?? ''
    }
  },
  { immediate: true },
)

onMounted(() => {
  void refreshSnapshots()
})

function reasonLabel(reason: string) {
  return { manual: '手动', auto: '自动', pre_restore: '恢复前', pre_import: '导入前' }[reason] ?? reason
}

function formatDate(value: string) {
  return new Date(value).toLocaleString('zh-CN', {
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
  })
}

function formatBytes(value: number) {
  if (value < 1024) return `${value} B`
  return `${(value / 1024).toFixed(1)} KB`
}

async function refreshSnapshots() {
  if (!workbench.project) return
  snapshotLoading.value = true
  snapshotError.value = ''
  try {
    snapshots.value = (await workbenchService.listSnapshots(workbench.project.id, 50)).items
  } catch (caught) {
    snapshotError.value = caught instanceof Error ? caught.message : '快照加载失败'
  } finally {
    snapshotLoading.value = false
  }
}

async function createSnapshot() {
  if (!workbench.project || snapshotBusy.value) return
  snapshotBusy.value = true
  status.value = ''
  snapshotError.value = ''
  try {
    await workbench.flush()
    const created = await workbenchService.createSnapshot(workbench.project.id, {
      label: snapshotLabel.value.trim() || '手动快照',
    })
    snapshotLabel.value = ''
    status.value = `快照已创建：${created.label}`
    await refreshSnapshots()
  } catch (caught) {
    snapshotError.value = caught instanceof Error ? caught.message : '快照创建失败'
  } finally {
    snapshotBusy.value = false
  }
}

async function restoreSnapshot(snapshot: SnapshotSummary) {
  if (!workbench.project) return
  if (!window.confirm(`恢复到「${snapshot.label}」？当前版本会先自动留一份快照。`)) return
  snapshotBusy.value = true
  status.value = ''
  snapshotError.value = ''
  try {
    await workbench.flush()
    await workbenchService.restoreSnapshot(workbench.project.id, snapshot.id, {
      baseRevision: workbench.revision,
    })
    await workbench.reloadServerVersion()
    status.value = '快照已恢复，当前文档生成了新的修订。'
    await refreshSnapshots()
  } catch (caught) {
    snapshotError.value = caught instanceof Error ? caught.message : '快照恢复失败'
  } finally {
    snapshotBusy.value = false
  }
}

async function download(kind: 'json' | 'markdown' | 'csv') {
  if (!workbench.project || exporting.value) return
  exporting.value = kind
  status.value = ''
  try {
    const file =
      kind === 'json'
        ? await workbenchService.downloadJson(workbench.project.id)
        : kind === 'markdown'
          ? await workbenchService.downloadMarkdown(workbench.project.id)
          : await workbenchService.downloadOutlineCsv(workbench.project.id)
    saveDownloadedFile(file)
    status.value = `${file.filename} 已生成下载。`
  } catch (caught) {
    status.value = caught instanceof Error ? caught.message : '导出失败'
  } finally {
    exporting.value = ''
  }
}

async function downloadChapterPack() {
  if (!workbench.project || !selectedChapter.value || exporting.value) return
  exporting.value = 'chapter'
  status.value = ''
  try {
    const file = await workbenchService.downloadChapterPack(
      workbench.project.id,
      selectedChapter.value.id,
      chapterFormat.value,
    )
    saveDownloadedFile(file)
    status.value = `${file.filename} 已生成下载。`
  } catch (caught) {
    status.value = caught instanceof Error ? caught.message : '开章包导出失败'
  } finally {
    exporting.value = ''
  }
}

async function chooseBackup(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  backup.value = null
  importPreview.value = null
  importError.value = ''
  if (!file) return
  try {
    const parsed = JSON.parse(await file.text()) as WorkbenchBackup
    if (parsed?.format !== 'zhixuan-workbench-backup') {
      throw new Error('这不是知玄工作台备份文件')
    }
    backup.value = parsed
    importPreview.value = await workbenchService.previewImport(parsed)
    status.value = '备份已通过格式与摘要预检。'
  } catch (caught) {
    importError.value = caught instanceof Error ? caught.message : '备份文件无法读取'
    input.value = ''
  }
}

async function confirmImport() {
  if (!backup.value || !importPreview.value || importBusy.value) return
  importBusy.value = true
  importError.value = ''
  try {
    const project = await workbenchService.importProject(backup.value)
    await router.push(`/workspace/${project.id}/master`)
  } catch (caught) {
    importError.value = caught instanceof Error ? caught.message : '导入失败'
  } finally {
    importBusy.value = false
  }
}

function resetImport() {
  backup.value = null
  importPreview.value = null
  importError.value = ''
  if (fileInput.value) fileInput.value.value = ''
}

function countsText(preview: ImportPreview) {
  const counts = preview.counts
  return `${counts.characters} 人物 · ${counts.factions} 势力 · ${counts.locations} 地点 · ${counts.chapters} 章纲 · ${counts.foreshadowing} 伏笔`
}
</script>

<template>
  <div class="backup-page">
    <header class="page-head">
      <div>
        <p class="eyebrow">工具 · 数据保护</p>
        <h1 class="serif">让创作资产有退路，也有出口</h1>
        <p>快照保存在服务端；导出文件用于迁移与留档；导入永远创建新作品。</p>
      </div>
      <span class="revision">当前修订 {{ workbench.revision }}</span>
    </header>

    <div v-if="status" class="status-banner">{{ status }}</div>
    <div v-if="snapshotError" class="error-banner">{{ snapshotError }}</div>

    <div class="backup-grid">
      <section class="backup-card snapshots-card">
        <div class="card-head"><div><p class="eyebrow">服务端快照</p><h2 class="serif">回到某个修订</h2></div><span class="muted">{{ snapshots.length }} 个</span></div>
        <div class="create-row"><input v-model="snapshotLabel" aria-label="快照说明" placeholder="给这次快照一个说明" @keyup.enter="createSnapshot" /><button class="btn primary" type="button" :disabled="snapshotBusy || workbench.revision === 0" @click="createSnapshot">{{ snapshotBusy ? '处理中…' : '创建快照' }}</button></div>
        <div v-if="snapshotLoading" class="muted pad">正在读取快照…</div>
        <div v-else-if="snapshots.length" class="snapshot-list">
          <article v-for="snapshot in snapshots" :key="snapshot.id" class="snapshot-row">
            <div class="snapshot-main"><strong>{{ snapshot.label || '未命名快照' }}</strong><span>{{ reasonLabel(snapshot.reason) }} · r{{ snapshot.projectRevision }} · {{ formatDate(snapshot.createdAt) }} · {{ formatBytes(snapshot.byteSize) }}</span></div>
            <button class="btn" type="button" :disabled="snapshotBusy" @click="restoreSnapshot(snapshot)">恢复</button>
          </article>
        </div>
        <div v-else class="empty-note">还没有快照。第一次编辑保存后，系统会自动留下快照。</div>
      </section>

      <section class="backup-card exports-card">
        <div class="card-head"><div><p class="eyebrow">导出</p><h2 class="serif">带走一份可读资料</h2></div></div>
        <p class="muted">JSON 是完整工作台备份；Markdown 适合查看，CSV 适合表格整理。</p>
        <div class="export-actions"><button class="btn" type="button" :disabled="Boolean(exporting)" @click="download('json')">{{ exporting === 'json' ? '生成中…' : '导出 JSON 备份' }}</button><button class="btn" type="button" :disabled="Boolean(exporting)" @click="download('markdown')">{{ exporting === 'markdown' ? '生成中…' : '导出 Markdown' }}</button><button class="btn" type="button" :disabled="Boolean(exporting)" @click="download('csv')">{{ exporting === 'csv' ? '生成中…' : '导出章纲 CSV' }}</button></div>
      </section>

      <section class="backup-card chapter-card">
        <div class="card-head"><div><p class="eyebrow">作家助手协作</p><h2 class="serif">导出开章包</h2></div></div>
        <p class="muted">开章包只包含工作台里的章纲、人物、地点、伏笔和避免事项，不包含正文。</p>
        <div class="chapter-row"><select v-model="selectedChapterId" aria-label="选择开章章节"><option value="">选择章纲</option><option v-for="chapter in chapters" :key="chapter.id" :value="chapter.id">{{ chapter.label }}</option></select><select v-model="chapterFormat" aria-label="开章包格式"><option value="txt">TXT</option><option value="markdown">Markdown</option></select><button class="btn primary" type="button" :disabled="!selectedChapter || Boolean(exporting)" @click="downloadChapterPack">{{ exporting === 'chapter' ? '生成中…' : '下载开章包' }}</button></div>
        <p v-if="!chapters.length" class="muted">先在大纲中建立章纲。</p>
      </section>

      <section class="backup-card import-card">
        <div class="card-head"><div><p class="eyebrow">导入</p><h2 class="serif">从 JSON 备份建立新作品</h2></div></div>
        <p class="muted">导入前会校验格式、文档结构和摘要；不会覆盖当前作品。</p>
        <input ref="fileInput" class="file-input" type="file" accept="application/json,.json" aria-label="选择 JSON 备份" @change="chooseBackup" />
        <div v-if="importPreview" class="import-preview">
          <div class="import-ok">预检通过 · {{ countsText(importPreview) }}</div>
          <div v-if="importPreview.warnings.length" class="warning-list"><p v-for="warning in importPreview.warnings.slice(0, 6)" :key="`${warning.code}-${warning.path}`">{{ warning.message }}</p><span v-if="importPreview.warnings.length > 6">还有 {{ importPreview.warnings.length - 6 }} 条提醒，导入后可在检查页查看。</span></div>
          <div class="import-actions"><button class="btn primary" type="button" :disabled="importBusy" @click="confirmImport">{{ importBusy ? '导入中…' : '导入为新作品' }}</button><button class="btn" type="button" @click="resetImport">重新选择</button></div>
        </div>
        <div v-if="importError" class="error-banner">{{ importError }}</div>
      </section>
    </div>
  </div>
</template>

<style scoped>
.backup-page { display: grid; gap: 14px; }
.page-head { display: flex; align-items: flex-end; justify-content: space-between; gap: 16px; }
.eyebrow { margin: 0 0 5px; color: var(--v2-cinnabar); font-size: 10.5px; letter-spacing: 1.2px; }
h1 { margin: 0; color: var(--v2-ink); font-size: clamp(24px, 3vw, 32px); }
.page-head p { margin: 7px 0 0; color: var(--v2-ink-3); font-size: 12px; }.revision { padding: 3px 8px; border: 1px solid var(--v2-line-strong); border-radius: 999px; color: var(--v2-ink-3); font-size: 10px; }
.status-banner, .error-banner { padding: 9px 11px; border-radius: 4px; font-size: 11px; }.status-banner { border: 1px solid #b8d2c5; background: #f1faf5; color: var(--v2-jade); }.error-banner { margin-top: 8px; border: 1px solid #e0bdb6; background: #fff4f1; color: var(--v2-cinnabar); }
.backup-grid { display: grid; grid-template-columns: minmax(0, 1.2fr) minmax(280px, .8fr); gap: 11px; align-items: start; }.snapshots-card, .import-card { grid-row: span 2; }.backup-card { padding: 15px; border: 1px solid var(--v2-line); border-radius: 7px; background: var(--v2-paper-2); }.card-head { display: flex; align-items: center; justify-content: space-between; gap: 10px; padding-bottom: 10px; border-bottom: 1px solid var(--v2-line); }.card-head h2 { margin: 0; font-size: 19px; }.muted { color: var(--v2-ink-3); font-size: 10.5px; line-height: 1.7; }.pad { padding: 12px 0; }.empty-note { margin-top: 10px; padding: 12px; border: 1px dashed var(--v2-line-strong); border-radius: 5px; color: var(--v2-ink-3); font-size: 11px; line-height: 1.7; }
.btn { min-height: 31px; padding: 0 10px; border: 1px solid var(--v2-line-strong); border-radius: 4px; background: var(--v2-paper-2); color: var(--v2-ink-2); font-size: 11px; }.btn.primary { border-color: var(--v2-cinnabar); background: var(--v2-cinnabar); color: #fff; }.btn:disabled { opacity: .45; }
input, select { width: 100%; min-height: 32px; padding: 0 8px; border: 1px solid var(--v2-line-strong); border-radius: 4px; outline: none; background: #fff; color: var(--v2-ink); font: 11.5px/1.6 var(--sans); }.create-row { display: grid; grid-template-columns: 1fr auto; gap: 7px; margin-top: 11px; }.snapshot-list { display: grid; gap: 4px; max-height: 340px; overflow: auto; margin-top: 9px; }.snapshot-row { display: flex; align-items: center; justify-content: space-between; gap: 10px; padding: 8px 0; border-bottom: 1px solid var(--v2-line); }.snapshot-main { display: grid; gap: 2px; min-width: 0; }.snapshot-main strong { color: var(--v2-ink-2); font-size: 11.5px; }.snapshot-main span { color: var(--v2-ink-3); font-size: 9.5px; }
.export-actions { display: flex; flex-wrap: wrap; gap: 7px; margin-top: 13px; }.chapter-row { display: grid; grid-template-columns: 1fr 100px auto; gap: 7px; margin-top: 13px; }
.file-input { margin-top: 12px; font-size: 10.5px; }.import-preview { margin-top: 10px; padding: 10px; border: 1px solid #b8d2c5; border-radius: 5px; background: #f7fcf9; }.import-ok { color: var(--v2-jade); font-size: 10.5px; }.warning-list { display: grid; gap: 3px; margin-top: 7px; color: #80601d; font-size: 10px; line-height: 1.6; }.warning-list p { margin: 0; }.import-actions { display: flex; gap: 7px; margin-top: 10px; }
@media (max-width: 900px) { .backup-grid { grid-template-columns: 1fr; }.snapshots-card, .import-card { grid-row: auto; } }
@media (max-width: 620px) { .page-head { align-items: flex-start; flex-direction: column; }.create-row, .chapter-row { grid-template-columns: 1fr; } }
</style>

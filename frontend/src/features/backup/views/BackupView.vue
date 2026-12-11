<script setup lang="ts">
import { computed, onBeforeUnmount, ref } from 'vue'
import { ROUTE_NAMES } from '@/shared/constants/routes'
import { isApiError, isNetworkError } from '@/shared/api/errors'
import { useBooksStore } from '@/features/books/store'
import type { Preview } from '@/features/books/types'
import { backupApi } from '../api'
import type { BackupJob, RestoreJob, RestoreSwitchResult } from '../types'

const books = useBooksStore()

const passphrase = ref('')
const passphraseConfirm = ref('')
const retentionDays = ref(7)
const creating = ref(false)
const downloading = ref(false)
const backupJob = ref<BackupJob | null>(null)
const backupError = ref('')
const backupNotice = ref('')
const emailError = ref('')

const restoreFile = ref<File | null>(null)
const restorePassphrase = ref('')
const verifyOnly = ref(false)
const restoring = ref(false)
const restoreJob = ref<RestoreJob | null>(null)
const restoreError = ref('')
const restoreNotice = ref('')

const preview = ref<Preview | null>(null)
const previewing = ref(false)
const switching = ref(false)
const switchConfirmed = ref(false)
const switchResult = ref<RestoreSwitchResult | null>(null)
const switchError = ref('')

let pollTimer: ReturnType<typeof setTimeout> | null = null
let pollAttempts = 0

const passphraseValid = computed(
  () => passphrase.value.length >= 12 && passphrase.value === passphraseConfirm.value,
)
const restorePassphraseValid = computed(() => restorePassphrase.value.length >= 12)
const canSwitch = computed(
  () => restoreJob.value?.status === 'ready' && restoreJob.value.workspaceCopyId !== null,
)

function stopPolling() {
  if (pollTimer !== null) {
    clearTimeout(pollTimer)
    pollTimer = null
  }
}

async function createBackup() {
  backupError.value = ''
  backupNotice.value = ''
  emailError.value = ''
  if (passphrase.value.length < 12) {
    backupError.value = '恢复口令至少 12 个字符。'
    return
  }
  if (passphrase.value !== passphraseConfirm.value) {
    backupError.value = '两次输入的恢复口令不一致。'
    return
  }
  creating.value = true
  try {
    backupJob.value = await backupApi.create({
      recoveryPassphrase: passphrase.value,
      sendEmail: false,
      retentionDays: retentionDays.value,
    })
    passphrase.value = ''
    passphraseConfirm.value = ''
    backupNotice.value = '备份任务已创建。恢复口令不会保存，请立即存入密码管理器。'
    if (backupJob.value.status === 'generating' || backupJob.value.status === 'pending') {
      pollAttempts = 0
      scheduleBackupPoll()
    }
  } catch (caught) {
    backupError.value = apiMessage(caught, '创建备份失败')
  } finally {
    creating.value = false
  }
}

function scheduleBackupPoll() {
  stopPolling()
  if (!backupJob.value) return
  if (pollAttempts >= 60) {
    backupError.value = '备份任务仍在生成，请稍后手动刷新状态。'
    return
  }
  const id = backupJob.value.backupId
  pollTimer = setTimeout(async () => {
    pollAttempts += 1
    try {
      backupJob.value = await backupApi.get(id)
      if (backupJob.value.status === 'pending' || backupJob.value.status === 'generating') {
        scheduleBackupPoll()
      }
    } catch (caught) {
      backupError.value = apiMessage(caught, '查询备份状态失败')
    }
  }, 2_000)
}

async function downloadBackup() {
  if (!backupJob.value) return
  downloading.value = true
  backupError.value = ''
  try {
    const blob = await backupApi.download(backupJob.value.backupId)
    const url = URL.createObjectURL(blob)
    const anchor = document.createElement('a')
    anchor.href = url
    anchor.download = `zhixuan-backup-${backupJob.value.backupId}.zxb`
    document.body.appendChild(anchor)
    anchor.click()
    anchor.remove()
    setTimeout(() => URL.revokeObjectURL(url), 10_000)
    backupNotice.value = '加密备份包已开始下载；恢复时需要同一口令。'
  } catch (caught) {
    backupError.value = apiMessage(caught, '下载备份包失败')
  } finally {
    downloading.value = false
  }
}

async function retryEmail() {
  if (!backupJob.value) return
  emailError.value = ''
  try {
    backupJob.value = await backupApi.email(backupJob.value.backupId)
    backupNotice.value = `邮件投递状态：${backupJob.value.email.status}`
  } catch (caught) {
    if (isApiError(caught) && caught.status === 503) {
      emailError.value = 'SMTP 未配置，服务返回 503 DEPENDENCY_FAILED；加密包仍可下载。'
    } else {
      emailError.value = apiMessage(caught, '邮件投递失败')
    }
  }
}

function chooseRestoreFile(event: Event) {
  const target = event.target as HTMLInputElement
  restoreFile.value = target.files?.[0] ?? null
  restoreJob.value = null
  preview.value = null
  switchResult.value = null
  switchConfirmed.value = false
  restoreError.value = ''
  restoreNotice.value = ''
}

async function restoreBackup() {
  restoreError.value = ''
  restoreNotice.value = ''
  preview.value = null
  switchResult.value = null
  switchConfirmed.value = false
  if (!restoreFile.value) {
    restoreError.value = '请选择 .zxb 备份包。'
    return
  }
  if (restorePassphrase.value.length < 12) {
    restoreError.value = '恢复口令至少 12 个字符。'
    return
  }
  restoring.value = true
  try {
    restoreJob.value = await backupApi.restore(
      restoreFile.value,
      restorePassphrase.value,
      verifyOnly.value,
    )
    restorePassphrase.value = ''
    if (restoreJob.value.status === 'failed') {
      restoreError.value = restoreJob.value.error.message ?? '备份校验或恢复失败。'
      return
    }
    restoreNotice.value = verifyOnly.value
      ? '格式、完整性、口令与版本兼容性已校验；未导入任何数据。'
      : '已导入隔离工作区副本。请生成切换预览，确认影响后再切换。'
    if (restoreJob.value.status === 'verifying' || restoreJob.value.status === 'importing') {
      pollAttempts = 0
      scheduleRestorePoll()
    }
  } catch (caught) {
    restoreError.value = apiMessage(caught, '恢复备份失败')
  } finally {
    restoring.value = false
  }
}

function scheduleRestorePoll() {
  stopPolling()
  if (!restoreJob.value || pollAttempts >= 60) return
  const id = restoreJob.value.restoreId
  pollTimer = setTimeout(async () => {
    pollAttempts += 1
    try {
      restoreJob.value = await backupApi.getRestore(id)
      if (restoreJob.value.status === 'verifying' || restoreJob.value.status === 'importing') {
        scheduleRestorePoll()
      } else if (restoreJob.value.status === 'failed') {
        restoreError.value = restoreJob.value.error.message ?? '恢复失败。'
      } else {
        restoreNotice.value = '恢复任务完成，可以生成切换预览。'
      }
    } catch (caught) {
      restoreError.value = apiMessage(caught, '查询恢复状态失败')
    }
  }, 2_000)
}

async function createSwitchPreview() {
  if (!restoreJob.value) return
  previewing.value = true
  switchError.value = ''
  switchResult.value = null
  switchConfirmed.value = false
  try {
    preview.value = await backupApi.switchPreview(restoreJob.value.restoreId)
  } catch (caught) {
    switchError.value = apiMessage(caught, '生成切换预览失败')
  } finally {
    previewing.value = false
  }
}

async function switchWorkspace() {
  if (!restoreJob.value || !preview.value || !switchConfirmed.value) return
  switching.value = true
  switchError.value = ''
  try {
    switchResult.value = await backupApi.switchWorkspace(
      restoreJob.value.restoreId,
      preview.value.previewId,
      preview.value.fingerprint,
    )
    preview.value = null
    switchConfirmed.value = false
    books.select(null)
    try {
      await books.load()
    } catch {
      // The switch succeeded; the library can be refreshed manually later.
    }
  } catch (caught) {
    switchError.value = apiMessage(caught, '切换工作区失败')
  } finally {
    switching.value = false
  }
}

function apiMessage(caught: unknown, fallback: string): string {
  if (isApiError(caught)) {
    if (caught.status === 409) {
      return `${caught.message}（${caught.code}）请先在“离线与同步”完成同步并解决冲突。`
    }
    if (caught.status === 503) return `依赖服务不可用（${caught.code}）：${caught.message}`
    return `${caught.message}（${caught.code}）`
  }
  if (isNetworkError(caught)) return '无法连接服务器，请检查后端是否已启动。'
  return caught instanceof Error ? caught.message : fallback
}

function formatBytes(value: number | null): string {
  if (value === null) return '—'
  if (value < 1024) return `${value} B`
  const units = ['KB', 'MB', 'GB']
  let amount = value / 1024
  let index = 0
  while (amount >= 1024 && index < units.length - 1) {
    amount /= 1024
    index += 1
  }
  return `${amount.toFixed(1)} ${units[index]}`
}

function formatDateTime(value: string | null): string {
  return value ? new Date(value).toLocaleString('zh-CN', { hour12: false }) : '—'
}

function bookLabel(book: Record<string, unknown>): string {
  const title = typeof book.title === 'string' ? book.title : '未命名书籍'
  const count = typeof book.chapterCount === 'number' ? book.chapterCount : null
  return count === null ? title : `${title}（${count} 章）`
}

onBeforeUnmount(stopPolling)
</script>

<template>
  <div class="backup-view">
    <header class="head">
      <div>
        <h1 class="serif">备份与恢复</h1>
        <p class="muted">全工作区一致性快照、AES-256-GCM 加密包、隔离恢复与显式切换。</p>
      </div>
      <span class="tag amber">候选加密参数，待安全评审</span>
    </header>

    <p class="security-note">
      当前参数为 Argon2id 64 MB / 3 次 / 并行 4 / 16 字节盐，AES-256-GCM 4 MiB 分块。
      这是阶段 A 候选实现，生产启用前仍须完成安全签认与恢复演练。
    </p>

    <div class="grid">
      <section class="card panel">
        <h2>创建加密备份</h2>
        <p class="muted small">
          当前设备存在待同步修改或冲突时，服务端会拒绝创建备份。备份包不包含账号凭据、会话或恢复口令。
        </p>
        <div class="field">
          <label for="backup-passphrase">恢复口令（至少 12 个字符）</label>
          <input
            id="backup-passphrase"
            v-model="passphrase"
            class="input"
            type="password"
            autocomplete="new-password"
            minlength="12"
            maxlength="512"
          />
        </div>
        <div class="field">
          <label for="backup-passphrase-confirm">再次输入恢复口令</label>
          <input
            id="backup-passphrase-confirm"
            v-model="passphraseConfirm"
            class="input"
            type="password"
            autocomplete="new-password"
            minlength="12"
            maxlength="512"
          />
        </div>
        <div class="field">
          <label for="backup-retention">保留天数（1–30）</label>
          <input id="backup-retention" v-model.number="retentionDays" class="input" type="number" min="1" max="30" />
        </div>
        <p class="warn">恢复口令只用于本次加密，服务端不保存。丢失口令将无法恢复该备份包。</p>
        <button class="btn primary" :disabled="creating || !passphraseValid" @click="createBackup">
          {{ creating ? '正在创建…' : '创建加密备份' }}
        </button>
        <p v-if="backupError" class="alert">{{ backupError }}</p>
        <p v-if="backupNotice" class="notice">{{ backupNotice }}</p>

        <template v-if="backupJob">
          <div class="job">
            <div class="job-head">
              <strong>备份任务</strong>
              <span class="tag" :class="backupJob.status === 'ready' ? 'teal' : backupJob.status === 'failed' ? 'cinnabar' : 'amber'">
                {{ backupJob.status }}
              </span>
            </div>
            <dl class="facts">
              <div><dt>任务 ID</dt><dd class="mono">{{ backupJob.backupId }}</dd></div>
              <div><dt>创建时间</dt><dd>{{ formatDateTime(backupJob.createdAt) }}</dd></div>
              <div><dt>快照时间</dt><dd>{{ formatDateTime(backupJob.snapshotAt) }}</dd></div>
              <div><dt>保留至</dt><dd>{{ formatDateTime(backupJob.expiresAt) }}</dd></div>
              <div><dt>书籍数量</dt><dd>{{ backupJob.bookCount ?? '—' }}</dd></div>
              <div><dt>包大小</dt><dd>{{ formatBytes(backupJob.package.sizeBytes) }}</dd></div>
            </dl>
            <p v-if="backupJob.package.checksum" class="muted small mono break">
              SHA-256 {{ backupJob.package.checksum }}
            </p>
            <p v-if="backupJob.error.code" class="alert">
              {{ backupJob.error.code }}：{{ backupJob.error.message }}
            </p>
            <div class="actions">
              <button
                class="btn primary"
                :disabled="!backupJob.package.downloadable || downloading"
                @click="downloadBackup"
              >
                {{ downloading ? '下载中…' : '下载加密包' }}
              </button>
              <button class="btn" @click="retryEmail">重试邮件投递</button>
            </div>
            <p v-if="emailError" class="alert">{{ emailError }}</p>
            <p class="muted small">邮件投递仅发送加密包，不发送口令；阶段 A 未配置 SMTP 时返回 503。</p>
          </div>
        </template>
      </section>

      <section class="card panel">
        <h2>恢复隔离副本</h2>
        <p class="muted small">
          先校验格式、完整性、口令与版本兼容，再以全新 UUID 命名空间导入副本。失败只清理暂存副本，不影响当前工作区。
        </p>
        <div class="field">
          <label for="restore-file">备份包（.zxb）</label>
          <input id="restore-file" class="input file" type="file" accept=".zxb,application/octet-stream" @change="chooseRestoreFile" />
        </div>
        <p v-if="restoreFile" class="muted small">
          {{ restoreFile.name }} · {{ formatBytes(restoreFile.size) }}
        </p>
        <div class="field">
          <label for="restore-passphrase">恢复口令</label>
          <input
            id="restore-passphrase"
            v-model="restorePassphrase"
            class="input"
            type="password"
            autocomplete="current-password"
            minlength="12"
            maxlength="512"
          />
        </div>
        <label class="check">
          <input v-model="verifyOnly" type="checkbox" />
          只校验，不导入
        </label>
        <button class="btn primary" :disabled="restoring || !restoreFile || !restorePassphraseValid" @click="restoreBackup">
          {{ restoring ? '正在校验并导入…' : verifyOnly ? '校验备份包' : '校验并导入隔离副本' }}
        </button>
        <p v-if="restoreError" class="alert">{{ restoreError }}</p>
        <p v-if="restoreNotice" class="notice">{{ restoreNotice }}</p>

        <template v-if="restoreJob">
          <div class="job">
            <div class="job-head">
              <strong>恢复任务</strong>
              <span class="tag" :class="restoreJob.status === 'ready' ? 'teal' : restoreJob.status === 'failed' ? 'cinnabar' : 'amber'">
                {{ restoreJob.status }}
              </span>
            </div>
            <ul class="checks">
              <li v-for="check in restoreJob.checks" :key="check.name" :class="check.passed ? 'pass' : 'fail'">
                <span>{{ check.passed ? '✓' : '✕' }}</span>
                <span>{{ check.name }}</span>
                <span v-if="check.detail" class="muted small">{{ check.detail }}</span>
              </li>
            </ul>
            <p class="muted small">
              备份时间 {{ formatDateTime(restoreJob.sourceBackupAt) }} · 格式版本
              {{ restoreJob.verification.backupSchemaVersion ?? '—' }} · 兼容
              {{ restoreJob.verification.schemaCompatible ? '是' : '否' }}
            </p>
            <div v-if="restoreJob.verification.booksIncluded.length" class="included">
              <strong class="small">包含书籍</strong>
              <ul>
                <li v-for="(book, index) in restoreJob.verification.booksIncluded" :key="index">
                  {{ bookLabel(book) }}
                </li>
              </ul>
            </div>
            <div v-if="restoreJob.verification.reconfigurationRequired.length" class="included">
              <strong class="small">切换后需要重新配置</strong>
              <ul>
                <li v-for="item in restoreJob.verification.reconfigurationRequired" :key="item">{{ item }}</li>
              </ul>
            </div>
            <p v-if="restoreJob.error.code" class="alert">
              {{ restoreJob.error.code }}：{{ restoreJob.error.message }}
            </p>
            <button
              v-if="canSwitch"
              class="btn"
              :disabled="previewing"
              @click="createSwitchPreview"
            >
              {{ previewing ? '生成中…' : '生成切换预览' }}
            </button>
          </div>
        </template>

        <div v-if="preview" class="job switch-panel">
          <h3>切换影响预览</h3>
          <p class="muted small">预览 10 分钟内有效。原工作区不会删除，切换只更新活动工作区指针。</p>
          <ul class="changes">
            <li v-for="(change, index) in preview.changes" :key="index">
              <span class="mono small">{{ change.kind }}</span>
              {{ change.objectType }} · {{ change.objectId }}
            </li>
          </ul>
          <p v-if="preview.issues.length === 0" class="muted small">未发现阻断项。</p>
          <label class="check">
            <input v-model="switchConfirmed" type="checkbox" />
            我已阅读影响预览，确认切换到恢复副本
          </label>
          <button
            class="btn danger"
            :disabled="!switchConfirmed || switching"
            @click="switchWorkspace"
          >
            {{ switching ? '切换中…' : '确认切换工作区' }}
          </button>
          <p v-if="switchError" class="alert">{{ switchError }}</p>
        </div>

        <div v-if="switchResult" class="job">
          <p class="notice">工作区已切换。原工作区仍保留，可随时人工回退。</p>
          <p class="muted small mono">活动工作区 {{ switchResult.activeWorkspaceId }}</p>
          <p class="muted small mono">原工作区 {{ switchResult.previousWorkspaceId }}</p>
          <RouterLink class="btn primary" :to="{ name: ROUTE_NAMES.books }">返回书库</RouterLink>
        </div>
      </section>
    </div>
  </div>
</template>

<style scoped>
.backup-view { padding: var(--space-3); display: flex; flex-direction: column; gap: var(--space-2); }
.head { display: flex; justify-content: space-between; align-items: flex-end; gap: var(--space-2); flex-wrap: wrap; }
h1 { margin: 0 0 4px; font-size: 24px; }
h2 { margin: 0; font-size: 17px; }
h3 { margin: 0; font-size: 15px; }
.security-note { margin: 0; padding: 10px 12px; border: 1px solid var(--rule); border-radius: 8px; background: var(--amber-soft); color: var(--ink-2); font-size: 12.5px; }
.grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(400px, 1fr)); gap: var(--space-2); align-items: start; }
.panel { padding: var(--space-2); display: flex; flex-direction: column; gap: var(--space-2); }
.job { border-top: 1px solid var(--rule-2); padding-top: var(--space-2); display: flex; flex-direction: column; gap: var(--space-1); }
.job-head { display: flex; align-items: center; justify-content: space-between; gap: var(--space-1); }
.facts { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: var(--space-1) var(--space-2); margin: 0; }
.facts div { display: flex; justify-content: space-between; gap: var(--space-1); border-bottom: 1px solid var(--rule-2); padding-bottom: 4px; }
.facts dt { color: var(--ink-3); font-size: 12px; }
.facts dd { margin: 0; text-align: right; }
.actions { display: flex; gap: var(--space-1); flex-wrap: wrap; }
.warn { margin: 0; padding: 8px 10px; border-radius: 8px; background: var(--danger-bg); color: var(--danger); font-size: 12px; }
.notice { margin: 0; padding: 8px 10px; border: 1px solid var(--rule); border-radius: 8px; background: var(--paper); color: var(--ink-2); font-size: 12.5px; }
.check { display: inline-flex; align-items: center; gap: 6px; color: var(--ink-2); font-size: 13px; }
.file { padding-top: 7px; height: auto; }
.break { word-break: break-all; }
.checks { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 4px; }
.checks li { display: flex; align-items: baseline; gap: 6px; font-size: 13px; }
.checks .pass > span:first-child { color: var(--teal); }
.checks .fail > span:first-child { color: var(--danger); }
.included ul, .changes { margin: 4px 0 0; padding-left: 20px; color: var(--ink-2); }
.switch-panel { border: 1px solid var(--rule); border-radius: 8px; padding: var(--space-2); background: var(--paper); }
.small { font-size: 12px; }
p { margin: 0; }
@media (max-width: 700px) {
  .grid { grid-template-columns: 1fr; }
  .facts { grid-template-columns: 1fr; }
}
</style>

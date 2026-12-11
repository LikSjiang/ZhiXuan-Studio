export interface BackupPackageInfo {
  generated: boolean
  downloadable: boolean
  sizeBytes: number | null
  checksum: string | null
  downloadPath: string | null
}

export interface BackupEmailInfo {
  requested: boolean
  status: 'not_requested' | 'queued' | 'accepted_by_provider' | 'failed'
  failureReason: string | null
  attemptedAt: string | null
}

export interface BackupJob {
  backupId: string
  status: 'pending' | 'generating' | 'ready' | 'failed'
  createdAt: string
  snapshotAt: string | null
  retentionDays: number
  expiresAt: string | null
  bookCount: number | null
  includesUnsyncedDevices: boolean
  package: BackupPackageInfo
  email: BackupEmailInfo
  error: { code: string | null; message: string | null }
}

export interface RestoreVerification {
  formatValid: boolean
  integrityValid: boolean
  passphraseValid: boolean
  schemaCompatible: boolean
  backupSchemaVersion: number | null
  booksIncluded: Array<Record<string, unknown>>
  reconfigurationRequired: string[]
}

export interface RestoreCheck {
  name: string
  passed: boolean
  detail: string | null
}

export interface RestoreJob {
  restoreId: string
  status: 'verifying' | 'importing' | 'ready' | 'failed'
  sourceBackupAt: string | null
  verification: RestoreVerification
  workspaceCopyId: string | null
  checks: RestoreCheck[]
  error: { code: string | null; message: string | null }
}

export interface CreateBackupInput {
  recoveryPassphrase: string
  sendEmail?: boolean
  retentionDays?: number
}

export interface RestoreSwitchResult {
  activeWorkspaceId: string
  previousWorkspaceId: string
}

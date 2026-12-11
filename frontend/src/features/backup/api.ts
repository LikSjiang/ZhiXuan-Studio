import { http } from '@/shared/api/http'
import type { Preview } from '@/features/books/types'
import type { BackupJob, CreateBackupInput, RestoreJob, RestoreSwitchResult } from './types'

export const backupApi = {
  create: (input: CreateBackupInput) => http.post<BackupJob>('/backups', input),
  get: (backupId: string) => http.get<BackupJob>(`/backups/${backupId}`),
  email: (backupId: string) => http.post<BackupJob>(`/backups/${backupId}/email`),
  download: (backupId: string) => http.download(`/backups/${backupId}/download`),
  restore: (file: File, recoveryPassphrase: string, verifyOnly = false) => {
    const form = new FormData()
    form.set('file', file)
    form.set('recoveryPassphrase', recoveryPassphrase)
    form.set('verifyOnly', verifyOnly ? 'true' : 'false')
    return http.postForm<RestoreJob>('/restores', form)
  },
  getRestore: (restoreId: string) => http.get<RestoreJob>(`/restores/${restoreId}`),
  switchPreview: (restoreId: string) => http.post<Preview>(`/restores/${restoreId}/switch-previews`),
  switchWorkspace: (restoreId: string, previewId: string, fingerprint: string) =>
    http.post<RestoreSwitchResult>(`/restores/${restoreId}/switch`, {
      confirmed: true,
      previewId,
      fingerprint,
    }),
}

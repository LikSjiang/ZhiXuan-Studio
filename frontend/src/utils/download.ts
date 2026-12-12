import type { DownloadedFile } from '@/typings/workbench'

export function saveDownloadedFile(file: DownloadedFile) {
  const url = URL.createObjectURL(file.blob)
  const anchor = document.createElement('a')
  anchor.href = url
  anchor.download = file.filename || 'download'
  anchor.click()
  window.setTimeout(() => URL.revokeObjectURL(url), 0)
}

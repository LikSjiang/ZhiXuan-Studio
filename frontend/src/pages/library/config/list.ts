export type BookStatus = 'active' | 'archived'

export interface BookStatusConfig {
  label: string
  tone: '' | 'teal'
}

export const BOOK_STATUS_CONFIG: Record<BookStatus, BookStatusConfig> = {
  active: { label: '创作中', tone: 'teal' },
  archived: { label: '已归档', tone: '' },
}

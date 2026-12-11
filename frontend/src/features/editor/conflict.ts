import type { CanonicalDocument } from '@/features/books/types'
import { textToCanonical } from './canonical'

export type ConflictResolution = 'local' | 'server' | 'manual'

export interface ConflictDocuments {
  local: CanonicalDocument
  server: CanonicalDocument
}

export function resolveConflictDocument(
  state: ConflictDocuments,
  resolution: ConflictResolution,
  manualText = '',
): CanonicalDocument {
  if (resolution === 'local') return state.local
  if (resolution === 'server') return state.server
  return textToCanonical(manualText)
}

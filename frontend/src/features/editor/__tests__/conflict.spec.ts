import { describe, expect, it } from 'vitest'
import type { CanonicalDocument } from '@/features/books/types'
import { canonicalPlainText, textToCanonical } from '../canonical'
import { resolveConflictDocument } from '../conflict'

const local = textToCanonical('本地版本')
const server = textToCanonical('服务端版本')

describe('冲突裁决', () => {
  it('保留本地版本', () => {
    expect(resolveConflictDocument({ local, server }, 'local')).toBe(local)
  })

  it('采用服务端版本', () => {
    expect(resolveConflictDocument({ local, server }, 'server')).toBe(server)
  })

  it('手工合并文本生成新的 canonical 文档', () => {
    const merged: CanonicalDocument = resolveConflictDocument(
      { local, server },
      'manual',
      '第一段\n第二段',
    )
    expect(merged.blocks).toHaveLength(2)
    expect(canonicalPlainText(merged)).toBe('第一段\n第二段')
  })
})

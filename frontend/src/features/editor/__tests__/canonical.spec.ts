import { describe, expect, it } from 'vitest'
import type { JSONContent } from '@tiptap/core'
import type { CanonicalDocument } from '@/features/books/types'
import {
  canonicalToTiptap,
  canonicalWordCount,
  emptyCanonicalDocument,
  tiptapToCanonical,
} from '../canonical'

const editorDocument: JSONContent = {
  type: 'doc',
  content: [
    { type: 'heading', attrs: { level: 2 }, content: [{ type: 'text', text: '卷一' }] },
    {
      type: 'paragraph',
      content: [
        { type: 'text', text: '风起', marks: [{ type: 'bold' }] },
        { type: 'text', text: '云涌', marks: [{ type: 'italic' }] },
        { type: 'text', text: '链接文字', marks: [{ type: 'link', attrs: { href: 'https://example.com' } }] },
      ],
    },
    { type: 'blockquote', content: [{ type: 'paragraph', content: [{ type: 'text', text: '引文' }] }] },
    {
      type: 'bulletList',
      content: [
        { type: 'listItem', content: [{ type: 'paragraph', content: [{ type: 'text', text: '甲' }] }] },
        { type: 'listItem', content: [{ type: 'paragraph', content: [{ type: 'text', text: '乙' }] }] },
      ],
    },
    { type: 'codeBlock', content: [{ type: 'text', text: 'const a = 1' }] },
    { type: 'horizontalRule' },
  ],
}

describe('canonical 与 TipTap 映射', () => {
  it('只把支持的节点映射为 canonical 块', () => {
    const canonical = tiptapToCanonical(editorDocument)
    expect(canonical.format).toBe('zx-canonical')
    expect(canonical.blocks.map((block) => block.type)).toEqual([
      'heading',
      'paragraph',
      'quote',
      'list_item',
      'list_item',
      'code',
      'horizontal_rule',
    ])
    expect(canonical.blocks[0]).toMatchObject({ type: 'heading', level: 2, text: '卷一' })
    expect(canonical.blocks[1]?.marks).toEqual(['strong', 'em'])
    expect(canonical.blocks[1]?.text).toBe('风起云涌链接文字')
  })

  it('canonical 反向映射后再次转换保持一致', () => {
    const canonical = tiptapToCanonical(editorDocument)
    const roundtrip = tiptapToCanonical(canonicalToTiptap(canonical))
    expect(roundtrip.blocks).toEqual(canonical.blocks)
    expect(roundtrip.plainText).toBe(canonical.plainText)
  })

  it('字数按 Unicode 非空白字符计算', () => {
    const document: CanonicalDocument = {
      format: 'zx-canonical',
      formatVersion: 1,
      plainText: '一 二\n三\t四 🙂',
      blocks: [],
    }
    expect(canonicalWordCount(document)).toBe(5)
  })

  it('空编辑器生成一个空段落', () => {
    const canonical = tiptapToCanonical({ type: 'doc' })
    expect(canonical.blocks).toEqual([{ type: 'paragraph', level: null, text: '', marks: [] }])
    expect(canonicalWordCount(emptyCanonicalDocument())).toBe(0)
  })
})

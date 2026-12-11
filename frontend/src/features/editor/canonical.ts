import type { JSONContent } from '@tiptap/core'
import type {
  CanonicalBlock,
  CanonicalDocument,
  CanonicalMark,
  CanonicalBlockType,
} from '@/features/books/types'

export const CANONICAL_FORMAT = 'zx-canonical' as const
export const CANONICAL_FORMAT_VERSION = 1

const MARK_TO_TIPTAP: Record<CanonicalMark, string> = {
  strong: 'bold',
  em: 'italic',
  strike: 'strike',
  code: 'code',
}

const TIPTAP_TO_MARK: Record<string, CanonicalMark> = {
  bold: 'strong',
  strong: 'strong',
  italic: 'em',
  em: 'em',
  strike: 'strike',
  code: 'code',
}

const BLOCK_TYPES = new Set<CanonicalBlockType>([
  'paragraph',
  'heading',
  'quote',
  'code',
  'list_item',
  'horizontal_rule',
])

function marksToTipTap(marks: CanonicalMark[] | undefined): JSONContent['marks'] {
  return marks?.map((mark) => ({ type: MARK_TO_TIPTAP[mark] }))
}

function textContent(text: string, marks?: CanonicalMark[]): JSONContent[] {
  if (text.length === 0) return []
  const node: JSONContent = { type: 'text', text }
  const markNodes = marksToTipTap(marks)
  if (markNodes?.length) node.marks = markNodes
  return [node]
}

function textNodeContent(node: JSONContent): string {
  if (node.type === 'text') return node.text ?? ''
  if (node.type === 'hardBreak') return '\n'
  return (node.content ?? []).map(textNodeContent).join('')
}

function marksFromInline(nodes: JSONContent[]): CanonicalMark[] {
  const marks = new Set<CanonicalMark>()
  const visit = (node: JSONContent) => {
    for (const mark of node.marks ?? []) {
      const canonical = TIPTAP_TO_MARK[mark.type]
      if (canonical) marks.add(canonical)
    }
    for (const child of node.content ?? []) visit(child)
  }
  for (const node of nodes) visit(node)
  return [...marks]
}

function headingBlock(node: JSONContent): CanonicalBlock {
  const level = Number(node.attrs?.level ?? 1)
  return {
    type: 'heading',
    level: Math.max(1, Math.min(6, level)),
    text: textNodeContent(node),
    marks: marksFromInline(node.content ?? []),
  }
}

function paragraphBlock(node: JSONContent): CanonicalBlock {
  return {
    type: 'paragraph',
    level: null,
    text: textNodeContent(node),
    marks: marksFromInline(node.content ?? []),
  }
}

function listItemBlocks(node: JSONContent): CanonicalBlock[] {
  const blocks: CanonicalBlock[] = []
  const visitItem = (item: JSONContent) => {
    const inlineNodes: JSONContent[] = []
    const nested: JSONContent[] = []
    for (const child of item.content ?? []) {
      if (child.type === 'bulletList' || child.type === 'orderedList') nested.push(child)
      else if (child.type === 'paragraph') inlineNodes.push(...(child.content ?? []))
      else inlineNodes.push(child)
    }
    blocks.push({
      type: 'list_item',
      level: null,
      text: inlineNodes.map(textNodeContent).join(''),
      marks: marksFromInline(inlineNodes),
    })
    for (const list of nested) {
      for (const child of list.content ?? []) visitItem(child)
    }
  }
  for (const item of node.content ?? []) visitItem(item)
  return blocks
}

function blocksFromNode(node: JSONContent): CanonicalBlock[] {
  switch (node.type) {
    case 'paragraph':
      return [paragraphBlock(node)]
    case 'heading':
      return [headingBlock(node)]
    case 'blockquote':
      return (node.content ?? []).flatMap((child) => {
        const blocks = blocksFromNode(child)
        return blocks.map((block) => ({ ...block, type: 'quote' as const, level: null }))
      })
    case 'codeBlock':
      return [{ type: 'code', level: null, text: textNodeContent(node), marks: [] }]
    case 'bulletList':
    case 'orderedList':
      return listItemBlocks(node)
    case 'horizontalRule':
      return [{ type: 'horizontal_rule', level: null, text: '', marks: [] }]
    default:
      return (node.content ?? []).flatMap(blocksFromNode)
  }
}

function canonicalBlockToTipTap(block: CanonicalBlock): JSONContent[] {
  switch (block.type) {
    case 'paragraph':
      return [{ type: 'paragraph', content: textContent(block.text, block.marks) }]
    case 'heading':
      return [
        {
          type: 'heading',
          attrs: { level: Math.max(1, Math.min(6, block.level ?? 1)) },
          content: textContent(block.text, block.marks),
        },
      ]
    case 'quote':
      return [
        {
          type: 'blockquote',
          content: [{ type: 'paragraph', content: textContent(block.text, block.marks) }],
        },
      ]
    case 'code':
      return [{ type: 'codeBlock', content: block.text ? [{ type: 'text', text: block.text }] : [] }]
    case 'list_item':
      return [
        {
          type: 'bulletList',
          content: [
            {
              type: 'listItem',
              content: [{ type: 'paragraph', content: textContent(block.text, block.marks) }],
            },
          ],
        },
      ]
    case 'horizontal_rule':
      return [{ type: 'horizontalRule' }]
    default:
      return []
  }
}

function mergeAdjacentLists(nodes: JSONContent[]): JSONContent[] {
  const merged: JSONContent[] = []
  for (const node of nodes) {
    const previous = merged[merged.length - 1]
    if (node.type === 'bulletList' && previous?.type === 'bulletList') {
      previous.content = [...(previous.content ?? []), ...(node.content ?? [])]
    } else {
      merged.push(node)
    }
  }
  return merged
}

export function canonicalToTiptap(document: CanonicalDocument): JSONContent {
  const blocks = document.blocks.filter((block) => BLOCK_TYPES.has(block.type))
  const content = mergeAdjacentLists(blocks.flatMap(canonicalBlockToTipTap))
  return {
    type: 'doc',
    content: content.length ? content : [{ type: 'paragraph' }],
  }
}

export function tiptapToCanonical(document: JSONContent): CanonicalDocument {
  const blocks = (document.content ?? []).flatMap(blocksFromNode)
  const normalized = blocks.length
    ? blocks
    : [{ type: 'paragraph' as const, level: null, text: '', marks: [] }]
  return {
    format: CANONICAL_FORMAT,
    formatVersion: CANONICAL_FORMAT_VERSION,
    plainText: normalized.map((block) => block.text).join('\n'),
    blocks: normalized,
  }
}

export function emptyCanonicalDocument(): CanonicalDocument {
  return {
    format: CANONICAL_FORMAT,
    formatVersion: CANONICAL_FORMAT_VERSION,
    plainText: '',
    blocks: [{ type: 'paragraph', level: null, text: '', marks: [] }],
  }
}

export function canonicalPlainText(document: CanonicalDocument): string {
  return document.plainText ?? document.blocks.map((block) => block.text).join('\n')
}

export function canonicalWordCount(document: CanonicalDocument): number {
  return [...canonicalPlainText(document)].filter((character) => !/\s/u.test(character)).length
}

export function textToCanonical(text: string): CanonicalDocument {
  const lines = text.replace(/\r\n/g, '\n').split('\n')
  const blocks: CanonicalBlock[] = lines.map((line) => ({
    type: 'paragraph',
    level: null,
    text: line,
    marks: [],
  }))
  return {
    format: CANONICAL_FORMAT,
    formatVersion: CANONICAL_FORMAT_VERSION,
    plainText: lines.join('\n'),
    blocks,
  }
}

export function canonicalAsText(document: CanonicalDocument): string {
  return document.blocks
    .filter((block) => block.type !== 'horizontal_rule')
    .map((block) => {
      if (block.type === 'heading') return `${'#'.repeat(block.level ?? 1)} ${block.text}`
      if (block.type === 'quote') return `> ${block.text}`
      if (block.type === 'list_item') return `- ${block.text}`
      return block.text
    })
    .join('\n')
}

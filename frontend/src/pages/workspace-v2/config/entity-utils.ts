import type { WorkbenchDocument } from '@/typings/workbench'

export interface ChapterOption {
  id: string
  title: string
  label: string
  locationIds: string[]
  characterIds: string[]
  status: string
}

export function entityId(prefix: string): string {
  return `${prefix}_${crypto.randomUUID().replace(/-/g, '').slice(0, 10)}`
}

export function splitList(value: string): string[] {
  return value
    .split(/[,，、]/)
    .map((item) => item.trim())
    .filter(Boolean)
}

export function joinList(value: string[] | undefined): string {
  return (value ?? []).join('，')
}

export function chaptersOf(document: WorkbenchDocument): ChapterOption[] {
  const result: ChapterOption[] = []
  for (const volume of document.outline.volumes) {
    const arcs = Array.isArray(volume.arcs) ? volume.arcs : []
    for (const arc of arcs as Array<Record<string, unknown>>) {
      const chapters = Array.isArray(arc.chapters) ? arc.chapters : []
      for (const chapter of chapters as Array<Record<string, unknown>>) {
        const id = typeof chapter.id === 'string' ? chapter.id : ''
        const title = typeof chapter.title === 'string' ? chapter.title : '未命名章节'
        const order = typeof chapter.order === 'number' ? chapter.order : result.length + 1
        const volumeTitle = typeof volume.title === 'string' ? volume.title : '未分卷'
        result.push({
          id,
          title,
          label: `${volumeTitle} · 第${order}章 ${title}`,
          locationIds: Array.isArray(chapter.locationIds)
            ? chapter.locationIds.filter((value): value is string => typeof value === 'string')
            : [],
          characterIds: Array.isArray(chapter.characterIds)
            ? chapter.characterIds.filter((value): value is string => typeof value === 'string')
            : [],
          status: typeof chapter.status === 'string' ? chapter.status : '',
        })
      }
    }
  }
  return result
}

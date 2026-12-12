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
    for (const arc of volume.arcs) {
      for (const chapter of arc.chapters) {
        result.push({
          id: chapter.id,
          title: chapter.title,
          label: `${volume.title} · 第${chapter.order}章 ${chapter.title}`,
          locationIds: chapter.locationIds ?? [],
          characterIds: chapter.characterIds ?? [],
          status: chapter.status ?? '',
        })
      }
    }
  }
  return result
}

import type { WorkbenchSectionKey } from '@/typings/workbench'

export interface WorkbenchNavItem {
  key: WorkbenchSectionKey
  label: string
  glyph: string
  description: string
}

export interface WorkbenchNavGroup {
  label: string
  items: readonly WorkbenchNavItem[]
}

export const WORKBENCH_NAV_GROUPS: readonly WorkbenchNavGroup[] = [
  {
    label: '创作',
    items: [
      { key: 'master', label: '总纲', glyph: '纲', description: '作品核心、结局与整体推进方向' },
    ],
  },
  {
    label: '设定',
    items: [
      { key: 'world', label: '世界观', glyph: '界', description: '天地规则、种族、异兽与历史纪事' },
      { key: 'power', label: '修炼体系', glyph: '境', description: '境界阶梯、旁支体系与资源品阶' },
      { key: 'characters', label: '人物', glyph: '人', description: '角色档案、境界轨迹与人物关系' },
      { key: 'factions', label: '势力', glyph: '势', description: '宗门、王朝、族群与势力关系' },
      { key: 'locations', label: '地点', glyph: '地', description: '地点设定、地图归属与揭示章节' },
    ],
  },
  {
    label: '结构',
    items: [
      { key: 'map', label: '世界地图', glyph: '图', description: '多尺度地图树、疆域、通道与 3D 漫游' },
      { key: 'outline', label: '大纲', glyph: '卷', description: '卷纲、篇纲和章纲的结构编排' },
      { key: 'foreshadow', label: '伏笔', glyph: '伏', description: '埋设、推进、回收与超期提醒' },
      { key: 'timeline', label: '时间线', glyph: '时', description: '纪元大事记与故事内事件' },
    ],
  },
  {
    label: '工具',
    items: [
      { key: 'glossary', label: '术语', glyph: '词', description: '专名、释义与禁用错写形式' },
      { key: 'inbox', label: '灵感箱', glyph: '灵', description: '快速记录尚未归类的灵感片段' },
      { key: 'checks', label: '一致性校验', glyph: '校', description: '引用、境界、时间线和伏笔检查' },
      { key: 'backup', label: '数据保护', glyph: '备', description: '快照、导出、导入与开章包' },
      { key: 'settings', label: '设置', glyph: '设', description: '校验规则、阈值与作品偏好' },
    ],
  },
]

export const ALL_SECTIONS = WORKBENCH_NAV_GROUPS.flatMap((group) => group.items)

export function normalizeSection(value: unknown): WorkbenchSectionKey {
  return ALL_SECTIONS.some((item) => item.key === value) ? (value as WorkbenchSectionKey) : 'master'
}

export function sectionMeta(key: WorkbenchSectionKey): WorkbenchNavItem {
  return ALL_SECTIONS.find((item) => item.key === key) ?? ALL_SECTIONS[0]!
}

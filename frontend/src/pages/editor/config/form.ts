export interface EditorContentConfig {
  defaultTitle: string
  defaultBody: string
  hint: string
}

export const EDITOR_CONTENT_CONFIG: EditorContentConfig = {
  defaultTitle: '第三章　玄桥试剑',
  defaultBody:
    '风从鸣沙口灌进来，吹得灯焰斜斜地倒向西边。玄桥上的剑鸣先是细得像一根线，而后骤然绷紧——',
  hint: '在此输入正文。自动本地保存、版本历史与回收站将在阶段 A 接入（IndexedDB + 服务端版本）。',
}

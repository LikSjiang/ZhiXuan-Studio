export interface LoginFeaturePointConfig {
  label: string
  tone: 'teal' | 'amber' | 'cinnabar'
  text: string
}

export interface LoginPageCopy {
  brandTitle: string
  brandSubtitle: string
  headline: string
  summary: string
  featurePoints: readonly LoginFeaturePointConfig[]
  footer: string
}

export const LOGIN_PAGE_COPY: LoginPageCopy = {
  brandTitle: '知玄',
  brandSubtitle: '创作工作台',
  headline: '落笔有时，知玄有序。',
  summary: '单作者、私有部署的写作与设定工作台。',
  featurePoints: [
    { label: '仅本机', tone: 'teal', text: '默认只监听 127.0.0.1' },
    { label: '书籍隔离', tone: 'amber', text: '跨书访问一律 404' },
    { label: '会话可控', tone: 'cinnabar', text: '按设备查看与撤销' },
  ],
  footer: '账号仅一个；首次部署通过服务端 CLI 恢复口令。',
}

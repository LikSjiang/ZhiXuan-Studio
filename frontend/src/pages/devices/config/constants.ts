export interface DevicesPageCopy {
  title: string
  description: string
  loadingText: string
  loadErrorText: string
  revokeErrorText: string
}

export const DEVICES_PAGE_COPY: DevicesPageCopy = {
  title: '登录设备',
  description: '撤销后该设备已签发的 cookie 立即失效。当前设备也可以撤销。',
  loadingText: '正在读取…',
  loadErrorText: '读取设备列表失败。',
  revokeErrorText: '撤销失败：请确认会话仍然有效后重试。',
}

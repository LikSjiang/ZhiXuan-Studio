export interface DeviceListConfig {
  currentLabel: string
  revokeLabel: string
  emptyText: string
}

export const DEVICE_LIST_CONFIG: DeviceListConfig = {
  currentLabel: '当前设备',
  revokeLabel: '撤销',
  emptyText: '没有活跃会话。',
}

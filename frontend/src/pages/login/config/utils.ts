export function getDefaultDeviceName(userAgent: string = navigator.userAgent): string {
  const platform = userAgent.includes('Mac')
    ? 'Mac'
    : userAgent.includes('Windows')
      ? 'Windows'
      : 'Browser'
  return 'Chrome on ' + platform
}

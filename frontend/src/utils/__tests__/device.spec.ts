import { describe, expect, it } from 'vitest'
import { getDefaultDeviceName } from '../device'

describe('getDefaultDeviceName', () => {
  it('识别 Windows', () => {
    expect(getDefaultDeviceName('Mozilla/5.0 (Windows NT 10.0; Win64; x64)')).toBe(
      'Chrome on Windows',
    )
  })

  it('识别 macOS', () => {
    expect(getDefaultDeviceName('Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7)')).toBe(
      'Chrome on Mac',
    )
  })

  it('未知平台回退为 Browser', () => {
    expect(getDefaultDeviceName('CustomBrowser')).toBe('Chrome on Browser')
  })
})

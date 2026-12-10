import { afterEach, describe, expect, it } from 'vitest'
import { readCookie } from '../cookies'

describe('readCookie', () => {
  afterEach(() => {
    document.cookie = 'csrf_token=; Max-Age=0; path=/'
  })

  it('读取指定 Cookie', () => {
    document.cookie = 'csrf_token=token-value; path=/'
    expect(readCookie('csrf_token')).toBe('token-value')
  })

  it('不存在时返回 null', () => {
    expect(readCookie('missing')).toBeNull()
  })
})

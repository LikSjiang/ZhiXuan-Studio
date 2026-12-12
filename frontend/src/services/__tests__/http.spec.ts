import { afterEach, describe, expect, it, vi } from 'vitest'
import { httpV2 } from '../http'

describe('http request security headers', () => {
  afterEach(() => {
    document.cookie = 'csrf_token=; Max-Age=0; path=/'
    vi.unstubAllGlobals()
  })

  it('uses the full CSRF cookie and an idempotency key for writes', async () => {
    document.cookie = 'csrf_token=full-csrf-token-value; path=/'
    const fetchMock = vi.fn().mockResolvedValue(
      new Response(JSON.stringify({ ok: true }), {
        status: 200,
        headers: { 'Content-Type': 'application/json' },
      }),
    )
    vi.stubGlobal('fetch', fetchMock)

    await httpV2.request<{ ok: boolean }>('/projects', {
      method: 'POST',
      body: JSON.stringify({ title: '测试' }),
    })

    const init = fetchMock.mock.calls[0]?.[1] as RequestInit
    const headers = init.headers as Headers
    expect(headers.get('X-CSRF-Token')).toBe('full-csrf-token-value')
    expect(headers.get('Idempotency-Key')).toMatch(
      /^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i,
    )
  })

  it('does not add write-only headers to GET requests', async () => {
    document.cookie = 'csrf_token=full-csrf-token-value; path=/'
    const fetchMock = vi.fn().mockResolvedValue(
      new Response(JSON.stringify({ ok: true }), {
        status: 200,
        headers: { 'Content-Type': 'application/json' },
      }),
    )
    vi.stubGlobal('fetch', fetchMock)

    await httpV2.request<{ ok: boolean }>('/projects')

    const init = fetchMock.mock.calls[0]?.[1] as RequestInit
    const headers = init.headers as Headers
    expect(headers.get('X-CSRF-Token')).toBeNull()
    expect(headers.get('Idempotency-Key')).toBeNull()
  })
})

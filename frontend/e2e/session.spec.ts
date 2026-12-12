import { test, expect, type APIRequestContext } from '@playwright/test'

const API = process.env.E2E_API_URL ?? 'http://127.0.0.1:8080/api/v2'
const USERNAME = process.env.ZX_AUTHOR_USERNAME ?? 'author'
const PASSWORD = process.env.ZX_AUTHOR_PASSWORD ?? 'e2e-passphrase'

interface ApiErrorBody {
  error: { code: string; message: string }
}

interface AuthSessionBody {
  csrfTokenHint: string
  displayName: string
}

interface DeviceListBody {
  items: {
    deviceId: string
    deviceName: string
    name: string
    current: boolean
    userAgentSummary: string | null
    userAgent: string | null
    idleExpiresAt: string
  }[]
}

interface ApiResult {
  status: number
  headers: Headers
  body: string
  json: <T>() => Promise<T>
}

async function call(method: string, path: string, options: { cookie?: string; csrf?: string; body?: unknown } = {}): Promise<ApiResult> {
  const headers: Record<string, string> = {}
  if (options.cookie) headers.Cookie = options.cookie
  if (options.csrf) headers['X-CSRF-Token'] = options.csrf
  if (options.body !== undefined) headers['Content-Type'] = 'application/json'
  if (!['GET', 'HEAD', 'OPTIONS'].includes(method.toUpperCase()) && !headers['Idempotency-Key']) {
    headers['Idempotency-Key'] = crypto.randomUUID()
  }
  const response = await fetch(API + path, {
    method,
    headers,
    body: options.body === undefined ? undefined : JSON.stringify(options.body),
  })
  const text = await response.text()
  return {
    status: response.status,
    headers: response.headers,
    body: text,
    json: async function <T>(): Promise<T> {
      return JSON.parse(text) as T
    },
  }
}

function parseCookies(setCookie: string[]): Record<string, string> {
  const cookies: Record<string, string> = {}
  for (const raw of setCookie) {
    const pair = raw.split(';')[0] ?? ''
    const index = pair.indexOf('=')
    if (index > 0) cookies[pair.slice(0, index)] = pair.slice(index + 1)
  }
  return cookies
}

async function login(deviceName = 'Playwright') {
  const result = await call('POST', '/auth/login', {
    body: { username: USERNAME, password: PASSWORD, deviceName },
  })
  expect(result.status).toBe(200)
  const setCookie = result.headers.getSetCookie()
  expect(setCookie.length).toBeGreaterThanOrEqual(2)
  const cookies = parseCookies(setCookie)
  expect(cookies.zx_session).toBeTruthy()
  expect(cookies.csrf_token).toBeTruthy()
  return {
    session: cookies.zx_session ?? '',
    csrf: cookies.csrf_token ?? '',
    cookie: 'zx_session=' + (cookies.zx_session ?? '') + '; csrf_token=' + (cookies.csrf_token ?? ''),
    setCookie,
  }
}

test.describe('API 登录会话', () => {
  test('v1 API 已退场并返回 404', async () => {
    const response = await fetch(API.replace('/api/v2', '/api/v1') + '/projects')
    expect(response.status).toBe(404)
    expect(((await response.json()) as ApiErrorBody).error.code).toBe('NOT_FOUND')
  })

  test('未登录访问受限资源返回 401', async () => {
    const result = await call('GET', '/projects')
    expect(result.status).toBe(401)
    expect((await result.json<ApiErrorBody>()).error.code).toBe('UNAUTHENTICATED')
  })

  test('错误口令不区分用户名与密码', async () => {
    const result = await call('POST', '/auth/login', {
      body: { username: 'missing-user', password: 'not-the-passphrase', deviceName: 'x' },
    })
    expect(result.status).toBe(401)
    expect((await result.json<ApiErrorBody>()).error.message).toBe('Invalid username or password')
  })

  test('登录成功下发 HttpOnly 会话 cookie，会话接口返回作者', async () => {
    const auth = await login('Playwright')
    const combined = auth.setCookie.join('\n')
    expect(combined).toContain('zx_session=')
    expect(combined).toContain('HttpOnly')
    expect(combined).toContain('SameSite=Strict')
    expect(combined).toContain('csrf_token=')

    const session = await call('GET', '/auth/session', { cookie: auth.cookie })
    expect(session.status).toBe(200)
    const body = await session.json<AuthSessionBody>()
    expect(body.csrfTokenHint).toBe(auth.csrf.slice(0, 8))
    expect(body.displayName).toBeTruthy()
  })

  test('写操作缺少 CSRF 双提交返回 403，带齐后 201', async () => {
    const auth = await login()

    const without = await call('POST', '/projects', {
      cookie: 'zx_session=' + auth.session,
      body: { title: 'E2E 无 CSRF', authorName: '作者', template: 'blank' },
    })
    expect(without.status).toBe(403)
    expect((await without.json<ApiErrorBody>()).error.code).toBe('CSRF_TOKEN_MISMATCH')

    const created = await call('POST', '/projects', {
      cookie: auth.cookie,
      csrf: auth.csrf,
      body: { title: 'E2E 新书 ' + Date.now(), authorName: '作者', template: 'blank' },
    })
    expect(created.status).toBe(201)
  })

  test('跨项目/越权访问返回 404', async () => {
    const auth = await login()
    const result = await call('GET', '/projects/99999999-9999-9999-9999-999999999999', {
      cookie: 'zx_session=' + auth.session,
    })
    expect(result.status).toBe(404)
    expect((await result.json<ApiErrorBody>()).error.code).toBe('NOT_FOUND')
  })

  test('撤销设备后该会话立即失效', async () => {
    const auth = await login('Revoked device')
    const devices = await call('GET', '/auth/devices', { cookie: 'zx_session=' + auth.session })
    expect(devices.status).toBe(200)
    const items = (await devices.json<DeviceListBody>()).items
    const current = items.find((item) => item.current)
    expect(current).toBeTruthy()
    expect(current?.deviceName).toBe('Revoked device')
    expect(current?.name).toBe('Revoked device')
    expect(current?.idleExpiresAt).toBeTruthy()

    const revoke = await call('DELETE', '/auth/devices/' + current?.deviceId, { cookie: auth.cookie, csrf: auth.csrf })
    expect(revoke.status).toBe(204)

    const after = await call('GET', '/auth/session', { cookie: 'zx_session=' + auth.session })
    expect(after.status).toBe(401)
  })

  test('登出后会话失效', async () => {
    const auth = await login()
    const logout = await call('POST', '/auth/logout', { cookie: 'zx_session=' + auth.session })
    expect(logout.status).toBe(204)
    expect(logout.headers.getSetCookie().join('\n')).toContain('Max-Age=0')

    const after = await call('GET', '/auth/session', { cookie: 'zx_session=' + auth.session })
    expect(after.status).toBe(401)
  })
})

test.describe('浏览器登录流程', () => {
  test('登录 -> 工作台 -> 设备页 -> 退出', async ({ page }) => {
    await page.goto('/')
    await expect(page).toHaveURL(/\/login/)
    await page.getByLabel('用户名').fill(USERNAME)
    await page.getByLabel('密码').fill(PASSWORD)
    await page.getByLabel('设备名称').fill('Playwright 浏览器')
    await page.getByRole('button', { name: '登录' }).click()

    await expect(page.getByRole('navigation')).toContainText('工作台')
    await page.getByRole('link', { name: '设备' }).click()
    await expect(page.getByRole('heading', { name: '登录设备' })).toBeVisible()
    await expect(page.getByText('当前设备', { exact: true })).toBeVisible()

    await page.getByRole('button', { name: '退出' }).click()
    await expect(page).toHaveURL(/\/login/)
  })
})

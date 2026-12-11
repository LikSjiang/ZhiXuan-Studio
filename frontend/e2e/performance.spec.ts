import { test, expect, type Page } from '@playwright/test'

const USERNAME = process.env.ZX_AUTHOR_USERNAME ?? 'author'
const PASSWORD = process.env.ZX_AUTHOR_PASSWORD ?? 'e2e-passphrase'

async function login(page: Page): Promise<string> {
  await page.goto('/', { waitUntil: 'domcontentloaded' })
  await page.getByLabel('用户名').fill(USERNAME)
  await page.getByLabel('密码').fill(PASSWORD)
  await page.getByLabel('设备名称').fill('Playwright 性能验收')
  await page.getByRole('button', { name: '登录' }).click()
  await expect(page.getByRole('navigation')).toContainText('工作台')
  const csrf = (await page.context().cookies()).find((cookie) => cookie.name === 'csrf_token')?.value
  expect(csrf).toBeTruthy()
  return csrf as string
}

test('300 章书籍打开、按需加载正文与章节分页满足 2 秒目标', async ({ page }) => {
  test.skip(process.env.E2E_PERFORMANCE !== '1', '设置 E2E_PERFORMANCE=1 后运行性能验收')
  test.setTimeout(240_000)

  const csrf = await login(page)
  const headers = { 'X-CSRF-Token': csrf, 'Idempotency-Key': crypto.randomUUID() }
  const title = `性能验收 300 章 ${Date.now()}`
  const createdResponse = await page.request.post('/api/v1/books', {
    headers,
    data: { title, description: '300 章性能验收数据' },
  })
  expect(createdResponse.ok()).toBeTruthy()
  const created = (await createdResponse.json()) as { id: string }

  let previousChapterId: string | null = null
  let lastChapterId = ''
  for (let index = 1; index <= 300; index += 1) {
    const chapterResponse = await page.request.post(`/api/v1/books/${created.id}/chapters`, {
      headers: { 'X-CSRF-Token': csrf, 'Idempotency-Key': crypto.randomUUID() },
      data: {
        title: `第 ${index} 章`,
        afterChapterId: previousChapterId,
        baseTimelineRevision: index,
      },
    })
    expect(chapterResponse.ok(), `创建第 ${index} 章失败`).toBeTruthy()
    const chapter = (await chapterResponse.json()) as { id: string }
    previousChapterId = chapter.id
    lastChapterId = chapter.id
  }

  const listStarted = Date.now()
  const listResponse = await page.request.get(`/api/v1/books/${created.id}/chapters?limit=500`)
  const listDuration = Date.now() - listStarted
  expect(listResponse.ok()).toBeTruthy()
  const list = (await listResponse.json()) as { items: unknown[] }
  expect(list.items.length).toBe(300)

  await page.goto(`/books/${created.id}`, { waitUntil: 'domcontentloaded' })
  await expect(page.getByRole('heading', { name: title })).toBeVisible({ timeout: 30_000 })

  const detailStarted = Date.now()
  await page.reload({ waitUntil: 'domcontentloaded' })
  await expect(page.getByRole('heading', { name: title })).toBeVisible({ timeout: 30_000 })
  const detailDuration = Date.now() - detailStarted

  await page.goto(`/books/${created.id}/editor?chapterId=${lastChapterId}`, {
    waitUntil: 'domcontentloaded',
  })
  await expect(page.getByLabel('章节标题')).toHaveValue('第 300 章', { timeout: 30_000 })

  const editorStarted = Date.now()
  await page.reload({ waitUntil: 'domcontentloaded' })
  await expect(page.getByLabel('章节标题')).toHaveValue('第 300 章', { timeout: 30_000 })
  await expect(page.getByRole('textbox', { name: '正文编辑器' })).toBeVisible()
  const editorDuration = Date.now() - editorStarted

  console.log(
    `performance: chapterList=${listDuration}ms bookDetail=${detailDuration}ms editor=${editorDuration}ms`,
  )
  expect(listDuration, '章节列表应在 2 秒内返回').toBeLessThan(2_000)
  expect(detailDuration, '打开书籍应在 2 秒内完成').toBeLessThan(2_000)
  expect(editorDuration, '按需载入正文并打开编辑器应在 2 秒内完成').toBeLessThan(2_000)
})

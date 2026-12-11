import { test, expect, type Page } from '@playwright/test'

test.describe.configure({ mode: 'serial' })

const USERNAME = process.env.ZX_AUTHOR_USERNAME ?? 'author'
const PASSWORD = process.env.ZX_AUTHOR_PASSWORD ?? 'e2e-passphrase'

async function login(page: Page): Promise<void> {
  await page.goto('/', { waitUntil: 'domcontentloaded' })
  await expect(page).toHaveURL(/\/login/)
  await page.getByLabel('用户名').fill(USERNAME)
  await page.getByLabel('密码').fill(PASSWORD)
  await page.getByLabel('设备名称').fill('Playwright 阶段 A')
  await page.getByRole('button', { name: '登录' }).click()
  await expect(page.getByRole('navigation')).toContainText('工作台')
}

async function createBookWithChapter(page: Page, suffix: string): Promise<{ bookId: string; title: string }> {
  const title = `阶段 A ${suffix} ${Date.now()}`
  await page.getByPlaceholder('新书名').fill(title)
  await page.getByPlaceholder('一句简介（可选）').fill('Playwright 自动化验收书籍')
  await page.getByRole('button', { name: '新建书籍' }).click()
  await expect(page.getByRole('heading', { name: title })).toBeVisible()
  await expect(page).toHaveURL(/\/books\/[0-9a-f-]+$/)
  const bookId = page.url().match(/\/books\/([0-9a-f-]+)$/)?.[1]
  expect(bookId).toBeTruthy()

  await page.getByPlaceholder('新章节标题').fill('第一章 初稿')
  await page.getByRole('button', { name: '新增章节' }).click()
  await expect(page).toHaveURL(/\/books\/[0-9a-f-]+\/editor\?chapterId=/)
  await expect(page.getByLabel('章节标题')).toHaveValue('第一章 初稿')
  return { bookId: bookId as string, title }
}

async function waitForSaved(page: Page): Promise<void> {
  await expect(page.getByText('已保存', { exact: true })).toBeVisible({ timeout: 15_000 })
}

test('创建书籍、章节、自动保存并在刷新后恢复正文', async ({ page }) => {
  test.setTimeout(60_000)
  await login(page)
  await createBookWithChapter(page, '创作闭环')

  const content = '山雨欲来，灯火未眠。第一章正文由 Playwright 写入。'
  const editor = page.getByRole('textbox', { name: '正文编辑器' })
  await editor.click()
  await page.keyboard.type(content)
  await expect(page.getByText('未保存', { exact: true })).toBeVisible()
  await waitForSaved(page)

  await page.getByRole('button', { name: '历史', exact: true }).click()
  await expect(page.getByText('历史版本', { exact: true })).toBeVisible()
  await expect(page.locator('.revision-list li')).not.toHaveCount(0)
  await page.getByRole('button', { name: '关闭', exact: true }).click()

  await page.reload({ waitUntil: 'domcontentloaded' })
  await expect(page.getByRole('textbox', { name: '正文编辑器' })).toContainText(content)
  await expect(page.getByLabel('章节标题')).toHaveValue('第一章 初稿')
})

test('双标签编辑触发冲突并可保留本地版本', async ({ page }) => {
  test.setTimeout(90_000)
  await login(page)
  await createBookWithChapter(page, '双标签冲突')

  const editorA = page.getByRole('textbox', { name: '正文编辑器' })
  const secondPage = await page.context().newPage()
  await secondPage.goto(page.url(), { waitUntil: 'domcontentloaded' })
  const editorB = secondPage.getByRole('textbox', { name: '正文编辑器' })
  await expect(editorB).toBeVisible()

  await editorA.click()
  await page.keyboard.type('标签 A 的版本')
  await waitForSaved(page)

  await editorB.click()
  await secondPage.keyboard.type('标签 B 的版本')
  const conflict = secondPage.getByRole('dialog', { name: '版本冲突处理' })
  await expect(conflict).toBeVisible({ timeout: 15_000 })
  await expect(conflict).toContainText('共同基线')
  await expect(conflict).toContainText('服务端当前')
  await expect(conflict).toContainText('本地版本')
  await expect(conflict).toContainText('标签 A 的版本')
  await expect(conflict).toContainText('标签 B 的版本')

  await conflict.getByRole('button', { name: '保留本地' }).click()
  await expect(conflict).toBeHidden()
  await waitForSaved(secondPage)
  await secondPage.reload({ waitUntil: 'domcontentloaded' })
  await expect(secondPage.getByRole('textbox', { name: '正文编辑器' })).toContainText('标签 B 的版本')

  await secondPage.close()
})

test('下载离线书、断网编辑并在恢复网络后推送', async ({ page }) => {
  test.setTimeout(120_000)
  await login(page)
  await createBookWithChapter(page, '离线同步')

  const initial = '离线前的服务端正文。'
  const editor = page.getByRole('textbox', { name: '正文编辑器' })
  await editor.click()
  await page.keyboard.type(initial)
  await waitForSaved(page)

  await page.getByRole('link', { name: '离线与同步' }).click()
  await expect(page.getByRole('heading', { name: '离线与同步' })).toBeVisible()
  await page.getByRole('button', { name: '校验离线清单' }).click()
  await expect(page.getByText('离线清单已校验，请确认空间与未包含内容后开始下载。')).toBeVisible()
  await expect(page.getByText('本轮不包含')).toBeVisible()
  await page.getByRole('button', { name: '下载整书' }).click()
  await expect(page.getByText('可离线使用', { exact: true })).toBeVisible({ timeout: 30_000 })
  await expect(page.getByText('整书离线副本已写入本地，并完成校验。')).toBeVisible()

  await page.context().setOffline(true)
  await page.getByRole('link', { name: '正文' }).click()
  await expect(page.getByRole('textbox', { name: '正文编辑器' })).toContainText(initial)
  const offlineText = '断网后新增的一段内容。'
  await page.getByRole('textbox', { name: '正文编辑器' }).click()
  await page.keyboard.type(offlineText)
  await expect(page.getByText('已离线保存', { exact: true })).toBeVisible({ timeout: 15_000 })

  await page.getByRole('link', { name: '离线与同步' }).click()
  await expect(page.getByRole('button', { name: /推送本地修改 \([1-9]\d*\)/ })).toBeVisible()
  await page.context().setOffline(false)
  await page.getByRole('button', { name: /推送本地修改 \([1-9]\d*\)/ }).click()
  await expect(page.getByText(/推送回执：已应用 1，冲突 0，可重试 0，拒绝 0。/)).toBeVisible({ timeout: 30_000 })

  await page.getByRole('link', { name: '正文' }).click()
  await expect(page.getByRole('textbox', { name: '正文编辑器' })).toContainText(offlineText)
})

test('创建加密备份、错误口令校验、恢复隔离副本并切换工作区', async ({ page }, testInfo) => {
  test.setTimeout(180_000)
  await login(page)
  await createBookWithChapter(page, '备份恢复')

  const passphrase = 'stage-a-passphrase-2026'
  await page.getByRole('link', { name: '备份与恢复' }).click()
  await expect(page.getByRole('heading', { name: '备份与恢复' })).toBeVisible()
  await page.getByLabel('恢复口令（至少 12 个字符）').fill(passphrase)
  await page.getByLabel('再次输入恢复口令').fill(passphrase)
  await page.getByRole('button', { name: '创建加密备份' }).click()
  await expect(page.getByText('备份任务已创建。恢复口令不会保存，请立即存入密码管理器。')).toBeVisible()
  await expect(page.getByText('ready', { exact: true })).toBeVisible({ timeout: 30_000 })

  const downloadPromise = page.waitForEvent('download')
  await page.getByRole('button', { name: '下载加密包' }).click()
  const download = await downloadPromise
  const packagePath = testInfo.outputPath(`${download.suggestedFilename()}`)
  await download.saveAs(packagePath)

  await page.getByLabel('备份包（.zxb）').setInputFiles(packagePath)
  await page.getByLabel('恢复口令', { exact: true }).fill('wrong-passphrase-2026')
  await page.getByRole('button', { name: '校验并导入隔离副本' }).click()
  await expect(
    page.getByText('Backup passphrase is incorrect or the package was modified', { exact: true }).first(),
  ).toBeVisible({ timeout: 30_000 })

  await page.getByLabel('恢复口令', { exact: true }).fill(passphrase)
  await page.getByRole('button', { name: '校验并导入隔离副本' }).click()
  await expect(
    page.getByText('已导入隔离工作区副本。请生成切换预览，确认影响后再切换。'),
  ).toBeVisible({ timeout: 30_000 })
  await page.getByRole('button', { name: '生成切换预览' }).click()
  await expect(page.getByText('切换影响预览')).toBeVisible()
  await page.getByLabel('我已阅读影响预览，确认切换到恢复副本').check()
  await page.getByRole('button', { name: '确认切换工作区' }).click()
  await expect(page.getByText('工作区已切换。原工作区仍保留，可随时人工回退。')).toBeVisible({
    timeout: 30_000,
  })
})

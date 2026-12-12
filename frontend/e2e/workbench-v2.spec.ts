import { expect, test, type Page } from '@playwright/test'

const USERNAME = process.env.ZX_AUTHOR_USERNAME ?? 'author'
const PASSWORD = process.env.ZX_AUTHOR_PASSWORD ?? 'e2e-passphrase'

async function login(page: Page) {
  await page.goto('/login')
  await page.getByLabel('用户名').fill(USERNAME)
  await page.getByLabel('密码').fill(PASSWORD)
  await page.getByLabel('设备名称').fill('Workbench v2 E2E')
  await page.getByRole('button', { name: '登录', exact: true }).click()
  await expect(page).toHaveURL(/\/projects$/)
}

async function createProject(page: Page, title: string) {
  await page.getByRole('button', { name: /新建作品/ }).first().click()
  await page.getByLabel('书名').fill(title)
  await page.getByRole('button', { name: '创建并进入工作台' }).click()
  await expect(page).toHaveURL(/\/workspace\/[^/]+\/master$/)
  await expect(page.getByRole('heading', { name: '先把故事的骨架立住' })).toBeVisible()
}

test.describe('v2 工作台', () => {
  test('创建作品后自动保存总纲，刷新后数据保持', async ({ page }) => {
    await login(page)
    const title = `E2E 作品 ${Date.now()}`
    await createProject(page, title)

    const logline = '一个少年在灵潮下行的世界里寻找九柄断剑。'
    const textarea = page.getByLabel('一句话故事')
    await textarea.fill(logline)
    await expect(page.getByText('待保存')).toBeVisible()
    await expect(page.getByText('已保存')).toBeVisible({ timeout: 8_000 })

    await page.reload()
    await expect(page.getByRole('heading', { name: '先把故事的骨架立住' })).toBeVisible()
    await expect(page.getByLabel('一句话故事')).toHaveValue(logline)
  })

  test('世界观、修炼体系和人物可持续编辑并自动保存', async ({ page }) => {
    await login(page)
    await createProject(page, `E2E 设定库 ${Date.now()}`)

    await page.getByRole('link', { name: /世界观/ }).click()
    await expect(page.getByRole('heading', { name: '让世界的规则先站得住' })).toBeVisible()
    await page.getByRole('button', { name: '+ 新建设定' }).click()
    await page.getByLabel('标题').fill('灵潮下行')
    await page.getByLabel('内容').fill('天地灵气每百年退潮一次，旧有秘境逐渐闭合。')
    await expect(page.getByText('待保存')).toBeVisible()
    await expect(page.getByText('已保存')).toBeVisible({ timeout: 8_000 })

    await page.getByRole('link', { name: /修炼体系/ }).click()
    await page.getByRole('button', { name: '+ 新增境界' }).click()
    await page.getByLabel('境界名').fill('炼气')
    await expect(page.getByText('待保存')).toBeVisible()
    await expect(page.getByText('已保存')).toBeVisible({ timeout: 8_000 })

    await page.getByRole('link', { name: /人物/ }).click()
    await page.getByRole('button', { name: '+ 新建人物' }).click()
    await page.getByLabel('姓名').fill('林砚')
    await page.getByLabel('目标').fill('寻找师父留下的断剑来历。')
    await expect(page.getByText('待保存')).toBeVisible()
    await expect(page.getByText('已保存')).toBeVisible({ timeout: 8_000 })

    await page.reload()
    await expect(page.getByLabel('姓名')).toHaveValue('林砚')
    await page.getByRole('link', { name: /世界观/ }).click()
    await expect(page.getByRole('button', { name: /灵潮下行/ })).toBeVisible()
    await page.getByRole('link', { name: /修炼体系/ }).click()
    await expect(page.getByLabel('境界名')).toHaveValue('炼气')
  })
  test('服务器版本更新后显示版本冲突弹窗并保留本地草稿', async ({ page }) => {
    await login(page)
    await createProject(page, `E2E 冲突 ${Date.now()}`)

    const projectId = page.url().match(/\/workspace\/([^/]+)\//)?.[1]
    expect(projectId).toBeTruthy()

    const serverStatus = await page.evaluate(async (id) => {
      const csrf =
        document.cookie
          .split('; ')
          .find((part) => part.startsWith('csrf_token='))
          ?.split('=')[1] ?? ''
      const currentResponse = await fetch(`/api/v2/projects/${id}/document`, {
        credentials: 'same-origin',
      })
      const current = await currentResponse.json()
      current.document.master.logline = '服务器版本更新'
      const saveResponse = await fetch(`/api/v2/projects/${id}/document`, {
        method: 'PUT',
        credentials: 'same-origin',
        headers: {
          'Content-Type': 'application/json',
          'X-CSRF-Token': decodeURIComponent(csrf),
          'Idempotency-Key': crypto.randomUUID(),
        },
        body: JSON.stringify({
          baseRevision: current.revision,
          document: current.document,
        }),
      })
      return saveResponse.status
    }, projectId)

    expect(serverStatus).toBe(200)

    await page.getByLabel('一句话故事').fill('本地尚未提交的冲突内容')
    await expect(page.getByRole('dialog', { name: '服务器上已有新的修订' })).toBeVisible({
      timeout: 8_000,
    })
    await expect(page.getByText('服务器上已有新的修订')).toBeVisible()
    await expect(page.getByRole('button', { name: '下载本地草稿' })).toBeVisible()
  })
})

import { join } from 'node:path'
import { expect, test, type Page } from '@playwright/test'

const USERNAME = process.env.ZX_AUTHOR_USERNAME ?? 'author'
const PASSWORD = process.env.ZX_AUTHOR_PASSWORD ?? 'e2e-passphrase'

async function login(page: Page) {
  await page.goto('/login', { waitUntil: 'domcontentloaded' })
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

async function waitForAutosave(page: Page) {
  await expect(page.getByText('待保存')).toBeVisible()
  await expect(page.getByText('已保存')).toBeVisible({ timeout: 8_000 })
}
test.describe('v2 工作台', () => {
  test('v1 旧版入口已退场并回到作品列表', async ({ page }) => {
    await login(page)
    await page.goto('/legacy')
    await expect(page).toHaveURL(/\/projects$/)
    await expect(page.getByRole('button', { name: /新建作品/ }).first()).toBeVisible()
  })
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

  test('工作台三档响应式布局可用', async ({ page }) => {
    await login(page)
    await createProject(page, `E2E 响应式 ${Date.now()}`)

    const artifactDir = process.env.ACCEPTANCE_ARTIFACTS_DIR
    await page.setViewportSize({ width: 1440, height: 900 })
    await expect(page.locator('.sidebar')).toBeVisible()
    await expect(page.locator('.inspector')).toBeVisible()
    if (artifactDir) await page.screenshot({ path: join(artifactDir, 'v2-1440.png'), fullPage: true })

    await page.setViewportSize({ width: 1024, height: 800 })
    await page.getByTitle('打开检查面板').click()
    await expect(page.locator('.inspector')).toHaveClass(/open/)
    if (artifactDir) await page.screenshot({ path: join(artifactDir, 'v2-1024.png'), fullPage: true })
    await page.getByTitle('打开检查面板').click()

    await page.setViewportSize({ width: 390, height: 844 })
    await expect(page.locator('.nav-toggle')).toBeVisible()
    await page.getByTitle('打开导航').click()
    await expect(page.locator('.sidebar')).toHaveClass(/open/)
    if (artifactDir) await page.screenshot({ path: join(artifactDir, 'v2-390.png'), fullPage: true })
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
  test('势力与地点复用人物、地图和章纲关联', async ({ page }) => {
    await login(page)
    await createProject(page, `E2E 势力地点 ${Date.now()}`)

    await page.getByRole('link', { name: /人物/ }).click()
    await page.getByRole('button', { name: '+ 新建人物' }).click()
    await page.getByLabel('姓名').fill('林砚')
    await waitForAutosave(page)

    await page.getByRole('link', { name: /势力/ }).click()
    await page.getByRole('button', { name: '+ 新建势力' }).click()
    await page.getByLabel('名称').fill('玄天宗')
    await page.getByLabel('掌门 / 首领').selectOption({ label: '林砚' })
    await waitForAutosave(page)

    await page.getByRole('link', { name: /地点/ }).click()
    await page.getByRole('button', { name: '+ 新建地点' }).click()
    await page.getByLabel('名称').fill('问剑峰')
    await page.getByLabel('归属势力').selectOption({ label: '玄天宗' })
    await waitForAutosave(page)

    await page.getByRole('link', { name: /势力/ }).click()
    await page.getByLabel('驻地').selectOption({ label: '问剑峰' })
    await waitForAutosave(page)

    await page.getByRole('link', { name: /世界地图/ }).click()
    await expect(page.locator('.map-wrap svg')).toContainText('问剑峰')
    await page.getByRole('button', { name: '添加地点' }).click()
    await page.locator('.map-wrap svg').click({ position: { x: 520, y: 310 } })
    await expect(page.locator('.detail-card')).toContainText('新地点')
    await waitForAutosave(page)

    await page.getByRole('button', { name: '3D 漫游' }).click()
    await expect(page.locator('.map-3d-canvas')).toBeVisible({ timeout: 10_000 })
    await expect(page.locator('.map-3d-hud')).toContainText('球体')
    const location3dLabel = page.locator('.map-3d-label').filter({ hasText: '问剑峰' })
    await expect(location3dLabel).toBeVisible()
    await location3dLabel.click()
    await expect(page.locator('.detail-card')).toContainText('问剑峰')
    await page.getByRole('button', { name: '2D 编辑' }).click()
    await expect(page.locator('.map-wrap svg')).toBeVisible()
    await expect(page.locator('.detail-card')).toContainText('问剑峰')

    await page.getByRole('link', { name: /大纲/ }).click()
    await page.getByRole('button', { name: '+ 新建卷' }).first().click()
    await page.getByLabel('卷名').fill('第一卷 问剑')
    await page.getByRole('button', { name: '+ 新建篇' }).click()
    await page.getByLabel('篇名').fill('第一篇 山门')
    await page.getByRole('button', { name: '+ 新建章纲' }).click()
    await page.getByLabel('章节名').fill('问剑峰试炼')
    await page.getByRole('checkbox', { name: '林砚' }).check()
    await page.getByRole('checkbox', { name: '问剑峰' }).check()
    await waitForAutosave(page)

    const projectId = page.url().match(/\/workspace\/([^/]+)\//)?.[1]
    expect(projectId).toBeTruthy()
    const linked = await page.evaluate(async (id) => {
      const response = await fetch(`/api/v2/projects/${id}/document`, { credentials: 'same-origin' })
      const envelope = await response.json()
      const docData = envelope.document
      const faction = docData.factions.find((item: { name: string }) => item.name === '玄天宗')
      const location = docData.locations.find((item: { name: string }) => item.name === '问剑峰')
      const character = docData.characters.find((item: { name: string }) => item.name === '林砚')
      const map = docData.maps.find((item: { markers: string[] }) => item.markers.includes(location.id))
      const chapter = docData.outline.volumes[0]?.arcs[0]?.chapters[0]

      return {
        leaderLinked: character.factionId === faction.id && faction.leaderId === character.id,
        seatLinked: location.ownerFactionId === faction.id && faction.seatPlaceId === location.id,
        mapLinked: Boolean(map),
        outlineLinked:
          chapter?.locationIds?.includes(location.id) && chapter?.characterIds?.includes(character.id),
      }
    }, projectId)

    expect(linked.leaderLinked).toBe(true)
    expect(linked.seatLinked).toBe(true)
    expect(linked.mapLinked).toBe(true)
    expect(linked.outlineLinked).toBe(true)

    await page.getByRole('link', { name: /地点/ }).click()
    await page.getByRole('button', { name: /问剑峰/ }).click()
    await expect(page.getByRole('heading', { name: '1 章' })).toBeVisible()
    await expect(page.locator('.chip').filter({ hasText: '问剑峰试炼' })).toBeVisible()
  })
  test('伏笔、时间线与一致性检查串起章纲引用', async ({ page }) => {
    await login(page)
    await createProject(page, `E2E 检查 ${Date.now()}`)

    await page.getByRole('link', { name: /大纲/ }).click()
    await page.getByRole('button', { name: '+ 新建卷' }).first().click()
    await page.getByLabel('卷名').fill('第一卷 检查')
    await page.getByRole('button', { name: '+ 新建篇' }).click()
    await page.getByLabel('篇名').fill('第一篇 线索')
    await page.getByRole('button', { name: '+ 新建章纲' }).click()
    await page.getByLabel('章节名').fill('第一章 埋线')
    await page.getByRole('button', { name: '+ 新建章纲' }).click()
    await page.getByLabel('章节名').fill('第二章 回收')
    await waitForAutosave(page)

    await page.getByRole('link', { name: /伏笔/ }).click()
    await page.getByRole('button', { name: '+ 新建伏笔' }).click()
    await page.getByLabel('伏笔标题').fill('断剑线索')
    await page.getByLabel('埋设章节').selectOption({ label: '第一卷 检查 · 第1章 第一章 埋线' })
    await page.getByLabel('计划回收章节').selectOption({ label: '第一卷 检查 · 第1章 第一章 埋线' })
    await waitForAutosave(page)

    await page.getByRole('link', { name: /时间线/ }).click()
    await page.getByRole('button', { name: '+ 新建事件' }).click()
    await page.getByLabel('事件标题').fill('断剑来历')
    await page.getByLabel('发生章节').selectOption({ label: '第一卷 检查 · 第2章 第二章 回收' })
    await page.getByLabel('揭示章节').selectOption({ label: '第一卷 检查 · 第1章 第一章 埋线' })
    await waitForAutosave(page)

    await page.getByRole('link', { name: /一致性校验/ }).click()
    await expect(page.locator('.issue-row').filter({ hasText: '伏笔超期' })).toBeVisible({ timeout: 8_000 })
    await expect(page.locator('.issue-row').filter({ hasText: '时间线冲突' })).toBeVisible()
  })
  test('WebGL 不可用时自动回退到 2D 地图', async ({ browser }) => {
    const context = await browser.newContext()
    const page = await context.newPage()
    await page.addInitScript(() => {
      const original = HTMLCanvasElement.prototype.getContext
      HTMLCanvasElement.prototype.getContext = function (type: string, ...args: unknown[]) {
        if (type === 'webgl' || type === 'webgl2' || type === 'experimental-webgl') return null
        return original.call(this, type as never, ...args as never[])
      } as typeof HTMLCanvasElement.prototype.getContext
    })
    await login(page)
    await createProject(page, `E2E WebGL 回退 ${Date.now()}`)
    await page.getByRole('link', { name: /世界地图/ }).click()
    await page.getByRole('button', { name: '3D 漫游' }).click()
    await expect(page.getByText(/不支持 WebGL/)).toBeVisible()
    await expect(page.locator('.map-wrap svg')).toBeVisible()
    await context.close()
  })
  test('数据保护支持快照、JSON 导出与新作品导入', async ({ page }) => {
    await login(page)
    await createProject(page, `E2E 数据保护 ${Date.now()}`)

    await page.getByRole('link', { name: /数据保护/ }).click()
    await expect(page.getByRole('heading', { name: '让创作资产有退路，也有出口' })).toBeVisible()
    await page.getByLabel('快照说明').fill('E2E 基线')
    await page.getByRole('button', { name: '创建快照' }).click()
    await expect(page.getByText('快照已创建：E2E 基线')).toBeVisible()
    await expect(page.locator('.snapshot-row').filter({ hasText: 'E2E 基线' })).toBeVisible()

    const projectId = page.url().match(/\/workspace\/([^/]+)\//)?.[1]
    expect(projectId).toBeTruthy()
    const downloadPromise = page.waitForEvent('download')
    await page.getByRole('button', { name: '导出 JSON 备份' }).click()
    const download = await downloadPromise
    expect(download.suggestedFilename()).toBe('workbench-backup.json')

    const backup = await page.evaluate(async (id) => {
      const response = await fetch(`/api/v2/projects/${id}/exports/json`, { credentials: 'same-origin' })
      return await response.text()
    }, projectId)
    expect(JSON.parse(backup).format).toBe('zhixuan-workbench-backup')

    await page.getByLabel('选择 JSON 备份').setInputFiles({
      name: 'workbench-backup.json',
      mimeType: 'application/json',
      buffer: Buffer.from(backup),
    })
    await expect(page.getByText(/预检通过/)).toBeVisible({ timeout: 8_000 })
    await page.getByRole('button', { name: '导入为新作品' }).click()
    await expect(page).toHaveURL(/\/workspace\/[^/]+\/master$/, { timeout: 8_000 })
    await expect(page.getByRole('heading', { name: '先把故事的骨架立住' })).toBeVisible()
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

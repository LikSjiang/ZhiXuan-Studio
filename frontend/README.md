# 知玄工作台 · 前端

Vue 3 + TypeScript + Vite + Pinia + UnoCSS，接口契约见 `../docs/api/openapi.yaml`。工程规范见 [`docs/开发规范/frontend.md`](../docs/开发规范/frontend.md)。

## Recommended IDE Setup

[VS Code](https://code.visualstudio.com/) + [Vue (Official)](https://marketplace.visualstudio.com/items?itemName=Vue.volar) (and disable Vetur).

## Recommended Browser Setup

- Chromium-based browsers (Chrome, Edge, Brave, etc.):
  - [Vue.js devtools](https://chromewebstore.google.com/detail/vuejs-devtools/nhdogjmejiglipccpnnnanhbledajbpd)
  - [Turn on Custom Object Formatter in Chrome DevTools](http://bit.ly/object-formatters)
- Firefox:
  - [Vue.js devtools](https://addons.mozilla.org/en-US/firefox/addon/vue-js-devtools/)
  - [Turn on Custom Object Formatter in Firefox DevTools](https://fxdx.dev/firefox-devtools-custom-object-formatters/)

## Type Support for `.vue` Imports in TS

TypeScript cannot handle type information for `.vue` imports by default, so we replace the `tsc` CLI with `vue-tsc` for type checking. In editors, we need [Volar](https://marketplace.visualstudio.com/items?itemName=Vue.volar) to make the TypeScript language service aware of `.vue` types.

## Customize configuration

See [Vite Configuration Reference](https://vite.dev/config/).

## Project Setup

```powershell
npm ci
```

### Compile and Hot-Reload for Development

```sh
npm run dev
```

## 目录

```text
src/
├── app/
│   ├── main.ts                 # 应用入口
│   ├── App.vue                 # 根组件
│   ├── router/                 # 路由表、路由名与认证守卫
│   └── layouts/                # 工作台壳、导航与应用级布局
├── shared/
│   ├── api/                    # HTTP 传输、错误解析
│   ├── composables/            # 跨领域复用的组合式能力
│   ├── constants/              # 路由名、存储键等跨 feature 常量
│   ├── styles/                 # 设计令牌与全局样式
│   └── utils/                  # 无状态工具
└── features/
    ├── auth/                   # api / store / types / device / views
    ├── books/                  # 书籍、章节、大纲 API 与书库页面
    ├── editor/                 # TipTap、canonical 映射、自动保存、冲突处理
    ├── outline/                # 大纲工作页
    ├── timeline/               # 阶段 B 占位页
    ├── offline/                # IndexedDB、离线下载、pull/push
    ├── ai/                     # 后续阶段占位页
    └── backup/                 # 加密备份、恢复与工作区切换
```

领域内按需保留 `api.ts / store.ts / types.ts / views/`。页面私有逻辑留在对应 feature，跨领域复用的能力才上移到 `shared/`。

`offline` 是前端产品名称，对应后端 `sync` 模块；离线页中的“离线与同步”就是该领域的用户入口。

## 架构约束

- 依赖方向：`app -> features -> shared`；`shared` 不得反向依赖 `app` 或 `features`。
- 一个 feature 可以引用其他 feature 的公开入口（根级 `api.ts / store.ts / types.ts`，以及明确作为跨领域能力的 `offline/db.ts`、`offline/sync.ts`），不得导入其他 feature 的 `views/`、测试或私有实现。
- 路由名统一放在 `shared/constants/routes.ts`；feature 不得反向导入 `app/router`。
- `shared/api/http.ts` 只负责传输、CSRF、幂等键和错误 envelope；具体接口封装放在各 feature 的 `api.ts`。
- 认证会话摘要只放 `features/auth/store.ts`；书库共享状态只放 `features/books/store.ts`。
- 路由可表达的状态放 URL/query，不复制进 Pinia 后长期双写。
- 颜色和间距使用 `shared/styles/tokens.css`；UnoCSS 颜色映射保持 `brand / ink / muted / surface / line`。
- 编辑器只启用阶段 A 约定的 TipTap 节点与标记，统一映射为 `zx-canonical`；不要绕过 canonical 直接持久化 HTML。
- 程序化载入正文必须抑制自动保存；用户输入才进入 `dirty` 状态。
- 离线数据写入 IndexedDB 使用版本化事务；只有下载、校验和事务全部成功后才能标记“可离线”。

### Type-Check, Compile and Minify for Production

```sh
npm run build
```

### Run Unit Tests with [Vitest](https://vitest.dev/)

```sh
npm run test:unit
```

### Run End-to-End Tests with [Playwright](https://playwright.dev)

```sh
# Install browsers for the first run
npx playwright install chromium

# When testing on CI, must build the project first
npm run build

# Runs the end-to-end tests
npm run test:e2e
# Runs the tests only on Chromium
npm run test:e2e -- --project=chromium
# Runs the tests of a specific file
npm run test:e2e -- e2e/example.spec.ts
# Runs the tests in debug mode
npm run test:e2e -- --debug
```

## 与后端联调

开发服务器默认把 `/api` 代理到 `http://127.0.0.1:8080`；可用 `VITE_BACKEND_URL` 覆盖。

一键端到端（含后端）：

```powershell
pwsh ../scripts/e2e.ps1
```

阶段 A 浏览器用例：

```powershell
# 创建书籍/章节、自动保存、双标签冲突
pwsh ../scripts/e2e.ps1 -TestPath stage-a.spec.ts

# 300 章性能验收（默认跳过）
$env:E2E_PERFORMANCE = '1'
pwsh ../scripts/e2e.ps1 -TestPath performance.spec.ts
Remove-Item Env:E2E_PERFORMANCE
```

`scripts/e2e.ps1` 会自动设置 `ZX_BACKUP_ENABLED=true` 与隔离的备份目录，用于验证加密备份和恢复流程。

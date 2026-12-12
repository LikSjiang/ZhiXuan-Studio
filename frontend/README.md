# 知玄工作台 · 前端

Vue 3 + TypeScript + Vite + Pinia + UnoCSS。v2 是默认工作台，接口以 [`../docs/api/workbench-v2.openapi.yaml`](../docs/api/workbench-v2.openapi.yaml) 为准；旧版 `/legacy` 仍使用 [`../docs/api/openapi.yaml`](../docs/api/openapi.yaml)。工程规范见 [`docs/开发规范/frontend.md`](../docs/开发规范/frontend.md)。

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

## UnoCSS

- 配置位于 `frontend/uno.config.ts`，使用 `presetWind3`。
- `src/main.ts` 引入 `virtual:uno.css`。
- 工作台骨架和占位页已使用原子类与 `skeleton-*` shortcuts。
- 颜色通过 `brand / ink / muted / surface / line` 映射到现有 CSS 设计令牌。
- 间距遵循 8px 体系：`2 = 8px`、`4 = 16px`、`6 = 24px`。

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

## 目录

```text
src/
├── components/             # 通用组件（PascalCase）
│   └── layout/             # 工作台布局组件
├── pages/                  # 页面模块（{module}/index.vue + 私有内容）
├── hooks/                  # 可复用组合式逻辑（useXxx）
├── services/               # HTTP 客户端与领域 API 封装
├── models/                 # Pinia 状态模型
├── utils/                  # 无状态工具函数
├── typings/                # 接口、DTO 与领域类型
├── constants/              # 路由名、导航和存储键等常量
├── router/                 # 路由表与守卫装配
├── styles/                 # 设计令牌与全局基础样式
├── App.vue                 # 根组件
└── main.ts                 # 应用入口
```

## 架构约束

- 依赖方向：`pages / components / router` → `hooks / models` → `services` → `utils / typings / constants`。
- `services/` 只封装接口请求，不依赖页面、组件或 Pinia 模型。
- `models/` 只管理领域状态与状态操作，不依赖页面或组件。
- 页面私有组件、Hook、接口、配置与工具放在 `pages/{module}/`；跨页面复用后再上移。
- 跨层复用逻辑放入 `hooks/`；全局纯函数放入 `utils/`。
- 颜色和间距统一使用 `styles/tokens.css` 中的设计令牌，不在组件内散落硬编码颜色。
- 当前样式方案为 UnoCSS 原子类 + Vue SFC 局部样式 + 设计令牌，不引入额外 UI 组件库或 CSS 预处理器。
- 通用布局优先使用 UnoCSS；复杂局部视觉继续使用 SFC 局部样式。
- UnoCSS 颜色必须使用 `brand / ink / muted / surface / line` 或设计令牌变量。

`offline` 是前端产品名称，对应后端规划中的 `sync` 模块；两者当前均未接入离线同步实现。
## v2 页面入口

- `/projects`：v2 作品列表
- `/workspace/:projectId/:section`：v2 工作台壳层，已接入总纲、世界观、修炼体系、人物、势力、地点、2D/3D 世界地图、卷/篇/章大纲、伏笔、时间线、一致性检查、规则设置与数据保护
- `/legacy`：旧版书库、编辑器和设备页面

v2 页面使用 `services/http.ts` 中的 `httpV2` 客户端；所有编辑统一进入 `WorkbenchDocument` 自动保存队列，旧版页面继续使用 `/api/v1`。

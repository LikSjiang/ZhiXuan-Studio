# 知玄工作台 · 前端

Vue 3 + TypeScript + Vite + Pinia，接口契约见 `../docs/api/openapi.yaml`。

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
pnpm build

# Runs the end-to-end tests
npm run test:e2e
# Runs the tests only on Chromium
pnpm test:e2e --project=chromium
# Runs the tests of a specific file
pnpm test:e2e tests/example.spec.ts
# Runs the tests in debug mode
pnpm test:e2e --debug
```

## 与后端联调

开发服务器默认把 `/api` 代理到 `http://127.0.0.1:8080`；可用 `VITE_BACKEND_URL` 覆盖。

一键端到端（含后端）：

```powershell
pwsh ../scripts/e2e.ps1
```

## 目录

- `src/app/`：应用入口、根组件、路由与工作台布局
- `src/shared/api/`：HTTP 客户端（自动附带 `X-CSRF-Token` 双提交）与统一错误类型
- `src/shared/styles/`：设计令牌与全局样式
- `src/features/auth/`：登录/会话/设备，自包含 `api / store / types / views`
- `src/features/books/`：书籍列表与新建，自包含 `api / store / types / views`
- `src/features/{editor,timeline,offline,ai,backup}/views/`：按领域拆分的功能视图骨架

`offline` 是前端产品名称，对应后端规划中的 `sync` 模块；两者当前均未接入离线同步实现。

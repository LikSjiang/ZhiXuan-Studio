# 前端工程规范

| 项目     | 内容                                                    |
| -------- | ------------------------------------------------------- |
| 技术栈   | Vue 3 + TypeScript + Vite + Pinia + Vue Router + UnoCSS |
| 包管理器 | npm，依赖事实来源为 `frontend/package-lock.json`        |
| 样式     | UnoCSS 原子类 + Vue SFC 局部样式 + CSS 设计令牌         |
| 运行环境 | Node.js `^22.18.0` 或 `>=24.12.0`                       |
| 测试     | Vitest + Playwright                                     |
| 规范级别 | 必须 / 应当 / 可以 / 禁止                               |

## 1. 强制技术基线

- 必须使用 Vue 3 Composition API 和 `<script setup lang="ts">`。
- 必须使用 TypeScript，禁止 JavaScript 业务文件。
- 必须使用 npm；不得在同一个工程中混用 pnpm/yarn。
- 依赖变更必须同时更新 `package.json` 与 `package-lock.json`，且 lockfile 只能由 npm 生成。
- 禁止手工修改 `package-lock.json`。
- 禁止提交 `dist/`、测试报告、Playwright 临时产物和本地环境文件。
- 禁止修改框架自动生成且无需维护的文件。
- 新增运行依赖前必须说明必要性；能用浏览器 API 或现有依赖解决时不得新增包。

## 2. 目录与职责

```text
frontend/
├── uno.config.ts
├── vite.config.ts
├── package.json
├── package-lock.json
└── src/
    ├── App.vue
    ├── main.ts
    ├── components/
    │   ├── common/
    │   └── layout/
    ├── pages/
    │   └── {module}/
    │       ├── index.vue
    │       ├── components/
    │       ├── api/
    │       ├── hooks/
    │       └── config/
    ├── hooks/
    ├── models/
    ├── services/
    ├── utils/
    ├── typings/
    ├── constants/
    ├── router/
    └── styles/
```

| 目录                | 职责                           | 禁止事项                           |
| ------------------- | ------------------------------ | ---------------------------------- |
| `components/common` | 跨页面展示组件                 | 不承载具体业务流程，不直接请求 API |
| `components/layout` | 应用壳、导航、工作台布局       | 不包含页面业务实现                 |
| `pages/{module}`    | 路由页面及页面私有实现         | 不导入其他页面的内部文件           |
| `hooks`             | 跨页面组合式逻辑               | 不放纯类型、常量和无状态函数       |
| `models`            | Pinia 跨页面状态模型           | 不依赖页面、组件或路由             |
| `services`          | HTTP 客户端与领域 API 封装     | 不依赖 Pinia、页面或组件           |
| `utils`             | 无副作用纯工具函数             | 不发起请求，不访问全局业务状态     |
| `typings`           | 接口、DTO、领域类型            | 不包含运行时代码                   |
| `constants`         | 全局常量、路由名、导航、存储键 | 不放业务请求函数                   |
| `router`            | 路由表、守卫和应用装配         | 不实现业务逻辑                     |
| `styles`            | 设计令牌和全局基础样式         | 不放组件私有样式                   |

## 3. 依赖方向

允许的依赖方向：

```text
router / pages / components
          ↓
   hooks / models / services
          ↓
 utils / typings / constants
```

强制规则：

- `services` 只能依赖 HTTP 客户端、类型、常量和纯工具。
- `models` 可以依赖 `services / typings / constants / utils`。
- `hooks` 可以依赖 `models / services / typings / constants / utils`。
- `pages` 可以依赖 `hooks / models / components / typings / constants / utils`，不得直接依赖 `services`。
- `components/common` 只能依赖类型、常量、纯工具和通用展示组件。
- `components/layout` 可以使用应用级 Hook 和常量，但不得依赖具体页面内部文件。
- `utils` 和 `typings` 不得反向依赖上层模块。
- 页面和组件的接口调用必须经 Hook 或 Model 进入 Service，不得直接导入 Service。
- `services`、`models`、`utils` 禁止依赖 `pages`、`components`、`router`。
- 页面模块之间禁止导入内部文件；确需跨页协作时通过后端、路由或上移公共能力实现。

允许：

```ts
// pages/projects-v2/index.vue
import { useWorkbenchStore } from "@/models/workbench";
```

禁止：

```ts
// services/workbench.service.ts
import { useWorkbenchStore } from "@/models/workbench";
```

禁止：

```ts
// pages/projects-v2/index.vue
import { internalHelper } from "@/pages/workspace-v2/config/utils";
```

## 4. 页面模块规范

每个路由页面必须使用独立目录：

```text
pages/{module}/
├── index.vue
├── components/
├── api/
├── hooks/
└── config/
    ├── index.ts
    ├── form.ts
    ├── list.ts
    ├── search.ts
    ├── constants.ts
    └── utils.ts
```

规则：

- 页面入口必须命名为 `index.vue`，路由直接指向该文件。
- `index.vue` 负责页面编排、数据获取入口和用户动作，不堆放大量可复用实现。
- 页面私有组件放 `components/`，组件名使用 PascalCase。
- 页面私有 Hook 放 `hooks/`，命名使用 `useXxx.ts`。
- 页面独占接口放 `api/`；跨页面领域接口必须保留在 `services/`。
- 页面文案、表单配置、列表配置、搜索配置、常量和私有工具放 `config/`。
- `config/index.ts` 是该模块配置的统一出口。
- 页面私有内容不得放进全局 `utils`、`hooks` 或 `components`，除非已经出现第二个页面复用。
- 页面内部文件使用相对路径；跨目录引用使用 `@/*` 别名。
- 页面模块不得隐式共享可变单例，跨页面共享状态必须进入 Pinia 模型。

### 4.1 页面入口职责

`index.vue` 可以：

- 组合页面私有组件和公共组件。
- 调用页面 Hook、Pinia Action 或领域 Service 封装。
- 处理页面级加载、空态、错误态和路由跳转。
- 声明页面级 `ref / computed / watch`。

`index.vue` 不得：

- 直接调用 `fetch`。
- 直接拼接后端 URL。
- 直接操作其他页面的内部状态。
- 把表单字段、列表列、搜索条件等大段配置硬编码在模板中。
- 成为一个超过约 250 行且混合多种职责的单体组件；超过后应评估拆分。

## 5. 命名规范

- 目录名：小写 kebab-case，例如 `pages/login`、`pages/settings-v2`。
- 页面入口：固定 `index.vue`。
- Vue 组件：PascalCase，例如 `WorldMap3D.vue`、`SaveStatus.vue`。
- Hook：`useXxx.ts`。
- Service：`{domain}.service.ts`。
- Pinia 模型：`{domain}.ts`。
- 类型文件：`{domain}.ts`。
- 常量：`UPPER_SNAKE_CASE`。
- 函数和变量：`camelCase`。
- 类型和接口：PascalCase。
- 布尔变量：使用 `is / has / can / should` 前缀。
- 禁止使用无意义缩写和拼音命名。

## 6. TypeScript 规范

- `strict` 相关配置不得关闭，不得通过修改 tsconfig 规避错误。
- 禁止 `any`；未知外部数据使用 `unknown` 并显式收窄。
- 组件 Props、Emits 必须使用 `interface`。
- 与后端契约对应的 DTO 类型必须放 `typings/`。
- 仅页面内部使用的类型可以放页面模块 `config` 或同文件，但不得导出为全局契约。
- 类型导入使用 `import type`。
- 禁止无理由使用非空断言 `!`、双重类型断言和 `@ts-ignore`。
- 必须处理可能为空的响应字段、数组索引和路由参数。
- 禁止把后端 DTO 直接当作页面视图模型长期使用；视图派生字段应通过 `computed` 或映射函数生成。
- 代码注释使用中文；具名逻辑优先使用 `function` 声明，只解释原因和约束。

## 7. API 调用与错误处理

统一调用链：

```text
page / component
  -> hook / model
  -> service
  -> shared http client
  -> /api/v2
```

强制规则：

- 只有 `services/` 可以使用底层 `fetch` 或 HTTP 客户端。
- 页面和组件禁止直接调用 `fetch`。
- 请求必须返回明确类型，禁止使用未收窄的 `unknown` 作为页面状态。
- 写操作必须由统一 HTTP 客户端附带 CSRF Header，页面不得自行拼接 token。
- 后端错误必须通过 `ApiError` 统一承载，页面只负责将错误语义映射为可读提示。
- 不得根据 HTTP 状态在多个页面重复实现同一套错误解析。
- 超时、重试、取消和并发策略出现第二次复用时必须上移到公共层。
- 请求参数必须来自类型化对象，禁止散落字符串拼接。

允许：

```ts
const projects = await workbenchService.listProjects();
```

禁止：

```ts
const response = await fetch("/api/v2/projects");
```

## 8. 状态管理边界

| 状态类型                     | 放置位置                             |
| ---------------------------- | ------------------------------------ |
| 路由可表达的状态             | URL、路由参数、query                 |
| 单页面临时输入、开关、加载态 | 页面或组件 `ref`                     |
| 多个页面共享的客户端业务状态 | Pinia `models/`                      |
| 服务端数据缓存               | 对应领域模型；必须明确失效和刷新策略 |
| 认证会话摘要                 | `models/auth.ts`                     |
| 表单配置、列表配置、选项常量 | 页面模块 `config/`                   |
| 环境配置                     | `import.meta.env.VITE_*`             |

规则：

- 不得把路由状态复制到 Pinia 后长期双写。
- 不得从组件直接修改其他模型的内部状态。
- Store 内只暴露明确的 Action，不暴露可绕过规则的写入口。
- 页面卸载后清理定时器、事件监听和未完成的订阅。
- `watch` 必须有明确触发条件和清理逻辑，禁止用 watch 隐式修复数据流设计问题。

## 9. Vue 组件规范

- 组件必须声明清晰的 Props 和 Emits 接口。
- 列表渲染必须提供稳定 `key`，禁止使用数组索引作为可变列表 key。
- 派生值使用 `computed`，禁止在模板中执行复杂计算。
- 渲染路径禁止执行耗时操作、网络请求或大规模数据转换。
- 异步生命周期必须处理失败态和组件卸载后的状态更新。
- 公共组件不得依赖页面路由和业务 Store。
- 复杂组件优先拆分为“容器组件 + 展示组件”。
- 不使用隐式 `v-html`；确需使用时必须经过可信白名单清洗并完成安全评审。
- 所有交互元素必须可键盘访问，并具备必要标签和 `aria-*` 属性。

## 10. UnoCSS 与样式规范

样式优先级：

1. UnoCSS 原子类和 shortcuts。
2. Vue SFC `<style scoped>` 处理复杂局部视觉。
3. `styles/tokens.css` 设计令牌。

强制规则：

- 禁止内联 `style`。
- 禁止在组件中硬编码颜色值。
- UnoCSS 颜色只能使用 `brand / ink / muted / surface / line` 或设计令牌变量。
- 间距遵循 8px 体系：`2 = 8px`、`4 = 16px`、`6 = 24px`。
- 跨页面重复的原子类组合应提升为 `uno.config.ts` shortcuts。
- 组件私有样式必须使用 `scoped`。
- 禁止通过全局选择器修改第三方或其他模块内部样式。
- 类名应表达布局或语义，不使用 `.box1`、`.left2` 等无语义命名。
- 响应式断点必须保持一致，不在单页面随意增加新断点。

## 11. 安全边界

- 禁止在前端硬编码密钥、token、数据库地址或内部管理接口。
- 禁止把敏感数据写入 `localStorage`、`sessionStorage` 或 URL。
- 认证 cookie 必须由后端控制；前端不得尝试读取 HttpOnly 会话 cookie。
- 前端表单校验只改善体验，不能代替后端校验。
- 任何 `v-html`、富文本渲染、文件下载和外部跳转都必须做安全校验。
- 外部链接使用明确的 `rel="noopener noreferrer"`。
- 禁止把后端异常堆栈、请求 Cookie 或完整敏感请求体直接展示和记录。

## 12. 测试与验证

提交前必须按改动范围执行：

```powershell
npm run type-check
npm run test:unit -- --run
npm run build
```

涉及真实联调时还必须执行：

```powershell
pwsh ../scripts/e2e.ps1
```

规则：

- 纯函数和配置转换优先补单元测试。
- Store、Hook 的关键状态转换必须有测试。
- 页面关键流程使用 Playwright 覆盖。
- 认证、CSRF、错误态、空态、跨书隔离等流程必须真实联调。
- 不得用 Mock 通过替代提测前真实联调。
- 接口字段不一致时以 OpenAPI 为准修正，不得靠前端临时兼容字段。

## 13. 前端 MR 检查清单

- [ ] 页面/组件/Hook/Service/Model 放置层级正确。
- [ ] 没有页面间内部导入和反向依赖。
- [ ] 没有 `any`、内联样式或硬编码颜色。
- [ ] API 调用只存在于 Service 封装中。
- [ ] 页面配置、常量和私有工具已在模块内收口。
- [ ] 列表 key、空态、错误态和加载态完整。
- [ ] 无敏感信息进入 localStorage、日志或 URL。
- [ ] `type-check`、单测和构建通过。
- [ ] 涉及接口时已对照 OpenAPI 并完成真实联调。

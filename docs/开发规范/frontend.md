# 前端工程规范

| 项目     | 内容                                                    |
| -------- | ------------------------------------------------------- |
| 技术栈   | Vue 3 + TypeScript + Vite + Pinia + Vue Router + UnoCSS |
| 编辑器   | TipTap 3 + `zx-canonical` 文档模型                       |
| 离线存储 | IndexedDB（`idb`），版本化 schema                       |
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
- 禁止提交 `dist/`、测试报告、Playwright 临时产物、浏览器存储导出物和本地环境文件。
- 禁止修改框架自动生成且无需维护的文件。
- 新增运行依赖前必须说明必要性；能用浏览器 API 或现有依赖解决时不得新增包。
- 编辑器只允许阶段 A 约定的 TipTap 节点和标记；不得为了局部效果偷偷扩大 schema。
- 离线能力必须通过 `idb` 的版本化数据库和事务实现，禁止直接用未封装的 `indexedDB` 散落读写。

## 2. 目录结构

```text
frontend/src/
├── app/
│   ├── main.ts
│   ├── App.vue
│   ├── router/
│   │   ├── index.ts
│   │   └── guard.ts
│   └── layouts/
│       ├── WorkspaceLayout.vue
│       └── navigation.ts
├── features/
│   ├── auth/
│   │   ├── api.ts
│   │   ├── device.ts
│   │   ├── store.ts
│   │   ├── types.ts
│   │   ├── views/
│   │   └── __tests__/
│   ├── books/
│   │   ├── api.ts
│   │   ├── chapterApi.ts
│   │   ├── outlineApi.ts
│   │   ├── store.ts
│   │   ├── types.ts
│   │   └── views/
│   ├── editor/
│   │   ├── autosave.ts
│   │   ├── canonical.ts
│   │   ├── conflict.ts
│   │   ├── views/
│   │   └── __tests__/
│   ├── outline/views/
│   ├── offline/
│   │   ├── api.ts
│   │   ├── db.ts
│   │   ├── download.ts
│   │   ├── sync.ts
│   │   ├── types.ts
│   │   ├── views/
│   │   └── __tests__/
│   ├── backup/
│   │   ├── api.ts
│   │   ├── types.ts
│   │   └── views/
│   ├── timeline/views/
│   └── ai/views/
└── shared/
    ├── api/
    │   ├── http.ts
    │   └── errors.ts
    ├── constants/
    │   ├── routes.ts
    │   └── storage.ts
    ├── styles/tokens.css
    └── utils/
```

| 目录                  | 职责                                             | 禁止事项                                 |
| --------------------- | ------------------------------------------------ | ---------------------------------------- |
| `app/`                | 应用入口、路由表、守卫、应用壳和导航             | 不承载具体领域业务规则                   |
| `features/{domain}/`  | 一个业务领域的接口、类型、状态、页面和纯领域逻辑 | 不放置其他领域的实现                     |
| `features/*/views/`   | 路由页面和页面私有交互                           | 不被其他 feature 导入                    |
| `shared/api/`         | HTTP 传输、CSRF、幂等键、错误 envelope           | 不包含具体领域接口                       |
| `shared/constants/`   | 路由名、存储键等跨 feature 稳定常量              | 不放业务请求函数或可变状态               |
| `shared/styles/`      | 设计令牌和全局基础样式                           | 不放组件私有样式                         |
| `shared/utils/`       | 无副作用、可独立测试的工具                       | 不访问 Pinia、路由或后端                 |

`offline` 是前端产品名称，对应后端 `sync` 领域。新增页面时，优先在已有领域内扩展；只有形成独立业务边界时才新建 feature。

禁止重新建立旧的 `src/pages`、`src/stores`、`src/models`、`src/services`、`src/hooks`、`src/typings`、`src/router`、`src/styles`、`src/components` 或 `src/api` 目录。

## 3. 依赖方向

允许的依赖方向：

```text
app  ->  features  ->  shared
```

强制规则：

- `app` 是应用装配层，可以导入 feature 的公开入口和 `views/`，负责路由、布局和启动。
- `features` 可以依赖 `shared`，不得导入 `app`。
- `shared` 不得依赖 `app` 或 `features`。
- feature 之间只能通过稳定入口协作：根级 `api.ts / store.ts / types.ts`，以及明确作为跨领域能力的模块（当前为 `offline/db.ts`、`offline/sync.ts`）。
- 禁止跨 feature 导入 `views/`、`__tests__/` 或私有辅助文件。
- 路由名统一放在 `shared/constants/routes.ts`；feature 不得引用 `app/router`。
- 认证会话摘要只放 `features/auth/store.ts`；书库共享状态只放 `features/books/store.ts`。

允许：

```ts
// features/editor/views/EditorView.vue
import { chapterApi } from '@/features/books/chapterApi'
import { ROUTE_NAMES } from '@/shared/constants/routes'
```

禁止：

```ts
// features/books/views/LibraryView.vue
import { ROUTE_NAMES } from '@/app/router/names'
```

禁止：

```ts
// features/editor/views/EditorView.vue
import { internalHelper } from '@/features/offline/views/private-helper'
```

## 4. Feature 模块规范

feature 根目录按职责平铺文件，页面统一放 `views/`：

```text
features/{domain}/
├── api.ts              # 该领域的 HTTP 封装
├── store.ts            # 跨页面共享的 Pinia 状态，可选
├── types.ts            # 该领域的 DTO 与视图类型，可选
├── <domain-logic>.ts   # 可独立测试的纯领域逻辑，可选
├── views/
│   └── XxxView.vue
└── __tests__/
```

规则：

- 路由页面必须命名为 `XxxView.vue`，由 `app/router/index.ts` 懒加载。
- 接口封装、Store、类型和领域逻辑优先放在所属 feature 根目录，不建立“万能公共层”。
- 页面私有组件放在对应 `views/` 或 feature 内的明确子目录；跨 feature 复用前先确认确实出现第二个使用方。
- 新增页面必须在所属 feature 内创建 View，并在 `app/router/index.ts` 注册路由；路由路径保持产品既有约定。
- 页面不得成为超过约 300 行且混合 API、状态机、渲染和持久化的单体组件；编辑器等复杂页面应把纯逻辑拆到根级模块。
- feature 不得隐式共享可变单例；跨页面共享状态必须进入 Pinia Store。
- 页面内部文件使用相对路径，跨目录引用使用 `@/*` 别名。

## 5. 命名规范

- feature 目录：小写 kebab-case，例如 `books`、`editor`、`offline`。
- 页面组件：PascalCase + `View` 后缀，例如 `LibraryView.vue`、`EditorView.vue`。
- 普通组件：PascalCase，例如 `BookCard.vue`。
- API 模块：`api.ts`、`chapterApi.ts`、`outlineApi.ts`。
- Store：`store.ts`，Store ID 使用领域名，例如 `defineStore('books', ...)`。
- 类型文件：`types.ts`；共享错误类型放 `shared/api/errors.ts`。
- 函数和变量：`camelCase`；类型和接口：PascalCase；常量：`UPPER_SNAKE_CASE`。
- 布尔变量：使用 `is / has / can / should` 前缀。
- 禁止无意义缩写和拼音命名。

## 6. TypeScript 规范

- `strict` 相关配置不得关闭，不得通过修改 tsconfig 规避错误。
- 禁止 `any`；未知外部数据使用 `unknown` 并显式收窄。
- 组件 Props、Emits 必须使用 `interface`。
- 与后端契约对应的 DTO 类型必须放所属 feature 的 `types.ts`，不得散落在页面中。
- 仅页面内部使用的视图类型可以留在对应 View 或 feature 私有模块，但不得伪装成共享契约。
- 类型导入使用 `import type`。
- 禁止无理由使用非空断言 `!`、双重类型断言和 `@ts-ignore`。
- 必须处理可能为空的响应字段、数组索引和路由参数。
- 禁止把后端 DTO 直接当作页面视图模型长期使用；派生字段通过 `computed` 或映射函数生成。
- 代码注释使用中文，只解释原因和约束，不复述代码做了什么。

## 7. API 调用与错误处理

统一调用链：

```text
view / component
  -> feature api（或 feature store）
  -> shared/api/http
  -> /api/v1
```

强制规则：

- 只有 `shared/api/http.ts` 可以使用底层 `fetch`；页面和领域模块禁止直接调用 `fetch`。
- 请求必须返回明确类型，禁止使用未收窄的 `unknown` 作为页面状态。
- 写操作必须由统一 HTTP 客户端附带 CSRF Header，页面不得自行拼接 token。
- 写操作默认自动生成 `Idempotency-Key`；需要重试同一业务动作时必须复用同一个显式键，不得每次重试都换新键。
- 后端错误必须通过 `ApiError` / `NetworkError` 统一承载；页面只负责把错误语义映射为可读提示。
- 不得根据 HTTP 状态在多个页面重复实现同一套错误解析。
- 超时、重试、取消和并发策略出现第二次复用时必须上移到公共层或所属 feature。
- 请求参数必须来自类型化对象，禁止散落字符串拼接。

允许：

```ts
const books = await booksApi.list()
```

禁止：

```ts
const response = await fetch('/api/v1/books')
```

## 8. 状态管理边界

| 状态类型                         | 放置位置                                      |
| -------------------------------- | --------------------------------------------- |
| 路由可表达的状态                 | URL、路由参数、query                          |
| 单页面临时输入、开关、加载态     | 对应 View 或局部组件的 `ref`                  |
| 多个页面共享的领域状态           | 所属 feature 的 `store.ts`                    |
| 认证会话摘要与离线登录标记       | `features/auth/store.ts`                      |
| 服务端数据缓存                   | 所属 feature Store 或离线数据库；明确失效策略 |
| 离线书籍、正文、大纲和待同步队列 | `features/offline/db.ts` 的 IndexedDB         |
| 跨 feature 稳定常量              | `shared/constants/`                           |
| 环境配置                         | `import.meta.env.VITE_*`                      |

规则：

- 不得把路由状态复制到 Pinia 后长期双写。
- 不得从组件直接修改其他 Store 的内部状态；只调用公开 Action。
- Store 内只暴露明确的 Action，不暴露可绕过规则的写入口。
- 页面卸载后清理定时器、事件监听、轮询和未完成的订阅。
- `watch` 必须有明确触发条件和清理逻辑，禁止用 watch 隐式修复数据流设计问题。
- 只有非敏感、可重建的界面偏好可以写入 `localStorage`；认证 Cookie、口令和正文不得写入。

编辑器状态必须明确区分 `dirty / saving / saved / offline-saved / error / conflict`，不得用单个布尔值混合表达。

## 9. 编辑器和 canonical 规范

- TipTap schema 只允许：段落、标题、引用、代码块、粗体、斜体、删除线、行内代码、无序列表和分隔线。
- 必须关闭有序列表、链接、表格等阶段 A 未支持节点；不得在客户端静默降级后再覆盖服务端内容。
- 正文持久化唯一格式为 `zx-canonical`，不得绕过 `canonical.ts` 直接保存 HTML 或 TipTap JSON。
- 用户输入停止 1 秒后自动保存，连续输入最多 30 秒保存一次；切换章节、显式保存、首次保存和恢复操作必须立即落盘。
- 普通自动保存的快照生成频率由服务端 `RevisionPolicy` 控制，前端不得自行伪造版本号或快照。
- 程序化 `setContent` 必须抑制 TipTap update；载入正文时不得触发自动保存，也不得把空文档误判为用户修改。
- 正文与 baseline 一致时不得进入 `dirty`；首次载入、章节切换和离线恢复都要保持这一语义。
- 冲突时不得自动覆盖。必须同时保留本地文档、服务端当前文档和共同基线，并向用户提供“保留本地、采用服务端、手工合并”三种处理。
- 字数只用于界面提示；真实字数以服务端按 canonical 文本重算的结果为准。

## 10. 离线与同步规范

- IndexedDB schema 必须版本化；升级时必须保留已有书籍、正文、大纲和待同步操作，不得以清库代替迁移。
- 下载离线书时必须先取得清单，再写入书籍、章节、正文、大纲和元数据；所有事务提交且校验通过后才能标记“可离线”。
- 下载前必须检查 `navigator.storage.estimate()`，单书上限 1GB，并预留至少 20% 空间；不足时阻止下载并说明原因。
- 离线清单本轮只承诺书籍、章节、正文和大纲；实体、事件、规则、伏笔和附件必须写入 `omissions`，界面不得暗示这些能力已可离线使用。
- 必须明确提示本地离线数据未加密，不得把 IndexedDB 当作安全存储。
- pull 必须先落盘数据和版本，再推进本地游标；不得出现游标已前进但正文未保存的状态。
- push 必须按操作逐条处理并消费完整回执；成功、冲突、拒绝都要清除对应待同步项，未处理冲突要持久化。
- 冲突不得自动合并或覆盖；冲突副本在刷新、重新登录和重试后仍必须可见。
- 网络恢复后先拉取服务端变化，再推送本地待同步操作；不得用离线缓存推测服务端最新版本。

## 11. 备份与恢复规范

- 备份口令只在当前提交和请求内使用，禁止写入 Pinia、localStorage、IndexedDB 或日志。
- 恢复必须先完成格式、口令、完整性和兼容性校验，再导入隔离工作区副本。
- 切换工作区必须在作者确认预览后执行；失败时只清理暂存副本，不得破坏原工作区。
- 界面必须标注当前加密参数为“候选参数，待安全评审”，不得宣传为已完成安全认证。
- 备份邮件端点未配置 SMTP 时会返回依赖失败；前端必须展示可理解提示，不得伪报成功。
- `.zxb` 文件选择、大小检查和错误提示必须在真实 API 下联调。

## 12. Vue 与样式规范

- 组件必须声明清晰的 Props 和 Emits 接口。
- 列表渲染必须提供稳定 `key`，禁止使用数组索引作为可变列表 key。
- 派生值使用 `computed`，禁止在模板中执行复杂计算。
- 渲染路径禁止执行耗时操作、网络请求或大规模数据转换。
- 异步生命周期必须处理失败态和组件卸载后的状态更新。
- 公共组件不得依赖具体页面路由和领域 Store。
- 复杂组件优先拆分为“容器组件 + 展示组件”。
- 不使用隐式 `v-html`；确需使用时必须经过可信白名单清洗并完成安全评审。
- 所有交互元素必须可键盘访问，并具备必要标签和 `aria-*` 属性。

样式优先级：

1. UnoCSS 原子类和 shortcuts。
2. Vue SFC `<style scoped>` 处理复杂局部视觉。
3. `shared/styles/tokens.css` 设计令牌。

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

## 13. 安全边界

- 禁止在前端硬编码密钥、token、数据库地址或内部管理接口。
- 禁止把敏感数据写入 `localStorage`、`sessionStorage`、IndexedDB 或 URL。
- 认证 Cookie 必须由后端控制；前端不得尝试读取 HttpOnly 会话 cookie。
- 前端表单校验只改善体验，不能代替后端校验。
- 任何富文本渲染、文件下载、备份导入和外部跳转都必须做安全校验。
- 外部链接使用明确的 `rel="noopener noreferrer"`。
- 禁止把后端异常堆栈、请求 Cookie、恢复口令或完整敏感请求体直接展示和记录。

## 14. 测试与验证

提交前必须执行：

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

- canonical 与 TipTap 双向映射、自动保存状态机、IndexedDB 迁移、游标落盘顺序和冲突合并必须有单元测试。
- Store、API 适配层和关键状态转换必须有测试；纯函数优先于组件快照。
- 页面关键流程使用 Playwright 覆盖；认证、CSRF、错误态、空态、跨书隔离必须真实联调。
- 阶段 A 至少覆盖：创建书籍/章节、自动保存和刷新恢复、双标签冲突、离线下载与恢复同步、备份恢复和工作区切换。
- 不得用 Mock 通过替代提测前真实联调。
- 接口字段不一致时以 `docs/api/openapi.yaml` 为准修正，不得靠前端临时兼容字段。
- 300 章性能验收默认跳过，需显式设置 `E2E_PERFORMANCE=1` 后执行。

## 15. 前端 MR 检查清单

- [ ] 新文件放在 `app / features / shared` 的正确层级，没有重新建立旧目录。
- [ ] feature 没有反向依赖 `app`，共享能力没有反向依赖 feature。
- [ ] 没有跨 feature 导入 `views/`、测试或私有实现。
- [ ] 路由名来自 `shared/constants/routes.ts`。
- [ ] API 调用只经过 `shared/api/http` 和 feature API 封装。
- [ ] 写操作具有 CSRF 和可复用幂等键语义。
- [ ] 没有 `any`、内联样式或硬编码颜色。
- [ ] 编辑器没有绕过 canonical，程序化载入不会触发自动保存。
- [ ] 离线写入、游标推进和冲突持久化符合事务顺序。
- [ ] 列表 key、空态、错误态和加载态完整。
- [ ] 无敏感信息进入 localStorage、IndexedDB、日志或 URL。
- [ ] `type-check`、单测、构建和必要 E2E 通过。
- [ ] 涉及接口时已对照 OpenAPI 并完成真实联调。

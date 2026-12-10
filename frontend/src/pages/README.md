# 页面模块规范

上级规范见 [`docs/开发规范/frontend.md`](../../../docs/开发规范/frontend.md)。

每个路由页面使用独立目录：

```text
pages/
└── {module}/
    ├── index.vue              # 页面入口，只负责页面编排
    ├── components/            # 页面私有组件
    ├── api/                   # 页面独占接口，可选
    ├── hooks/                 # 页面私有组合式逻辑，可选
    └── config/
        ├── index.ts           # 配置统一出口
        ├── form.ts            # 表单配置，可选
        ├── list.ts            # 列表配置，可选
        ├── search.ts          # 搜索表单配置，可选
        ├── constants.ts       # 页面文案与常量
        └── utils.ts           # 页面私有工具
```

## 约束

- 页面入口统一命名为 `index.vue`，路由直接指向该文件。
- 页面私有组件、Hook、配置和工具不得放到全局目录。
- 页面独占接口放在本模块 `api/`；跨页面领域接口保留在 `services/`。
- 页面模块不得导入其他页面模块的内部文件。
- 通用布局优先使用 UnoCSS 原子类；复杂局部视觉使用 Vue SFC 局部样式。
- 跨页面复用后再上移到 `components/`、`hooks/`、`services/`、`typings/` 或 `utils/`。

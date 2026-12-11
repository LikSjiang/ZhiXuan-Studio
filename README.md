# 知玄创作工作台

私有、自托管、单作者、多书籍的写作工作台。需求与技术决策见 `docs/`，接口契约以 `docs/api/openapi.yaml` 为唯一来源。

## 目录

| 路径                    | 说明                                                                                    |
| ----------------------- | --------------------------------------------------------------------------------------- |
| `backend/`              | Spring Boot 4.2 + Java 21 模块化单体，Maven 多模块 `common / api / core / as / runtime` |
| `backend/README.md`     | 后端模块职责、依赖方向、类放置规则与常用命令                                            |
| `frontend/`             | Vue 3 + TypeScript + Vite + Pinia + UnoCSS 前端，Playwright 端到端测试                  |
| `docs/开发规范/`        | 前后端工程规范、依赖边界、接口协作和 MR 门禁                                            |
| `docs/api/openapi.yaml` | API 契约（OpenAPI 3.1）                                                                 |
| `docs/技术方案/`        | 技术实施方案                                                                            |
| `docs/原型/`            | 高保真可点击原型                                                                        |
| `scripts/`              | 初始化数据库、启动前后端、运行端到端测试                                                |

## 环境

- JDK 21、Node.js 24、PostgreSQL 16+（本机已验证 18）
- 不依赖 Docker；测试直接使用本机 PostgreSQL 的独立库 `zhixuan_test`

## 首次初始化

```powershell
# 1) 建库 zhixuan / zhixuan_test 与应用账号
pwsh ./scripts/init-db.ps1 -AdminPassword <postgres 管理员口令>

# 2) 生成本地配置并填写数据库口令与初始作者口令
Copy-Item ./backend/config/local.example.yaml ./backend/config/local.yaml

# 3) 启动后端（http://127.0.0.1:8080，Swagger UI 在 /swagger-ui/index.html）
pwsh ./scripts/dev-backend.ps1

# 4) 另开终端启动前端（http://127.0.0.1:5173，/api 自动代理到后端）
pwsh ./scripts/dev-frontend.ps1
```

## 阶段 A 已实现

- 认证：Argon2id 登录、HttpOnly 会话 cookie、CSRF 双提交、设备撤销、失败限速；当前会话保存在服务端内存中，重启即失效。
- 书库与正文：书籍详情/简介/归档、章节 CRUD、TipTap 富文本、1 秒防抖自动保存、历史版本、pin、恢复、删除预览与 30 天回收站。
- 结构保护：整数章节顺序、事务内乐观锁、统一 `Idempotency-Key` 重放；版本冲突返回 `409 VERSION_CONFLICT`，绝不自动覆盖。
- 大纲：树形节点 CRUD、父子循环校验，并与书籍时间线修订联动。
- 离线同步：离线清单、IndexedDB 整书下载与校验、pull/push、逐操作回执、冲突副本保留；前端“离线”对应后端 `sync` 模块。
- 备份恢复：工作区一致性快照、候选 Argon2id + AES-256-GCM 分块加密包、隔离恢复副本、显式切换预览；原工作区永久保留。
- 维护任务：未 pin 历史版本与回收站 30 天保留，runtime 每小时清理过期数据。

当前边界：封面/附件、SMTP 实际投递、多实例会话、时间线事件、规则、伏笔和 AI 能力尚未接入。备份加密参数仍是候选方案，生产启用前必须完成安全评审与恢复演练。

口令恢复：停服务后在 `backend/` 执行 `java -jar studio-runtime/target/studio-0.0.1-SNAPSHOT.jar --reset-password=author`。

## 测试

```powershell
# 后端测试（真实 PostgreSQL：认证、正文、幂等、同步、备份恢复、Flyway V1→V4）
cd ./backend; ./mvnw.cmd clean test

# 前端类型检查与构建
cd ./frontend; npm run build

# 前端单元测试
cd ./frontend; npm run test:unit -- --run

# 端到端测试（自动拉起 e2e 后端 + Playwright 真实浏览器）
pwsh ./scripts/e2e.ps1

# 300 章性能验收（按需运行）
$env:E2E_PERFORMANCE = '1'; pwsh ./scripts/e2e.ps1 -TestPath performance.spec.ts; Remove-Item Env:E2E_PERFORMANCE
```

端到端用例覆盖：认证与会话、设备撤销、创建书籍与章节、自动保存刷新恢复、双标签冲突处理、离线下载与断网同步、加密备份与错误口令恢复、隔离副本切换；性能用例验证 300 章书籍列表、书籍详情和按需正文加载均在 2 秒内。

## 技术约束

- Spring Boot 4 使用 Jackson 3（`tools.jackson.*`），接口 DTO 直接使用 record
- Argon2id 依赖 `spring-security-crypto` + `bcprov-jdk18on`，未引入 Spring Security 过滤链
- 会话当前为进程内存储：重启即失效（安全兜底），多实例前替换为加密的 PostgreSQL 会话表

## 配置项

| 变量                                          | 默认                    | 说明                                                   |
| --------------------------------------------- | ----------------------- | ------------------------------------------------------ |
| `ZX_PORT`                                     | `8080`                  | 后端端口                                               |
| `ZX_BIND_ADDRESS`                             | `127.0.0.1`             | 默认仅本机监听                                         |
| `ZX_DB_URL` / `ZX_DB_USER` / `ZX_DB_PASSWORD` | 见 `application.yaml`   | 数据库连接                                             |
| `ZX_SECURE_COOKIES`                           | `false`                 | 生产必须为 `true`，并经 HTTPS 反向代理                 |
| `ZX_AUTHOR_USERNAME` / `ZX_AUTHOR_PASSWORD`   | `author` / 空           | 首次启动初始化作者账号；生产不建议长期保留环境变量明文 |
| `ZX_BACKUP_ENABLED`                           | `false`                 | 启用加密备份与恢复；开发/测试需显式设为 `true`         |
| `ZX_BACKUP_DIR`                               | `./data/backups`        | 加密备份包本地存储目录                                 |
| `ZX_BACKUP_SMTP_ENABLED`                      | `false`                 | 是否允许发起备份邮件投递；阶段 A 未接入实际 SMTP       |
| `VITE_BACKEND_URL`                            | `http://127.0.0.1:8080` | 前端开发代理目标                                       |

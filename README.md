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

## 登录会话骨架（已实现）

- `POST /api/v1/auth/login`：Argon2id 校验，下发 `zx_session`（HttpOnly、SameSite=Strict）与 `csrf_token` cookie；失败不区分用户名/密码，按来源限速 5 次 / 15 分钟
- `GET /api/v1/auth/session`：返回作者与滑动过期时间（7 天滑动、30 天绝对）
- `GET /api/v1/auth/devices`、`DELETE /api/v1/auth/devices/{deviceId}`：按设备查看与撤销，撤销即时失效
- `POST /api/v1/auth/logout`：清除会话与 cookie
- 所有写操作必须携带 `X-CSRF-Token`，与 `csrf_token` cookie 双提交一致，否则 `403 CSRF_TOKEN_MISMATCH`
- `GET /api/v1/books`、`POST /api/v1/books`、`GET /api/v1/books/{bookId}`：书籍隔离骨架；跨工作区或不存在统一 `404 NOT_FOUND`
- 口令恢复：停服务后在 `backend/` 执行 `java -jar studio-runtime/target/studio-0.0.1-SNAPSHOT.jar --reset-password=author`

当前会话保存在服务端内存中（重启即失效，安全兜底）；多实例部署前需替换为加密的 PostgreSQL 会话表。

## 测试

```powershell
# 后端集成测试（真实 PostgreSQL，覆盖登录/会话/CSRF/设备撤销/限速/书籍隔离）
cd ./backend; ./mvnw.cmd clean test

# 前端类型检查与构建
cd ./frontend; npm run build

# 端到端测试（自动拉起 e2e 后端 + Playwright 真实浏览器）
pwsh ./scripts/e2e.ps1
```

端到端用例覆盖：未登录 401、错误口令、cookie 属性、CSRF 缺失 403 与带齐成功、跨书 404、设备撤销后会话失效、登出、浏览器登录到设备页再退出。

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
| `VITE_BACKEND_URL`                            | `http://127.0.0.1:8080` | 前端开发代理目标                                       |

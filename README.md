# 知玄创作工作台

私有、自托管、单作者的创作工作台。v2 是唯一工作台，当前接口以 `docs/api/openapi.yaml` 为唯一事实来源，统一使用 `/api/v2` 前缀。

## 目录

| 路径                    | 说明                                                                                    |
| ----------------------- | --------------------------------------------------------------------------------------- |
| `backend/`              | Spring Boot 4.2 + Java 21 模块化单体，Maven 多模块 `common / api / core / as / runtime` |
| `backend/README.md`     | 后端模块职责、依赖方向、类放置规则与常用命令                                            |
| `frontend/`             | Vue 3 + TypeScript + Vite + Pinia + UnoCSS 前端，Playwright 端到端测试                  |
| `docs/开发规范/`        | 前后端工程规范、依赖边界、接口协作和 MR 门禁                                            |
| `docs/api/openapi.yaml` | 当前唯一 API 契约（OpenAPI 3.1，`/api/v2`）                                               |
| `docs/api/README.md`    | 契约状态、变更记录与使用规则                                                              |
| `docs/技术方案/`        | 技术实施方案                                                                            |
| `docs/部署/`            | 生产 Compose、HTTPS、备份与恢复手册                                                      |
| `docs/验收/`            | v2 全量验收结果、响应式证据与 v1 退场结论                                                 |
| `docs/原型/`            | 高保真可点击原型                                                                        |
| `deploy/`               | 生产 Compose、Caddyfile、环境变量示例与运行数据目录                                     |
| `scripts/`              | 初始化数据库、启动前后端、端到端测试、生产备份与恢复                                    |

## 环境

- JDK 21、Node.js 24、PostgreSQL 16+（本机 Docker 已验证 16.16）
- 本地开发与测试不依赖 Docker，测试直接使用本机 PostgreSQL 的独立库 `zhixuan_test`
- 生产部署使用 Docker Compose + PostgreSQL 16 + Caddy HTTPS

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

## 登录会话与 v2 工作台 API（已实现）

- `POST /api/v2/auth/login`：Argon2id 校验，下发 `zx_session`（HttpOnly、SameSite=Strict）与 `csrf_token` cookie；失败不区分用户名/密码，按来源限速 5 次 / 15 分钟
- `GET /api/v2/auth/session`：返回作者与滑动过期时间（7 天滑动、30 天绝对）
- `GET /api/v2/auth/devices`、`DELETE /api/v2/auth/devices/{deviceId}`：按设备查看与撤销，撤销即时失效
- `POST /api/v2/auth/logout`：清除会话与 cookie
- 所有写操作必须携带 `X-CSRF-Token`，与 `csrf_token` cookie 双提交一致，否则 `403 CSRF_TOKEN_MISMATCH`
- `GET/POST /api/v2/projects`、`GET/PATCH/DELETE /api/v2/projects/{projectId}`：v2 作品列表、创建、元数据、软归档
- `GET/PUT /api/v2/projects/{projectId}/document`：JSONB 工作台文档读取与 `baseRevision` 乐观锁保存
- v2 写操作要求 `X-CSRF-Token` 与 `Idempotency-Key`；跨工作区访问统一 `404 NOT_FOUND`
- 口令恢复：停服务后在 `backend/` 执行 `java -jar studio-runtime/target/studio-0.0.1-SNAPSHOT.jar --reset-password=author`

会话持久化在 PostgreSQL `auth_session` 表中，数据库只保存 token 的 SHA-256 哈希；服务重启后会话仍有效，登出和设备撤销会立即删除对应会话。

## v2 前端工作台（已实现）

- `/projects`：作品列表、新建作品、进入工作台
- `/workspace/:projectId/:section`：三栏工作台壳层
- `/settings/devices`：v2 登录设备管理
- 总纲页已接入自动保存：800ms 防抖、单保存串行、失败重试状态
- 世界观、修炼体系、人物、势力、地点五个设定库模块已接入统一文档、自动保存、查询筛选和关联编辑
- 世界地图支持多尺度地图树、地点标记拖拽、疆域、路径、量距、纪元和章纲进度迷雾
- 世界地图提供 Three.js 3D 只读漫游：球体/星域盘/宇宙星海、CSS2D 标签、跨图入口和 WebGL 自动回退
- 大纲支持卷 → 篇 → 章纲排序，并联通人物、地点、视角人物与伏笔引用
- 伏笔库支持埋设、推进、计划/实际回收、超期提示；时间线支持纪元、发生/揭示章节和关联实体
- 一致性检查由服务端计算引用、专名、境界、时间线、伏笔、地理、角色出场与势力孤岛问题，并提供规则开关与阈值
- 数据保护支持服务端快照创建/恢复、JSON 备份导出/预览/导入新作品、Markdown/CSV 导出和单章开章包
- 势力复用人物、地点与地图疆域数据；地点复用势力、地图标记、纪元和章纲引用
- 版本冲突弹窗会保留浏览器冲突草稿，并支持下载草稿或重新加载服务器版本
- v2 前端请求使用 `/api/v2`，写操作自动发送完整 CSRF Cookie 与 `Idempotency-Key`

## 生产自托管

生产拓扑为 Caddy + Vue 静态文件 + Spring Boot + PostgreSQL 16，只暴露 80/443；数据库和后端仅在 Compose 内网可达。

```powershell
Copy-Item ./deploy/.env.example ./deploy/.env
# 编辑 deploy/.env：域名、数据库口令、作者初始口令
docker compose --env-file ./deploy/.env -f ./deploy/docker-compose.prod.yml build --pull
docker compose --env-file ./deploy/.env -f ./deploy/docker-compose.prod.yml up -d
```

完整步骤、首次登录、Caddy 证书、每日备份、恢复演练和应用回滚见：
[`docs/部署/自托管部署与恢复.md`](docs/部署/自托管部署与恢复.md)。

当前 v2 技术验收结果见 [`docs/验收/v2全量验收报告.md`](docs/验收/v2全量验收报告.md)。

## 测试

```powershell
# 后端集成测试（真实 PostgreSQL，覆盖持久会话、CSRF、幂等、作品/文档乐观锁、设备撤销、限速与书籍隔离）
cd ./backend; ./mvnw.cmd clean test

# 前端类型检查与构建
cd ./frontend; npm run build

# 端到端测试（自动拉起 e2e 后端 + Playwright 真实浏览器）
pwsh ./scripts/e2e.ps1

# v2 全量验收（调用当前已启动的本地前后端）
$env:ZX_AUTHOR_PASSWORD = '<本地作者口令>'
pwsh ./scripts/acceptance.ps1
```

端到端用例覆盖：未登录 401、错误口令、cookie 属性、CSRF 缺失 403 与带齐成功、跨书 404、设备撤销后会话失效、登出、浏览器登录到设备页再退出，以及 v2 项目、设定库、地图标记、大纲章纲关联、伏笔/时间线检查串联、快照与 JSON 导出导入和版本冲突草稿。v2 后端集成测试额外覆盖作品创建、文档保存、版本冲突、幂等重放、归档拒绝写入、文档结构校验、一致性检查、快照恢复、JSON 导入导出与开章包。

## 技术约束

- Spring Boot 4 使用 Jackson 3（`tools.jackson.*`），接口 DTO 直接使用 record
- Argon2id 依赖 `spring-security-crypto` + `bcprov-jdk18on`，未引入 Spring Security 过滤链
- 会话持久化在 PostgreSQL：服务端只保存 token/CSRF 哈希，滑动续期最多每 5 分钟写一次数据库

## 配置项

| 变量                                          | 默认                    | 说明                                                   |
| --------------------------------------------- | ----------------------- | ------------------------------------------------------ |
| `ZX_PORT`                                     | `8080`                  | 后端端口                                               |
| `ZX_BIND_ADDRESS`                             | `127.0.0.1`             | 默认仅本机监听                                         |
| `ZX_DB_URL` / `ZX_DB_USER` / `ZX_DB_PASSWORD` | 见 `application.yaml`   | 数据库连接                                             |
| `ZX_SECURE_COOKIES`                           | `false`                 | 生产必须为 `true`，并经 HTTPS 反向代理                 |
| `ZX_AUTHOR_USERNAME` / `ZX_AUTHOR_PASSWORD`   | `author` / 空           | 首次启动初始化作者账号；生产不建议长期保留环境变量明文 |
| `VITE_BACKEND_URL`                            | `http://127.0.0.1:8080` | 前端开发代理目标                                       |
| `VITE_API_V2_BASE`                            | `/api/v2`               | v2 API 基础路径                                        |

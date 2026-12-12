# 后端架构

后端是 Spring Boot 4.2 / Java 21 的**模块化单体**。技术栈保持 `JdbcClient + Flyway + PostgreSQL`，使用自定义 `AuthFilter` 与 PostgreSQL 持久会话；没有引入 MyBatis-Plus、Mapper XML 或 Quartz。工程规范见 [`docs/开发规范/backend.md`](../docs/开发规范/backend.md)。

## 模块与职责

| 模块             | 职责                                                     | 允许依赖的内部模块                                        |
| ---------------- | -------------------------------------------------------- | --------------------------------------------------------- |
| `studio-common`  | 统一错误码、`ApiException`、`ErrorEnvelope`              | 无                                                        |
| `studio-api`     | 领域模型、请求/响应 DTO、Repository 接口、Service 接口   | `studio-common`                                           |
| `studio-core`    | Service 实现、JDBC Repository、会话/限速/口令等基础设施  | `studio-api`、`studio-common`                             |
| `studio-as`      | Controller、Filter、全局异常处理、健康检查等 Web 接入    | `studio-core`、`studio-api`、`studio-common`              |
| `studio-runtime` | 启动类、启动 Runner、CLI、配置与 Flyway 资源、可执行打包 | `studio-as`、`studio-core`、`studio-api`、`studio-common` |

依赖方向固定为：

```text
runtime -> as -> core -> api -> common
   |        |       |
   +--------+-------+----> common
```

`studio-core` 不依赖 Servlet；`auth` 不依赖 `book`。工作区生命周期由独立的 `workspace` 领域负责，登录成功后通过 `WorkspaceService` 确保工作区存在。

## 包与类放置规则

按领域先分包，再按层放类：

```text
com.zhixuan.studio.api.<domain>.model       领域模型
com.zhixuan.studio.api.<domain>.dto         对外请求/响应 DTO
com.zhixuan.studio.api.<domain>.repository  仓储接口
com.zhixuan.studio.api.<domain>.service     Service 接口

com.zhixuan.studio.core.<domain>            Service 实现与 JDBC 仓储
com.zhixuan.studio.as.<domain>              Controller、Filter 等 Web 接入
com.zhixuan.studio.runtime.<area>           启动、CLI、Runner
```

当前领域：

- `auth`：作者账号、登录编排、PostgreSQL 持久会话、CSRF、设备撤销、失败限速
- `workbench`：v2 作品元数据、JSONB 文档、乐观锁、幂等命令
- `book`：书籍列表、新建、详情与工作区隔离
- `workspace`：工作区查询与首次创建

放置规则：

- 新增业务接口时，先放 `studio-api` 的模型/DTO/接口，再在 `studio-core` 实现，最后在 `studio-as` 暴露 HTTP。
- Controller 只做 HTTP 参数、状态码和响应组装；不要直接使用 `JdbcClient` 或 Repository。
- Repository 的 JDBC 实现和 Service 实现只放 `studio-core`。
- 只有 `studio-runtime` 放 `@SpringBootApplication`、`application.yaml`、Flyway 迁移和 CLI。
- 跨领域调用走对方 `studio-api` 的 Service 接口，不直接引用对方的实现类。

## 认证基础设施

- `AuthProperties`、`AuthConfiguration`、`PasswordHasher` 位于 `studio-core.auth`。
- `SessionManager` 负责会话创建、滑动过期、绝对过期、过期删除和设备撤销；会话原文只存在于 Cookie，数据库保存 SHA-256 哈希。
- `LoginRateLimiter` 负责失败窗口与 `RATE_LIMITED`。
- `AuthServiceImpl` 只编排登录、CSRF 校验和结果组装；CSRF 通过提交值与数据库中的 token 哈希比对。
- `AuthFilter` 同时写入 `AuthenticatedUser` 与 `CurrentUser`；业务 Controller 通过 `CurrentUsers.require(request)` 读取当前用户。
- `SessionIssued` 包含原始会话 token、CSRF token、`workspaceId` 和作者信息，仅用于登录响应写 Cookie；普通仓库查询不会返回 token 原文。

## 常用命令

在 `backend/` 目录执行：

```powershell
# 全量构建与测试（需要本机 PostgreSQL 的 zhixuan_test 库）
$env:ZX_DB_USER = 'zhixuan'
$env:ZX_DB_PASSWORD = '<数据库口令>'
.\mvnw.cmd clean test

# 启动开发实例（读取 backend/config/local.yaml）
.\mvnw.cmd -pl studio-runtime -am spring-boot:run '-Dspring-boot.run.profiles=dev'

# 打包可执行 jar
.\mvnw.cmd -DskipTests package
java -jar studio-runtime/target/studio-0.0.1-SNAPSHOT.jar
```

离线口令恢复（先停止服务）：

```powershell
java -jar studio-runtime/target/studio-0.0.1-SNAPSHOT.jar --reset-password=author
```

`studio-runtime` 的 Spring Boot 插件以 `backend/` 为工作目录，因此 `config/local.yaml` 仍通过 `optional:file:./config/local.yaml` 加载。Flyway 迁移位于 `studio-runtime/src/main/resources/db/migration`，打包后随 runtime jar 发布。

## 当前边界

- HTTP API、错误 envelope、OpenAPI 契约和数据库结构未因模块拆分改变。
- 会话已持久化到 `auth_session`；token 和 CSRF 仅保存哈希，滑动续期最多每 5 分钟写一次。
- 当前只提供 `/api/v2` 业务与认证接口；v1 前端路由和旧书库/认证 API 已退场，历史表保留用于回滚。
- `studio-task` 暂不创建；离线同步、备份等定时任务落地后再新增。

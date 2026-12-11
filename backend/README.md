# 后端架构

后端是 Spring Boot 4.2 / Java 21 的**模块化单体**。技术栈保持 `JdbcClient + Flyway + PostgreSQL`，使用自定义 `AuthFilter` 与内存会话；没有引入 MyBatis-Plus、Mapper XML 或 Quartz。工程规范见 [`docs/开发规范/backend.md`](../docs/开发规范/backend.md)。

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

- `auth`：作者账号、登录编排、会话、CSRF、设备撤销、失败限速
- `book`：书籍列表、新建、详情、简介、归档与工作区隔离
- `workspace`：工作区查询与首次创建
- `chapter`：章节顺序、canonical 正文、自动保存、历史版本、回收站
- `outline`：大纲树、父子循环校验与书籍时间线修订
- `sync`：离线清单、pull/push、逐操作回执与冲突记录
- `backup`：工作区快照、加密备份包、隔离恢复与活动工作区切换
- `idempotency`：写请求重放与载荷哈希校验

放置规则：

- 新增业务接口时，先放 `studio-api` 的模型/DTO/接口，再在 `studio-core` 实现，最后在 `studio-as` 暴露 HTTP。
- Controller 只做 HTTP 参数、状态码和响应组装；不要直接使用 `JdbcClient` 或 Repository。
- Repository 的 JDBC 实现和 Service 实现只放 `studio-core`。
- 只有 `studio-runtime` 放 `@SpringBootApplication`、`application.yaml`、Flyway 迁移和 CLI。
- 跨领域调用走对方 `studio-api` 的 Service 接口，不直接引用对方的实现类。
- 正文修改统一经过 `CanonicalDocuments` 校验；客户端字数不可信，由服务端重算。
- 快照策略统一收口在 `RevisionPolicy`，不得在 Controller 或 Repository 内散落判断。
- 结构写入必须使用事务内乐观锁；版本不匹配返回 `409 VERSION_CONFLICT`。

## 认证基础设施

- `AuthProperties`、`AuthConfiguration`、`PasswordHasher` 位于 `studio-core.auth`。
- `SessionManager` 负责会话创建、滑动过期、绝对过期、过期删除和设备撤销。
- `LoginRateLimiter` 负责失败窗口与 `RATE_LIMITED`。
- `AuthServiceImpl` 只编排登录、CSRF 校验和结果组装。
- `AuthFilter` 同时写入 `AuthenticatedUser` 与 `CurrentUser`；业务 Controller 通过 `CurrentUsers.require(request)` 读取当前用户。
- `SessionIssued` 包含 `workspaceId`，登录响应仍保持原 HTTP JSON 契约。

## 常用命令

在 `backend/` 目录执行：

```powershell
# 全量构建与测试（需要本机 PostgreSQL 的 zhixuan_test 库）
$env:ZX_DB_USER = 'zhixuan'
$env:ZX_DB_PASSWORD = '<数据库口令>'
.\mvnw.cmd clean test

# 仅运行阶段 A 集成测试
.\mvnw.cmd -pl studio-runtime -am test -Dtest=StageAFlowTest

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

## 数据库迁移

- `V1`：账号、工作区、书籍、章节与会话前置表结构。
- `V2`：canonical 正文、历史版本、删除预览、回收站、大纲节点与幂等记录；检测到旧 `chapter.content_html` 非空时迁移失败，必须人工处理。
- `V3`：离线同步变更、操作回执、游标与冲突。
- `V4`：备份任务、加密制品与恢复任务。

已发布迁移不得修改；修复必须新增更高版本。Flyway 测试同时验证空库 `V1→V4` 和 V2 对非空旧正文列的保护。

## 备份与维护

- 备份默认关闭，开发/测试显式设置 `ZX_BACKUP_ENABLED=true`；存储目录由 `ZX_BACKUP_DIR` 控制。
- 当前候选参数为 Argon2id 64 MB / 3 次 / 并行 4 / 16 字节盐，AES-256-GCM 4 MiB 分块；生产启用前必须完成安全评审。
- 未配置 SMTP 时备份邮件端点返回 `503 DEPENDENCY_FAILED`，加密包下载不受影响。
- `RetentionScheduler` 在 `studio-runtime` 每小时清理过期未 pin 版本、回收站与过期备份，不创建额外 `studio-task` 模块。

## 当前边界

- HTTP API 与错误 envelope 以 `docs/api/openapi.yaml` 为准；阶段 A 未修改既有契约字段。
- 会话仍为进程内存储，重启即失效；多实例部署前替换为 PostgreSQL 会话表。
- `studio-task` 暂不创建；当前小时级清理由 `studio-runtime` 的 `RetentionScheduler` 承担。
- 封面/附件、SMTP 实际投递、时间线事件、规则、伏笔与 AI 尚未接入。

# 后端工程规范

| 项目     | 内容                                                                    |
| -------- | ----------------------------------------------------------------------- |
| 技术栈   | Spring Boot 4.2 + Java 21 + Maven + JdbcClient + Flyway + PostgreSQL    |
| 架构形态 | 模块化单体                                                              |
| 模块     | `studio-common / studio-api / studio-core / studio-as / studio-runtime` |
| Web      | Spring MVC + 自定义 `AuthFilter`                                        |
| 序列化   | Jackson 3（`tools.jackson.*`）                                          |
| 规范级别 | 必须 / 应当 / 可以 / 禁止                                               |

## 1. 强制技术基线

- 必须使用 Java 21 和 Spring Boot 4.2。
- 必须保持 Maven 多模块结构，不得把全部代码堆进 `studio-runtime`。
- 数据访问必须使用 `JdbcClient`；禁止引入 MyBatis-Plus、Mapper XML、JPA 或重复 ORM。
- 数据库迁移必须使用 Flyway。
- HTTP DTO 必须使用 record；领域模型也优先使用不可变 record。
- 自定义认证必须继续围绕 `AuthFilter + AuthService + SessionManager` 演进，不得绕过现有安全链路直接放行接口。
- 禁止为了快速实现关闭鉴权、CSRF、校验、测试或 Flyway。

## 2. 模块职责

| 模块             | 可以放                                                               | 禁止放                                         |
| ---------------- | -------------------------------------------------------------------- | ---------------------------------------------- |
| `studio-common`  | 通用错误码、异常、错误 envelope、基础通用模型                        | 业务 Service、Controller、JDBC、配置、迁移     |
| `studio-api`     | 领域模型、对外 DTO、Repository 接口、Service 接口、校验注解          | 实现类、Servlet API、JDBC、Spring Boot 启动类  |
| `studio-core`    | Service 实现、JDBC Repository、认证、canonical、同步、备份等基础设施 | Controller、Filter、Flyway、启动类             |
| `studio-as`      | Controller、Filter、全局异常处理、健康检查、Web 参数适配             | JDBC、Repository、数据库迁移、启动类           |
| `studio-runtime` | `@SpringBootApplication`、启动 Runner、CLI、配置、Flyway、可执行打包 | 业务 Service 实现、Controller、JDBC Repository |

允许依赖方向：

```text
studio-runtime
  -> studio-as
  -> studio-core
  -> studio-api
  -> studio-common
```

强制规则：

- 下层不得依赖上层。
- `studio-core` 不得依赖 Servlet、Controller 或 Web Filter。
- `studio-as` 不得直接使用 `JdbcClient` 或 Repository。
- `studio-common` 不得依赖任何业务模块。
- 跨领域调用必须通过对方 `studio-api` 中的 Service 接口，不得引用 `studio-core` 实现类。
- `auth` 与 `book` 不得互相直接依赖；跨领域生命周期由独立 `workspace` 领域编排。
- `chapter` 负责章节、正文、版本、回收站；`outline` 负责大纲树；`sync` 负责离线变更与冲突；`backup` 负责快照、加密包、恢复和切换，不得把这些职责塞回 `book`。
- 通用技术基础设施可以放 `studio-core`，但不得反向包含 Controller、Servlet 或 HTTP DTO 组装逻辑。
- 新增模块必须先经过架构评审，不得因“文件多”随手拆模块。

## 3. 包与类放置

按领域优先、层次其次分包：

```text
com.zhixuan.studio.api.<domain>.model
com.zhixuan.studio.api.<domain>.dto
com.zhixuan.studio.api.<domain>.repository
com.zhixuan.studio.api.<domain>.service

com.zhixuan.studio.core.<domain>
com.zhixuan.studio.as.<domain>
com.zhixuan.studio.runtime.<area>
```

新增业务能力的顺序：

1. 在 `studio-api` 定义领域模型、DTO、Repository 接口和 Service 接口。
2. 在 `studio-core` 实现 Service 与 JDBC Repository。
3. 在 `studio-as` 暴露 HTTP Controller。
4. 在 `studio-runtime` 配置 Bean、迁移或启动装配。
5. 更新 OpenAPI、技术方案和测试。

禁止先在 Controller 中写业务，再逐步下沉。

当前领域及职责：

- `auth`：登录编排、会话、CSRF、设备撤销、失败限速。
- `workspace`：工作区查询、首次创建与活动工作区切换。
- `book`：书籍列表、详情、简介、归档与工作区隔离。
- `chapter`：章节顺序、canonical 正文、自动保存、历史版本、删除预览和回收站。
- `outline`：大纲树、父子循环校验与书籍时间线修订。
- `sync`：离线清单、pull/push、操作回执和冲突记录。
- `backup`：工作区快照、加密备份、隔离恢复和恢复切换预览。
- `idempotency`：写请求重放、请求哈希和响应缓存。

## 4. 分层边界

### 4.1 Controller

Controller 只负责：

- 接收和校验 HTTP 参数。
- 调用 Service 接口。
- 组装状态码和响应 DTO。
- 读取当前用户和工作区身份。
- 处理 HTTP Header、Cookie 和缓存控制。

Controller 禁止：

- 使用 `JdbcClient`、Repository 或手写 SQL。
- 在方法内实现业务状态机、权限规则或多步事务。
- 直接捕获并吞掉业务异常。
- 把 Cookie、token、内部异常消息写入响应或日志。
- 绕过 `CurrentUsers.require(request)` 从请求体或路径接收工作区 ID。

### 4.2 Service

Service 负责：

- 业务规则、权限判断、状态转换和跨 Repository 编排。
- 事务边界。
- 幂等、并发版本和业务错误。
- 对外提供稳定的领域能力。

规则：

- Service 接口放 `studio-api`，实现放 `studio-core`。
- `studio-core` 实现不得暴露给 Controller。
- 跨领域调用只调用接口。
- Service 不得依赖 `HttpServletRequest`、`HttpServletResponse` 或 `CurrentUser` Web 对象。
- 业务异常统一抛 `ApiException`，不得返回混合语义的 `null` 表示失败。
- 公开方法必须明确前置条件、空值和错误码。

### 4.3 Repository

Repository 负责：

- 单一聚合或明确查询边界的持久化。
- 参数化 SQL、结果映射、乐观锁更新和索引友好查询。
- 对 Service 暴露类型化接口。

规则：

- Repository 接口放 `studio-api`，实现放 `studio-core`。
- 禁止使用字符串拼接 SQL。
- 禁止 `SELECT *`；必须显式列出字段。
- 写操作必须考虑事务、并发版本和影响行数。
- 跨工作区访问与不存在统一返回 `404 NOT_FOUND`，避免信息泄露。
- 大查询必须说明分页、索引和上限。
- Repository 不实现业务授权，只执行带条件的查询；业务语义由 Service 决定。

### 4.4 DTO 与领域模型

- 对外 HTTP DTO 使用 `studio-api.<domain>.dto` 下的 record。
- 请求 DTO 必须有 Bean Validation 注解和明确约束。
- 响应 DTO 只包含契约字段，不暴露数据库行、密码哈希、会话 ID 或内部审计字段。
- 领域模型用于跨层业务表达，不得直接等同于数据库表行。
- 禁止在 Controller 层创建匿名 Map 作为稳定 API 响应。

### 4.5 正文、同步与备份领域规则

正文规则：

- `chapter.content_html` 已退役；正文唯一 canonical 存储为 `document.canonical_doc`，历史版本在 `document_revision`。
- 所有正文写入必须经过 `CanonicalDocuments` 校验和规范化；禁止直接信任客户端 JSON、HTML 或字数。
- 字数由服务端按 canonical `plainText` 的 Unicode 非空白字符重新计算，响应中的 `wordCount` 必须来自服务端。
- 章节位置继续使用整数，响应序列化为 `positionKey`；阶段 A 只支持在指定章节后插入，不支持任意重排。
- 自动保存、切换章节、显式保存、首次保存和恢复操作必须遵守 `RevisionPolicy`；普通自动保存的快照频率不得散落到 Controller 或 Repository。
- 所有正文和结构写入必须在事务内使用乐观锁；`baseVersion` 不匹配返回 `409 VERSION_CONFLICT`，不得覆盖较新的服务端或本地内容。

幂等规则：

- 所有受支持的写接口必须接受 `Idempotency-Key`，并按工作区隔离保存请求哈希、状态码和响应。
- 同一个键和同一载荷必须重放首次结果；同一个键携带不同载荷必须返回 `409 IDEMPOTENCY_PAYLOAD_MISMATCH`。
- 幂等记录不得跨工作区复用；过期清理与正文、回收站和备份保留任务由 `studio-runtime` 的维护调度统一触发。
- Controller 不得自行实现幂等表读写；统一通过 `IdempotencyFilter` 与 `IdempotencyService`。

同步规则：

- pull 必须先持久化服务端数据和版本，再更新客户端游标；游标使用数据库自增序列，作为不透明值传递。
- push 必须按操作逐条原子处理，返回完整回执；部分成功时不得把整个批次伪装成全成功或全失败。
- 版本冲突必须写入 `sync_conflict` 并保留本地、服务端与基线信息；不得自动覆盖任何一方。
- 离线清单只承诺当前已支持实体；未支持实体、事件、规则、伏笔和附件必须显式列入 `omissions`。

备份与恢复规则：

- 备份默认关闭，只有显式开启时才允许创建；开发、测试通过配置开启，生产启用前必须完成安全评审。
- 备份快照必须在重复读只读事务中生成，包内不得包含账号凭据、会话、恢复口令或口令校验值。
- 加密参数当前为候选方案：Argon2id 64 MB / 3 次 / 并行 4 / 16 字节盐，AES-256-GCM 4 MiB 分块；修改参数必须同步安全评审和兼容性测试。
- 恢复必须先校验格式、口令、完整性和兼容性，再使用全新 UUID 命名空间导入隔离副本；失败只清理暂存副本。
- 恢复切换只能在作者确认预览后原子更新活动工作区指针，原工作区永久保留，不得原地覆盖。

## 5. HTTP API 规范

- 对外路径统一以 `/api/v1` 开头。
- 资源路径使用复数名词和小写 kebab-case。
- 状态码必须符合语义：创建 `201`、无内容 `204`、校验失败 `400`、未认证 `401`、禁止 `403`、不存在 `404`、冲突 `409`、限流 `429`、内部错误 `500`。
- 所有错误必须返回统一 `ErrorEnvelope`。
- 所有请求必须带 `X-Request-Id` 或由后端生成，并写入响应 Header 和错误体。
- 写请求必须支持 `Idempotency-Key`；幂等冲突使用 `409` 和明确错误码，不得用通用 `500` 代替。
- 版本冲突响应必须包含稳定的 `conflict` 元数据（对象类型、对象 ID、服务端版本），前端不得靠解析错误文案判断冲突。
- 会话接口必须使用 `Cache-Control: no-store`。
- 时间字段统一使用 ISO-8601 带时区字符串。
- ID 统一使用 UUID。
- 列表响应必须提供稳定包装，例如 `{ items: [...] }`；游标分页必须保留扩展能力。
- 未在 OpenAPI 中定义的字段不得擅自返回。

## 6. 认证、CSRF 与授权

- 所有 `/api/` 接口默认受 `AuthFilter` 保护，除非明确加入公开白名单。
- 当前公开路径只允许登录、登出、健康检查等明确接口。登出是用于会话失效后清理 Cookie 的现有白名单例外；不得把业务写接口加入白名单，调整登出策略必须经过安全评审。
- 写操作必须校验 `X-CSRF-Token` 与 `csrf_token` Cookie 双提交一致。
- 会话 Cookie 必须 `HttpOnly`、`SameSite=Strict`，生产环境必须 `Secure`。
- 当前用户必须通过 `AuthFilter.currentUser(request)` 或 `CurrentUsers.require(request)` 获取。
- 工作区 ID 必须来自已认证会话，不得信任前端传入。
- 跨工作区资源统一返回 `404`，不得返回资源存在性提示。
- 鉴权、会话、CSRF、限速属于红灯区；任何修改必须由专长人员实现和双人复核。
- 多实例部署前必须移除进程内会话依赖。

## 7. 错误与日志

错误处理规则：

- 业务失败必须抛出带 `HttpStatus + ErrorCode + message + retryable` 的 `ApiException`。
- 不得在 Controller 中返回自定义错误 JSON。
- 未处理异常统一由 `GlobalExceptionHandler` 转换为 `INTERNAL_ERROR`。
- 对外错误消息不得包含堆栈、SQL、文件路径、密钥或内部实现细节。
- 错误码集合扩展必须同步 OpenAPI 和前端映射。

日志规则：

- 必须记录 `requestId`，便于前后端定位。
- 可记录业务标识，但不得记录口令、token、Cookie 原文、完整正文或敏感请求体。
- 生产环境禁止 `System.out.println`。
- 异常日志必须包含上下文，但不得泄露个人或客户数据。
- 安全失败、限流、会话撤销和跨工作区拒绝应有可审计日志。

## 8. 数据库与迁移

- 所有表结构变更必须新增 Flyway 迁移，放在 `studio-runtime/src/main/resources/db/migration`。
- 已发布迁移禁止修改；修正必须新增更高版本迁移。
- 禁止手工修改生产库后补脚本。
- 新建表必须定义主键、外键、非空、唯一约束和必要索引。
- 时间字段使用 `timestamptz`。
- 可并发修改的聚合必须使用版本字段或等价并发控制。
- 删除重要业务数据前必须评审软删除、回收站、保留期和恢复机制。
- 迁移脚本必须准备回滚或补偿方案，并在测试库演练。
- 数据迁移脚本属于红灯区，必须人工编写、评审和演练。
- 新增表命名先按项目技术方案确认；纳入公司平台时执行 `smps_{模块}_{表}` 规范。当前骨架表名见总纲例外说明。
- `V1` 为已发布基线，禁止修改；阶段 A 的 `V2` 负责 canonical 正文、版本、删除预览、回收站、大纲和幂等记录，发现旧 `chapter.content_html` 非空时必须迁移失败并要求人工处理。
- `V3` 负责同步变更、操作回执、游标和冲突；`V4` 负责备份、制品和恢复任务。
- 复合外键必须同时约束工作区、书籍和实体归属；跨工作区查询统一返回 `404`。
- 数据迁移和恢复导入必须可重复演练；迁移失败不得留下半完成结构。

## 9. 配置与环境

- 配置优先使用环境变量和 `application-{profile}.yaml`。
- 本地敏感配置写 `backend/config/local.yaml`，该文件不得入库。
- 生产配置修改必须双人复核。
- 禁止在源码中设置默认真实口令、私钥、token 或生产地址。
- `ZX_SECURE_COOKIES` 在生产必须为 `true`，并部署在 HTTPS 反向代理后。
- 默认监听地址保持 `127.0.0.1`，对外暴露必须经过明确部署方案。
- 新增配置项必须提供默认值或失败策略，并在 README/部署文档中说明。
- `ZX_BACKUP_ENABLED` 默认必须为 `false`；备份目录通过 `ZX_BACKUP_DIR` 配置，默认保留期 7 天且必须在允许范围内。
- 备份口令、会话 Cookie、数据库口令和 SMTP 凭据不得出现在配置示例、日志或响应中。

## 10. Java 与代码风格

- 类名使用 PascalCase；方法和变量使用 camelCase；常量使用 UPPER_SNAKE_CASE。
- 构造器注入依赖，禁止字段注入。
- 依赖字段优先 `final`。
- 能用 record 表达不可变数据时优先 record。
- 禁止 `Optional` 作为 Controller 响应或字段类型。
- 禁止吞异常、空 catch 或无上下文 `catch (Exception ignored)`。
- 禁止在业务代码中返回 `Map<String, Object>` 作为长期契约。
- 禁止无说明的 `@SuppressWarnings`。
- 公共方法必须表达清楚前置条件、错误码和事务语义。
- 代码注释使用中文，只解释“为什么”和边界约束，不复述代码“做了什么”。

## 11. 测试规范

必须覆盖：

- Service 核心规则和边界条件。
- Repository SQL、约束、索引路径和跨工作区隔离。
- Filter、CSRF、会话过期、设备撤销和限流。
- Controller 状态码、DTO 校验和错误 envelope。
- Flyway 在干净数据库上的完整迁移。
- 阶段 A 必须额外覆盖：canonical 校验与字数、快照策略、章节位置、回收期、非法大纲循环、幂等重放、同步冲突判定、备份分块加密和错误口令。
- Flyway 测试必须从空库依次执行 `V1 -> V4`，并验证 `V2` 对非空旧正文列的保护、迁移后约束、索引和复合外键。

提交前执行：

```powershell
cd backend
$env:ZX_DB_USER = 'zhixuan'
$env:ZX_DB_PASSWORD = '<数据库口令>'
.\mvnw.cmd clean test
```

规则：

- 测试不得依赖生产数据。
- 测试数据必须可重复创建和清理。
- 接口行为变更必须同步集成测试和 OpenAPI。
- 修复缺陷时必须补能复现缺陷的测试。
- 无法自动化的安全或迁移流程必须提供演练记录。

## 12. 后端 MR 检查清单

- [ ] 类放置模块和包层级正确，没有反向依赖。
- [ ] Controller 没有 JDBC、Repository 或业务规则。
- [ ] DTO、Service 接口与 OpenAPI 一致。
- [ ] 错误码、状态码、requestId 和 retryable 语义正确。
- [ ] 工作区身份只来自认证会话。
- [ ] 写接口经过 CSRF 校验。
- [ ] 写接口幂等语义正确，跨工作区不会复用幂等记录。
- [ ] 正文写入经过 canonical 校验，字数由服务端重算。
- [ ] 并发写入使用事务内乐观锁，版本冲突返回稳定 `409`。
- [ ] 同步 pull 先落盘再推进游标，push 返回完整逐操作回执。
- [ ] 备份默认关闭，包内无凭据，恢复失败不会破坏原工作区。
- [ ] SQL 参数化、字段显式、索引合理。
- [ ] 表结构变更通过新 Flyway 迁移。
- [ ] 无默认口令、真实密钥或敏感日志。
- [ ] 单测、集成测试和全量构建通过。
- [ ] 兼容、回滚和迁移演练说明完整。

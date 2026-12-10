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
| `studio-core`    | Service 实现、JDBC Repository、认证/会话/限速/口令等基础设施         | Controller、Filter、Flyway、启动类             |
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

## 5. HTTP API 规范

- 对外路径统一以 `/api/v1` 开头。
- 资源路径使用复数名词和小写 kebab-case。
- 状态码必须符合语义：创建 `201`、无内容 `204`、校验失败 `400`、未认证 `401`、禁止 `403`、不存在 `404`、冲突 `409`、限流 `429`、内部错误 `500`。
- 所有错误必须返回统一 `ErrorEnvelope`。
- 所有请求必须带 `X-Request-Id` 或由后端生成，并写入响应 Header 和错误体。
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

## 9. 配置与环境

- 配置优先使用环境变量和 `application-{profile}.yaml`。
- 本地敏感配置写 `backend/config/local.yaml`，该文件不得入库。
- 生产配置修改必须双人复核。
- 禁止在源码中设置默认真实口令、私钥、token 或生产地址。
- `ZX_SECURE_COOKIES` 在生产必须为 `true`，并部署在 HTTPS 反向代理后。
- 默认监听地址保持 `127.0.0.1`，对外暴露必须经过明确部署方案。
- 新增配置项必须提供默认值或失败策略，并在 README/部署文档中说明。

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
- [ ] SQL 参数化、字段显式、索引合理。
- [ ] 表结构变更通过新 Flyway 迁移。
- [ ] 无默认口令、真实密钥或敏感日志。
- [ ] 单测、集成测试和全量构建通过。
- [ ] 兼容、回滚和迁移演练说明完整。

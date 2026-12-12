# API 契约状态

| 文件 | 状态 | 用途 |
| --- | --- | --- |
| [`openapi.yaml`](./openapi.yaml) | 当前实现，v1 | 现有登录、书籍、编辑器、时间线、AI、备份等接口的过渡实现 |
| [`workbench-v2.openapi.yaml`](./workbench-v2.openapi.yaml) | v2 核心链路已实现 | 已实现 v2 认证/设备、项目 CRUD、文档读取/保存、幂等与乐观锁、一致性检查、快照、JSON/Markdown/CSV 导出、开章包、JSON 导入和 3D 地图；部署能力仍为草案 |

## 使用规则

1. 修改现有 v1 代码时，继续以 `openapi.yaml` 中已实现接口为准。
2. 开始 v2 编码前，先评审并定稿 `workbench-v2.openapi.yaml`。
3. v2 实现开始后，新接口以 `/api/v2` 和 `workbench-v2.openapi.yaml` 为唯一事实来源。
4. v1 与 v2 过渡期内不得把两套接口的字段混用。
5. v2 完成切换并删除 v1 后，再将 v2 契约重命名为 `openapi.yaml`，同步更新工程规范和 README。

## v2 关联文档

- [技术方案](../技术方案/自托管工作台-v2技术方案.md)
- [数据模型](../技术方案/自托管工作台-v2数据模型.md)

> v2 认证、项目、文档、一致性检查、快照、导入导出和前端 3D 地图已落地；生产部署和安全专项复核仍待完成。

## v2 契约变更记录

- 2026-12-12：初版 v2 草案。
- 2026-12-12：世界地图调整为多尺度地图树；新增地图单位、`parentId`、地点 `childMapId/eraIds`、跨图 `ascension` 通道和 `presentation3d`；Three.js 3D 漫游保持纯前端只读实现，不新增后端接口。
- 2026-12-12：一致性检查落地；`TimelineEvent` 增加 `occursChapterId`，`Arc` 增加 `maxPowerLevelId`，用于时间线冲突与篇纲境界上限检查。
- 2026-12-12：Three.js 3D 地图只读漫游落地；按 `scale.unit` 渲染球体/星域盘/星海，不新增后端接口，WebGL 不可用自动回退 2D。
## v2 实现状态

已实现：

- `/api/v2/auth/*` 登录、会话、设备撤销与登出
- `/api/v2/projects` 列表、创建、详情、元数据更新、软归档
- `/api/v2/projects/{projectId}/document` 读取与 `baseRevision` 乐观锁保存
- `X-CSRF-Token` 完整 Cookie 双提交
- `Idempotency-Key` 写操作重放保护
- 文档结构、实体 ID、地图树和 8 MiB 上限校验
- `POST /api/v2/projects/{projectId}/consistency-checks` 运行 9 类规则检查，支持检查已保存文档或提交未保存草稿
- 快照创建、列表、详情和恢复；恢复前自动创建 `pre_restore` 快照
- JSON、Markdown、CSV 和单章开章包导出；JSON 备份预览与导入新作品

前端已接入：

- `/projects` 项目列表与新建作品
- `/workspace/:projectId/:section` 三栏工作台壳层
- 总纲自动保存、保存失败重试与版本冲突草稿弹窗
- 世界观、修炼体系、人物、势力、地点五个设定库模块的新建、筛选、关联编辑与自动保存
- 2D/3D 世界地图树、地点标记、疆域、路径、量距、纪元/迷雾与地点下钻
- 卷 → 篇 → 章纲编辑、排序及人物/地点/伏笔关联
- 伏笔状态、推进/回收章节与超期提示，时间线事件与关联实体
- 一致性检查结果、规则开关和阈值设置
- 服务端快照、JSON 导出导入、Markdown/CSV 和开章包下载
- 旧版页面保留在 `/legacy`

尚未实现：

- 地图资源上传
- 正式服务器部署、域名证书签发与生产备份计划（Compose/HTTPS/备份恢复资产已准备）
- 鉴权与导入恢复的安全专项复核

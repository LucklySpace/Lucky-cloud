# lucky 全域测试方案 · 总纲（Master Test Plan）

> 适用范围：lucky-cloud **全部后端模块** + 桌面端 lucky-client + 移动端 lucky-mobile。
> 结构：`backend/<module>.md`（每个后端模块一份）、`clients/<client>.md`（两端各一份）、`risk-domain/`（风控域跨模块深度方案）、`_TEMPLATE.md`（统一模板）。
> 参考规范：ISTQB 测试分级、IEEE 829 测试文档结构、基于风险的测试（RBT）、测试左移。
> 版本：v2.0（2026-08）。文档随功能演进增量维护，改动须同步「追溯矩阵」。

## 0. 模块索引

| 模块 | 短码 | 测试方案 | 分层重点 |
|---|---|---|---|
| im-auth | AUTH | [backend/im-auth.md](backend/im-auth.md) | 登录/短信/令牌/多渠道/风控闸门 |
| im-message | MSG | [backend/im-message.md](backend/im-message.md) | 单/群发送/幂等/时序/敏感词/风控 |
| im-connect | CONN | [backend/im-connect.md](backend/im-connect.md) | 长连接/心跳/路由/百万并发 |
| im-business | BIZ | [backend/im-business.md](backend/im-business.md) | 好友/群/通知/举报编排 |
| im-oss | OSS | [backend/im-oss.md](backend/im-oss.md) | 分片上传/续传/防毒/CDN/风控 |
| im-live | LIVE | [backend/im-live.md](backend/im-live.md) | 通话状态机/信令/LiveKit/风控 |
| im-lbs | LBS | [backend/im-lbs.md](backend/im-lbs.md) | 位置/地图 SPI/实时共享 |
| im-push | PUSH | [backend/im-push.md](backend/im-push.md) | 离线推送/多厂商 |
| im-quartz | QRTZ | [backend/im-quartz.md](backend/im-quartz.md) | 分布式调度/泛化执行 |
| im-translation | TRANS | [backend/im-translation.md](backend/im-translation.md) | 多线路翻译/签名/语言码 |
| im-ai | AI | [backend/im-ai.md](backend/im-ai.md) | AI 能力接入 |
| im-analysis | ANALYT | [backend/im-analysis.md](backend/im-analysis.md) | 数据分析/统计 |
| im-platform | PLAT | [backend/im-platform.md](backend/im-platform.md) | 表情/平台管理 |
| im-gateway | GW | [backend/im-gateway.md](backend/im-gateway.md) | 网关/限流/灰度/WS |
| im-leaf | LEAF | [backend/im-leaf.md](backend/im-leaf.md) | 分布式 ID |
| im-database | DB | [backend/im-database.md](backend/im-database.md) | PO/Mapper/契约 |
| im-logging | LOG | [backend/im-logging.md](backend/im-logging.md) | 日志采集/中心 |
| im-framework | FW | [backend/im-framework.md](backend/im-framework.md) | starters/公共基座 |
| im-risk | RISK | [backend/im-risk.md](backend/im-risk.md) → [risk-domain/](risk-domain/) | 决策引擎（深度见 risk-domain） |
| im-system | SYS | [backend/im-system.md](backend/im-system.md) → [risk-domain/02](risk-domain/02-im-system-admin.md) | 管理后台各域 |
| 桌面 lucky-client | DTP | [clients/lucky-client.md](clients/lucky-client.md) | 全端功能 |
| 移动 lucky-mobile | MOB | [clients/lucky-mobile.md](clients/lucky-mobile.md) | 全端功能 |

> 风控域跨 im-risk/im-system/各接入模块/两端，单独成册见 [`risk-domain/`](risk-domain/)（引擎/后台/接入矩阵/桌面/移动/非功能+追溯，~194 用例）。各模块文档中的风控接入部分引用该册，不重复。

---

## 1. 目的

为风控域建立一套可执行、可追溯、可回归的测试基线：

- 明确**被测对象、分层策略、进出场准则**，让每次发布都有确定的质量门禁；
- 用**用例设计方法**（等价类、边界值、判定表、状态迁移、正交）覆盖功能、边界、负向、并发、安全、降级；
- 把**已存在的自动化测试**纳入基线并标注缺口，指导补测优先级；
- 建立**需求 ↔ 用例 ↔ 自动化**追溯，保证覆盖无盲区。

## 2. 被测系统概览

### 2.1 组件与职责

| 层 | 组件 | 职责 | 关键出参 |
|---|---|---|---|
| 决策 | im-risk `RiskEngine` | 规则快照评估：处罚→封禁→IP名单→频控/特征/画像→分数映射动作 | `RiskDecision{action,level,score,reasonCode,retryAfterMillis,matchedRuleIds,snapshotVersion}` |
| 决策 | im-risk `RedisRiskCounter` | 多窗口原子计数，`eventId` 幂等 | `long[] counts` |
| 决策 | im-risk `RuleSnapshotManager` | 3s 按 revision 差量重载 + 管理端显式 reload | `RiskSnapshotView` |
| 受理 | im-risk `RiskReportService` | 举报（证据固化）/申诉/查询本人处罚 | `RiskReportReceipt`/`RiskAppealReceipt`/`List<RiskPunishmentView>` |
| 后台 | im-system `RiskAdminController` 等 | 规则/名单/画像/处罚 CRUD、举报案件工单、申诉复核、结案即处置、仪表盘、模拟、reload | 分页 VO / Boolean |
| 网关 | im-business `RiskReportController` | 客户端举报/申诉/我的处罚 HTTP 入口 + 开关强拦截 | 同受理层 |
| 接入 | 各模块 `*RiskGuard` | 业务入口调用 `RiskRpcService.check`，按动作拦截/放行/降级 | 抛业务异常 / 放行 |

### 2.2 接入场景矩阵（RiskScene → 强制点）

| 场景 | 强制点（Guard / 类） | 拦截返回 |
|---|---|---|
| LOGIN | im-auth `AuthRiskGuard.checkLogin` + `assertLoginAllowed`/`requiresChallenge` | `AUTH_RATE_LIMITED` / 触发二次验证 |
| SMS_SEND | im-auth `AuthRiskGuard.checkSms` | `AUTH_RATE_LIMITED` |
| MESSAGE_SEND | im-message `MessageRiskGuard.check`（`MessageRiskFeatures` 抽特征） | `TOO_MANY_REQUESTS` |
| FRIEND_REQUEST / GROUP_CREATE / GROUP_INVITE / REPORT_SUBMIT | im-business `BusinessRiskGuard.check` | `TOO_MANY_REQUESTS` |
| FILE_UPLOAD | im-oss `FileUploadRiskGuard`（`OssFileServiceS3Impl` 上传/分片入口） | `TOO_MANY_REQUESTS` |
| CALL_START | im-live `CallStartRiskGuard`（`CallSignalRouter.startCall`） | 信令 `CODE_REJECTED` → SEND_FAILED |

### 2.3 关键链路（端到端）

1. **在线决策**：业务入口 → Guard → `RiskRpcService.check` → 引擎评估（读快照 + Redis 计数）→ 返回动作 → Guard 拦截/放行/降级 → 异步审计入 `im_risk_event`。
2. **举报→审核→处置→申诉**：客户端 `POST /risk/reports` → im-business（开关闸）→ im-risk 固化证据 + 聚合案件 → 后台认领/结案（**结案即处置**：定罪生成回链 `im_risk_punishment` + PERM_BAN 停号）→ 引擎 reload → 各端被拦 → 用户 `GET /risk/punishments/mine` → `POST /risk/appeals` → 后台复核 APPROVED 解除处罚 + reload。
3. **配置开关**：im-system 改 `im_config`（scope=BOTH）→ 发布 `im:config:all`/`im:config:client` → 登录 `clientConfig` 下发两端（控显隐）+ im-business `SystemRuntimeConfigReader` 读同键（强拦截）。

## 3. 测试策略（测试金字塔）

| 层级 | 目标 | 占比 | 工具 | 触发时机 |
|---|---|---|---|---|
| 单元 Unit | 纯逻辑：评估顺序、分数映射、动作合并、状态机、disposition 映射、IP 解析 | 60% | JUnit5 + Mockito + AssertJ（后端）；vitest（桌面）；flutter test（移动） | 每次提交 / CI |
| 契约 Contract | RPC/HTTP 出入参、枚举、返回码、字段命名；前后端口径一致 | 10% | 静态断言测试 + Schema 校验 | CI |
| 集成 Integration | 引擎 × Redis × PostgreSQL；快照重载；审计落库；证据固化 | 15% | Testcontainers（pg/redis）或嵌入库 | CI（夜间） |
| 组件 Component（UI） | 桌面组件/store、移动 widget/controller | 10% | vitest + jsdom；flutter widget test | CI |
| 端到端 E2E | 跨服务链路：举报→处置→拦截→申诉；开关下发 | 5% | 真机拉起 dubbo/nacos 全栈 + 脚本 | 版本回归 |
| 非功能 NFR | 性能/并发/安全/可靠性/降级 | 专项 | 压测脚本 + 混沌注入 | 里程碑 |

**基于风险的优先级**：P0=资损/封禁误伤/绕过开关/越权；P1=核心功能主路径；P2=边界/兼容；P3=文案/次要交互。

## 4. 测试环境与数据

### 4.1 环境依赖
- 基础设施：PostgreSQL（im-core / im-system 双库）、Redis（快照 + 计数）、Nacos（注册）、Dubbo（RPC）。
- 数据源初始化：`deploy/sql/` 顶层 DDL + `deploy/sql/migration/` 增量（含 `20260813_risk_case_disposition.sql`、`20260813_risk_client_feature_switches.sql`）。
- 单模块离线编译/跑测：`JAVA_HOME=jdk21 mvn -o -pl <module> test`（im-business 需先 `install` im-starter-redisson 到 .m2）。

### 4.2 测试数据夹具（种子）
- 频控规则：`33-core-admin-risk.sql` 已种子 10 条（覆盖 SMS/MESSAGE/FRIEND/GROUP/UPLOAD/REPORT）。
- 特征规则：`MESSAGE_URL_SIGNAL`（hasUrl→RECORD）、`MESSAGE_HIGH_CONTENT_RISK`（contentRiskScore≥70→REVIEW）。
- 开关：`im.risk.report.enabled` / `im.risk.appeal.enabled`（默认 true）。
- 专用测试账号：正常用户 A/B、被处罚用户 P（各类 disposition）、审核员账号（具 `im:risk` 权限）、越权账号（无权限）。
- **数据隔离**：并发/离线类用例须用独立账号，避免相互污染（见既有约定）。

## 5. 进入 / 退出准则

**进入（Entry）**：需求冻结；被测分支可编译；环境与种子数据就绪；本文档用例评审通过。

**退出（Exit）**：
- P0/P1 用例 100% 执行且通过；P2 ≥ 95%；无未关闭的 P0/P1 缺陷；
- 后端改动模块单测/契约测试全绿；桌面 `vue-tsc` + i18n 对齐 spec 绿；移动 `flutter analyze` 无 error；
- 非功能门禁达标（见 `06-nonfunctional-and-traceability.md`）；
- 追溯矩阵无「未覆盖」需求项。

## 6. 缺陷分级

| 级别 | 定义 | 示例 |
|---|---|---|
| S1 阻断 | 资损/误封/安全绕过/主链路不可用 | 正常用户被误判 BAN；开关关闭仍可提交；举报能读到无权访问的证据 |
| S2 严重 | 核心功能错误但有边界 | 结案不生成处罚；申诉通过未解除处罚 |
| S3 一般 | 次要功能/边界错误 | 分页过滤失效；文案错位 |
| S4 轻微 | 观感/提示 | toast 文案、对齐 |

## 7. 现有自动化基线（纳入回归）

| 模块 | 测试类 | 覆盖 |
|---|---|---|
| im-risk | `RiskEngineTest` | 引擎评估路径 |
| im-risk | `RuleSnapshotManagerTest` | 快照 revision/reload |
| im-risk | `RiskProfilesTest` / `IpNetworkTest` | 画像匹配 / IP·CIDR 解析 |
| im-risk | `RiskReportServiceIntegrationTest` | 举报/申诉/证据固化 |
| im-system | `RiskWorkflowAdminServiceTest`（6） | 认领/结案/**结案即处置**/申诉复核 |
| im-oss / im-live | `FileUploadRiskGuardTest` / `CallStartRiskGuardTest` | 上传/通话闸门 |
| 桌面 | `i18nKeys.spec.ts` | 中英 key 对齐 |

## 8. 文档索引

- **各模块方案**：见上「0. 模块索引」表（`backend/*.md`、`clients/*.md`）。
- **统一模板**：[`_TEMPLATE.md`](_TEMPLATE.md)（所有模块文档遵循）。
- **风控域深度方案**（跨模块，单独成册）：

| 文件 | 覆盖对象 |
|---|---|
| [`risk-domain/01-im-risk-engine.md`](risk-domain/01-im-risk-engine.md) | im-risk 决策引擎 + 计数 + 快照 + 审计 + 举报/申诉 |
| [`risk-domain/02-im-system-admin.md`](risk-domain/02-im-system-admin.md) | im-system 风控后台 + 结案即处置闭环 + 开关管理 |
| [`risk-domain/03-guards-integration.md`](risk-domain/03-guards-integration.md) | 接入闸门场景矩阵 + 端到端链路 |
| [`risk-domain/04-client-desktop.md`](risk-domain/04-client-desktop.md) | 桌面举报/申诉 |
| [`risk-domain/05-client-mobile.md`](risk-domain/05-client-mobile.md) | 移动举报/申诉 |
| [`risk-domain/06-nonfunctional-and-traceability.md`](risk-domain/06-nonfunctional-and-traceability.md) | 非功能 + 风控追溯矩阵 |

## 9. 用例编号约定

`RISK-<域>-<序号>`，域码：`ENG`(引擎)/`RPT`(举报申诉)/`ADM`(后台)/`GRD`(接入)/`CFG`(开关)/`DTP`(桌面)/`MOB`(移动)/`NFR`(非功能)。
优先级 P0–P3；类型：功能 F / 边界 B / 负向 N / 并发 C / 安全 S / 降级 D / 兼容 X。

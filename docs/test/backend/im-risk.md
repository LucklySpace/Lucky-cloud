# im-risk 测试方案（短码 RISK）· Hub

> 本文档是 im-risk 的**导航页 + 补充**。决策引擎、受理层、后台闭环、接入闸门、端到端、非功能的**详细用例已成册**，见 [`../risk-domain/`](../risk-domain/)，此处不重复。
> 遵循 [`../_TEMPLATE.md`](../_TEMPLATE.md)。用例编号沿用风控域约定 `RISK-<域>-<序号>`；本文档新增内部点用 `RISK-AGG/ASN/INT`。

## 1. 模块概览

- **职责**：风控决策引擎与受理中枢。业务入口经各模块 `*RiskGuard` → `RiskRpcService.check` → 引擎按固定短路顺序（处罚→封禁→IP 名单→频控/特征/画像→分数映射）裁决动作；并承载举报/申诉受理、证据固化、审计与关系画像聚合。
- **关键组件**（真实类名）：
  - 决策：`RiskEngine`、`RedisRiskCounter`（多窗口原子计数 + `eventId` 幂等）、`RuleSnapshotManager`（3s 差量重载 + 显式 `reload`）、`RiskRuleRepository`。
  - 受理/RPC：`RiskRpcServiceImpl`（impl `RiskRpcService`）、`RiskReportServiceImpl`←`RiskReportService`、`RiskReportRpcServiceImpl`。
  - 审计/信号：`RiskAuditSink`（异步批写 `im_risk_event`）、**`RiskProfileAggregator`**（关系→画像聚合作业）、**`RiskAssociationSink`**（关系边异步写入）。
  - 内部 HTTP：`RiskInternalController`（`/api/{version}/internal/risk/check`、`/snapshot`）。
  - 配置：`RiskProperties`（`lucky.im.risk.*`：`enabled`/`snapshotRefreshInterval`默认3s/`auditQueueCapacity`默认65536/`auditBatchSize`默认256/`auditFlushInterval`默认200ms/`allowAuditSampleBasisPoints`0–10000/`failClosedForLogin`）。
- **上下游依赖**：Redis（快照缓存 + Lua 计数）、PostgreSQL（`im_risk_*` 规则/处罚/名单/画像/关系/审计）、Dubbo（对各接入模块暴露 `RiskRpcService`/`RiskReportRpcService`）、Micrometer。
- **对外契约**：`RiskDecision{action,level,score,reasonCode,retryAfterMillis,matchedRuleIds,snapshotVersion}`；枚举 `RiskAction/RiskLevel/RiskScene/ReportReason/ReportTargetType`；命令 `RiskCheckCommand/RiskReportCommand/RiskAppealCommand`。详见 `../risk-domain/01`。

## 2. 测试策略（本模块）

引擎为纯逻辑热路径，主打**单元（评估顺序/边界/分数映射/降级）+ 契约（RPC 出入参/枚举）+ 集成（Redis 计数 × pg 快照/审计）**，端到端纳入版本回归。分层与门禁完整见 [`../README.md`](../README.md) §3 与 [`../risk-domain/06`](../risk-domain/06-nonfunctional-and-traceability.md)。

## 3. 详细用例导航（不在此重复）

| 覆盖面 | 详细册 | 关键用例区间 |
|---|---|---|
| 引擎评估顺序 / 频控计数 / 特征·画像·分数 / 降级开关 / 快照 / 审计 / 契约 / 举报·申诉受理 | [`risk-domain/01-im-risk-engine.md`](../risk-domain/01-im-risk-engine.md) | `RISK-ENG-001..073`、`RISK-RPT-001..015` |
| 后台风控（规则/名单/画像/处罚 CRUD、案件工单、结案即处置、申诉复核、权限、reload） | [`risk-domain/02-im-system-admin.md`](../risk-domain/02-im-system-admin.md) | `RISK-ADM-001..102` |
| 接入闸门（各 `*RiskGuard` 熔断/降级 + 场景×动作矩阵）与端到端链路 A/B/C | [`risk-domain/03-guards-integration.md`](../risk-domain/03-guards-integration.md) | `RISK-GRD-001..033`、`RISK-E2E/CFG-*` |
| 非功能（性能/并发/安全/降级/幂等/可观测/兼容）+ 全域追溯矩阵 | [`risk-domain/06-nonfunctional-and-traceability.md`](../risk-domain/06-nonfunctional-and-traceability.md) | `RISK-NFR-*` |

> im-system **风控子域（`function/risk`）不在 [`im-system.md`](im-system.md) 展开**，同样指向 `risk-domain/02`。

## 4. 补充用例（risk-domain 未覆盖的 im-risk 内部点）

### 4.1 关系画像聚合作业 `RiskProfileAggregator`（`@Scheduled fixedDelay=lucky.im.risk.profile-aggregate-interval:5m`）

将关系边聚合成有时效的 DEVICE/IP 画像，**避免决策热路径查关系**。两条 upsert 逻辑（PostgreSQL 专用 SQL）。

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| RISK-AGG-001 | P1 F | `im_risk_association` 中某 DEVICE 30 天内关联 ≥5 个 USER | 触发 `aggregate()` | 生成/更新 `DEVICE` 画像，`risk_tags` 含 `DEVICE_CLUSTER`，`risk_score=LEAST(70,20+cnt*2)`，`feature_data.accountCount30d` 正确，`expire_at=now+10m` |
| RISK-AGG-002 | P1 B | DEVICE 仅关联 4 个 USER（阈值 N-1） | 触发 | `HAVING COUNT(*)>=5` 不满足 → 不生成画像 |
| RISK-AGG-003 | P1 F | 某 IP 24h 内关联 ≥20 个 USER | 触发 | 生成 `IP` 画像 `SHARED_IP_CLUSTER`，`risk_score=LEAST(45,10+cnt/5)`，`accountCount24h` 正确 |
| RISK-AGG-004 | P1 F | 目标画像已存在（score 更高 / 永久 expire） | 再次触发 | `ON CONFLICT DO UPDATE`：score 取 `GREATEST`，tags 去重合并，`expire_at` 为 NULL 时保持 NULL（永久不被回缩） |
| RISK-AGG-005 | P2 B | association 全部超出时间窗（>30d / >24h） | 触发 | 窗口过滤后无行满足 → 无副作用 |
| RISK-AGG-006 | P2 F | 聚合后画像参与决策 | `check` 命中该 DEVICE/IP | 画像基分并入 `score`（与 `RISK-ENG-032` 联动） |

### 4.2 关系边异步写入 `RiskAssociationSink`（平台线程 `risk-association-writer` + `ArrayBlockingQueue`）

从 `RiskCheckCommand` 派生 DEVICE→USER / IP→USER / USER→GROUP|USER 关系边，批量 upsert `im_risk_association`；**关系只作特征，绝不单独封禁**。

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| RISK-ASN-001 | P1 F | subject 带 userId+deviceId+ip | `publish(command)` | 入队并批写 DEVICE→USER、IP→USER 两条边（`event_count` upsert 累加，`last_seen=GREATEST`） |
| RISK-ASN-002 | P1 F | targetId=`group:123` | publish | 写 USER→GROUP 边（去前缀）；`user:456`→USER→USER；裸 targetId 且 scene∈{MESSAGE_SEND,FRIEND_REQUEST}→USER→USER |
| RISK-ASN-003 | P1 B | subject.userId=null 或无 device/ip/target | publish | `hasAssociation` 短路，不入队（不产生空边） |
| RISK-ASN-004 | P2 B | source==target（自环，如 USER→USER 同 key） | publish | `add` 过滤自环，不写 |
| RISK-ASN-005 | P1 D | 队列满（超 `auditQueueCapacity`） | 高频 publish | `im.risk.association.dropped` 计数 +1，不阻塞决策热路径 |
| RISK-ASN-006 | P1 D | 批写抛异常（pg 抖动） | 写失败 | `im.risk.association.write.failed` 计数 + 回队列重试 + 30s 限频 ERROR（`nextErrorLogAt` CAS） |
| RISK-ASN-007 | P2 F | 优雅停机 | `@PreDestroy stop()` | `running=false`，worker join(3s)，队列剩余尽量写完 |

### 4.3 内部 HTTP 端点 `RiskInternalController`

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| RISK-INT-001 | P1 F | 引擎就绪 | `POST /api/{version}/internal/risk/check`（合法 `RiskCheckCommand`） | 返回 `RiskDecision`，与 `RiskRpcService.check` 同引擎口径 |
| RISK-INT-002 | P1 N | 非法命令（eventId 空/超长、scene null） | `POST /check` | `@Valid` 触发校验异常（与 `RISK-ENG-070..072` 对齐） |
| RISK-INT-003 | P2 F | 快照已加载 | `GET /internal/risk/snapshot` | 返回 `RiskSnapshotView`（version + 规则计数），供运维核对 |
| RISK-INT-004 | P1 S | 内部端点暴露面 | 校验 `/internal/risk/**` 仅内网/网关不透传外部 | 外部不可直达（避免绕过 Guard 直调 check 试探规则） |

## 5. 现有自动化基线 + 缺口

- **已有**（im-risk）：`RiskEngineTest`（引擎评估路径）、`RuleSnapshotManagerTest`（快照 revision/reload）、`RiskProfilesTest`（画像匹配）、`IpNetworkTest`（IP/CIDR 解析）、`RiskReportServiceIntegrationTest`（举报/申诉/证据固化）。
- **缺口（本 Hub 新增内部点，均无自动化）**：
  1. P1 `RiskProfileAggregator` 两条 upsert 的阈值/合并语义（`RISK-AGG-001..004`）——Testcontainers pg，验真实 SQL。
  2. P1 `RiskAssociationSink` 的边派生/自环过滤/队列满 drop/写失败重试（`RISK-ASN-001..006`）——含并发与降级计数。
  3. P1 `RiskInternalController` 契约 + 暴露面（`RISK-INT-002/004`）。
- 引擎/受理层缺口详见 [`risk-domain/01 §9`](../risk-domain/01-im-risk-engine.md) 与 [`risk-domain/06 §8`](../risk-domain/06-nonfunctional-and-traceability.md)（频控边界、降级分支、举报越权为 P0）。

## 6. 追溯

| 需求 | 用例 ID | 现有自动化 | 缺口/建议 |
|---|---|---|---|
| 决策引擎/计数/快照/审计/受理 | `RISK-ENG-*`、`RISK-RPT-*`（见 risk-domain/01） | RiskEngineTest, RuleSnapshotManagerTest, RiskProfilesTest, IpNetworkTest, RiskReportServiceIntegrationTest | 见 risk-domain/01 §9 |
| 关系画像聚合作业 | `RISK-AGG-001..006` | — | **P1 补**：Testcontainers pg 验 upsert 阈值/合并 |
| 关系边异步写入 | `RISK-ASN-001..007` | — | **P1 补**：边派生 + drop/重试 + 停机 |
| 内部 check/snapshot 端点 | `RISK-INT-001..004` | — | P1 补契约 + 暴露面安全 |
| 后台/接入/端到端/非功能 | 见 risk-domain/02/03/06 | RiskWorkflowAdminServiceTest, FileUploadRiskGuardTest, CallStartRiskGuardTest | 见对应册追溯矩阵 |

# im-leaf 测试方案（短码 LEAF）

> 遵循 [`_TEMPLATE.md`](../_TEMPLATE.md)。用例编号 `LEAF-<序号>`；优先级 P0–P3；类型 F/B/N/C/S/D/X/P。
> 基础设施发号模块，聚焦**唯一性/单调性契约 + 号段/雪花关键路径 + workerId 租约边界**。

## 1. 模块概览

- **职责**：分布式 ID 生成服务，统一 REST 与 Dubbo 入口，支持四种策略。全项目「不重复、趋势递增」的 ID 来源。
- **关键组件**：
  - `im-leaf-rpc-api`：`ImIdDubboService.generateId(type,key)` / `generateIds(type,key,count)`（返回 `IMetaId`）；`ImBizIdDubboService`（`nextChatId`/`nextSessionId`/`nextGroupId`/`nextPrivateMessageId`… 按 `BizIdKeys` 号段名封装，返回 `Long`/`String`）；`IdMetaIds`。
  - `im-leaf-service`：`IdController`（REST `/api/{version}/generator/id|ids`，响应式 `Mono`）、`IdService`（`@DubboService`，入参校验）、`IdGeneratorRegistry`（策略注册表 `EnumMap`）、`IdStrategyType`。
  - 生成器：`SnowflakeIDGenImpl`（无锁雪花）、`RedisSegmentIDGenImpl`（Redis 号段双缓冲）、`UIDGenImpl`、`UuidGenImpl`。
  - 号段：`SegmentBuffer`（current + 预取 next 双缓冲）、`SegmentLoader`、`LocalSegment`、`SegmentSnapshot`。
  - workerId：`NacosSnowflakeWorkerIdAllocator`（租约分配 + 续租 + fence）。
- **上下游依赖**：Redis（号段 INCR + Redisson 校准锁 `lock:idgen:calibrate:{key}`）、PostgreSQL `id_meta_info`（号段元数据）、Nacos（workerId 分配/租约）、Dubbo。
- **对外契约**：
  - `type` 取值：`snowflake` / `redis` / `uid` / `uuid`（`IdStrategyType.fromCode`，大小写不敏感）。
  - 入参约束（`IdService`）：`key` 非空、≤128 字符、`^[a-zA-Z0-9:_-]+$`；`count` ∈ [1, 1000]（REST 层 `@Min(1)@Max(1000)`）。
  - 雪花结构：`EPOCH=1622505600000`，10 位 workerId（0–1023）+ 12 位序列（4096/ms）。
  - `ResultCode`（模块 12）：`LEAF_STRATEGY_NOT_FOUND(121404)`、`LEAF_ERROR(121500)`、`LEAF_ID_GENERATE_FAILED(121501)`、`LEAF_SEGMENT_EXHAUSTED(121503)`、`LEAF_WORKER_ID_UNAVAILABLE(121504)`、`LEAF_REGISTRY_UNAVAILABLE(121505)`、`LEAF_WORKER_ID_FENCED(121506)`。

## 2. 测试策略（本模块）

- **单元**（主）：`SnowflakeIdWorker`（注入时钟/闸门）验单调唯一、时钟回拨、fence；`SegmentBuffer` 验双缓冲切换与耗尽；`IdService`/`IdStrategyType` 验入参与策略解析。
- **契约**：`LeafSchemaContractTest` 硬编码校验建表脚本含 `id_meta_info` 及关键列；策略码 ↔ REST/Dubbo `type` 一致。
- **集成**：Redis + `id_meta_info` 真实拉起验号段领取/切换/耗尽切换；Nacos 验 workerId 分配/续租/fence。
- **并发**（关键）：多线程/多实例发号验全局唯一，尤其号段边界与序列耗尽。
- **高风险区**：① 雪花时钟回拨（不能死循环、不能重号）；② workerId 租约丢失后继续发号（跨实例撞号）；③ 号段耗尽预取未就绪；④ `count` 边界/批量放大。

## 3. 功能用例（按子域分表）

### 3.1 入口与入参校验（IdService / IdController）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| LEAF-001 | P0 F | — | `GET /api/v1/generator/id?type=snowflake&key=chat:id` | 返回单个 `IMetaId`（`longId` 非空）|
| LEAF-002 | P0 F | — | `GET .../ids?type=redis&key=outbox:id&count=100` | 返回 100 个升序不重复 ID |
| LEAF-003 | P0 N | — | `type=unknown` | `IdStrategyType.fromCode` 抛 `IllegalArgumentException`（列出支持项）；`registry.require` 缺策略抛 `LEAF_STRATEGY_NOT_FOUND` |
| LEAF-004 | P0 B | — | `count=0` / `count=1001` | 拒绝：`count` 须 ∈ [1,1000]（REST `@Max(1000)` / `IdService.validateCount`）|
| LEAF-005 | P1 N | — | `key` 空 / 含非法字符（空格、中文）/ >128 字符 | `validateKey` 抛非法参数 |
| LEAF-006 | P1 F | — | `type=SNOWFLAKE`（大写）| 大小写不敏感解析成功 |
| LEAF-007 | P2 F | Dubbo 消费方 | 调 `ImBizIdDubboService.nextChatId()`/`nextPrivateMessageId()` | 分别走 `chat:id`/`private:message:id` 号段，返回 `Long`/`String`（雪花 ID 全程字符串出站）|

### 3.2 雪花（SnowflakeIDGenImpl）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| LEAF-010 | P0 C | 固定 workerId | 同一毫秒内连续取 N (>4096) 个 | 全部唯一且单调递增；序列耗尽自动阻塞到下一毫秒 |
| LEAF-011 | P0 C | 多线程 | 并发 `getId` | CAS `state` 无重号（`timestamp<<12 | seq`）|
| LEAF-012 | P0 B | 注入时钟小幅回拨 (≤5000ms) | 回拨后发号 | 短暂等待时钟追平后继续，不重叠已发时间戳 |
| LEAF-013 | P0 B | 大幅回拨 (>5000ms) | 回拨后持续发号 | **在 lastTimestamp 上按序列递进**发号（单调不重复），**不死循环、不日志洪水**（warn 节流 ≥1s/次）|
| LEAF-014 | P0 S | workerId 被 fence（`getWorkerId()<0`） | 发号 | `currentWorker()` fail-fast 抛 `LEAF_WORKER_ID_FENCED`（绝不在已易主 workerId 上发号）|
| LEAF-015 | P0 S | workerId 被重分配为新号 | 发号 | `rebind` 切换 `SnowflakeIdWorker` 实例到新 workerId，不复用旧闸门 |
| LEAF-016 | P1 B | workerId 越界 | 构造 workerId <0 或 >1023 | 构造期 `IllegalArgumentException`（10 位上限）|

### 3.3 Redis 号段（RedisSegmentIDGenImpl / SegmentBuffer）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| LEAF-020 | P0 F | `id_meta_info` 无该 key | 首次取号 | 初始化 meta（`max_id=initialId`,`step`）；Redis `INCR key step` 领段 `[max-step+1, max]` |
| LEAF-021 | P0 C | 双缓冲 | 消费到 `remaining < step*prefetchThreshold` | 触发异步预取 `nextSegment`；当前段耗尽时无缝切到预取段（`changeListener` 标脏）|
| LEAF-022 | P0 B | **号段耗尽切换** | 当前段耗尽且预取已就绪 | `synchronized` 内 `current=next`、`next=null`，继续发号不阻塞 |
| LEAF-023 | P0 D | 号段耗尽且**预取未就绪** | 高速消费打空 | 触发同步加载 + 退避重试（≤200 次），仍不就绪抛 `LEAF_SEGMENT_EXHAUSTED` |
| LEAF-024 | P0 C | 多实例共享同 key | 并发领段 | Redisson 锁 `lock:idgen:calibrate:{key}` 串行化领段，Redis `INCR` 原子，各实例段不重叠 → 全局唯一 |
| LEAF-025 | P1 D | `snapshotEnabled=true` 且本地快照存在 | 重启 | `SegmentBuffer.restore` 从快照恢复 current/next，不丢已领段游标 |
| LEAF-026 | P1 D | `localFallbackEnabled=true` 且初始加载失败 | 启动 Redis 不可达 | 用 `exhaustedFallbackSegment` 兜底并异步重试加载（默认关，谨慎评估重号风险）|
| LEAF-027 | P2 F | — | 周期持久化 `id_meta_info.max_id` | `scheduleMetaPersist` 异步落库，`persistCacheIfDirty` 5s 落快照 |

### 3.4 workerId 分配与租约（NacosSnowflakeWorkerIdAllocator）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| LEAF-030 | P0 F | Nacos + Redis 就绪 | 启动分配 | 抢占 [0,1023] 内可用 workerId（Nacos 记录 + Redis 租约双写）|
| LEAF-031 | P0 B | 1024 个实例已占满 | 第 1025 个启动 | 无可用号 → `LEAF_WORKER_ID_UNAVAILABLE` |
| LEAF-032 | P0 S | 持有租约 | 续租成功 | `leaseGoodThroughMillis` 前移，`isIssuable(id,now)` 恒 true |
| LEAF-033 | P0 S | 租约被他人抢占（ownership lost） | 续租检测 | fence：`workerId=-1`，`leaseGoodThroughMillis` 清零，发号侧 fail-fast |
| LEAF-034 | P1 D | Redis 短暂抖动，仍在有效期内 | 单次续租失败 | 容忍（有效期裕度 < TTL − 续租间隔），不误 fence |
| LEAF-035 | P0 D | Redis 持续不可用且有效期已过 | 续租失败超裕度 | fence（宁可熔断发号，不冒撞号风险）|
| LEAF-036 | P1 F | 停机 | `releaseWorkerId` | 释放 Nacos 记录 + Redis 租约，号可被复用 |
| LEAF-037 | P2 N | Nacos 配置含过期未续租的 stale id | 过滤活跃号 | `filterActiveWorkerIds` 剔除无租约的 stale id，避免误判占用 |

### 3.5 号段元数据契约（SQL）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| LEAF-040 | P0 X | — | 校验 `deploy/sql/39-core-admin-meta.sql` 与 `im-database .../schema.sql` | 均含表 `id_meta_info` 及列 `max_id`/`step`/`update_time`/`version`、主键 `pk_id_meta_info`、索引 `idx_id_meta_info_update_time` |

## 4. 非功能（按模块裁剪）

| ID | 优先级/类型 | 场景 | 预期 |
|---|---|---|---|
| LEAF-050 | P0 C | 全局唯一压测 | 多实例 × 多线程各生成百万级 ID（雪花 + 号段），汇总零重复 |
| LEAF-051 | P1 P | 号段吞吐 | 双缓冲下发号无锁热路径，预取不阻塞消费；`step` 越大领段频率越低 |
| LEAF-052 | P1 D | 依赖不可用 | Nacos/Redis 均不可用 → `LEAF_REGISTRY_UNAVAILABLE`；不静默发出可疑 ID |
| LEAF-053 | P2 B | 序列耗尽阻塞 | 单毫秒 4096 序列耗尽时阻塞到下一毫秒，无重号、无异常 |

## 5. 现有自动化基线 + 缺口

**已有测试类**（`im-leaf-service/src/test`）：

| 测试类 | 覆盖 |
|---|---|
| `SnowflakeIDGenImplTest` | 同毫秒单调唯一（LEAF-010）、大幅回拨不挂不重（LEAF-013）、闸门关闭 fail-fast（LEAF-014）、workerId 变更 rebind / 负值 fence（LEAF-015）|
| `NacosSnowflakeWorkerIdAllocatorTest` | 过滤 stale 号（LEAF-037）、ownership lost fence（LEAF-033）、续租前移有效期（LEAF-032）、容忍瞬时 Redis 抖动（LEAF-034）、Redis 不可用且失效则 fence（LEAF-035）|
| `LeafSchemaContractTest` | `id_meta_info` 建表脚本契约（LEAF-040）|
| `ImLeafApplicationTests`（+ `MyThread` 辅助）| 应用上下文/并发冒烟 |

**缺口与补测建议**：
- **P0**：`RedisSegmentIDGenImpl` / `SegmentBuffer` 无单测 → 补 LEAF-020~024（初始化、双缓冲预取切换、耗尽 `LEAF_SEGMENT_EXHAUSTED`、多实例领段不重叠，可用嵌入 Redis + mock repository）。
- **P0**：`IdService` 入参校验无测 → 补 LEAF-003~006（策略未知、count 越界、key 非法）。
- **P0**：全局唯一并发压测无自动化 → 补 LEAF-050（雪花 + 号段跨线程汇总去重）。
- **P1**：号段快照恢复 / 本地兜底路径（LEAF-025/026）无测，且 `localFallbackEnabled` 有重号风险，须专项验证边界。

## 6. 追溯

| 需求 | 用例 ID | 自动化 |
|---|---|---|
| 入口/入参校验 | LEAF-001~007 | 缺（补）|
| 雪花单调唯一/回拨/fence | LEAF-010~016 | `SnowflakeIDGenImplTest`（部分）|
| Redis 号段双缓冲/耗尽切换 | LEAF-020~027 | 缺（补）|
| workerId 租约/fence/耗尽 | LEAF-030~037 | `NacosSnowflakeWorkerIdAllocatorTest`（部分）|
| 号段元数据 SQL 契约 | LEAF-040 | `LeafSchemaContractTest` |
| 全局唯一/吞吐/降级（NFR）| LEAF-050~053 | 缺（补）|

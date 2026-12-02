# im-logging 测试方案（短码 LOG）

> 遵循 [`_TEMPLATE.md`](../_TEMPLATE.md)。用例编号 `LOG-<序号>`；优先级 P0–P3；类型 F/B/N/C/S/D/X/P。
> 覆盖**端到端日志链路**：采集端（业务内嵌）→ 传输 → 中心接收/存储/查询。聚焦线协议契约与两个历史致命阻断的回归。

## 1. 模块概览

- **职责**：集中式日志采集与检索。采集端内嵌于每个服务，异步批量外发；中心 `im-logging` 接收、落库（列式/关系可插拔）、聚合、检索、实时 tail。
- **关键组件**：
  - **采集端**（物理位于 `im-starter-logging`，见 [im-framework.md](im-framework.md) 装配部分）：`HttpLogAppender`（logback appender）→ `AsyncLogSender`（异步队列 + 攒批 + 外发）；属性 `LoggingProperties`（前缀 `lucky.im.logging`）。
  - **中心接收**（`im-logging-service`）：`LogController`（REST `/api/{version}/logs`）、`LenientTimeJacksonConfig`（时间戳宽松解析）、`GzipRequestFilter`（透明解压）、`LoggingApiKeyFilter`（`X-Api-Key` 鉴权）、`LogIngestPipeline`（Disruptor 环形缓冲攒批）、`LogStore` SPI（`PostgresLogStore`/`ClickHouseLogStore`）、`LogQueryService`/`LogAnalysisService`/`LogMaintenanceService`。
  - **RPC**：`LogIngestDubboServiceImpl`/`LogQueryDubboServiceImpl`/`LogAnalysisDubboServiceImpl`。
- **上下游依赖**：全部业务服务（采集端）、PostgreSQL 或 ClickHouse（存储）、Redis、WebSocket（实时 tail）、Dubbo。
- **对外契约**：
  - 批量摄取端点 `POST /api/logs/batch`（`AsyncLogSender` 目标，`LoggingProperties.ingestBatchPath`）；单条 `POST /api/logs`；`Content-Type: application/json`，可选 `Content-Encoding: gzip`，可选 `X-Api-Key`。
  - 日志记录字段（`LogRecordVo`）：`level`/`module`/`service`/`env`/`address`/`message`/`logger`/`timestamp`(epoch 毫秒或 ISO)/`thread`/`traceId`/`spanId`/`requestId`/`userId`/`grayTag`。
  - 结构化 `message` 约定：`event=<域.动作> action= status= k=v`（链路字段由 logback 自动带，勿重复）。
  - `LogStore` SPI：`saveBatch`/`query`/`histogram`/`top`/`deleteByIds`。

## 2. 测试策略（本模块）

- **单元**：`AsyncLogSender`（队列丢弃、攒批、gzip 阈值、HTTP/1.1）；`LenientTimeJacksonConfig`（时间戳三态）；`LogIngestPipeline`（环形缓冲攒批/过载丢弃）。
- **契约**（关键）：采集端外发的线协议（HTTP 版本、endpoint、header、body 结构）↔ 中心接收契约一致；结构化 event 约定。
- **集成**：真实采集端 → 中心（含 h2c/gzip/时间戳边界）端到端；`LogStore` 落库/查询/聚合/保留。
- **高风险区（两个历史致命阻断，必回归）**：
  1. **h2c 413**：`HttpClient` 默认 HTTP/2 → 明文 h2c 升级握手（带 body 的 Upgrade 请求）被服务端 Netty 回 **413** → 整批被拒（各模块日志发不出的真因）。修复：`AsyncLogSender` 强制 `.version(HTTP_1_1)`。**curl 默认 HTTP/1.1 会掩盖此问题，必须用 Java `HttpClient` 复现**。
  2. **时间戳 400**：采集端发 epoch 毫秒（数字）→ `LogRecordVo.timestamp` 为 `LocalDateTime`，jsr310 默认拒收裸数字 → 整批反序列化 **400** → 日志全丢。修复：`LenientTimeJacksonConfig` 兜底。

## 3. 功能用例（按子域分表）

### 3.1 采集端外发（AsyncLogSender / HttpLogAppender）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| LOG-001 | P0 S | 服务端 `http2.enabled=true` | 采集端外发一批日志 | `AsyncLogSender` 用 **HTTP/1.1** 发 `POST /api/logs/batch`，**不触发 h2c 升级、不被 413**（回归 h2c 阻断）|
| LOG-002 | P0 D | 队列 `queueCapacity`(默认 8192) 满 | 业务线程高频打日志 | `offer` 非阻塞，满即丢弃并计数（`getDropped`）；**业务线程零阻塞**（永不因日志外发卡住业务）|
| LOG-003 | P1 F | `batchSize`(200)/`flushIntervalMs`(500) | 连续产生日志 | 攒批：满 batchSize 或到 flush 周期即发；一轮尽量排空队列 |
| LOG-004 | P1 D | `maxInFlight`(4) 信号量 | 中心慢 | 在途请求封顶，回压落到**发送线程**（非业务）；队列随之填满由 offer 丢弃兜底，不无界堆积 |
| LOG-005 | P1 F | `gzipEnabled=true` | 批量体 ≥512B 且压缩后更小 | 加 `Content-Encoding: gzip`；<512B 或压后更大则发明文 |
| LOG-006 | P1 S | 配置 `apiKey` | 外发 | 带 `X-Api-Key` 头 |
| LOG-007 | P2 D | 单次序列化失败 / 网络异常 | 发送 | 发送线程**不退出**（吞异常继续），单批丢弃不拖垮整条外发 |
| LOG-008 | P2 F | 停机 | `stop()` | best-effort `drainRemaining` 排空剩余队列 |

### 3.2 中心接收 / 时间戳宽松解析（LenientTimeJacksonConfig）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| LOG-010 | P0 S | 采集端发 `timestamp` = epoch 毫秒（数字） | `POST /api/logs/batch` | `LenientTimeJacksonConfig` 按 epoch 毫秒解析为 `LocalDateTime`，**不再 400**（回归时间戳阻断）|
| LOG-011 | P1 B | `timestamp` = ISO 字符串 | 摄取 | 按 ISO 解析 |
| LOG-012 | P1 B | `timestamp` 空/缺失 | 摄取 | 留 null，由服务端补 `now()` |
| LOG-013 | P0 N | 批中单条 `timestamp` 坏值 | 摄取 | 单条坏时间戳不再打挂整批（宽松解析或该条兜底）|

### 3.3 传输透明解压 / 鉴权（GzipRequestFilter / LoggingApiKeyFilter）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| LOG-020 | P0 F | 请求带 `Content-Encoding: gzip` | 摄取 | `GzipRequestFilter` 透明解压后交下游控制器 |
| LOG-021 | P1 F | 无 gzip 头 | 摄取 | 原样透传不解压 |
| LOG-022 | P0 S | 中心配置 `lucky.im.logging.api-key` 非空 | 请求 `/api/logs*` 缺/错 `X-Api-Key` | 401 `unauthorized` |
| LOG-023 | P2 S | `api-key` 未配置（空） | 请求 | 放行（本地/内网默认不强制）|

### 3.4 摄取管道 / 存储 / 查询（LogIngestPipeline / LogStore / LogQueryService）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| LOG-030 | P0 F | 管道已 `start` | 摄取批 | 环形缓冲攒批 → `logStore.saveBatch` + 逐条 `analysisService.aggregate` |
| LOG-031 | P0 D | 管道未 `start` | `offer` | 安全返回 false，不 NPE（`LogIngestPipelineTest` 已覆盖）|
| LOG-032 | P1 D | 环形缓冲过载 | 高速摄取 | 过载丢弃并计数（`event=logging.pipeline action=offer status=dropped`），不阻塞 |
| LOG-033 | P1 F | 存储可插拔 | 切 `PostgresLogStore` / `ClickHouseLogStore` | `LogStore` SPI 语义一致：`query`/`histogram`/`top` 结果结构不变 |
| LOG-034 | P1 F | 已落库 | `GET /api/logs?...`、`/stats/overview`、`/stats/histogram`、`/aggs/top/services` | 按条件返回分页/聚合，字段完整 |
| LOG-035 | P2 F | 保留策略 | `DELETE /api/logs/before?cutoff=` | `LogMaintenanceService`/`deleteByIds` 清理过期日志 |
| LOG-036 | P2 F | Dubbo | `LogIngestDubboService`/`LogQueryDubboService` | RPC 摄取/查询与 REST 同源，契约一致 |

### 3.5 结构化约定 / 级别纪律 / 投递级别

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| LOG-040 | P1 X | 结构化 event 约定 | 抽样各模块日志 | `message` 形如 `event=<域.动作> action= status= k=v`；链路字段（traceId/spanId/…）由 logback 自动带、不在 message 重复 |
| LOG-041 | P1 X | 级别纪律 | 业务异常 vs 意外异常 | 业务异常 WARN **不打栈**；意外异常 ERROR **带栈** |
| LOG-042 | P1 F | `lucky.im.logging.http-level`（默认 WARN） | 调为 INFO | 中心投递级别随之放宽（关键 INFO 也集中检索）；默认 WARN 降噪（见 `deploy/docs/logging-conventions.md`）|

## 4. 非功能（按模块裁剪）

| ID | 优先级/类型 | 场景 | 预期 |
|---|---|---|---|
| LOG-050 | P0 D | 中心不可用 | 采集端在途封顶 + 队列丢弃兜底，**业务不受影响**、不 OOM |
| LOG-051 | P1 P | 高吞吐摄取 | Disruptor 攒批 + 列式批写，追平即冲刷、突发攒批；单机稳态摄取达标 |
| LOG-052 | P2 X | 端到端复现工装 | 用 **Java HttpClient**（非 curl）复现 h2c/时间戳边界（curl 默认 1.1 掩盖真相）|

## 5. 现有自动化基线 + 缺口

**已有测试类**：

| 测试类 | 覆盖 |
|---|---|
| `GzipRequestFilterTest`（im-logging-service）| gzip 解压 / 非 gzip 透传（LOG-020/021）|
| `LogIngestPipelineTest`（im-logging-service）| 攒批入存储与聚合、未启动 offer 安全返回（LOG-030/031）|
| `ImLoggingApplicationTests` | 上下文冒烟 |

**缺口与补测建议**：
- **P0**：`AsyncLogSender` 的 **HTTP/1.1** 约束无测 → 补 LOG-001（对着开启 http2 的服务端断言不被 413；**必须用 Java HttpClient 复现**，防有人改回默认 HTTP/2 再犯全域日志丢失）。
- **P0**：`LenientTimeJacksonConfig` 无测 → 补 LOG-010~013（数字 epoch / ISO / 空 / 坏值四态解析）。
- **P0**：`AsyncLogSender` 队列丢弃/攒批/gzip 阈值/maxInFlight 无单测 → 补 LOG-002~005。
- **P1**：`LoggingApiKeyFilter` 无测 → 补 LOG-022/023。
- **P1**：`LogStore` SPI 双实现语义一致性无测 → 补 LOG-033。

## 6. 追溯

| 需求 | 用例 ID | 自动化 |
|---|---|---|
| 采集端外发（HTTP/1.1 抗 h2c）| LOG-001~008 | 缺（补，含 h2c 回归）|
| 时间戳宽松解析 | LOG-010~013 | 缺（补）|
| 透明解压 / ApiKey | LOG-020~023 | `GzipRequestFilterTest`（部分）|
| 摄取管道 / 存储 / 查询 | LOG-030~036 | `LogIngestPipelineTest`（部分）|
| 结构化约定 / 级别 / 投递级别 | LOG-040~042 | 缺 |
| 可靠性 / 吞吐 / 复现工装（NFR）| LOG-050~052 | 缺 |

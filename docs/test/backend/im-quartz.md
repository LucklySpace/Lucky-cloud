# im-quartz 测试方案（短码 QRTZ）

> 遵循 [`_TEMPLATE.md`](../_TEMPLATE.md)。用例编号 `QRTZ-<3位>`；优先级 P0–P3；类型 功能F/边界B/负向N/并发C/降级D/幂等I/兼容X。

## 1. 模块概览

- **职责**：对标 xxl-job 的分布式任务调度中心。以数据库任务表为唯一权威源，把任务定义翻译成 Quartz JobDetail/Trigger 管理生命周期；支持本地（LOCAL）与远程（REMOTE，Dubbo 泛化）执行、失败重试、超时判定、告警外呼、执行日志留存。
- **关键组件**（真实类名）：
  - `TaskDubboServiceImpl`（`@DubboService`，im-system 管理端唯一入口）：增删改（`addTask`/`updateTask`/`deleteTask`）、状态流转（`start`/`stop`/`pause`/`resume`/`triggerTask`/`batchStart`/`batchStop`）、查询（`findByPage`/`countByQuery`/`findLogsByPage`）、入口校验 `validate`。
  - `TaskScheduleManager`：任务 ⇆ Quartz 编排；JobKey=`jobName@jobGroup`；`schedule`（幂等重建）/`unschedule`/`pause`/`resume`/`triggerNow`；`buildTrigger`（CRON/FIXED_RATE/FIXED_DELAY 各自 Trigger）。
  - `DispatchJob`（调度核心 Job）：现读任务定义 → 执行（LOCAL Bean / REMOTE Dubbo 泛化）→ 写 `TaskLogEntity` → 失败重试（one-shot 触发器，重试轮次经 JobDataMap 传递）→ FIXED_DELAY 执行完自排下一次；有界执行 `executeWithTimeout`。
  - `SerialDispatchJob extends DispatchJob`（`@DisallowConcurrentExecution` + `@PersistJobDataAfterExecution`）：SERIAL 并发策略，集群范围同 JobKey 不并发。
  - `RemoteJobExecutor`：Dubbo 泛化调用业务侧 `JobHandlerService.execute(handlerName, params)`；以执行器 **appName 作 group**；按 `appName+timeout+loadbalance` 缓存 `ReferenceConfig`；`RouteStrategy → Dubbo loadbalance` 映射。
  - `QuartzSchedulerConfig`：把 Spring `ApplicationContext` 塞进 SchedulerContext（供反射建的 Job 取 Bean）；`jobExecutionExecutor` 线程池（仅超时任务用）；`ApplicationReadyEvent` **启动对账**（以 task_info 为权威补注册 RUNNING 任务）。
  - `EnumCodeConverters`（JPA `AttributeConverter`，`autoApply=true`）：枚举 ⇆ **code(int)**，刻意不用 ORDINAL。
- **枚举**（`im-quartz-rpc-api`，均 `BaseEnum` code）：`ScheduleType`（CRON0/FIXED_RATE1/FIXED_DELAY2）、`ConcurrencyStrategy`（SERIAL0/PARALLEL1）、`TriggerType`（LOCAL0/REMOTE1）、`RouteStrategy`（ROUND_ROBIN0/RANDOM1/LEAST_ACTIVE2/CONSISTENT_HASH3）、`TaskStatus`（STOPPED0/RUNNING1/PAUSED2）。
- **上下游依赖**：
  - **Quartz JDBC JobStore 集群**（`application.yml`：`instanceName=LuckySchedulerCluster`、`instanceId=AUTO`、`isClustered=true`、`clusterCheckinInterval=15000`、`driverDelegateClass=PostgreSQLDelegate`、`acquireTriggersWithinLock=true`、`misfireThreshold=60000`、`threadCount=10`）——`qrtz_*` 表行锁保证同一触发只被一个节点抢到。
  - 元数据/日志表（JPA `TaskInfoRepository`/`TaskLogRepository`）与 `qrtz_*` 表同在 im-system 管理库。
  - Dubbo consumer（REMOTE 泛化调用业务执行器）；`AlarmNotifier`/`WebhookAlarmNotifier`（重试耗尽外呼）。
- **对外契约**：Dubbo `TaskDubboService`/`AlarmDubboService`；被调方契约 `JobHandlerService.execute(String handlerName, String params)`；`LocalJob.execute(String jobData)`。

## 2. 测试策略（本模块）

- **单元/切片**为主：入口校验 `validate`、Trigger 构造、`RouteStrategy→loadbalance` 映射、枚举 code 往返、告警旁路不抛。
- **Repository 切片**（`@DataJpaTest` + `jpatest.yml`）：JPQL 语义（`findByStatus` 经 converter 过滤、`deleteByStartTimeBefore` 计数）。
- **集成（重）**：Quartz 集群行锁「同一触发只跑一次」、启动对账幂等、FIXED_DELAY 自排链、重试 one-shot 触发链、REMOTE 泛化调用——需真实 Quartz+PG+Dubbo，列为 P0 缺口。
- **高风险区（P0）**：集群不重复执行；FIXED_DELAY 续排断链（`scheduleNextFixedDelayIfNeeded` 失败即任务链中断）；重试耗尽必须写终态/告警；枚举 code 落库（错位=历史数据全乱）；REMOTE 泛化的 group=appName 路由。

## 3. 功能用例（按子域分表）

### 3.1 任务定义与校验（`TaskDubboServiceImpl.validate` / `addTask` / `updateTask`）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| QRTZ-001 | P0 F | 合法 REMOTE+CRON 定义 | `addTask` | 落库成功，状态强制 `STOPPED`（显式 start 才进调度），返回 id |
| QRTZ-002 | P0 N | CRON 表达式非法 | `addTask`/`updateTask` | `CronExpression.isValidExpression` 拒绝，抛 `CRON 表达式不合法` |
| QRTZ-003 | P0 N | FIXED_RATE 无 repeatInterval（或 ≤0） | `validate` | 抛 `FIXED_* 任务的 repeatInterval 必须为正` |
| QRTZ-004 | P0 N | REMOTE 缺 appName 或 jobHandler | `validate` | 抛 `REMOTE 任务必须指定 appName 与 jobHandler` |
| QRTZ-005 | P0 N | LOCAL 缺 jobClass | `validate` | 抛 `LOCAL 任务必须指定 jobClass` |
| QRTZ-006 | P1 N | 已存在同 jobName@jobGroup | `addTask` | 抛 `同名任务已存在`（唯一约束前置校验） |
| QRTZ-007 | P1 F | RUNNING 任务改 cron/间隔 | `updateTask` | 落库后 `scheduleManager.schedule` 重建，使新定义立即生效；`copy` 不覆写 id/status/时间戳 |
| QRTZ-008 | P2 F | 非 RUNNING 任务改定义 | `updateTask` | 仅落库不重排（状态由 start/stop/pause 单独流转） |

### 3.2 状态机流转（`start`/`stop`/`pause`/`resume`/`trigger`/`delete`）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| QRTZ-009 | P0 F | STOPPED 任务 | `startTask` | 置 RUNNING 并 `schedule` 进调度器 |
| QRTZ-010 | P0 F | RUNNING 任务 | `stopTask` | 置 STOPPED 并 `unschedule`（摘除全部触发器，含在途重试） |
| QRTZ-011 | P1 N | 非 RUNNING 任务 | `pauseTask` | 抛 `仅运行中任务可暂停` |
| QRTZ-012 | P1 N | 非 PAUSED 任务 | `resumeTask` | 抛 `仅暂停任务可恢复` |
| QRTZ-013 | P1 N | 非 RUNNING 任务 | `triggerTask`（执行一次） | 抛 `仅运行中任务可手动触发，请先启动` |
| QRTZ-014 | P1 F | RUNNING 任务 | `triggerTask` | `triggerNow` 立即触发一次，不改状态 |
| QRTZ-015 | P1 F | RUNNING 任务 | `deleteTask` | 先 `unschedule` 再删元数据（防半删）；`unschedule` 幂等 |
| QRTZ-016 | P2 F | 批量 id（含个别非法） | `batchStart`/`batchStop` | 逐个 try，跳过失败项并 WARN，返回成功数 |
| QRTZ-017 | P2 F | 停止态任务 | `triggerNow`（内部路径） | 挂临时 durable Job + MANUAL 一次性触发，执行后 Job 保留、无排程 |

### 3.3 Trigger 构造与并发策略（`buildTrigger` / `jobClassOf`）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| QRTZ-018 | P0 F | ScheduleType=CRON | `buildTrigger` | 构造 CronTrigger，misfire=`FireAndProceed`（错过窗口合并补一次，不轰炸） |
| QRTZ-019 | P0 F | FIXED_RATE，interval>0 | `buildTrigger` | SimpleTrigger `repeatForever`，misfire=`NextWithRemainingCount` |
| QRTZ-020 | P0 F | FIXED_DELAY | `buildTrigger` | 只排「第一枪」one-shot（`startNow`），后续由 DispatchJob 自排 |
| QRTZ-021 | P0 N | FIXED_* 且 interval≤0 | `buildTrigger` | 抛 `repeatInterval 必须为正` |
| QRTZ-022 | P0 F | ConcurrencyStrategy=SERIAL | `jobClassOf` | 返回 `SerialDispatchJob.class`；PARALLEL → `DispatchJob.class` |
| QRTZ-023 | P1 I | 同 JobKey 已存在 | `schedule` | 先 `deleteJob` 再重建（幂等） |

### 3.4 执行、重试、FIXED_DELAY 自排（`DispatchJob`）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| QRTZ-024 | P0 F | RUNNING 的 LOCAL 任务 | 触发 | `resolveLocalJob`（先 Bean 名后类全名）执行，写成功日志（含 executionNode/executionTime/result） |
| QRTZ-025 | P0 F | RUNNING 的 REMOTE 任务 | 触发 | 经 `RemoteJobExecutor` Dubbo 泛化调用，结果入日志 |
| QRTZ-026 | P0 F | 任务非 RUNNING（暂停/停止竞态窗口内触发） | 触发 | 跳过执行，不落业务副作用 |
| QRTZ-027 | P0 F | 任务已被删除 | 触发 | `findById` 空，记 WARN 跳过 |
| QRTZ-028 | P0 F | 执行抛异常且 retryRound<retryCount | 触发 | 补挂 RETRY one-shot 触发器（延后 `retryInterval` 秒，轮次+1），每次重试独立成一行日志 |
| QRTZ-029 | P0 F | 重试耗尽（retryRound≥retryCount） | 触发 | 记 ERROR，经 `AlarmNotifier` 外呼；失败/超时区分告警类型 |
| QRTZ-030 | P0 F | FIXED_DELAY 任务本轮（retryRound=0）结束 | finally | `scheduleNextFixedDelayIfNeeded` 续排下一次（now+interval ms）；重试轮（retryRound>0）不续排 |
| QRTZ-031 | P0 F | 任务配 timeout>0 且执行体超时 | `executeWithTimeout` | `future.get(timeout)` 抛超时 → `cancel(true)` 中断 → 抛 `JobTimeoutException`；`isTimeout` 识别走超时告警 |
| QRTZ-032 | P1 B | timeout=0 | `executeWithTimeout` | 零开销直跑，不卸载线程池 |
| QRTZ-033 | P1 N | LOCAL jobClass 对应 Bean 未实现 `LocalJob` | `resolveLocalJob` | 抛 `未实现 LocalJob` |
| QRTZ-034 | P1 D | 执行日志落库失败 | `saveQuietly` | 记 ERROR 但不影响任务执行/续排 |

### 3.5 远程执行与路由（`RemoteJobExecutor`）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| QRTZ-035 | P0 F | appName=svcA | `execute` | 以 appName 作 Dubbo `group`，泛化 `$invoke("execute", [handlerName, params])` |
| QRTZ-036 | P0 F | RouteStrategy 各取值 | `loadbalanceOf` | RANDOM/LEAST_ACTIVE/CONSISTENT_HASH/ROUND_ROBIN 正确映射到 Dubbo 规则；null → ROUND_ROBIN |
| QRTZ-037 | P1 F | 同 appName+timeout+loadbalance 多次调用 | `referenceFor` | 复用缓存的 `ReferenceConfig`（不重复建引用）；`check=false`（执行器可后启动）、`retries=0`（不叠加 Dubbo 重试） |
| QRTZ-038 | P1 N | 执行器不存在/抛业务异常 | `execute` | 异常上抛，由 DispatchJob 统一记日志与重试判定 |

### 3.5b Phase2（2026-08-18，对标 xxl-job）：阻塞策略 / 分片广播 / 子任务链 / 过期策略 / 触发来源 / 执行器与看板

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| QRTZ-050 | P0 F | 阻塞策略 DISCARD_LATER，任务上一轮仍在执行（任意节点） | 新触发到达 | `ClusterExecutionGuard.inFlightAhead` 查 `qrtz_fired_triggers`（同 job、EXECUTING、比自己**更早**触发；同毫秒按 entry_id 全序）→ 记一行跳过日志（success=false，resultMsg 含「丢弃后续」与节点名），**不重试不告警**；实测 FIXED_RATE 2s × sleep 7s：1 行成功 + 连续跳过行 |
| QRTZ-051 | P0 C | 两节点几乎同时触发同任务 | 双方判定 | 只有较晚（或 entry_id 较大）一方让路，绝不双双丢弃；查询失败 fail-open 按无在途 |
| QRTZ-052 | P1 F | COVER_EARLY，上一轮在本节点执行中 | 新触发 | 取消本节点在途 Future（`LOCAL_IN_FLIGHT`，中断线程）后执行，resultMsg 前缀「已中断本节点上一轮执行」；上一轮在其它节点 → 记「无法跨节点中断，本轮并行」后执行；COVER_EARLY 即使 timeout=0 也卸到独立线程以便可中断 |
| QRTZ-053 | P0 F | REMOTE + SHARDING_BROADCAST，执行器 2 实例 | 触发一次 | `RemoteJobExecutor.listProviderAddresses`（注册中心引用的 Dubbo 目录）→ 每实例一份**直连**引用（`dubbo://host:port`，按地址缓存、下线自动销毁）定向调用；每分片一行日志（shardIndex/shardTotal、executionNode=`节点 → host:port`）；执行器经 `JobContext.shardIndex()/shardTotal()/taskId()/logId()`（Dubbo attachment）读到上下文；实测 im-database ×2：`shard=0/2@20884` 与 `shard=1/2@20886` |
| QRTZ-054 | P0 N | 分片广播且执行器无在线实例 | 触发 | 记一行失败日志（shardTotal=0，「无在线实例」）并抛异常 → 走重试/告警（不静默成功） |
| QRTZ-055 | P1 N | 分片广播中任一分片失败 | 汇总 | 抛「N/M 个分片失败」→ 本轮失败，重试**重新广播全部分片**（实例可能变化，处理器须按分片幂等） |
| QRTZ-056 | P0 F | 任务 childTaskIds=子任务 ID，子任务 RUNNING 且已注册 | 父任务成功 | 以 CHILD 组 one-shot 触发子任务，子日志 triggerSource=PARENT(3)、parentLogId=父日志 id；子任务不存在/非运行/未注册/指向自身 → 只记日志跳过；父任务失败不触发 |
| QRTZ-057 | P1 F | misfireStrategy | `buildTrigger` | CRON：FIRE_ONCE_NOW→FireAndProceed（默认，与旧行为一致）/ DO_NOTHING→DoNothing；FIXED_RATE：NowWithRemainingCount / NextWithRemainingCount |
| QRTZ-058 | P1 F | 触发来源 | `resolveSource` | 触发器显式携带优先（手动=1/父任务=3）→ retryRound>0 或 RETRY 组=2 → 实际触发晚于计划 >60s=过期补跑(4) → 调度(0)；日志按来源可筛 |
| QRTZ-059 | P1 F | 「执行一次」带 params | `triggerTask(id, params)` | 一律 MANUAL 组 one-shot（携带 KEY_PARAMS/KEY_TRIGGER_SOURCE），仅本次用覆盖参数（重试轮沿用同一覆盖）；实测执行器回显 override 参数 |
| QRTZ-060 | P1 F | 执行日志两阶段 | 任意执行 | 执行前先落「进行中」行（end_time 空，logId 下发执行器），结束回写 success/耗时/结果；未结束行看板不计入、UI 显示「进行中」 |
| QRTZ-061 | P1 F | 执行器视图 | `listExecutors` | 按任务 appName 聚合：在线实例地址（Dubbo 目录）、任务数/运行中数、目录不可用 discoverable=false |
| QRTZ-062 | P1 F | 看板 | `dashboard(days)` | 任务总/运行/暂停/停止、执行器数、在线调度节点数（qrtz_scheduler_state 心跳未过期）、今日调度/成功/失败/成功率、近 N 日趋势、失败 Top10 |
| QRTZ-063 | P2 F | 触发预览 | `previewTriggerTimes(dto, n)` | CRON 用 Quartz CronExpression 计算接下来 n 次；FIXED_* 按间隔递推；非法 cron 抛 IllegalArgumentException（后台 400） |
| QRTZ-064 | P1 F | 告警邮件 | 重试耗尽/超时 | 除 webhook 外，`NotificationCenterAlarmNotifier` 经 im-push 通知中心（模板 `job.alarm` EMAIL，收件 alarmEmail 逗号分隔）发邮件；无收件人/通道关/im-push 不可达均只记日志不抛 |

### 3.6 枚举 code 转换与 Repository 语义

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| QRTZ-039 | P0 F | 各枚举 | `EnumCodeConverters` 往返 | `convertToDatabaseColumn`/`convertToEntityAttribute` 按 code 双向一致；null/未知 code → null |
| QRTZ-040 | P0 X | RUNNING(code=1) 数据 | `findByStatus(RUNNING)` | 经 converter 正确过滤仅 RUNNING（不受枚举顺序影响） |
| QRTZ-041 | P1 F | 存在过期日志 | `deleteByStartTimeBefore` | 只删早于阈值的行并返回删除条数；无匹配则 no-op 返回 0 |

### 3.7 启动对账（`QuartzSchedulerConfig.reconcileOnReady`）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| QRTZ-042 | P0 F | 库中有 RUNNING 任务但调度器未注册（冷启动/新节点入集群） | `ApplicationReadyEvent` | 对未注册的 RUNNING 任务补 `schedule`，记录 running/补注册数 |
| QRTZ-043 | P0 I | RUNNING 任务已注册 | 对账 | `checkExists` 命中则跳过（幂等，多实例并发对账最终一致） |
| QRTZ-044 | P1 D | 对账过程抛异常 | 对账 | 记 ERROR 但不阻断启动（可经管理端手动启停收敛） |

## 4. 非功能（裁剪）

| ID | 优先级/类型 | 关注点 | 预期 |
|---|---|---|---|
| QRTZ-N01 | P0 C | 集群多节点同一触发 | `qrtz_*` 行锁（`isClustered`+`acquireTriggersWithinLock`）保证同一触发只被一个节点执行一次 |
| QRTZ-N02 | P0 D | FIXED_DELAY 续排失败 | `scheduleNextFixedDelayIfNeeded` 抛错记 ERROR 会**中断任务链**——需监控/告警，评估补偿（对账不覆盖 FIXED_DELAY 自排链断裂） |
| QRTZ-N03 | P1 P | timeout 任务并发上限 | 受 Quartz `threadCount=10` 天然约束，`jobExecutionExecutor` cached 池空闲回收 |
| QRTZ-N04 | P1 D | 告警 webhook 未配置/被禁 | `WebhookAlarmNotifier` no-op，便捷方法永不抛（旁路失败不影响任务） |
| QRTZ-N05 | P2 X | 链路 traceId | `DispatchJob` 每次触发 `TraceContext.begin()`，REMOTE 经 Dubbo consumer filter 透传到执行器，调度↔执行器日志串联 |

## 5. 现有自动化基线 + 缺口

**已有测试类**（`im-quartz-service/src/test`）：
- `TaskDefinitionTest`——`validate` 全负向（非法 cron/缺间隔/缺 handler/缺 jobClass）、合法 REMOTE+CRON、`jobClass` 非 Bean 也接受、Trigger 构造（cron/fixed-rate/fixed-delay 各自）、`jobClassOf` 选类。
- `RemoteJobExecutorTest`——`RouteStrategy → Dubbo loadbalance` 映射 + null 回退轮询。
- `EnumCodeConvertersTest`——枚举按 code 往返、null/未知 code 处理。
- `RepositorySqlSemanticsTest`（`@DataJpaTest` + `jpatest.yml`）——`deleteByStartTimeBefore` 计数/no-op、`findByStatus` 经 converter 过滤。
- `WebhookAlarmNotifierTest`——未配置/禁用 no-op、便捷方法不抛。
- **Phase2**：`DispatchJobPhase2Test`（触发来源判定 / childIds 解析 / COVER_EARLY 本地中断语义）、`ClusterExecutionGuardTest`（更早在途才让路 / 自身排除 / 同毫秒 entry_id 全序只一方让路 / 查询失败 fail-open）、`TaskScheduleManagerTriggerTest`（misfire 映射 / 仅 SERIAL 用 @DisallowConcurrentExecution 类）、`NotificationCenterAlarmNotifierTest`、`TaskDefinitionTest` 增分片仅 REMOTE / childTaskIds 校验、`EnumCodeConvertersTest` 增新枚举 append-only 与未知 code 兜底；`DispatchJobTest.serialTimeout…` 更新为「进行中行 + 回写」两次 save 语义。**E2E 实测**（im-quartz + im-database×2）：分片广播 2 分片落 2 实例 / 子任务链 parentLogId / 带参触发 / DISCARD_LATER 跳过行 / 执行器列表 2 地址 / 看板 / 预览。

**缺口与补测建议**：
- **P0（集成，最大缺口）**：Quartz 集群行锁「同一触发只跑一次」、启动对账幂等（QRTZ-042/043）、FIXED_DELAY 自排链（QRTZ-030）、重试 one-shot 触发链与轮次传递（QRTZ-028/029）、超时中断（QRTZ-031）——均需真实 Quartz+PG，当前无集成测试。建议 Testcontainers PostgreSQL + 内嵌调度。
- **P0**：REMOTE 泛化「group=appName」的端到端调用（QRTZ-025/035）缺 Dubbo 集成验证。
- **P1**：`TaskDubboServiceImpl` 状态机流转与「落库先于调度、调度失败回滚」的事务边界（QRTZ-009~015）无自动化。
- **P1**：`DispatchJob` 非 RUNNING 跳过、任务被删跳过（QRTZ-026/027）无单测——可用 Mockito 造 `JobExecutionContext`。

## 6. 追溯

| 需求 | 用例 ID | 自动化 |
|---|---|---|
| 定义校验 | QRTZ-001~008 | `TaskDefinitionTest` |
| 状态机流转/删除 | QRTZ-009~017 | 缺 |
| Trigger 构造/并发策略 | QRTZ-018~023 | `TaskDefinitionTest` |
| 执行/重试/FIXED_DELAY/超时 | QRTZ-024~034 | 缺（P0 集成） |
| REMOTE 泛化 + 路由 | QRTZ-035~038 | `RemoteJobExecutorTest`（映射部分） |
| 枚举 code + Repo 语义 | QRTZ-039~041 | `EnumCodeConvertersTest`/`RepositorySqlSemanticsTest` |
| 启动对账 | QRTZ-042~044 | 缺（P0 集成） |
| 非功能（集群/告警/trace） | QRTZ-N01~N05 | `WebhookAlarmNotifierTest`（告警部分） |

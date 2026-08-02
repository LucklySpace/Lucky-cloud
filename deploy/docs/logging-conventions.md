# 日志规范（全模块统一）

目标：**接口 / 关键业务节点 / 异常** 三类日志格式统一、级别清晰、链路可串、一键定位，向主流可观测架构看齐。
开发者仍用原生 `log.info/warn/error/debug`，无需引入新 API——统一靠**格式约定 + 共享地基**达成。

---

## 1. 每行都带的链路字段（自动，勿手写）

logback pattern（`im-starter-logging` 的 `logback-defaults.xml`）已在**每一行**注入下列字段，业务日志里**不要重复**：

```
service=<服务名> env=<环境> traceId=<链路> spanId=<跨度> requestId=<请求> userId=<用户>
```

- 来源：入站由 `TraceIdFilter`(servlet) / `TraceWebFilter`(reactive) 从请求头读取或生成，写入 MDC；
  经 `im-starter-dubbo` 的 Filter 随 RPC 透传；`@Async`/线程池由 MDC 装饰器透传。
- **定位一条链路**：拿到任意一行的 `traceId`，`grep traceId=xxxx` 即可串起跨服务全过程。

## 2. 结构化消息约定：`event=<域.动作>`

**关键业务节点**与**异常**的消息，统一以 `key=value` 结构书写，首字段固定为 `event`：

```
<简短中文说明>: event=<域.动作> action=<动作> status=<结果> <业务键>=<值> ...
```

- `event`：`<域>.<对象>`，如 `message.outbox`、`notification.delivery`、`user.session`、`http.request`、`exception`。
- `action`：动词，如 `send`/`recover`/`retry`/`push`/`parse`/`route`。
- `status`：`success|ok` / `failed` / `skipped` / `exhausted` / `fallback` 等。
- 业务键：`messageId=` `userId=` `broker=` `costMs=` … 一律 `key=value`，值含空格用不含空格的表达或去空格。
- **不要**把 traceId/userId 再写进消息（pattern 已带）。

示例（均取自现网 im-message，已是此约定）：
```java
log.info ("恢复待投递 outbox 完成: event=message.outbox action=recover status=success scanned={} recovered={}", scanned, recovered);
log.warn ("实时控制消息推送失败: event=message.realtime action=push status=failed code={} userId={} broker={} reason={}", code, uid, broker, reason);
log.error("消息分发循环异常: event=message.dispatch action=loop status=failed workerIndex={}", i, ex);
```

**定位方式**：`grep 'event=message.outbox'`、`grep 'status=failed'`、`grep 'event=message.outbox.*userId=1001'`。

## 3. 级别规范（严谨、少噪音）

| 级别 | 用途 | 是否打异常栈 |
|---|---|---|
| `ERROR` | 意外故障、需人工介入（未捕获异常、依赖不可用、数据不一致） | **是**（传 `ex`）|
| `WARN`  | 预期内的异常路径（业务校验失败、降级、重试、限流、被拒） | **否**（只记 reason，别传 `ex` 免刷栈）|
| `INFO`  | 关键业务里程碑与状态迁移（启动完成、恢复完成、重要动作成功），**稀疏** | 否 |
| `DEBUG` | 排障细节流水（跳过原因、分支命中） | 否 |

要点：**业务异常（`BusinessException` 等）不是 ERROR、不打栈**——它是预期结果，记 WARN 即可；只有真正意外才 ERROR 带栈。

### 3.1 两条红线（严谨）

- **绝不记录敏感数据**：密码、验证码、短信码、token/密钥、完整请求体、手机号/证件号明文一律不进日志；接口入口日志只放 ID / 类型 / 数量等非敏感键。
- **热路径降级**：高频接口（发号、心跳、拉流、批量拉取等）的"入口一条"用 `log.debug` 而非 `info`，避免刷屏；普通业务接口用 `info`。

### 3.2 接口入口一条

每个 controller 映射方法入口打一条动作日志（普通接口 INFO、热路径 DEBUG）：
```java
log.info("登录请求: event=auth.login action=login status=received account={} device={}", account, device); // 注意:不打 password
```
不要打"进入/离开 controller"这类与自动接口日志重复的内容。

## 4. 接口日志（自动，无需手写）

`TraceIdFilter`/`TraceWebFilter` 在请求完成时输出：
```
接口请求完成: event=http.request action=complete method= path= status= costMs= clientIp= userAgent= userId=
```
- 采样：正常请求按 `lucky.im.logging.request-log-sample-rate`（默认 1%）；**4xx/5xx 与慢请求（≥`slow-request-threshold-ms`，默认 1s）必打**。
- 无需在 controller 里再手写"进入/离开"日志。

## 5. 异常日志（共享基类，各模块只留专属）

- 共享基类：`AbstractGlobalExceptionHandler`（servlet 在 `im-starter-general`，reactive 在 `im-starter-general-webflux`）。
- 各模块只写一个空壳继承它、声明为 advice；**模块专属异常**（如 OSS 的 `FileException`）在子类补 `@ExceptionHandler`：
  ```java
  @RestControllerAdvice(basePackages = "com.xy.lucky")
  @Order(Ordered.HIGHEST_PRECEDENCE)
  public class GlobalExceptionHandler extends AbstractGlobalExceptionHandler { }
  ```
- 统一输出 `event=exception scope=<域> code=<业务码> path=<请求路径> reason=<原因>`，级别按第 3 节。

## 6. 中心化采集（im-logging）

- 所有服务经 `HttpLogAppender` 把日志批量投递到 im-logging（Postgres/ClickHouse 可切）。
- **投递级别**默认 `WARN`（降噪）：由 `lucky.im.logging.http-level` 控制；需要把关键业务 `INFO` 也集中检索时改为 `INFO`。
- 本地始终落 `info/warn/error` 三份滚动文件（`~/logs/lucky-cloud/<service>/`）。

## 7. 落地清单（新模块或迁移旧模块）

1. `logback-plus.xml` 只留一行 `<include resource="logback-defaults.xml"/>`（继承共享基线）。
2. 异常处理器改成空壳继承共享基类，删掉重复的通用处理方法，只留模块专属。
3. 业务关键节点/异常按第 2、3 节写 `event=` 结构化消息与正确级别。
4. 不手写链路字段、不在 controller 手写进出日志。

## 8. 分布式追踪（可选，默认关）

现状：链路只有**自定义 traceId**（MDC + 日志 + `X-Trace-Id` 头 + Dubbo 透传），能 `grep` 串日志，但**没有 span 可视化**（跨服务调用图、各段耗时）。仅有 Prometheus 指标，无 tracing 后端。

要补上分布式追踪，标准做法是引入 **Micrometer Tracing（OTel bridge）+ OTLP 导出**，接 Jaeger / Tempo / Zipkin。但**必须与既有 traceId 调和**，否则两套系统抢 `traceId`/`spanId` 这两个 MDC 键、日志与 trace 对不上：

- **谁拥有 traceId（关键决策）**：Micrometer/OTel 默认就用 `traceId`/`spanId` 这两个 MDC 键（与本项目一致）。启用追踪时，应让 **Micrometer 接管** traceId/spanId 生成（标准 W3C：128 位 trace / 64 位 span），现有 `TraceIdFilter`/`TraceWebFilter` **退化为只补 `requestId`/`userId`/`grayTag`、不再自己生成 traceId**。这样日志里的 traceId 就是 OTel 的 traceId——grep 与可视化用同一个 ID。
- **透传**：从自定义 `X-Trace-Id` 迁到 W3C `traceparent`；Dubbo 侧 `im-starter-dubbo` 的 `TraceContextFilter` 需换成 OTel 的 Dubbo instrumentation，或改为透传 `traceparent`。

采用步骤（建议先在 2 个服务做 PoC + 联调验证 span 导出/跨服务串联/Dubbo 透传，再全量）：
1. 依赖：`io.micrometer:micrometer-tracing-bridge-otel` + `io.opentelemetry:opentelemetry-exporter-otlp`。
2. 配置：`management.tracing.sampling.probability`（生产建议 0.05~0.1）+ `management.otlp.tracing.endpoint`（指向 collector）。
3. 代码：按上文让 `TraceIdFilter`/`TraceWebFilter` 让出 traceId 生成、只补业务字段。

**默认关**：不加上述依赖即零变化，现有自定义 traceId 链路照常。这是一次**跨全部服务**的改动，必须在可运行环境实测（span 是否导出、跨服务是否串成一条 trace、Dubbo 是否透传），不宜一次盲铺——故本仓当前只落地"就绪方案"，启用作为独立事项推进。

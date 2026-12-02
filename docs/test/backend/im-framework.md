# im-framework 测试方案（短码 FW）

> 遵循 [`_TEMPLATE.md`](../_TEMPLATE.md)。用例编号 `FW-<序号>`；优先级 P0–P3；类型 F/B/N/C/S/D/X/P。
> 公共基座（各 starter）。主线：**starter 契约与自动装配**——每个 starter 的对外契约、条件装配、`spring.factories`/`AutoConfiguration.imports` 注册、跨模块口径一致性。不测业务链路。

## 1. 模块概览

- **职责**：为全部业务模块提供开箱即用的横切能力（响应/异常/i18n、RPC、缓存锁、加解密、敏感词、日志链路、健康探测、鉴权、分片、ID 序列化等），以「引入依赖即生效、可 yml 覆盖」为设计目标。
- **关键 starter 与核心类**：

  | starter | 核心类 | 对外契约 / 装配点 |
  |---|---|---|
  | `im-starter-common` | `JacksonUtils`、`LuckyJacksonLongIdModule`、`IdUtils` | Long→String 序列化；ObjectMapper 注册 JavaTimeModule |
  | `im-starter-core` | `JwtUtil`、`AuthTokenKeys`、`IMessageType`、`MessageTimeValidator` | JWT 签发/校验/版本；令牌 Redis 键前缀跨模块共用；消息类型码 |
  | `im-starter-general`（servlet）/ `im-starter-general-webflux` | `ResultCode`、`Result`、`ResponseHandler`、`AbstractGlobalExceptionHandler`、`I18nService`、`PrefixedSemanticApiVersionParser` | **双份 ResultCode 必须同步**；统一响应封套；异常→码映射；API 版本解析 |
  | `im-starter-rpc` | `DubboDefaultsEnvironmentPostProcessor`、`TraceContextFilter`、`GrayTagRoutingFilter`、`GrayProviderTagBeanPostProcessor` | Dubbo 默认关 QoS；RPC traceId/grayTag 透传；灰度标签路由 |
  | `im-starter-redisson` | `LuckyRedissonAutoConfiguration`、`RedissonFailureAnalyzer` | Redisson 与 Spring Data Redis 共用同一 boot 连接；版本匹配 |
  | `im-starter-crypto` | `ImCryptoAutoConfiguration`、`AesAlgorithm`、`SignatureAspect` | AES 无密钥 fail-fast；HMAC 签名 + nonce 防重放 |
  | `im-starter-sensitive` | `DfaSensitiveWordFilter`、`SensitiveWordProvider` | DFA 匹配/脱敏；词源 SPI |
  | `im-starter-logging` | `ActuatorDefaultsEnvironmentPostProcessor`、`TraceIdFilter`/`TraceWebFilter`、`MdcExecutorBeanPostProcessor` | actuator/health 默认；HTTP→线程池 MDC 透传 |
  | `im-starter-security` | `ImSecurityAutoConfiguration`、`TokenAuthenticationFilter`、`AccessTokenPolicy` | 令牌鉴权过滤链装配 |
  | `im-starter-oss` | `OssTemplateImpl`、`ObjectUrlResolver`、`CdnProperties` | S3 模板；URL 解析（预签名/CDN 接缝）|
  | `im-starter-sharding` / `im-starter-mybatis` / `im-starter-redis` | `LuckyModuloShardingAlgorithm`、`Lucky*AutoConfiguration`、`RedisSerializationFactory` | 分片算法；MP/Redis 装配 |
  | `im-starter-gray` | `GrayRouteDecider`、`GrayServiceInstanceListSupplier` | 可复用灰度判定 + LB 实例筛选 |
  | `im-starter-job` / `im-starter-mq-rabbit` / `im-starter-distributed-transaction` / `im-starter-ai` / `im-starter-address` | `JobExecutorController`、`ImRabbitAutoConfiguration`、`DistributedTransactionExecutor`、`LuckyAiClient` | 执行器/MQ/分布式事务/AI 客户端装配 |
  | `im-spring` | 自研 mini DI/Boot（annotations/context/event/boot） | 独立容器实现，非业务装配 |

- **上下游依赖**：被全部业务模块以依赖形式引入；间接依赖 Redis/Redisson、Dubbo/Nacos、Actuator/Micrometer、PostgreSQL/ShardingSphere、S3。

## 2. 测试策略（本模块）

- **装配测试**（主）：`ApplicationContextRunner` / `StaticApplicationContext` 验条件装配（`@ConditionalOnProperty`/`OnClass`/`OnWebApplication`）、Bean 是否出现、默认值注入、可被覆盖。
- **契约测试**：`spring.factories`/`AutoConfiguration.imports` 注册项；双份 `ResultCode` 同步；`AuthTokenKeys` 键前缀跨模块口径；Redisson 属性前缀与凭证归一化。
- **单元**：纯逻辑（DFA 匹配、JWT、分片取模、签名、Long 序列化、灰度判定、时间校验）。
- **集成**：Redisson × Spring Data Redis 共享连接（Testcontainers）；Dubbo Filter 透传。
- **高风险区**：① 双份 ResultCode 漂移；② Dubbo QoS 未关（单机多服务抢 22222 启动失败）；③ Redisson 版本不匹配（`pExpire` 无限递归 StackOverflow → 消费者停摆）；④ crypto AES 无密钥「伪加密」启动；⑤ EPP 默认值未被显式配置覆盖；⑥ MDC 跨线程池丢链路。

## 3. 功能用例（按 starter 分表）

### 3.1 general / webflux 响应基座（双份 ResultCode 同步）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| FW-001 | P0 X | 两份 `ResultCode.java`（servlet + webflux） | 逐枚举比对 code + i18n key | **完全一致**（当前两文件字节相同）；任一侧新增码另一侧必须同步 |
| FW-002 | P0 X | 编码规范 `1·MM·BB·SSS` | 抽样各域码 | 结构合法、模块码不冲突（07 网关 / 12 leaf / 13 database …）|
| FW-003 | P0 F | `AbstractGlobalExceptionHandler` | 抛 `BusinessException`/`GlobalException`/`MethodArgumentNotValidException` | 映射为 `Result.failed(ResultCode,...)`；校验失败 → `AUTH_VALIDATION_INCOMPLETE`；日志 `event=exception scope= code= path= reason=` |
| FW-004 | P0 S | 基类**刻意不加** `@RestControllerAdvice`/`@Component` | 扫描 | 基类不被 `@ComponentScan` 扫成 advice；各模块空壳子类加 `@RestControllerAdvice` 继承生效 |
| FW-005 | P1 F | `ResponseHandler` + `ResponseNotIntercept` | 控制器返回裸对象 / 标注不拦截 | 统一封 `Result`；标注项原样返回 |
| FW-006 | P1 F | `I18nService` + `LocaleConfig` | 不同 `Accept-Language` | ResultCode message 按 locale 取 i18n |
| FW-007 | P1 F | `PrefixedSemanticApiVersionParser` | 路径版本 `/api/v1/...` | 正确解析版本、无需 controller 版本条件（`ImServletWebAutoConfigurationTest` 已覆盖）|
| FW-008 | P2 F | `SlowRequestAspect` | 请求 > 阈值 | 记慢请求日志 |

### 3.2 common / core 基础工具（跨模块口径）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| FW-010 | P0 S | `LuckyJacksonLongIdModule` | 序列化含 Long 的对象 | `Long` → 字符串（`ToStringSerializer`），防 JS/前端精度丢失 |
| FW-011 | P0 D | `JacksonUtils` | 序列化含 `Duration`/时间类型 | ObjectMapper 注册 JavaTimeModule 且禁 `WRITE_DATES_AS_TIMESTAMPS`；**不因缺 JavaTimeModule 序列化失败被吞成 null**（曾致 im_outbox payload null）|
| FW-012 | P0 F | `JwtUtil` | 签发/校验 access token、取 username、取 tokenVersion | 合法通过、篡改/过期拒绝、版本可读（`JwtUtilTest`）|
| FW-013 | P0 S | `AuthTokenKeys` | `blacklistKey(token)`/`versionKey(uid)` | 键前缀 `im:auth:token:blacklist:` + sha256、`im:auth:...version` 与 im-auth/im-gateway 写入侧共用（`AuthTokenKeysTest`），防前缀漂移致撤销/版本不生效 |
| FW-014 | P1 X | `IMessageType` 等枚举 | 逐码 | 与客户端契约逐码对齐（`ImCoreEnumTest`）|
| FW-015 | P1 B | `MessageTimeValidator` | 越界/合法时间戳 | 按规则通过/拒绝（`IMessageValidationTest`）|

### 3.3 rpc（Dubbo）：QoS 默认关 + traceId 透传 + 灰度路由

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| FW-020 | P0 S | `spring.factories` 注册 `DubboDefaultsEnvironmentPostProcessor`（`EnvironmentPostProcessor`）| 启动经 rpc-api 传递的任一服务 | 注入默认 `dubbo.application.qos-enable=false`（避免单机多服务抢 22222 `QosBindException`）；`registry/config-center/metadata-report.check=false`、`nacos.discovery.fail-fast=false` |
| FW-021 | P0 S | EPP 以 `LOWEST_PRECEDENCE` `addLast` | 服务自身 yml 设 `qos-enable=true`/`qos-port=22223` | 显式配置**覆盖**默认（EPP 仅作默认值）|
| FW-022 | P0 F | `TraceContextFilter`（`@Activate` provider+consumer） | consumer MDC 有 traceId → 调 provider | 经 attachment 透传 `traceId/spanId/requestId/userId/grayTag` 并回填 provider MDC；调用后还原，防线程池污染（`TraceContextFilterTest`）|
| FW-023 | P1 F | `GrayProviderTagBeanPostProcessor` + `GrayTagRoutingFilter` | provider 打灰度标签、consumer 带 grayTag | 按标签路由到灰度 provider，失败回退稳定（内建 TagStateRouter）（`GrayProviderTagBeanPostProcessorTest`/`GrayTagRoutingFilterTest`）|
| FW-024 | P1 X | `GrayTagRoutingFilter` order | 与普通 Filter 排序 | ClusterFilter 早于普通 Filter 设 `dubbo.tag`，标签在路由前就绪 |

### 3.4 redisson：版本匹配 + 单一连接源

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| FW-030 | P0 S | Boot 3.5（SDR 3.5.7）+ Redisson（带 spring-data-35） | 真实 Redis，执行 `pExpire` 等 SDR 操作（`RedissonSpringDataRedisIT`） | **不发生 `DefaultedRedisConnection.pExpire` 无限递归 StackOverflow**；Redisson 与 Spring Data Redis 共用同一 boot 连接 |
| FW-031 | P0 X | `LuckyRedissonAutoConfiguration`（`before RedissonAutoConfigurationV4`）| 校验属性来源 | 标准 `spring.data.redis.*` 为唯一连接源；boot 连接细节覆盖静态端点/凭证（`RedissonConfigurationContractTest`）|
| FW-032 | P1 B | `redissonCredentialNormalizer` | Config username/password 为空串 | 归一化为 null（空凭证不误传给 Redis 连接）|
| FW-033 | P1 D | `RedissonFailureAnalyzer`（`spring.factories` FailureAnalyzer） | 密码错/需认证/连不上 | 输出可执行诊断（指向 `spring.data.redis.password` 等），**不泄露凭证**（`RedissonFailureAnalyzerTest`）|
| FW-034 | P0 X | 依赖版本 | 校验 pom Redisson 版本 | 只用带匹配 `spring-data-35` 的版本（如 3.52.0）；**禁止**升到带 `-36` 的版本 |

### 3.5 crypto：AES fail-fast + 签名/防重放

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| FW-040 | P0 S | `crypto.enabled=true` 且默认模式含 AES/HYBRID，但 `aes-key` 未配 | 启动 | **fail-fast** 抛 `IllegalStateException`（拒绝「无密钥的伪加密」启动，不再只 warn 放行）|
| FW-041 | P0 B | 同上，`aes-key` 长度非法 | 启动 | 抛异常（须 16/24/32 位，对应 AES-128/192/256）|
| FW-042 | P1 F | 有效 AES 配置 | 启动 | 装配 `AesAlgorithm`、Decrypt/EncryptBodyAdvice；日志确认模式 |
| FW-043 | P1 F | `rsa-public-key` 存在 | 启动 | 才装配 `RsaAlgorithm`（无配置不污染算法集合）|
| FW-044 | P1 S | `sign.enabled=true` + secret | 带签名请求 + 重复 nonce | `SignatureAspect` 验签通过；nonce 防重放拦截二次（`NonceCache`）|
| FW-045 | P2 D | `security.enabled=false` | 启动 | 加解密自动配置不生效（`@ConditionalOnProperty` matchIfMissing=true，仅显式关才停）|

### 3.6 sensitive：DFA 引擎

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| FW-050 | P0 F | 词库含敏感词 | 过滤含敏感词文本 | 命中并脱敏（`detectsAndMasks`）|
| FW-051 | P1 B | 重叠词 | 长短词共存 | 最长匹配优先（`longestMatchWins`）|
| FW-052 | P1 B | 大小写/干扰字符 | `A-B-C` 夹符号、变体 | 默认忽略大小写；`CharNormalizer` 归一化破解跳字符规避（`skipCharsDefeatEvasion`）|
| FW-053 | P0 N | 短拉丁词 | `id` 出现在 `video` 中 | 要求词边界，不误伤子串（`shortLatinWordsRequireBoundary`）|
| FW-054 | P2 F | `SensitiveWordProvider` SPI | 换词源实现 | 引擎存储无关，装配可替换 |

### 3.7 logging：actuator/health + MDC 透传

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| FW-060 | P0 F | `spring.factories` 注册 `ActuatorDefaultsEnvironmentPostProcessor` | Web 服务启动 | 默认暴露 `health,info,prometheus`；开启 `health.probes`（`/actuator/health/liveness`、`/readiness`）；`show-details=when_authorized` |
| FW-061 | P1 D | 纯 Netty 服务（im-connect/live，无 actuator） | 启动 | 上述属性惰性、无副作用（health 走内嵌 TCP/`/health` 例外）|
| FW-062 | P1 F | im-message 额外暴露 prometheus | yml 覆盖 | 显式配置覆盖 EPP 默认 |
| FW-063 | P0 F | `TraceIdFilter`/`TraceWebFilter` | HTTP 入口无 traceId | 生成并写 MDC；响应/下游头带出 |
| FW-064 | P0 C | `MdcExecutorBeanPostProcessor`/`MdcTaskDecorator` | 提交任务到线程池 | MDC（traceId 等）随任务传递到工作线程、执行后清理（`MdcExecutorBeanPostProcessorTest`/`TraceContextTest`），不串号 |

### 3.8 其它 starter（装配契约）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| FW-070 | P1 F | `im-starter-sharding` | 取模分片键 | `LuckyModuloShardingAlgorithm` 正确取模路由（`LuckyModuloShardingAlgorithmTest`）；`ShardingAutoConfiguration` 条件装配 |
| FW-071 | P1 F | `im-starter-security` | 装配鉴权过滤链 | `TokenAuthenticationFilter`/`AccessTokenPolicy` 就位（`ImSecurityAutoConfigurationTest`）|
| FW-072 | P1 F | `im-starter-oss` | `ObjectUrlResolver` 默认/CDN | 预签名 vs 稳定 CDN URL 接缝（`DefaultObjectUrlResolverTest`/`OssAutoConfigurationContractTest`）|
| FW-073 | P1 F | `im-starter-redis` | `RedisSerializationFactory` | 序列化器契约（`RedisSerializationFactoryTest`）|
| FW-074 | P1 F | `im-starter-mybatis` | 装配 | `LuckyMybatisAutoConfiguration`（`LuckyMybatisAutoConfigurationTest`）|
| FW-075 | P1 F | `im-starter-gray` | `GrayRouteDecider`/`GrayServiceInstanceListSupplier` | 判定 + LB 实例筛选（`GrayRouteDeciderTest`/`GrayServiceInstanceListSupplierTest`）|
| FW-076 | P2 F | `im-starter-job` | `LuckyJob` 注册/执行 | 执行器注册与触发（`LuckyJobAutoConfigurationTest`）|
| FW-077 | P2 F | `im-starter-mq-rabbit` / `im-starter-distributed-transaction` / `im-starter-ai` | 装配 | 对应 AutoConfiguration 生效（各自 `*Test`）|

## 4. 非功能（按模块裁剪）

| ID | 优先级/类型 | 场景 | 预期 |
|---|---|---|---|
| FW-080 | P0 X | EPP 默认值可覆盖性 | 全部 `EnvironmentPostProcessor`（dubbo/actuator）以 `LOWEST_PRECEDENCE` `addLast`，任何显式配置均可覆盖，且幂等（`contains(SOURCE_NAME)` 早返回）|
| FW-081 | P1 X | 注册项完整性 | 各 starter `spring.factories`/`AutoConfiguration.imports` 列全；根 pom `resources` 白名单含 `*.factories`（否则 EPP 不生效）|
| FW-082 | P1 D | 中间件缺省容错 | Nacos/Redis 短暂不可用不阻断 Spring 容器启动（check=false / fail-fast=false）|

## 5. 现有自动化基线 + 缺口

**已有测试类**（按 starter）：

| starter | 测试类 |
|---|---|
| common | `JacksonLongIdTest`（FW-010）|
| core | `ImCoreEnumTest`、`IMessageBodySubTypeTest`、`IMessageValidationTest`、`AuthTokenKeysTest`、`JwtUtilTest`、`ResizableCapacityLinkedBlockingQueueTest`（FW-012~015）|
| general / webflux | `ImServletWebAutoConfigurationTest`、`ImReactiveWebAutoConfigurationTest`、`PrefixedSemanticApiVersionParserTest`（×2）（FW-007）|
| rpc | `TraceContextFilterTest`、`GrayProviderTagBeanPostProcessorTest`、`GrayTagRoutingFilterTest`（FW-022~024）|
| redisson | `RedissonConfigurationContractTest`、`RedissonFailureAnalyzerTest`、`RedissonSpringDataRedisIT`（FW-030~033）|
| crypto | `ImCryptoAutoConfigurationTest`（FW-040~045）|
| sensitive | `DfaSensitiveWordFilterTest`（FW-050~053）|
| logging | `MdcExecutorBeanPostProcessorTest`、`TraceContextTest`（FW-064）|
| security | `ImSecurityAutoConfigurationTest`（FW-071）|
| oss | `DefaultObjectUrlResolverTest`、`OssAutoConfigurationContractTest`（FW-072）|
| redis / mybatis / sharding | `RedisSerializationFactoryTest`、`LuckyMybatisAutoConfigurationTest`、`LuckyModuloShardingAlgorithmTest`、`ShardingAutoConfigurationTest`（FW-070/073/074）|
| gray | `GrayRouteDeciderTest`、`GrayAutoConfigurationTest`、`GrayServiceInstanceListSupplierTest`（FW-075）|
| job / mq / dtx / ai | `LuckyJobAutoConfigurationTest`、`ImRabbitAutoConfigurationTest`、`DistributedTransactionExecutorTest`、`DistributedTransactionAutoConfigurationTest`、`AiAutoConfigurationTest`（FW-076/077）|

**缺口与补测建议**：
- **P0**：双份 `ResultCode` 同步**无自动化守护**（两文件靠人工保持一致）→ 补 FW-001（反射逐枚举比对 servlet vs webflux 的 code + i18n key，防漂移）。
- **P0**：`DubboDefaultsEnvironmentPostProcessor` 无测 → 补 FW-020/021（默认注入 `qos-enable=false` + 可被显式覆盖）。
- **P0**：`ActuatorDefaultsEnvironmentPostProcessor` 无测 → 补 FW-060（默认暴露端点 + 覆盖性 FW-062）。
- **P0**：`JacksonUtils` JavaTimeModule 注册无测 → 补 FW-011（`Duration`/时间类型序列化不丢，回归 outbox payload null）。
- **P1**：EPP 覆盖性与 `spring.factories`/`imports` 注册完整性无统一契约测 → 补 FW-080/081。
- **P1**：`AbstractGlobalExceptionHandler` 未被扫成 advice 的约束无测 → 补 FW-004。

## 6. 追溯

| 需求 | 用例 ID | 自动化 |
|---|---|---|
| 双份 ResultCode 同步 + 响应/异常基座 | FW-001~008 | `ImServletWebAutoConfigurationTest` 等（ResultCode 同步缺）|
| common/core 工具跨模块口径 | FW-010~015 | `JacksonLongIdTest`/`JwtUtilTest`/`AuthTokenKeysTest`（JavaTime 缺）|
| Dubbo QoS 关 + traceId/灰度透传 | FW-020~024 | `TraceContextFilterTest`/gray 系（EPP 缺）|
| Redisson 版本匹配 + 单一连接源 | FW-030~034 | `RedissonSpringDataRedisIT`/`RedissonConfigurationContractTest` |
| crypto AES fail-fast + 签名 | FW-040~045 | `ImCryptoAutoConfigurationTest` |
| sensitive DFA | FW-050~054 | `DfaSensitiveWordFilterTest` |
| actuator/health + MDC 透传 | FW-060~064 | `MdcExecutorBeanPostProcessorTest`/`TraceContextTest`（actuator EPP 缺）|
| 其它 starter 装配 | FW-070~077 | 各 `*AutoConfigurationTest` |
| EPP 覆盖性 / 注册完整性（NFR）| FW-080~082 | 缺（补）|

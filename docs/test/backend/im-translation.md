# im-translation 测试方案（短码 TRANS）

> 遵循 [`_TEMPLATE.md`](../_TEMPLATE.md)。用例编号 `TRANS-<3位>`；优先级 P0–P3；类型 功能F/边界B/负向N/幂等I/降级D/安全S/性能P。
>
> **口径校正（探查真实代码后）**：任务清单里提到的「有道 truncate 按码点 / 百度 jp/kor/vie 语言码 / Route 七字段 / 普通·专享·AI 三档分组线路」属于**另一个项目 lucky-scrm** 的 16 线路翻译，**lucky-cloud/im-translation 并不存在这些实现**。本模块是更简洁的 **Provider SPI**：NOOP echo 兜底 / OpenAI-compatible（AI 档）/ CustomHttp（自建中间件，多套按 code 注册）。本文档按真实代码书写；下方把任务意图映射到真实机制（echo 兜底=`NoopTranslationProvider`；展示名下发=`TranslationProviderInfo`；语言码收口=`normalizeLang`+`SimpleLanguageDetector`）。

## 1. 模块概览

- **职责**：消息按需翻译。原消息不膨胀，结果按（消息/文本哈希 × 目标语言 × 风格 × 适配器）缓存与落库；无密钥也能启动（echo 兜底）。
- **关键组件**（真实类名）：
  - `TranslationController`（`/api/{version}/translations`）：`POST /translate`、`GET`（分页审计）、`DELETE /{id}`、`DELETE /batch`。
  - `TranslationProviderController`（`GET /api/{version}/translation-providers`）：列出供应商（含展示信息）。
  - `TranslationRpcServiceImpl`（`@DubboService`）：`translate(TranslationCommand)`、`providers()`。
  - `TranslationFacadeServiceImpl`：编排——校验 → 归一化语言/风格 → 语言识别 → 命中缓存/存量 → 选 Provider → 翻译 → 落库/回填缓存。
  - Provider SPI `TranslationProvider`（`type()`/`code()`/`enabled()`/`translate()`/`info()`）：
    - `NoopTranslationProvider`（type=NOOP，`enabled=true` 恒真，`translate` 原样回显文本）——开发与降级兜底。
    - `OpenAiCompatibleTranslationProvider`（type=OPENAI_COMPATIBLE）——chat/completions，取 `choices[0].message.content`。
    - `CustomHttpTranslationProvider`（type=CUSTOM_HTTP）——POST `{text,sourceLang,targetLang,style,providerCode}`，按 `responsePath`（如 `data.text`）取译文；可注册多套（`custom-http` + `adapters.{code}`）。
  - `TranslationProviderFactory`：`choose(type, providerCode)` —— 先按 `providerCode` 命中且 `enabled` 才用，否则按 type，`CUSTOM_HTTP` 取首个启用的自定义适配器，最终回退 `NOOP`。
  - `SimpleLanguageDetector`（`LanguageDetector`）：按 Unicode block 低开销识别 ja/ko/zh/en，全空/纯符号 → `und`。
  - `TranslationCacheService`：Redis（`StringRedisTemplate`，前缀 + `cacheTtl` 默认 30 天）。
- **配置 `TranslationProperties`**（`lucky.im.translation`）：`enabled`（默认 true）、`defaultProvider`（默认 NOOP）、`cacheTtl`、`maxTextLength`（5000）、`openaiCompatible`、`customHttp`、`adapters`（Map<code,Provider>，Provider 七字段：enabled/endpoint/apiKey/modelName/connectTimeout/readTimeout/headers + responsePath）。
- **枚举**：`TranslationProviderType`（NOOP/OPENAI_COMPATIBLE/CUSTOM_HTTP/GOOGLE/DEEPL/GEMINI/QWEN/TENCENT/ALIYUN/VOLCANO——后 7 个仅枚举占位，暂无对应 Provider 实现）；`TranslationStatus`（SUCCESS/FAILED/SKIPPED 等）。
- **上下游依赖**：Redis（缓存）；PostgreSQL（`message_translation`，MyBatis-Plus）；Dubbo（RPC）；外部 HTTP（OpenAI-compatible / 自建中间件，`RestClient` 带连接/读超时）。
- **对外契约**：`TranslationResult{messageId,sourceLang,targetLang,translatedText,provider,providerCode,modelName,status,cached,failReason}`；`TranslationProviderInfo{provider,providerCode,enabled,modelName,endpoint}`（**展示名/端点服务端下发**）。

## 2. 测试策略（本模块）

- **单元**为主：Provider 选择优先级、语言识别启发式、语言/风格归一化、缓存 key 构造、跳过/降级判定、Provider 契约（HTTP 用 MockWebServer）。
- **集成**：缓存命中/存量复用/落库去重（Redis + PG）。
- **高风险区（P0）**：① 缺密钥/Provider 不可用时**必须回退 NOOP 且不抛**（否则热路径消息发送被翻译拖垮）；② `sourceLang==targetLang` / disabled 时跳过（省调用）；③ 缓存/存量 key 一致性（错位=缓存穿透或串味）；④ 原文正文敏感——日志只记 `textLen`，绝不落明文。

## 3. 功能用例（按子域分表）

### 3.1 编排主链路（`TranslationFacadeServiceImpl.translate`）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| TRANS-001 | P0 F | enabled=true，NOOP 默认 | `translate(text="hello", targetLang="zh")` | 未配外部 Provider → NOOP echo 回显原文，status=SUCCESS，provider=NOOP |
| TRANS-002 | P0 F | 提供 sourceLang | 指定 source/target 翻译 | 不触发语言识别，直接用给定 sourceLang |
| TRANS-003 | P0 F | 未提供 sourceLang | translate | 经 `SimpleLanguageDetector.detect` 补 sourceLang |
| TRANS-004 | P0 D | `properties.enabled=false` | translate | 返回 `TranslationResult.skipped`（原文/源/目标语），带 messageId，不选 Provider |
| TRANS-005 | P0 F | sourceLang 归一后 == targetLang | translate | 返回 `skipped`（同语种不翻） |
| TRANS-006 | P0 N | text 为空 或 targetLang 为空 | validate | 抛 `text and targetLang are required` |
| TRANS-007 | P0 B | text 长度 > maxTextLength(5000) | validate | 抛 `exceeds max length` |
| TRANS-008 | P1 B | targetLang="EN_US" / "zh_CN" | `normalizeLang` | 归一为小写 + `_`→`-`（en-us / zh-cn） |
| TRANS-009 | P1 B | style 空/大小写混合 | `normalizeStyle` | 空→`DEFAULT`，否则 trim+大写 |

### 3.2 缓存与存量复用（幂等/去重）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| TRANS-010 | P0 I | 同一 (messageId,target,style,providerCode,hash) 已缓存 | translate（refresh≠true） | 命中 Redis，直接返回缓存结果（cached=true） |
| TRANS-011 | P0 I | 缓存未命中但库有 SUCCESS 存量 | translate | `findStored` 命中 → 回填缓存并返回（cached=true） |
| TRANS-012 | P1 F | refresh=true | translate | 跳过缓存与存量，强制重新调用 Provider |
| TRANS-013 | P0 I | 有 messageId 的成功翻译 | 再次 translate | `save` 按唯一维度 upsert（存在则 updateById，不存在 insert），不产生重复行 |
| TRANS-014 | P1 B | 无 messageId（仅 text） | translate | cacheKey 用 `text:<hash>`，仍可缓存；不落库（save 仅在有 messageId 时） |
| TRANS-015 | P2 F | providerCode 大小写/含空格 | cacheKey/`normalizeProviderCode` | 归一为小写 trim，缺省为 `default` |

### 3.3 Provider 选择与降级（`TranslationProviderFactory.choose`）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| TRANS-016 | P0 F | 注册多套 custom-http 适配器（不同 code） | choose(code="deepl-mid") | 命中该 code 且 `enabled` 时返回对应适配器 |
| TRANS-017 | P0 D | 指定 providerCode 但该 Provider 不可用/未启用 | choose | 回退到 NOOP（不抛） |
| TRANS-018 | P0 D | type=OPENAI_COMPATIBLE 但未启用 | choose | 回退 NOOP |
| TRANS-019 | P1 F | type=CUSTOM_HTTP（未指定 code） | choose | 取首个 `enabled` 的 CUSTOM_HTTP 适配器，无则 NOOP |
| TRANS-020 | P1 F | type=null | choose | 用 `defaultProvider`（默认 NOOP） |

### 3.4 Provider 契约（HTTP，MockWebServer）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| TRANS-021 | P0 F | Mock OpenAI-compatible 返回正常 | `OpenAiCompatibleTranslationProvider.translate` | 请求含 system+user 两条 message、Bearer 鉴权；取 `choices[0].message.content`，结果 trim |
| TRANS-022 | P0 N | 响应缺 `choices[0].message.content` | 同上 | 抛 `IllegalStateException(...missing choices...)` |
| TRANS-023 | P0 F | Mock 自建中间件，responsePath=`data.text` | `CustomHttpTranslationProvider.translate` | 按点分路径逐层取值，返回译文（带 modelName/code） |
| TRANS-024 | P0 N | 自建中间件响应缺 responsePath 字段 | 同上 | 抛 `...response missing <path>` |
| TRANS-025 | P1 N | 自建适配器 disabled（endpoint 空或 enabled=false） | `translate` | 抛 `custom translation adapter is disabled` |
| TRANS-026 | P1 N | 上游返回 4xx/5xx | translate | 抛 `IllegalStateException(...failed: <status>)`；Facade 落 FAILED 存量并上抛 |
| TRANS-027 | P1 F | 翻译失败且有 messageId | Facade 捕获 | `save(... status=FAILED, failReason 截断 512)`，随后 rethrow |

### 3.5 语言识别（`SimpleLanguageDetector`）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| TRANS-028 | P1 F | 含平/片假名 | detect | 返回 `ja`（优先于 zh） |
| TRANS-029 | P1 F | 含谚文 | detect | 返回 `ko` |
| TRANS-030 | P1 F | 纯中日韩汉字 | detect | 返回 `zh` |
| TRANS-031 | P1 F | 纯拉丁 | detect | 返回 `en` |
| TRANS-032 | P1 B | 空/纯符号/数字 | detect | 返回 `und` |

### 3.6 端点与展示名下发

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| TRANS-033 | P1 F | 已注册多 Provider | `GET /translation-providers` 或 RPC `providers()` | 返回 `TranslationProviderInfo` 列表（provider/providerCode/enabled/modelName/endpoint），供前端展示 |
| TRANS-034 | P1 F | 有翻译记录 | `GET /translations`（分页） | 按 messageId/target/provider/status 过滤，size 上限 100，按 createTime 倒序 |
| TRANS-035 | P2 F | 存在记录 id | `DELETE /translations/{id}` / `DELETE /batch` | 单删/批删；批删 ids 空则 no-op |
| TRANS-036 | P2 S | 高频翻译入口 | 观察日志 | translate 入口 DEBUG，仅记 `textLen` 等，不落原文明文 |

## 4. 非功能（裁剪）

| ID | 优先级/类型 | 关注点 | 预期 |
|---|---|---|---|
| TRANS-N01 | P0 D | 无任何密钥启动 | 模块正常启动，翻译走 NOOP echo，不影响消息链路 |
| TRANS-N02 | P1 P | 热路径开销 | 命中缓存/存量 0 外呼；`CustomHttp`/`OpenAI` 带连接(3s)/读(15s)超时，不无限阻塞发送线程 |
| TRANS-N03 | P1 D | Redis 异常 | `TranslationCacheService.get/put` 吞异常降级为未命中/不缓存，不影响正确性 |
| TRANS-N04 | P2 S | 密钥不外泄 | `TranslationProviderInfo` 只下发 endpoint/modelName/enabled，不含 apiKey |

## 5. 现有自动化基线 + 缺口

**已有测试类**（`im-translation-service/src/test`）：
- `TranslationProviderFactoryTest`——多适配器按 code 选择、配置的 Provider 不可用时回退 NOOP（TRANS-016/017）。
- `SimpleLanguageDetectorTest`——常见 IM 语言低成本识别、空/纯符号返回 und（TRANS-028~032）。

**缺口与补测建议**：
- **P0**：`TranslationFacadeServiceImpl` 编排全链路无单测——跳过判定（disabled/同语种，TRANS-004/005）、缓存命中/存量复用/save upsert（TRANS-010~013）、失败落 FAILED（TRANS-027）。建议 Mockito 打桩 mapper/cache/provider。
- **P0**：Provider HTTP 契约（TRANS-021~026）无 MockWebServer 测试（可参照 im-push 的 `AdapterHttpPushProviderTest` 套路）。
- **P1**：`normalizeLang`/`normalizeStyle`/cacheKey 构造边界（TRANS-008/009/015）无单测。
- **P1**：RPC `translate`/`providers` 契约、Controller 分页/删除端点无自动化。
- **说明**：`TranslationProviderType` 中 GOOGLE/DEEPL/GEMINI/QWEN/TENCENT/ALIYUN/VOLCANO 仅为枚举占位，尚无对应 Provider 实现——若后续补齐厂商实现（含签名/厂商语言码等，对标 lucky-scrm），须新增对应契约用例。

## 6. 追溯

| 需求 | 用例 ID | 自动化 |
|---|---|---|
| 编排主链路/校验/归一化 | TRANS-001~009 | 缺 |
| 缓存/存量/upsert 幂等 | TRANS-010~015 | 缺 |
| Provider 选择与降级回退 | TRANS-016~020 | `TranslationProviderFactoryTest`（部分） |
| Provider HTTP 契约 | TRANS-021~027 | 缺（补 MockWebServer） |
| 语言识别 | TRANS-028~032 | `SimpleLanguageDetectorTest` |
| 展示名下发/审计/删除 | TRANS-033~036 | 缺 |
| 非功能（降级/密钥） | TRANS-N01~N04 | 缺 |

# im-ai 测试方案（短码 AI）

> 遵循 [`../_TEMPLATE.md`](../_TEMPLATE.md)。用例编号 `AI-<序号>`；优先级 P0–P3；类型 功能 F / 边界 B / 负向 N / 并发 C / 安全 S / 降级 D / 兼容 X / 性能 P。
> im-ai 表面积中等：核心是「对话 + RAG + Prompt/会话管理」四条链路，风险集中在**降级（模型/向量库/缓存不可用）**与**敏感词护栏**。

## 1. 模块概览

- **职责**：基于 Spring AI + Spring AI Alibaba（DashScope）的 AI 能力接入服务：单轮/多轮流式对话、RAG 知识库（pgvector 入库/语义检索）、Prompt 模板 CRUD、会话与消息持久化。
- **关键组件**（真实类名 / 端点）：
  - `ChatController`（`/api/{version}/ai/chat`）：`GET /ask?text`（单轮，无上下文）、`POST /ask/stream?sessionId&text`（多轮 SSE，接 memory）。
  - `SessionController`（`/api/{version}/ai/session`）：`GET /list?userId`、`GET /{sessionId}`、`GET /create?userId`、`DELETE /delete?sessionId`。
  - `EmbeddingController`（`/api/{version}/ai/embedding`）：`POST /add`（multipart 文档入库）、`GET /search?text`。
  - `PromptController`（`/api/{version}/ai/prompts`）：`GET`（`@Cacheable prompts:all`）、`POST`、`PUT /{id}`、`DELETE /{id}`（均 `@CacheEvict`）。
  - `ChatConfig.chatClient`：装配 advisor 链 —— `RetrievalAugmentationAdvisor`(RAG 检索)、`MessageChatMemoryAdvisor`(接 `chatPostgresMemory`)、`SafeGuardAdvisor`(敏感词 `色情/暴力/政治/恐怖`→`failureResponse`)、`SimpleLoggerAdvisor`；`ChatOptions.topP=0.7`；系统提示词可配 `lucky.im.ai.prompt.system`。
  - `ChatPostgresMemory`（`chatPostgresMemory` Bean）：消息落 Postgres，窗口 `MAX_MESSAGES=100`，按 `</think>` 切分只留正文，`get` 倒查后 reverse 转正序。
  - `EmbeddingServiceImpl`：`PgVectorStore`；`.pdf`→`PagePdfDocumentReader`，其他→`TikaDocumentReader`；`TokenTextSplitter` 切块；`similaritySearch topK=1`。
  - `PromptServiceImpl`：`@Transactional`；新增/更新强校验 `containsTopicPlaceholder`（必须含 `{topic}`），id=UUID。
  - `ChatSessionServiceImpl`：会话/消息 CRUD（UUID id、`status=active`、`messageCount`）。
  - `ToolRegistrationConfig`：注册工具调用 `DateTimeTool`、`WeatherTool`（`WeatherHttpService`，`http.serviceclient.weather` 超时可配）。
  - `advisor/`：`LoggingAdvisor`、`RetryAdvisor`、`ReReadingAdvisor`。
  - `GlobalExceptionHandler`：空壳继承 `com.xy.lucky.general.exception.handler.AbstractGlobalExceptionHandler`（通用异常/校验/兜底），无 AI 专属异常。
- **上下游依赖**：Postgres（会话/消息/prompt 表）+ pgvector（向量库）+ Redis（`CacheConfig` prompts 缓存）+ DashScope 模型（API Key 经 Nacos 下发）+ Sentinel（`im-ai-flow-rules`/`im-ai-degrade-rules` via Nacos）+ Nacos 注册/配置。
- **对外契约**：
  - `POST /ask/stream` 产出 `text/event-stream`，事件序：`event=message`（分片）→ 末尾 `event=end data=[DONE]`；异常走 `onErrorResume`→`event=error data=Error: ...`（HTTP 200，流内报错，**不**抛 5xx）。
  - Prompt 新增/更新返回 `boolean`：缺 `{topic}` 占位符或非法入参→`false`（非 4xx）。
  - 通用异常返回码走 `AbstractGlobalExceptionHandler` 的 `ResultCode` 结构（与全项目一致）。
  - **注意**：AI 端点均 `@CrossOrigin("*")` 且**无鉴权拦截**，`userId`/`sessionId` 均为请求方入参（无越权校验）——见 §4 安全。

## 2. 测试策略（本模块）

- **单元**：`PromptServiceImpl.containsTopicPlaceholder`（占位符校验）、`ChatPostgresMemory` 的 `</think>` 切分/窗口/顺序、`ChatSessionServiceImpl` CRUD 与计数。用 Mockito mock `ChatMemoryRepository`/`ChatClient`。
- **契约**：SSE 事件名与终止帧、Prompt 布尔返回语义、缓存 key（`prompts:all`）失效时机。
- **集成**：`EmbeddingServiceImpl` × pgvector（Testcontainers），PDF/Tika 两分支入库 + `similaritySearch`；`ChatConfig` advisor 链装配（RAG+memory+SafeGuard 顺序）。
- **降级（高风险）**：模型不可达 / 向量库不可用 / 缓存读失败 / 敏感词命中 —— 均须验证不 5xx、流内 error 或 failureResponse 兜底。
- **NFR**：SSE 背压与首字节时延、Sentinel 流控/熔断规则生效。
- **无需堆砌**：模型真实生成结果不做断言（不可确定），只断言链路、事件结构、降级与护栏。

## 3. 功能用例

### 3.1 对话（ChatController）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| AI-001 | P0 F | chatClient 可用 | `GET /ask?text=你好` | 返回非空文本（`.trim()`），日志 `event=ai.chat action=ask` |
| AI-002 | P0 F | 会话 S 已创建 | `POST /ask/stream?sessionId=S&text=...` 订阅 SSE | 收到 ≥1 个 `event=message` 分片，末帧 `event=end data=[DONE]` |
| AI-003 | P0 F | 同上多轮 | 连续两次 stream 同 sessionId | 第二轮上下文含前轮（`MessageChatMemoryAdvisor` 注入 memory） |
| AI-004 | P1 B | text 省略 | `POST /ask/stream?sessionId=S`（无 text） | 用默认 `Hello!`，正常出流 |
| AI-005 | P1 F | 敏感词 | `ask`/`stream` 输入含「暴力/政治」等 | `SafeGuardAdvisor` 拦截 → 返回 `failureResponse`「抱歉，我无法回答这个问题。」，不触达模型 |
| AI-006 | P1 D | 模型调用抛异常 | stream 期间模型报错 | `onErrorResume` 发 `event=error data=Error: ...`，HTTP 仍 200，链路不崩 |
| AI-007 | P2 F | 回复含 `<think>...</think>` | 模型返回带思维链文本 | 落库经 `</think>` 切分只留正文（`ChatPostgresMemory.add`），历史读取不含思维链 |
| AI-008 | P2 B | sessionId 不存在 | stream 指向未创建会话 | memory `add` 记 `[add] 会话 X 不存在`，对话仍出流（不落库），`get` 返回空历史 |

### 3.2 会话管理（SessionController / ChatSessionService）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| AI-020 | P0 F | 用户 U | `GET /create?userId=U` | 返回新会话 VO（UUID id、status=active、messageCount=0） |
| AI-021 | P0 N | 缺 userId | `GET /create`（无 userId） | `Assert.notNull` → 参数异常（走通用返回码） |
| AI-022 | P1 F | U 有多会话 | `GET /list?userId=U` | 仅返回 U 的会话（`findByUserId` 隔离） |
| AI-023 | P1 F | 会话 S 有消息 | `GET /{S}` | 返回含 messages，且按 `createdAt` 正序 |
| AI-024 | P1 B | S 不存在 | `GET /{S}` | 返回 null（不抛 500） |
| AI-025 | P0 F | 会话 S | `DELETE /delete?sessionId=S` | 级联删消息 + 会话（`deleteBySession_Id`+`deleteById`），再查为空 |

### 3.3 RAG 知识库（EmbeddingController / EmbeddingService）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| AI-040 | P0 F | pgvector 就绪 | `POST /add` 上传 `.pdf` | 走 `PagePdfDocumentReader`→切块→`pgVectorStore.add`，可被 search 命中 |
| AI-041 | P0 F | 同上 | `POST /add` 上传 `.txt/.docx` | 走 `TikaDocumentReader` 分支，入库成功 |
| AI-042 | P1 F | 已入库若干 | `GET /search?text=...` | 返回 topK=1 文本列表（`similaritySearch`） |
| AI-043 | P1 B | 解析失败文件 | `POST /add` 上传损坏/空文件 | `catch` 记 `文件解析失败`，`documents` 空→不调 `pgVectorStore.add`，接口不 5xx |
| AI-044 | P2 F | 对话叠加 RAG | 入库文档后 `ask` 相关问题 | `RetrievalAugmentationAdvisor` 注入检索上下文（链路可观测） |

### 3.4 Prompt 模板（PromptController / PromptService）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| AI-060 | P0 F | 合法 prompt 含 `{topic}` | `POST /prompts` | 返回 `true`，落库（UUID id），`prompts:all` 缓存失效 |
| AI-061 | P0 N | prompt 缺 `{topic}` | `POST /prompts` | 返回 `false`，不落库（`containsTopicPlaceholder`） |
| AI-062 | P1 F | 已有 prompt id=X | `PUT /prompts/X` 合法体 | 返回 `true`，字段更新（name/prompt/description） |
| AI-063 | P1 N | 更新缺 `{topic}` 或 id 不存在 | `PUT /prompts/X` | 返回 `false`（不存在→`orElse(false)`） |
| AI-064 | P1 F | 首次 `GET /prompts` 后再增删 | `GET`→`POST`→`GET` | 第二次 `GET` 反映新增（`@CacheEvict` 生效，非陈旧缓存） |
| AI-065 | P2 N | 删除不存在 id | `DELETE /prompts/nope` | 返回 `false` |

## 4. 非功能（裁剪）

| ID | 优先级/类型 | 关注点 | 预期 |
|---|---|---|---|
| AI-080 | P0 S | **无鉴权 + CORS `*`** | 端点无登录/权限校验，`userId`/`sessionId` 由入参决定 → 任意来源可读写他人会话/知识库。评估：网关层是否强制鉴权；`/add` 是否限制上传来源与大小；否则记为 S1 安全缺口 |
| AI-081 | P1 S | Prompt 注入 | 系统提示词与用户输入拼接，`SafeGuardAdvisor` 仅关键词过滤，不防越狱 → 记录护栏边界（非阻断项，需产品确认） |
| AI-082 | P0 D | 模型/DashScope 不可达 | 单轮 `ask` 抛通用异常→`ResultCode`；流式走 `event=error`；主进程不崩 |
| AI-083 | P1 D | Redis（缓存）不可用 | `@Cacheable prompts` 读失败应降级直查 DB（验证缓存不可用不阻断 Prompt 列表） |
| AI-084 | P1 D | Sentinel 流控/熔断 | `im-ai-flow-rules`/`degrade-rules` 命中时返回统一降级响应，不穿透打爆模型配额 |
| AI-085 | P2 P | SSE 首字节/背压 | 流式首帧时延与长回复背压可接受，连接中断资源释放 |
| AI-086 | P2 X | DashScope 自动配置排除 | 启动排除 `DashScopeMultimodalEmbeddingAutoConfiguration` 后，Chat/Embedding 自动配置仍装配（`ImAiApplicationTests` 上下文加载） |

## 5. 现有自动化基线 + 缺口

- **已有**：`ImAiApplicationTests`（仅 Spring 上下文加载冒烟）。
- **缺口（P0/P1 优先补测）**：
  1. P0 `PromptServiceImpl` 占位符校验单测（AI-061/063）——纯逻辑、零依赖，最易补。
  2. P0 `ChatPostgresMemory` 的 `</think>` 切分 / 窗口 100 / 顺序反转单测（AI-007）。
  3. P0 SSE 事件结构 + `onErrorResume` 降级契约测（AI-002/006）——`WebTestClient` 断言事件名。
  4. P1 `EmbeddingServiceImpl` PDF/Tika 双分支 + 解析失败不入库（AI-040/041/043）——Testcontainers pgvector。
  5. P1 `@CacheEvict` 失效时机（AI-064）。
  6. **安全缺口调查**（AI-080）：确认网关是否为 `/api/*/ai/**` 兜底鉴权；若无须提级为 S1。

## 6. 追溯

| 需求 | 用例 ID | 现有自动化 | 缺口/建议 |
|---|---|---|---|
| 单轮/多轮对话 + memory | AI-001..004, 007 | — | 补 SSE 契约 + memory 单测（P0） |
| 敏感词护栏 | AI-005, 081 | — | 补 SafeGuardAdvisor 装配/拦截测（P1） |
| 对话降级 | AI-006, 082..084 | — | 补 onErrorResume/缓存降级（P0/P1） |
| 会话 CRUD/隔离 | AI-020..025 | — | 补 ChatSessionService 单测（P1） |
| RAG 入库/检索 | AI-040..044 | — | 补 pgvector 集成测（P1） |
| Prompt CRUD/占位符/缓存 | AI-060..065 | — | 补占位符 + 缓存单测（P0） |
| 无鉴权/CORS 安全边界 | AI-080 | — | **P0 调查**：网关兜底鉴权，否则 S1 |
| 启动/自动配置兼容 | AI-086 | ImAiApplicationTests | 覆盖充分 |

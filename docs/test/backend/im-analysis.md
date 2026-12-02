# im-analysis 测试方案（短码 ANALYT）

> 遵循 [`_TEMPLATE.md`](../_TEMPLATE.md)。用例编号 `ANALYT-<3位>`；优先级 P0–P3；类型 功能F/边界B/负向N/性能P/兼容X。
>
> **口径校正（探查真实代码后）**：索引把本模块列为「数据分析/统计」，但真实代码是 **HanLP 语义/文本分析** 服务（分词、关键词/摘要/短语提取、拼音、简繁转换、依存句法、相似度）——**不是**运营数据统计/报表。模块很薄（1 个 Controller + 1 个 Service + 4 个 HanLP 工具类），本文档如实简明覆盖。

## 1. 模块概览

- **职责**：对外提供中文文本 NLP 能力，薄封装 HanLP。无状态计算，无 RPC / DB / Redis / MQ / 风控接入。
- **关键组件**（真实类名，包 `com.xy.lucky.alysis`）：
  - `HanLPController`（`/api/{version}/analysis`）——全部 `@PostMapping` + `@RequestParam`（依存类接口用 `@RequestBody CoNLLSentence`）。
  - `HanLPService`——业务封装，方法与端点一一对应。
  - 工具：`HanLPSegmenter`、`HanLPKeyWord`、`HanLPConversion`、`HanLPDependencyParser`。
- **端点清单**（`/api/{version}/analysis/*`）：
  - 分词：`standardSegment`、`nlpSegment`、`indexSegment`、`nShortSegment`、`shortestSegment`、`crfSegment`、`speedSegment`（返回 `List<Term>` 或串）。
  - 抽取：`extractKeyword(content,size)`、`extractSummary(document,size)`、`extractPhrase(text,size)`。
  - 拼音/转换：`convertAndPinyinFirstLetter`、`convertAndPrintPinyin`、`convertToTraditional`、`convertToSimplified`。
  - 依存句法：`parseDependency`、`formatDependency`、`formatDependencyReverse`、`traverseUp(sentence,index)`。
  - 相似度：`similarity(content1,content2)` → double。
  - NLP 综合：`nlpAnalyze`。
- **上下游依赖**：HanLP 词典/模型（启动时加载资源）。无外部服务依赖。
- **对外契约**：纯 HTTP；返回 HanLP 原生类型（`Term`/`CoNLLSentence`/`List<String>`/`double`/`String`）。

## 2. 测试策略（本模块）

- 定位为**基础能力薄封装**，聚焦：端点连通性（词典加载后各方法可跑通）、入参边界（空串/超长/非中文/size 越界）、返回结构稳定。
- 无需分布式/并发/风控专项。HanLP 内核正确性由上游库负责（本仓 `com.hankcs.*` 下的大量测试是**vendored 库自带**，不计入本模块基线）。
- **风险点**：① 词典/模型资源缺失导致启动或首调失败（属部署问题，须冒烟）；② `size`/`index` 越界的健壮性；③ 依存类接口 `@RequestBody` 反序列化 `CoNLLSentence` 的兼容性；④ 大文本/高并发下的 CPU 与延迟（HanLP 计算密集）。

## 3. 功能用例（按子域分表）

### 3.1 分词

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| ANALYT-001 | P1 F | 词典就绪 | `POST /standardSegment?text=商品和服务` | 返回非空 `List<Term>`，切出合理词元 |
| ANALYT-002 | P2 F | — | `nlpSegment`/`indexSegment`/`nShortSegment`/`shortestSegment`/`speedSegment` | 各返回对应策略的分词结果，不抛异常 |
| ANALYT-003 | P2 F | — | `POST /crfSegment?text=...` | 返回 CRF 分词串 |
| ANALYT-004 | P1 B | — | text 为空串 | 返回空列表/空串，不抛未捕获异常 |
| ANALYT-005 | P2 X | — | text 含英文/数字/emoji 混排 | 正常切分，返回稳定结构 |

### 3.2 抽取（关键词/摘要/短语）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| ANALYT-006 | P1 F | — | `POST /extractKeyword?content=...&size=5` | 返回至多 5 个关键词 |
| ANALYT-007 | P1 F | — | `POST /extractSummary?document=...&size=3` | 返回至多 3 句摘要 |
| ANALYT-008 | P2 F | — | `POST /extractPhrase?text=...&size=5` | 返回短语列表 |
| ANALYT-009 | P1 B | — | size=0 / 负数 / 超过文本词数 | 返回空或全量的合理结果，不越界报错 |

### 3.3 拼音与简繁转换

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| ANALYT-010 | P2 F | — | `POST /convertAndPinyinFirstLetter?content=中国` | 返回首字母列表（zg 等） |
| ANALYT-011 | P2 F | — | `convertToTraditional` / `convertToSimplified` | 简繁互转结果正确且可逆 |
| ANALYT-012 | P3 F | — | `convertAndPrintPinyin` | 无返回值（void），仅打印，不抛异常 |

### 3.4 依存句法与相似度

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| ANALYT-013 | P2 F | — | `POST /parseDependency?sentence=...` | 返回 `CoNLLSentence` 结构 |
| ANALYT-014 | P2 X | 合法 `CoNLLSentence` JSON | `POST /formatDependency`（`@RequestBody`） | 反序列化成功并格式化输出 |
| ANALYT-015 | P2 B | — | `traverseUp(sentence, index)` index 越界 | 健壮处理，不抛未捕获异常 |
| ANALYT-016 | P1 F | — | `POST /similarity?content1=苹果&content2=水果` | 返回 [0,1] 区间 double，语义相近得分较高 |

## 4. 非功能（裁剪）

| ID | 优先级/类型 | 关注点 | 预期 |
|---|---|---|---|
| ANALYT-N01 | P0 X | 词典/模型资源 | 服务启动即完成 HanLP 资源加载；缺资源时 fail 清晰（部署冒烟必测） |
| ANALYT-N02 | P1 P | 大文本/高并发 | 长文档摘要/依存解析延迟与 CPU 在可接受范围；无内存泄漏 |
| ANALYT-N03 | P2 S | 入参 | 超长文本有上限保护，避免被大 payload 打爆（当前无显式长度上限，建议补） |

## 5. 现有自动化基线 + 缺口

**已有测试类**：
- `com.xy.alysis.ImAnalysisApplicationTests`——仅 `contextLoads()`（Spring 上下文加载冒烟）。
- 说明：`src/test/java/com/hankcs/**` 下数百个测试为 **HanLP 库自带 vendored 测试**，非本模块业务代码，不计入本模块自动化基线。

**缺口与补测建议**：
- **P0**：`HanLPService` 各方法的 slice 测试缺失——建议对分词/抽取/相似度/转换用固定输入做黄金样本断言（ANALYT-001~016），并覆盖空串/size 越界边界。
- **P1**：`HanLPController` 端点连通性（`@WebMvcTest` 或 MockMvc）——验证参数绑定与返回结构。
- **P1**：依存类接口 `@RequestBody CoNLLSentence` 的序列化/反序列化兼容性（ANALYT-014）。
- **建议**：为文本入参补显式长度上限（ANALYT-N03），并加一条部署冒烟用例校验词典加载（ANALYT-N01）。

## 6. 追溯

| 需求 | 用例 ID | 自动化 |
|---|---|---|
| 分词 | ANALYT-001~005 | 缺 |
| 抽取（关键词/摘要/短语） | ANALYT-006~009 | 缺 |
| 拼音/简繁转换 | ANALYT-010~012 | 缺 |
| 依存句法/相似度 | ANALYT-013~016 | 缺 |
| 资源加载/性能/入参保护 | ANALYT-N01~N03 | `ImAnalysisApplicationTests`（仅上下文加载） |

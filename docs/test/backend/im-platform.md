# im-platform 测试方案（短码 PLAT）

> 遵循 [`_TEMPLATE.md`](../_TEMPLATE.md)。用例编号 `PLAT-<3位>`；优先级 P0–P3；类型 功能F/边界B/负向N/幂等I/降级D/安全S/兼容X。
> 深度按子域裁剪：**表情包管理（写）+ 读写职责拆分**是重点；短链/应用发布/更新/语言包/OCR/地址为平台配套能力，覆盖关键路径即可。

## 1. 模块概览

- **职责**：平台侧「管理/发布」聚合服务——表情包与贴纸管理（写）、应用版本发布与安装包分发、短链、语言包、OCR、IP/区域查询。表情、语言包等资产的**使用端读取在 im-business**，本模块只负责写并主动失效使用端缓存。
- **关键组件与端点**（真实类名/路径）：
  - **表情/贴纸（写）** `StickerController`（`/api/{version}/sticker`）+ `StickerService`（JPA `StickerPackRepository`/`StickerRepository` + `OssTemplate` MinIO）+ `StickerCacheEvictor`（发布主动失效）。端点：`GET /pack/{packId}`、`GET /pack/code`、`POST /pack`（upsert）、`GET /pack/list`、`POST /upload`、`POST /pack/{packId}/upload/batch`、`GET /pack/{packId}/items`、`GET /item/{emojiId}/download`、`POST /pack/{packId}/cover`、`POST /pack/{packId}/enable/{enabled}`、`DELETE /item/{emojiId}`。
  - **应用发布** `PlatformController`（`/api/{version}/platform`：`POST /release`、`POST /assets`）+ `UpdaterService`/`PlatformService`（安装包上传 MinIO）。
  - **更新检查** `UpdateController`（`/api/{version}/update`：`GET /tauri/latest`、`GET /download/{fileName:.+}`）。
  - **短链** `ShortLinkController`（`/api/{version}/short/link`：`POST /create`、`GET /info/{code}`、`POST /disable/{code}`）+ `RedirectController`（`GET /r/{code}`）+ `ShortLinkService`（`MurmurHashUtils`/`MD5Utils`）。
  - **语言包** `LanguageController`（`/api/{version}/lang`：`POST /pack`、`POST /upload`、`GET /pack/list`、`GET /pack/{locale}/download`）。
  - **OCR** `OcrController`（`/api/{version}/ocr`，PaddleOCR：`POST /system`、`POST /upload`、`POST /url`、`GET /url`）。
  - **地址** `AddressController`（`/api/{version}/address`：`GET /ip/{ip}`、`GET /area/{id}`、`GET /area/parse`、`GET /area/format/{id}`）。
  - 通知能力 `EmailSender`/`SmsSender`（`SmtpEmailSender`）、`NotifyService`。
- **上下游依赖**：PostgreSQL（JPA：sticker_pack/sticker/release/asset/short_link/language_pack/notify_record）；MinIO/S3（`OssTemplate`，预签名 URL 24h）；Redis（`StringRedisTemplate`，表情缓存失效 + 短链）；使用端 `im-business`（读表情/语言包）。
- **读写职责拆分（核心契约）**：
  - **写**（本模块）：`StickerService` 变更后调用 `StickerCacheEvictor` 主动删除使用端 Redis 快照。
  - **读**（im-business）：`StickerRedisCache` 读快照，未命中回源，任意异常降级为未命中。
  - **跨服务 Redis 键必须逐字一致**：`im:sticker:item:{id}` / `im:sticker:packItems:{packId}` / `im:sticker:packs`（两份约定，改一处必改另一处）。
- **返回码**：通用 `ResultCode` + 表情专用 `STICKER_NOT_FOUND`/`STICKER_ITEM_NOT_FOUND`/`STICKER_NAME_DUPLICATE`/`STICKER_OPERATION_FAILED`/`PARAM_ERROR`。

## 2. 测试策略（本模块）

- **单元/切片**：`StickerService` 各写路径的校验与异常映射、`StickerCacheEvictor` 失效范围、短链哈希/编码、地址解析。
- **契约**：跨服务 Redis 键前缀「im-platform 失效器 ↔ im-business 读缓存」逐字一致（防发布后使用端读到脏数据）。
- **集成**：MinIO 上传/预签名、JPA 唯一约束（同包同名表情）、Redis 失效链路。
- **高风险区（P0）**：① 表情键契约漂移 → 使用端缓存永不失效（发布不生效或串数据）；② 上传临时文件必清理（`Files.deleteIfExists` finally）；③ 短链重定向的开放跳转/越权禁用；④ 下载/OCR 端点的路径穿越与 SSRF（`GET /ocr/url`、`download/{fileName:.+}`）。

## 3. 功能用例（按子域分表）

### 3.1 表情包/条目管理（写，`StickerService` / `StickerController`）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| PLAT-001 | P0 F | 合法 code/name | `POST /pack`（`upsertPack`） | 按 code 存在则更新否则新建，`enabled` 缺省 true，`evictPacks()` 失效包列表 |
| PLAT-002 | P0 N | code 或 name 为空 | upsertPack | 抛 `StickerException(PARAM_ERROR, "code/name 不能为空")` |
| PLAT-003 | P0 F | 包存在，合法图片 | `POST /upload`（`uploadSticker`） | 上传 MinIO（objectKey=`sticker/{packId}/{uuid.ext}`），落库，返回预签名 URL；`evictSticker(id, packId)` 失效条目+包内列表 |
| PLAT-004 | P0 N | 包不存在 | uploadSticker | 抛 `STICKER_NOT_FOUND` |
| PLAT-005 | P0 N | 同包同名已存在 | uploadSticker | 抛 `STICKER_NAME_DUPLICATE`（唯一性由 `findByPackIdAndName` 前置校验） |
| PLAT-006 | P0 N | file 为空/无文件名 | uploadSticker | 抛 `PARAM_ERROR("文件不能为空")` |
| PLAT-007 | P1 F | 批量文件（含同名/空项） | `POST /pack/{packId}/upload/batch` | 逐个处理：同名跳过并 WARN、空项跳过；`baseSort` 递增排序；`evictPackItems(packId)` |
| PLAT-008 | P0 D | 上传后临时文件 | 任一上传路径 | `finally` 中 `Files.deleteIfExists` 清理临时文件（异常仅 WARN） |
| PLAT-009 | P0 D | MinIO putObject 抛异常 | uploadSticker | 抛 `STICKER_OPERATION_FAILED("文件上传失败")`，不留半条脏数据 |
| PLAT-010 | P1 F | 包存在 | `POST /pack/{packId}/enable/{enabled}` | 切换 enabled，`evictPacks()`+`evictPackItems(packId)`（影响可见性） |
| PLAT-011 | P1 F | 封面文件 | `POST /pack/{packId}/cover` | 上传封面，回填 pack.url，`evictPacks()` |
| PLAT-012 | P1 F | 条目存在 | `DELETE /item/{emojiId}`（removeObject 可选） | 删库；removeObject=true 则删对象存储；`evictSticker(emojiId, packId)` |
| PLAT-013 | P2 F | 下载表情 | `GET /item/{emojiId}/download` | 流式返回，包热度 +1（`incrementHeatById`，失败仅 WARN 不阻断） |
| PLAT-014 | P2 F | 生成包编码 | `getPackCode` | base62 UUID；已存在则递归重取（`i%5>0` 分支为异常保护） |

### 3.2 缓存主动失效与读写拆分（`StickerCacheEvictor` ↔ im-business `StickerRedisCache`）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| PLAT-015 | P0 F | 使用端已缓存条目 | 管理端改/删该条目 | `evictSticker` 删 `im:sticker:item:{id}` + `im:sticker:packItems:{packId}`，使用端下次读回源 |
| PLAT-016 | P0 F | 使用端已缓存包列表 | 管理端 upsert/封面/启停 | `evictPacks` 删 `im:sticker:packs` |
| PLAT-017 | P0 X | — | 比对两模块键常量 | `StickerCacheEvictor` 与 `StickerRedisCache` 的 3 个键前缀逐字一致（契约守卫） |
| PLAT-018 | P1 D | Redis 不可用 | 任一失效调用 | 捕获异常仅 WARN，不阻断写操作（读缓存 TTL 24h 兜底） |
| PLAT-019 | P1 F | 使用端读 | im-business `getItems`（MGET）/`getPackItems`/`getPacks` | 命中返回；未命中/坏数据/异常一律视为未命中回源，不影响正确性 |

### 3.3 短链（`ShortLinkService` / `RedirectController`）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| PLAT-020 | P1 F | 合法长链 | `POST /short/link/create` | 生成短码（Murmur/MD5），落库，返回 code |
| PLAT-021 | P1 F | 有效 code | `GET /r/{code}` | 302 重定向到原始 URL |
| PLAT-022 | P1 N | 不存在/已禁用 code | `GET /r/{code}` | 不重定向（404/失败提示），`POST /disable/{code}` 后即失效 |
| PLAT-023 | P1 S | code 越权禁用 | `disable` | 仅允许创建者/管理端禁用（校验归属） |
| PLAT-024 | P2 B | 相同长链重复创建 | create | 短码策略确定（复用或新建，按实现）——断言无冲突 |

### 3.4 应用发布 / 更新（`PlatformController` / `UpdateController`）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| PLAT-025 | P1 F | 合法版本信息 | `POST /platform/release` | 创建/更新发布记录（`Mono<ReleaseVo>`） |
| PLAT-026 | P1 F | releaseId + 安装包 | `POST /platform/assets` | 上传安装包到 MinIO，落 asset |
| PLAT-027 | P1 F | 存在最新版本 | `GET /update/tauri/latest` | 返回 Tauri updater 兼容的最新版本清单 |
| PLAT-028 | P0 S | 恶意 fileName | `GET /update/download/{fileName:.+}` | 防路径穿越（`../` 拒绝/规范化），仅允许发布目录内文件 |

### 3.5 语言包 / OCR / 地址

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| PLAT-029 | P1 F | 合法语言包 | `POST /lang/pack` + `POST /lang/upload` + `GET /lang/pack/{locale}/download` | 新建/上传/下载语言包闭环 |
| PLAT-030 | P1 F | 图片/URL | `POST /ocr/upload` / `POST /ocr/url` | PaddleOCR 识别返回文字项 |
| PLAT-031 | P0 S | 内网/危险 URL | `POST/GET /ocr/url` | 校验目标 URL 防 SSRF（禁内网/非白名单协议） |
| PLAT-032 | P1 F | 合法 IP/区域 id | `GET /address/ip/{ip}`、`GET /address/area/{id}`、`GET /address/area/parse` | 返回归属地/区域解析 |
| PLAT-033 | P2 N | 非法 IP/未知区域 id | 同上 | 返回空/错误码，不抛未捕获异常 |

## 4. 非功能（裁剪）

| ID | 优先级/类型 | 关注点 | 预期 |
|---|---|---|---|
| PLAT-N01 | P0 X | 表情键契约 | 失效器与读缓存键前缀漂移会导致发布不生效——须有守卫（PLAT-017） |
| PLAT-N02 | P1 D | MinIO 抖动 | 上传失败明确报错并清临时文件，不产生半条记录 |
| PLAT-N03 | P1 P | 表情读热路径 | 使用端 Redis 快照抵挡群聊表情刷屏；管理端写不在热路径 |
| PLAT-N04 | P1 S | 下载/OCR/短链 | 路径穿越、SSRF、开放重定向三类外部输入攻击面重点验证 |
| PLAT-N05 | P2 S | 预签名 URL | 24h 过期，不长期暴露对象存储凭证 |

## 5. 现有自动化基线 + 缺口

**已有测试类**：**无**（`im-platform` 无 `src/test` 目录）。

**缺口与补测建议**（全新覆盖，按优先级）：
- **P0**：`StickerService` 写路径的校验/异常映射与临时文件清理（PLAT-001~012）——Mockito 打桩 Repository/`OssTemplate`/`StickerCacheEvictor`。
- **P0（契约）**：表情缓存键「im-platform `StickerCacheEvictor` ↔ im-business `StickerRedisCache`」逐字一致的守卫测试（PLAT-017）——静态断言即可，防漂移。
- **P0（安全）**：`download/{fileName:.+}` 路径穿越、`ocr/url` SSRF、短链开放重定向/越权禁用（PLAT-028/031/023）。
- **P1**：`StickerCacheEvictor` 失效范围与 Redis 异常降级（PLAT-015/018）。
- **P1**：短链哈希/编码与地址解析纯逻辑（PLAT-020/032）。
- **说明**：模块混用 WebFlux（`FilePart`、`Mono`）与 JPA 阻塞访问（`StickerService` 内 `.block()`），集成测试须注意反应式线程与阻塞调用的边界。

## 6. 追溯

| 需求 | 用例 ID | 自动化 |
|---|---|---|
| 表情包/条目管理（写） | PLAT-001~014 | 缺（P0 新增） |
| 缓存失效 + 读写拆分契约 | PLAT-015~019 | 缺（P0 契约守卫） |
| 短链 | PLAT-020~024 | 缺 |
| 应用发布/更新/下载安全 | PLAT-025~028 | 缺 |
| 语言包/OCR/地址 | PLAT-029~033 | 缺 |
| 非功能（契约/安全/热路径） | PLAT-N01~N05 | 缺 |

# im-oss 测试方案（短码 OSS）

> 遵循 [`_TEMPLATE.md`](../_TEMPLATE.md) 六节结构。用例编号 `OSS-<3位>`；优先级 P0–P3；类型 功能 F / 边界 B / 负向 N / 并发 C / 安全 S / 降级 D / 幂等 I / 性能 P。
> 风控接入（`FileUploadRiskGuard` 闸门语义）只在本册引用，深度见 [`risk-domain/03-guards-integration.md`](../risk-domain/03-guards-integration.md)。

## 1. 模块概览

- **职责**：对象存储服务——分片/单发上传、断点续传、秒传、合并、下载（Range）、图片/头像/语音媒体处理、防毒扫描门控、NSFW 图片审核、CDN/预签名 URL 解析。存储抽象在共享 starter `im-framework/im-starter-oss`（`OssTemplate`/`ObjectUrlResolver`/`CdnProperties`）。
- **关键组件**（`im-oss-service/src/main/java/com/xy/lucky/oss/`）：
  - 控制器：`FileController`（`/api/{version}/file`，owner 头 `X-User-Id`）、`MediaController`（`/api/{version}/media`）。
  - 服务：`service/impl/OssFileServiceS3Impl`（分片/续传/合并/秒传/下载）、`service/impl/OssFileMediaServiceS3Impl`（图片/头像/语音 + NSFW 审核）。
  - 防毒：`scan/FileScanService`、`scan/VirusScanner`(SPI) → `ClamavVirusScanner` / `HttpVirusScanner`、`scan/VirusScanProperties`、`enums/ScanStatus`、`domain/po/OssScanTaskPo`。
  - 审核：`review/ImageContentReviewService` → `NsfwImageContentReviewService`、`NsfwReviewDecisionPolicy`、`NsfwReviewProperties`。
  - MIME：`util/FileTypeDetector`（Tika 魔数）+ `config/UploadWhitelistProperties`（`lucky.im.upload.whitelist`）；`enums/StorageBucketEnum`。
  - 风控：`risk/FileUploadRiskGuard`（scene `FILE_UPLOAD`）。
  - CDN：`im-starter-oss` 的 `client/ObjectUrlResolver`(SPI) → `DefaultObjectUrlResolver` + `client/CdnProperties`（`lucky.im.oss.cdn`）。
  - RPC：`rpc/impl/file/FileDubboServiceImpl`、`rpc/impl/media/MediaDubboServiceImpl`（实现 `im-oss-rpc-api` 的 `FileDubboService`/`MediaDubboService`）。
- **上下游依赖**：S3 兼容对象存储；Redis（进度/分片元数据 `im:oss:file:*`、上传锁 `im:oss:upload:lock:*`、合并锁 `im:oss:merge:lock:*`、清理锁、扫描恢复锁 `im:oss:scan:recovery:lock`）；DB（`im_oss_file`/`im_oss_scan_task`）；Dubbo（对外文件 RPC）；ClamAV/HTTP 扫描服务、NSFW 审核服务（均默认关）。
- **对外契约**：HTTP 端点见第 3 节。`ResultCode`（05 域）：`FILE_NOT_FOUND(501404)`、`FILE_ALREADY_UPLOADING(501409)`、`FILE_ALREADY_MERGED(501410)`、`FILE_MD5_MISMATCH(501422)`、`FILE_NOT_COMPLETED(501423)`、`FILE_CHUNK_INVALID(501424)`、`FILE_CONTENT_ILLEGAL(501425)`、`FILE_INITIALIZING(501429)`、`FILE_OPERATION_FAILED(501500)`；通用 `PARAM_ERROR(100400)` / `TOO_MANY_REQUESTS(100429)` / `FORBIDDEN(403)`。`FileException`（单参构造默认 `FILE_OPERATION_FAILED 501500`）经 `GlobalExceptionHandler`。

## 2. 测试策略（本模块）

- **单元（主力）**：`OssFileServiceS3Impl` 分支（init 硬校验、合并三层幂等、秒传只命中完成态、扫描门控 path 下发）；`FileScanService` 状态机（PENDING→SCANNING 原子领取、感染删除、fail-closed/fail-open）；`NsfwReviewDecisionPolicy` 阈值；`FileTypeDetector` 场景归一。均 Mockito 打桩 S3/Redis/Dubbo。
- **契约**：`ResultCode` 05 域码；`OssSchemaContractTest`（DDL 与 PO 对齐，改列须同步两份 DDL）；RPC 接口签名。
- **集成**：ClamAV/HTTP 扫描端到端（Testcontainers clamd）；S3 分片合并真桶冒烟。
- **高风险区**：① 合并幂等与并发（重放/多实例并发 merge）；② 防毒门控（扫描未过绝不下发 URL）；③ MIME 反多态（合并后按魔数校验、pin content-type，防 stored-XSS/polyglot）；④ 秒传越权（跨 owner 不得命中）；⑤ 语音 MIME 归一（AAC-in-MP4 判 video/mp4）；⑥ 风控/审核降级 fail-open。

## 3. 功能用例（按子域分表）

### 3.1 断点续传：check → init → PUT → merge（`OssFileServiceS3Impl`）

作用域 `(ownerId, identifier)`，`identifier = 内容 md5`。分片 PUT 直传 S3，预签名 URL 由 `/multipart/init` 的 `FileChunkVo.uploadUrl:Map<part,url>` 下发，缺片由 `/multipart/check` 的 `undoneChunkMap` 补发（**无独立 per-chunk 端点**）。

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| OSS-001 | P0 F | 新文件 | `POST /file/multipart/init` {identifier,fileName,partNum,partSize,fileSize} | 返回 `FileChunkVo{uploadId, uploadUrl:Map<part,presignedPutUrl>}` |
| OSS-002 | P0 F | init 后传了部分分片 | `GET /file/multipart/check?identifier=` | 返回 `FileUploadProgressVo{isNew=false,isFinish=false,uploadId, undoneChunkMap=缺片的预签名PUT}`；断点续传据此只补缺片 |
| OSS-003 | P0 F | 全部分片已 PUT | `POST /file/multipart/merge?identifier=` | `listUploadedParts` 无缺 → `completeMultipartUpload` → 魔数校验 → 返回 `FileVo`（path 视扫描态） |
| OSS-004 | P0 N | 仍有分片未传 | merge | `ossUtils.mergeOssFileUpload` 检出 undone → `FILE_NOT_COMPLETED(501423)`（"仍有分片未上传完成"） |
| OSS-005 | P1 B | — | init partNum>10000 | `FILE_CHUNK_INVALID(501424)`（超 `S3_MAX_PART_COUNT`） |
| OSS-006 | P1 B | 多分片 | init partSize < 5 MiB | `FILE_CHUNK_INVALID(501424)`（低于 `S3_MIN_PART_SIZE_BYTES`）；单发（partNum=1）不受此限 |
| OSS-007 | P1 B | — | init `(fileSize+partSize-1)/partSize != partNum` | `FILE_CHUNK_INVALID(501424)`（分片数与文件大小不自洽） |
| OSS-008 | P1 N | — | init md5/name 空 / partNum<1 / fileSize≤0 / partSize≤0 | `PARAM_ERROR(100400)` |
| OSS-009 | P1 F | 单发路径 | `POST /file/upload` {identifier,file} | `MD5Utils.checkMD5(identifier,file)` 通过后单发上传，返回 `FileVo` |
| OSS-010 | P2 N | — | upload 文件内容 md5 ≠ identifier | `FILE_MD5_MISMATCH(501422)` |
| OSS-011 | P1 F | 已合并文件 | `GET /file/download?identifier=` Range | 返回 `ResponseEntity`（206/200），Range 续传；不可消费态 → `403 FORBIDDEN` |
| OSS-012 | P2 P | 过期未完成上传 | `@Scheduled` `cleanupExpiredMultipartUploads` | abort S3 分片 + 清元数据/缓存（锁 `im:oss:multipart:cleanup:lock`） |

### 3.2 合并锁幂等 & 并发（3 层幂等）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| OSS-020 | P0 I | 文件已 `isFinish=YES` | 再次 `POST /file/multipart/merge` | 快路径重放：直接 `buildFileVo` 返回，不重复合并 |
| OSS-021 | P0 C | 两请求同 `(owner,identifier)` 并发 merge | 并发 merge | Redis 合并锁 `im:oss:merge:lock:`（`setIfAbsent`,300s）串行；后者进锁再 `isFinish` 二次判定 → 重放，不双合并 |
| OSS-022 | P1 N | 未取到合并锁 | merge | `FILE_INITIALIZING(501429)` 或退避重试语义（另一实例合并中） |
| OSS-023 | P1 I | init 时上传锁被占 | 并发 init 同 key | 上传锁 `im:oss:upload:lock:`（60s）保证只一路初始化 |

### 3.3 秒传 / 内容寻址去重（`isExits`）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| OSS-030 | P0 F | owner 已有完成且存在的同 md5 文件 | `GET /file/multipart/isExits?identifier=` | 命中：`isFinish=YES && isServable && checkObjectExists` → 返回 `FileVo`（秒传） |
| OSS-031 | P1 N | 文件存在但未完成 | isExits | `FILE_NOT_FOUND(501404)`（秒传只命中完成态） |
| OSS-032 | P0 S | 文件属于**他人** owner | isExits 同 md5 | 不命中（按 owner 收口，租户维度去重，无跨 owner IDOR）→ `FILE_NOT_FOUND` |
| OSS-033 | P1 N | 文件被判 INFECTED | isExits | 不可消费 → 视为未命中 |

### 3.4 防毒 scan_status 门控（`FileScanService` / `ScanStatus`）

`ScanStatus{PENDING,SCANNING,PASSED,INFECTED,FAILED}`；`isServable = null || PASSED`。默认 `lucky.im.oss.virus-scan.enabled=false`（合并即 PASSED，立即可用）。开启时 `initialStatusForMerge()=PENDING`。

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| OSS-040 | P0 F | 扫描开启 | 合并完成 | 落库 `scan_status=PENDING`，`FileVo.path` **不下发**（不可下载/秒传）；`submit` 建 `OssScanTaskPo` 异步扫描 |
| OSS-041 | P0 F | 扫描通过 | 扫描器返回 CLEAN | `applyResult`→PASSED，之后 path 才下发；下载放行 |
| OSS-042 | P0 S | 病毒文件 | 扫描返回 INFECTED | 删除对象 + file/task 置 INFECTED；下载 `403 FORBIDDEN`；秒传不命中 |
| OSS-043 | P1 I | 同 identifier 已有 PENDING/SCANNING 任务 | 再次 `submit` | `existsByIdentifierAndScanStatusIn` 命中 → 不重复建任务（幂等） |
| OSS-044 | P1 C | 多实例并发领取 | 两实例扫同任务 | `compareAndClaim(PENDING→SCANNING)` 原子，仅一个执行 |
| OSS-045 | P1 D | 扫描器不可达 + `failClosed=true`（默认） | 扫描 ERROR | 按 `maxRetries`(2) requeue，耗尽 → FAILED（不可消费） |
| OSS-046 | P1 D | 扫描器 ERROR + `failClosed=false` | 扫描 ERROR | PASSED（fail-open，warn）——可消费 |
| OSS-047 | P2 D | SCANNING 长时间无更新（疑似宕机） | `@Scheduled recoverStuckScans` | Redis 锁选主，重认领回 PENDING 重跑 |
| OSS-048 | P2 F | 扫描关闭（默认） | 合并 | `initialStatusForMerge()=PASSED`，立即可服务 |

### 3.5 MIME 检测与语音归一（`FileTypeDetector` / 白名单）

场景 `UploadScene{FILE,IMAGE,AVATAR,AUDIO}`；白名单 `lucky.im.upload.whitelist.{file,image,avatar,audio}`。

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| OSS-050 | P0 F | 语音 AAC-in-MP4（Tika 判 `video/mp4`） | `POST /media/audio/upload` | `detectForScene(AUDIO)` 归一：`video/mp4`/`application/mp4`/`audio/x-m4a`/`audio/m4a`/`audio/mp4a-latm` → `audio/mp4`（ext m4a），落 audio 桶白名单 |
| OSS-051 | P0 N | 非白名单音频 mime | audio/upload | `validateWhitelist` 抛 `FileException("音频不支持该文件类型: <mime>")` → `FILE_OPERATION_FAILED(501500)` |
| OSS-052 | P0 S | 声明 image/png 实为脚本 | 合并/图片上传 | `enforceMergedContentType` 读 64KiB 魔数重判 + `validateByScene`；不符 → `discardRejectedUpload` 删对象/清缓存/删行 |
| OSS-053 | P1 S | 通过校验的文件 | 合并 | `setObjectContentType` pin 为可信 MIME（反 polyglot/stored-XSS） |
| OSS-054 | P1 N | 头像非 jpeg/png/webp | `POST /media/avatar/upload` | avatar 白名单拒绝 → `FILE_OPERATION_FAILED` |
| OSS-055 | P2 F | — | 各桶归属 | `StorageBucketEnum.fromMimeType` 前缀映射（image/audio/video/text→document 等） |

### 3.6 NSFW 图片审核（`OssFileMediaServiceS3Impl.reviewImage`）

默认 `lucky.im.oss.nsfw.enabled=false`（跳过，SKIPPED）；`failOpen=false`。阈值 block=0.75 / review=0.55，blockClasses={Porn,Hentai,Sexy}。

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| OSS-060 | P0 F | 审核开启，命中色情 ≥0.75 | 图片/头像上传 | `NsfwReviewDecisionPolicy` 判 BLOCK → `blocked()` → `FileException(FILE_CONTENT_ILLEGAL 501425)` |
| OSS-061 | P1 F | 概率在 [0.55,0.75) | 上传 | 判 REVIEW（不阻断上传，走人工/记录） |
| OSS-062 | P1 D | 审核服务异常 + `failOpen=false`（默认） | 上传 | `failed()` → `FileException(FILE_OPERATION_FAILED "图片审核失败")` |
| OSS-063 | P1 D | 审核服务异常 + `failOpen=true` | 上传 | ERROR 放行（fail-open） |
| OSS-064 | P2 F | 审核关闭 | 上传 | `ImageReviewResult.skipped()`，PASS；仅图片/头像走审核，语音不走 |

### 3.7 CDN / ObjectUrlResolver（`im-starter-oss`）

默认 `lucky.im.oss.cdn.enabled=false`（全预签名）；`presignedUrlExpiry=7d`。

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| OSS-070 | P1 F | CDN 关（默认） | 解析对象 URL | `DefaultObjectUrlResolver.resolve` → `ossTemplate.getPresignedUrl`（预签名，每次变） |
| OSS-071 | P1 F | CDN 开 + 桶策略=public + domain 有值 | 解析公开桶（如头像） | 返回稳定 `cdnPublicUrl`（`{domain}/{bucket}/{key}`，内容寻址永久缓存） |
| OSS-072 | P2 F | CDN 开但桶策略非 public | 解析私有内容 | 仍走预签名（`policyFor` 命中 `defaultPolicy=presigned`） |
| OSS-073 | P2 B | `bucketPolicy` glob 匹配 | `*` 前/后缀/包含匹配 | 命中对应 policy，未命中用 `defaultPolicy` |

### 3.8 上传风控闸门（`FileUploadRiskGuard`）——引用

`check(String ownerId, String contentType, Long fileSize)`：拦截动作 ∈ {CHALLENGE,REVIEW,THROTTLE,REJECT,BAN} → `FileException(TOO_MANY_REQUESTS 100429, "文件上传已被风控策略拦截，请稍后重试")`；非数字/空 owner（系统上传）跳过；RPC 失败 → 5s 熔断 fail-open。入口：`initMultiPartUpload`、`uploadFile`。**频控阈值/降级用例见 [`risk-domain/03`](../risk-domain/03-guards-integration.md) RISK-GRD-017/019，本册不重复。**

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| OSS-080 | P1 F | 风控判 THROTTLE | init/upload | 抛 `TOO_MANY_REQUESTS(100429)` |
| OSS-081 | P2 F | 系统上传（owner 非数字/空） | init/upload | 跳过风控放行 |

## 4. 非功能（本模块裁剪）

| ID | 优先级/类型 | 关注点 | 预期 |
|---|---|---|---|
| OSS-100 | P0 S | 防毒不可绕 | 任何未 PASSED 文件，download/isExits/progress 均不下发 path（OSS-040/042/011） |
| OSS-101 | P0 S | 反多态/存储 XSS | 合并后必按魔数复检并 pin content-type（OSS-052/053） |
| OSS-102 | P0 C | 合并/领取原子 | 并发 merge 幂等（OSS-021）；扫描领取 CAS（OSS-044） |
| OSS-103 | P1 S | 越权隔离 | 秒传/查询按 owner 收口，无跨租户命中（OSS-032） |
| OSS-104 | P1 D | 依赖降级 | 风控/审核/扫描外部依赖失联时按配置 fail-open/closed，主链路可控（OSS-045/046/062/063/080） |
| OSS-105 | P2 X | Schema 契约 | 改 `im_oss_file`/`im_oss_scan_task` 列须同步两份 DDL，`OssSchemaContractTest` 守 |
| OSS-106 | P2 F | 对象键不可预测 | 存储 key 用随机 + 代码桶，不用客户端文件名（`OssUtilsTest`） |

## 5. 现有自动化基线 + 缺口

**已有测试类**（`im-oss-service/src/test/java/com/xy/lucky/oss/`）：

| 测试类 | 覆盖 |
|---|---|
| `service/impl/OssFileServiceS3ImplTest`（13） | 过期清理 abort+清元数据；init 拒非白名单声明类型（建对象前）；merge 拒并删非白名单真内容；merge pin 检测到的 content-type；扫描开启时 merge 扣留 path 并 submit 扫描；已完成时 merge 重放成功；isExits 拒未完成/INFECTED 视未命中/完成且存在返回/他人 owner 未命中；init 拒 partNum 超限/partSize<5MiB/分片数不自洽 |
| `service/impl/OssFileMediaServiceS3ImplTest`（1） | 头像上传传对 content-length 到 OSS |
| `scan/FileScanServiceTest`（12） | initialStatus 按开关；submit 关闭 no-op/开启建+派发/活跃任务跳过；clean→PASSED；infected 隔离+删；预算内 requeue；耗尽+failClosed→FAILED；error+failOpen→PASSED；领取丢失；已决幂等；终态文件对账不重扫 |
| `scan/ClamavVirusScannerTest`（4） | clean 流；infected+签名提取；超 max-size error；clamd 不可达 error |
| `review/NsfwReviewDecisionPolicyTest`（3） | 高危 BLOCK；中危 REVIEW；安全 PASS |
| `risk/FileUploadRiskGuardTest`（5） | throttle/reject 拦；allow 放行；系统 owner 跳过；风控失联 fail-open 触发熔断 |
| `schema/OssSchemaContractTest`（1） | init SQL 建出 OSS 表 |
| `util/OssUtilsTest`（2） | initUpload/initMultiPartUpload 用随机 key + 代码桶 |

**覆盖缺口与补测建议**：

- **P0**：CDN `DefaultObjectUrlResolver` **无单测**（OSS-070~073）——补 CDN 开/关 × 桶策略矩阵（预签名 vs 稳定 URL）。
- **P0**：语音 MIME 归一（OSS-050/051 `video/mp4→audio/mp4`）当前无针对性单测——补 `FileTypeDetector.detectForScene(AUDIO)` 别名归一 + 白名单拒绝。
- **P1**：`HttpVirusScanner` 无单测（仅 Clamav 有）——补 HTTP 扫描 CLEAN/INFECTED/异常。
- **P1**：`OssFileMediaServiceS3ImplTest` 仅 1 例——补图片 NSFW BLOCK→`FILE_CONTENT_ILLEGAL`、fail-open/closed（OSS-060/062/063）。
- **P1**：合并并发（OSS-021）与下载 Range（OSS-011）建议补集成测试（真 S3/Redis）。
- **P2**：RPC 层（`FileDubboServiceImpl`/`MediaDubboServiceImpl`）owner 传递与控制器不同（无 `X-User-Id`），建议补契约/冒烟。

## 6. 追溯

| 需求 | 用例 ID | 自动化 |
|---|---|---|
| 断点续传 check→init→PUT→merge | OSS-001~004 | `OssFileServiceS3ImplTest`（部分） |
| init 硬校验（分片/大小/自洽） | OSS-005~008 | `OssFileServiceS3ImplTest` |
| 合并 3 层幂等 + 并发 | OSS-020/021 | `OssFileServiceS3ImplTest`（重放）；并发待补 |
| 秒传只命中完成态 + 租户隔离 | OSS-030/031/032 | `OssFileServiceS3ImplTest` |
| 防毒门控（未过不下发/感染删） | OSS-040/041/042 | `OssFileServiceS3ImplTest` + `FileScanServiceTest` |
| 扫描状态机 fail-closed/open | OSS-045/046 | `FileScanServiceTest` |
| 语音 MIME 归一 | OSS-050/051 | **缺，待补** |
| 反多态/pin content-type | OSS-052/053 | `OssFileServiceS3ImplTest` |
| NSFW 阈值/降级 | OSS-060~064 | `NsfwReviewDecisionPolicyTest`（阈值）；上传路径待补 |
| CDN 预签名 vs 稳定 URL | OSS-070~073 | **缺，待补 `DefaultObjectUrlResolverTest`** |
| 上传风控闸门 | OSS-080/081 | `FileUploadRiskGuardTest` + risk-domain RISK-GRD-* |

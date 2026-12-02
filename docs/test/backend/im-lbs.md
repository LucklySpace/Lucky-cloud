# im-lbs 测试方案（短码 LBS）

> 遵循 [`_TEMPLATE.md`](../_TEMPLATE.md) 六节结构。用例编号 `LBS-<3位>`；优先级 P0–P3；类型 功能 F / 边界 B / 负向 N / 并发 C / 安全 S / 降级 D / 幂等 I / 性能 P。
> 基础设施类模块：聚焦地图 SPI 主备切换、实时共享 Redis 房间、位置消息契约、key 不下发等关键路径，不堆砌。

## 1. 模块概览

- **职责**：位置服务——上报/附近搜索、地图能力（逆地理/POI/静态图）SPI（高德主、OSM 兜底）、实时位置共享（Redis 房间 + 客户端短轮询）、行政区划（省市县镇村）。
- **关键组件**（`im-lbs-service/src/main/java/com/xy/lucky/lbs/`）：
  - 控制器：`controller/LocationController`（`/api/{version}/lbs`）、`controller/MapController`（`/api/{version}/lbs/map`）、`controller/RegionController`（`/api/{version}/lbs/region`）、`share/LocationShareController`（`/api/{version}/lbs/share`）。
  - 服务：`service/impl/LocationServiceImpl`（GeoHash 分区 + Redis GEO + PostGIS 兜底）、`service/impl/RegionServiceImpl`、`share/LocationShareService`。
  - 地图 SPI：`map/MapProvider`(接口)、`map/AmapMapProvider`（高德）、`map/OsmMapProvider`（OSM，免 key）、`map/MapService`（主备选择/failover）、`map/MapRuntimeConfig`（`lucky.im.lbs.map`）。
  - 工具：`utils/GeoHashUtil`（**未被引用，实际用第三方 `ch.hsr.geohash.GeoHash`**）。
- **上下游依赖**：Redis（GEO `im:lbs:geo:`、分区 Hash `im:lbs:user:partition`、活跃 ZSet `im:lbs:user:last_active`、共享房间 `im:lbs:share:{sessionId}`、配置 Hash `im:config:all`）；PostGIS（`LocationHistoryMapper` 兜底、行政区划 `findNearest`）；高德 REST / OSM Nominatim（经服务端代理，key 不下发）。身份经 `MDC.get("userId")`（网关注入 `X-User-Id`）。
- **对外契约**：HTTP 端点见第 3 节。`ResultCode`（09 域）：`LBS_CONTEXT_INVALID(901400)`（未认证/上下文空）、`LBS_ERROR(901500)`（位置服务失败，兜底）。`LbsException` extends `GlobalException`（单参默认 `LBS_ERROR`），经 `GlobalExceptionHandler`（`@Order(HIGHEST_PRECEDENCE)`，非 `Result` 体自动包 `Result.success`，除非 `@ResponseNotIntercept`）。位置消息/共享信令走内容类型码 `IMessageContentType.LOCATION(300)` / `LOCATION_SHARE(301)`。RPC 接口 `LocationDubboService` / `RegionDubboService`（**当前 rpc-api 只声明，无 `@DubboService` 实现**）。

> 口径提醒：`IMessageContentType.LOCATION=300` / `LOCATION_SHARE=301`（本模块用）；与 `IMessageType.ACK=300 / ACK_RESP=301`（连接层协议信封）**不同枚举、勿混淆**。

## 2. 测试策略（本模块）

- **单元（主力）**：`MapService` 主备选择与 failover（已有基线）；`LocationShareService` Redis 房间 TTL/惰性清理；`LocationServiceImpl` 分区迁移与附近搜索；`AmapMapProvider`/`OsmMapProvider` 的 HTTP 响应解析。
- **契约**：`ResultCode` 09 域码；内容类型 300/301 与三端对齐；`MapProvider` SPI 方法签名。
- **集成**：Redis GEO 附近搜索 + PostGIS 兜底切换；高德/OSM 真实响应解析（可用 WireMock 打桩）。
- **高风险区**：① key 不下发（静态图/POI 经服务端代理）；② 主备 failover 幂等（换供应商重试一次）；③ 实时共享房间 TTL 自愈（无显式清理任务）；④ 身份 fail-closed（`MDC.userId` 缺失）；⑤ **半径单位不一致 bug**（Redis 路径按 KILOMETERS、DB 兜底按 meters）；⑥ **表名不一致 bug**（PO `im_lbs_location_history` vs 原生 SQL `t_user_location_history`）。

## 3. 功能用例（按子域分表）

### 3.1 位置上报 / 附近搜索（`LocationController` / `LocationServiceImpl`）

`getCurrentUserId()` 读 `MDC.get("userId")`，空白 → `LbsException(LBS_CONTEXT_INVALID)`（修复了历史"恒返回空串"占位实现）。

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| LBS-001 | P0 F | 已认证（MDC userId 有值） | `POST /lbs/location` {longitude,latitude} | GeoHash 4 字符分区（≈20km），Redis GEO add + 更新活跃 ZSet + 异步落 `LocationHistoryMapper`；返回 void |
| LBS-002 | P0 S | 未认证（MDC userId 空） | `POST /lbs/location` | `LbsException(LBS_CONTEXT_INVALID 901400)`（"用户未认证或上下文为空"） |
| LBS-003 | P1 F | 用户已在旧分区 | 上报新坐标致跨分区 | 从旧分区移除、加入新分区（分区迁移正确） |
| LBS-004 | P0 F | 附近有其他用户 | `POST /lbs/nearby` {radius,limit,page} | 搜中心 hash + 8 邻居（`getAdjacent`）并行 GEOSEARCH，过滤自己，按距离排序，坐标保留 2 位小数，返回 `List<LocationVo>` |
| LBS-005 | P1 D | Redis GEO 异常 | nearby | `@SentinelResource fallback=searchNearbyFallback` → PostGIS `searchNearbyHistory`（ST_DWithin） |
| LBS-006 | P2 P | 有非活跃用户 | `@Scheduled(cron="0 */5 * * * ?")` clearInactiveUsers | 移除 >30 分钟未活跃用户 |
| LBS-007 | P1 B | — | radius 单位 | **已知 bug 待验证/修复**：DTO 注释=米，Redis 路径按 `Metrics.KILOMETERS`，DB 兜底按米传 ST_DWithin → 两路径半径口径不一致 |

### 3.2 地图能力（`MapController`）——key 不下发

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| LBS-010 | P0 F | 主供应商已配 | `GET /lbs/map/regeo?lat&lng` | 返回 `MapProvider.RegeoResult{formattedAddress,shortName}`；供应商 key 只在服务端，不出现在响应/请求参数 |
| LBS-011 | P1 F | — | `GET /lbs/map/poi/around?lat&lng&keyword&page&pageSize` | 返回 `List<PoiItem>`（含 distanceMeters） |
| LBS-012 | P1 F | — | `GET /lbs/map/poi/search?keyword&city&page&pageSize` | 返回 `List<PoiItem>` |
| LBS-013 | P0 F | 主供应商能出图 | `GET /lbs/map/staticmap?lat&lng&zoom&width&height` | 返回 `IMAGE_PNG` 字节 + `CacheControl.maxAge(7d).cachePublic()`；字节由服务端代理（key 不下发） |
| LBS-014 | P0 D | 静态图为空/主供应商不支持（OSM staticMap 返回 null） | staticmap | `ResponseEntity.notFound()`（404）→ 客户端降级到瓦片渲染（免 key） |
| LBS-015 | P2 B | — | pageSize>50 | `MapService` 钳制到 1..50 |

### 3.3 地图 SPI 主备切换（`MapService` / `MapProvider`）

`MapProvider` 方法：`name()`、`isConfigured()`、`regeo`、`searchAround`、`searchByKeyword`、`staticMap`（均抛 `MapProviderException`）。`pickPrimary()`=已配的 `config.provider()`，否则第一个 `isConfigured()`（高德无 key → OSM）。

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| LBS-020 | P0 F | provider=amap 且已配 | regeo/poi | 用高德主供应商（`preferredProviderWins`） |
| LBS-021 | P0 F | provider=amap 但无 key | regeo | `isConfigured=false` → 回退 OSM（`unconfiguredPreferredFallsBackToNext`） |
| LBS-022 | P0 D | 高德已配但抛 `MapProviderException` | regeo | `call` 遍历其余已配供应商重试一次（幂等）→ OSM |
| LBS-023 | P0 N | 无任一已配供应商 | regeo | `LbsException(LBS_ERROR, "无可用地图供应商")` |
| LBS-024 | P1 N | 全部供应商失败 | regeo | `LbsException(LBS_ERROR, "地图服务不可用")` |
| LBS-025 | P1 F | 主供应商无静态图能力（OSM）| staticMap | **只调主供应商、不 failover** → 返回 null（→ 404，见 LBS-014） |
| LBS-026 | P2 F | DB 覆盖配置 | 改 `im:config:all` field `lbs.map` | `MapRuntimeConfig` 读 Redis（30s 缓存），失败 fail-open 回退 yml（`LBS_MAP_PROVIDER`/`LBS_AMAP_KEY`/`LBS_OSM_ENDPOINT`） |
| LBS-027 | P2 X | 高德 GCJ-02 / OSM WGS-84 | 各供应商解析 | 高德 `status!="1"` 视失败、静态图返回 JSON 视失败；坐标系差异按供应商处理 |

### 3.4 实时位置共享（`LocationShareController` / `LocationShareService`）——Redis 房间

Redis 房间键 `im:lbs:share:{sessionId}`（Hash: field=userId, value=JSON{userId,lat,lng,updatedAt}）；`MEMBER_TTL_SECONDS=15`、`ROOM_TTL_SECONDS=60`（每次 update 重置）。**刻意不走消息链路**；发起/结束卡片由 `LOCATION_SHARE(301)` 信令三端同步，房间才是权威状态。

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| LBS-030 | P0 F | 已认证 | `POST /lbs/share/update` {sessionId,lat,lng} | 写 hash field + `expire(key,60s)`，返回**全房成员** `List<MemberLocation>` |
| LBS-031 | P0 F | 房内多成员 | `GET /lbs/share/members?sessionId` | 返回成员列表，惰性剔除 >15s 未刷新的陈旧 field |
| LBS-032 | P0 F | 成员在房 | `POST /lbs/share/leave?sessionId` | 删除本人 field；若 hash 空则删房键；返回 Boolean |
| LBS-033 | P1 F | 无任何上报 60s | 等待 | 房键 TTL 到期自动消亡（无需显式清理任务） |
| LBS-034 | P1 F | 成员 15s 未刷新 | members | 视为离开，被惰性清理（3 个 2-5s 轮询周期） |
| LBS-035 | P0 S | 未认证 | share/update | `LbsException(LBS_CONTEXT_INVALID 901400)`（`currentUserId()` 读 MDC） |
| LBS-036 | P1 B | — | lat∉[-90,90] / lng∉[-180,180] | Bean Validation（`@DecimalMin/@DecimalMax`）→ `PARAM_ERROR/400` |
| LBS-037 | P2 D | Redis/序列化故障 | update | ERROR 带栈日志，不抛给用户破坏轮询（尽力而为） |

### 3.5 位置消息 / 移动发起-桌面只收（客户端约定）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| LBS-040 | P1 X | — | 发送位置消息 | 内容类型 `LOCATION(300)`，三端渲染一致（后端提供逆地理/地图数据） |
| LBS-041 | P1 X | — | 发起实时共享 | `LOCATION_SHARE(301)` 信令 |
| LBS-042 | P2 N | — | 移动发起 / 桌面只收 | **服务端无平台门控**：`LocationShareService` 无平台字段、无发起/加入区分（上报即在场）；移动发起、桌面只收是**客户端行为**，服务端不强制（用例落在两端文档，此处仅备注边界） |

### 3.6 行政区划（`RegionController` / `RegionServiceImpl`）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| LBS-050 | P2 F | — | `GET /lbs/region/provinces` / `/cities?code` / `/counties?code` / `/towns?code` / `/villages?code` | 级联返回 `List<RegionVo>`；前四级 `@Cacheable`（村级不缓存） |
| LBS-051 | P2 F | — | `GET /lbs/region/nearest-county?lat&lng` | `countyMapper.findNearest`（PostGIS）返回 `RegionVo` |
| LBS-052 | P2 F | — | `GET /lbs/region/reverse-geo?lat&lng` | 村→镇→县级联 `findNearest`，构 `AddressVo`（省市区镇村/adCode/fullAddress） |
| LBS-053 | P2 F | — | `GET /lbs/region/search?keyword` | 模糊跨省(LIMIT5)/市(LIMIT10)/县/镇 |

## 4. 非功能（本模块裁剪）

| ID | 优先级/类型 | 关注点 | 预期 |
|---|---|---|---|
| LBS-100 | P0 S | key 不下发 | 静态图/POI/逆地理均经服务端代理，供应商 key 不进响应体/URL 参数（LBS-010/013） |
| LBS-101 | P0 S | 身份 fail-closed | `MDC.userId` 缺失即 `LBS_CONTEXT_INVALID`，不用占位空串（LBS-002/035） |
| LBS-102 | P1 D | 主备/兜底降级 | 地图 failover 幂等（LBS-022）；附近搜索 Sentinel 兜底 PostGIS（LBS-005）；房间 TTL 自愈（LBS-033） |
| LBS-103 | P1 B | 半径单位一致性 | **待修**：Redis(km) 与 DB 兜底(m) 口径不一致（LBS-007），须统一 |
| LBS-104 | P2 X | 表名一致性 | **待修**：`LocationHistoryPo @TableName("im_lbs_location_history")` 与原生 `searchNearbyHistory` 查 `t_user_location_history` 不一致 |
| LBS-105 | P2 P | 附近搜索并行 | 中心 + 8 邻居 `parallelStream` GEOSEARCH，坐标 2 位小数 |

## 5. 现有自动化基线 + 缺口

**已有测试类**（`im-lbs-service/src/test/java/com/xy/lucky/lbs/`）：

| 测试类 | 覆盖 |
|---|---|
| `map/MapServiceTest`（5，JUnit5+Mockito，手写可编程 `MapProvider`） | `preferredProviderWins`（配置的高德胜）；`unconfiguredPreferredFallsBackToNext`（高德未配→OSM）；`primaryFailureFallsBackToSecondary`（高德配了但抛异常→OSM）；`allUnavailableThrows`（无供应商→`LbsException`）；`staticMapReturnsNullWhenPrimaryLacksCapability`（主=OSM 返回 null，不 failover） |

**覆盖缺口与补测建议**：

- **P0**：`LocationShareService` **无单测**（LBS-030~037）——补房间 TTL/惰性清理/离开删房键/序列化故障降级。这是实时链路核心，缺口最大。
- **P0**：`LocationServiceImpl` **无单测**（LBS-001/003/004/005）——补分区迁移、附近搜索排序/自过滤、Sentinel 兜底切换；**顺带覆盖半径单位 bug（LBS-007）与表名 bug（LBS-104）**。
- **P0**：控制器身份 fail-closed（LBS-002/035）无测——补 `MDC.userId` 缺失 → `LBS_CONTEXT_INVALID`。
- **P1**：`AmapMapProvider`/`OsmMapProvider` 的 HTTP 响应解析、404→null、key 不下发**无测**——补 WireMock 打桩（高德 `status!="1"`、静态图 JSON 视失败等）。
- **P1**：`RegionServiceImpl` 级联/缓存无测。
- **P2**：`GeoHashUtil` 为死代码（实际用第三方库），确认是否删除或补测。
- **P2**：`LocationDubboService`/`RegionDubboService` RPC 接口无实现（`@DubboService` 缺失），若规划外部消费需补实现 + 契约测试。

## 6. 追溯

| 需求 | 用例 ID | 自动化 |
|---|---|---|
| 位置上报/分区/附近搜索 | LBS-001/003/004 | **缺，待补 `LocationServiceImplTest`** |
| 附近搜索兜底降级 | LBS-005 | **缺** |
| 地图主备切换/failover | LBS-020~025 | `MapServiceTest`（全覆盖） |
| 静态图 404→瓦片降级 | LBS-014/025 | `MapServiceTest`（staticMap null） |
| key 不下发 | LBS-010/013/100 | 部分（`MapServiceTest`）；HTTP 层待补 |
| 实时共享房间 TTL | LBS-030~034 | **缺，待补 `LocationShareServiceTest`** |
| 身份 fail-closed | LBS-002/035 | **缺** |
| 内容类型 300/301 契约 | LBS-040/041 | 两端文档（引用） |
| 移动发起-桌面只收边界 | LBS-042 | 客户端文档（服务端不强制） |
| 半径单位/表名一致性 | LBS-007/104 | **缺，修复时须加回归** |

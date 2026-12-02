# 在线路由表：String 键 → Hash 分桶 + 字段级 TTL 灰度迁移

## 背景

在线路由表（连接注册表）原本每用户一个 String 键 `im:user:{uid}`，值是完整的 `IMRegisterUser`。
在 1 亿+ 连接规模下有两处结构性浪费：

1. **值冗余**：`userId`（=键本身）、`token`（恒 null）、`Driver.deviceId`（无路由用途）纯占空间。
2. **每键开销**：1 亿个独立 String 键 → 顶层 keyspace dict 项 + key/val robj + **独立 expires dict 项**，
   每键上百字节，合计数 GB。

本次改造：

- 值瘦身为 `IMRouteValue`（只留 `drivers{group→{deviceType,brokerId,loginTime}}` + 用户级 `brokerId` 兜底）。
- 键改为 **Hash 分桶** `im:route:{bucket}`（`bucket = floorMod(uid.hashCode(), 16384)`，`field = uid`）。
- 字段级 TTL 用 **Redis 7.4 `HEXPIRE`/`HPEXPIRE`/`HPTTL`**（心跳续期改 HEXPIRE，CAS 写回保留剩余字段 TTL）。

> **硬依赖：Redis ≥ 7.4**。低版本无 HEXPIRE，读写 Hash TTL 会失败。`deploy/*` 的 redis 镜像已固定到 `redis:7.4-alpine`。
> 预检：`redis-cli COMMAND DOCS HEXPIRE` 有输出即支持。

## 两个开关（默认 OFF = 改造前行为，零变化）

各服务经 Spring relaxed-binding 认以下环境变量（等价属性 `lucky.im.route.write-mode` / `lucky.im.route.read-mode`）：

| 环境变量 | 消费方 | 取值 |
|---|---|---|
| `LUCKY_IM_ROUTE_WRITE_MODE` | **仅 im-connect** | `STRING_ONLY`(默认) / `DUAL_STRING_PRIMARY` / `DUAL_HASH_PRIMARY` / `HASH_ONLY` |
| `LUCKY_IM_ROUTE_READ_MODE` | im-message / im-live / im-auth / im-gateway（及 im-connect 的 DeviceChangeNotifier） | `STRING_ONLY`(默认) / `HASH_FIRST` / `HASH_ONLY` |

- **primary**（被读方读取、受 CAS 保护、防并发登录/清理 lost update）由 write-mode 显式决定；
  **mirror**（另一库，best-effort 同值）供平滑切读/内存实测预热。
- `HASH_FIRST` = 先读 Hash 桶、miss 回退旧 String 键（接住尚未刷进 Hash 的存量路由）。

## 灰度顺序（每步独立、可秒回滚）

> 关键不变量：**读方读的库，必须正是写侧的 CAS primary**。故切读（步骤 3）前，写侧必须先切到 Hash primary。

| 步 | im-connect `WRITE_MODE` | 读方 `READ_MODE` | 效果 |
|---|---|---|---|
| 0 | `STRING_ONLY` | `STRING_ONLY` | 全默认，代码路径休眠，**零变化** |
| 1 | `DUAL_STRING_PRIMARY` | `STRING_ONLY` | String 权威（读来源），Hash 并写预热。核对 Hash 正确性 + 跑内存实测 |
| 2 | `DUAL_HASH_PRIMARY` | `HASH_FIRST` | Hash 变 CAS 权威 + 读来源；String 仍镜像兜底；miss 回退旧键 |
| 3 | `HASH_ONLY` | `HASH_ONLY` | 只用 Hash。**旧 String 键靠路由 TTL(120s) 自然过期排空，无需批量删** |

回滚：任一步把两个变量回退到上一行即可；步骤 0 恒等于改造前。

### 步骤 3 的前置条件：Hash 已被心跳回填收敛

切到含 Hash 的档位（步骤 1/2）**之前**登录、且一直没重登的连接，路由只在旧 String 键里、Hash 里没有；
它们不会因为改了开关就自动进 Hash。若直接切到步骤 3（读写只看 Hash），这批在线用户会"隐身"（下行 NO_ROUTE）。

im-connect 的**心跳回填**（`RouteHeartbeatBatcher` → `RouteBackfiller`）负责把它们补进去：心跳续期对 Hash 字段做
`HEXPIRE`，返回 `-2`（字段不存在）即触发回填——从本节点该用户的在线连接重建全部 driver（loginTime 取连接上记录的
登录时刻），经 `UserRouteStore.upsertDrivers` 读→合并→CAS 写入 Hash（他节点的端由各自心跳回填、CAS 合并互不覆盖）。
同用户在途只跑一份，执行器满时放弃、下个心跳周期自动重试。**因此在步骤 1/2 至少停留一个心跳周期以上**，
并观察 `RouteHeartbeatBatcher.getBackfillRequested()` / `RouteBackfiller.getBackfilled()`：切档后先冲高再归零即收敛完毕，
此后再切步骤 3；若持续增长说明路由在被反复清掉（Redis 抖动/误删），先排查再切。

同时，步骤 2（`DUAL_HASH_PRIMARY`）下写方 `UserRouteStore.readForUpdate` 在 Hash miss 时**回退读 String 镜像**作为合并
基准（`readSnapshot().primaryHit()=false` → 走 createIfAbsent 而非对不存在的字段 CAS），登录/回填不会把 String 里他端的
driver 整份丢掉。`HASH_ONLY` 无镜像可回退。

### 路由值线格式回退解析

路由值经历过 `IMRegisterUser`（旧，带 userId/token/deviceId）→ slim `IMRouteValue` 的瘦身，两者类型 id 互不兼容。
im-connect 所有读路由值的点（登录合并 / 断连清理 / 设备变更通知）统一走 `RouteValueCodec.decode`：先按新格式解析，
失败再按旧格式解析并映射（drivers 逐项转、用户级 brokerId 保留），两种都不行返回 empty。**不可解析的处理是显式的**：
登录/回填侧 WARN（`status=unparsable`）后按新建覆盖（仍以原始串 CAS，不踩并发写入）；清理侧 WARN 后**删除**该记录
而不是原样保留（否则垃圾记录一直残留，下游读到即整表解析失败）。

滚动发布窗口内不同实例可能短暂处于相邻两步（如部分 `DUAL_STRING_PRIMARY`、部分 `DUAL_HASH_PRIMARY`）：
双写使两库都拿到写入、last-writer-wins，且路由 TTL + 心跳在秒级重新收敛；同用户跨 connect 节点并发登录本就极少。

> ⚠️ `BUCKET_COUNT`（`RouteKeys.BUCKET_COUNT`，默认 16384）**一经上线有数据就不可更改**：
> 改 N = 全表 field 的 bucket 归属重排 = 路由大面积 miss。确需变更须走全量 drain（停写→等 TTL 排空→改 N→放量）。

## 收益与实测口径（**必须实测校准，勿凭空承诺**）

- **主要收益 = 顶层 keyspace 开销消除**：1e8 独立键的顶层 dict + key/val robj + 独立 expires dict →
  换成 16384 个 Hash 的每字段项 + 字段级 TTL。字段项比顶层键省（无独立 key robj、共享 hash 头、无独立 expires dict）。
  数 GB 量级，这是真奖赏。
- **listpack 压缩在此场景基本拿不到**：slim JSON 值 >64B（超 `hash-max-listpack-value`）、且 1e8/16384≈6k 字段/桶
  >128（超 `hash-max-listpack-entries`）→ 桶恒 hashtable 编码。想吃 listpack 需二进制/packed 值 + 巨大 N（桶变极小、
  HLEN 计数退化成百万级命令扫）。因此内存实测就是为了不盲飞。

用 `deploy/docs/route-memory-bench.sh` 灌相同数据到 String 键 vs Hash 分桶，采样 `INFO memory` 出 before/after 对比表。

## 覆盖的读写方（全量）

- **写**（im-connect）：`LoginProcess`、`RouteBackfiller`（心跳回填）→ `UserRouteStore.upsertDrivers`、`ChannelCleanupHelper`（经 `UserRouteStore` 的 CAS/mirror）、`RouteHeartbeatBatcher`（续期 + `-2` 触发回填）。
- **读**：`RouteRegistryReader`（im-message 收口，单读 HGET + 批读单次 pipeline HGET + 回退 MGET）、
  `OnlineConnectionCountReporter`（HLEN 累加替代 SCAN）、`LiveDownlinkPublisher`、`DeviceChangeNotifier`、
  `AuthServiceImpl#isOnline`（HEXISTS）、网关 `NacosWebsocketClusterChooseRule`（reactive HGET，顺带修复其
  旧的 List-vs-Map 隐性失效）。
- **线格式契约守卫**：`RouteValueWireFormatTest`（im-connect，写用 connect JacksonUtil、读复刻 im-message 真实路径）；
  新旧格式回退解析：`RouteValueCodecTest`；回填：`RouteHeartbeatBatcherTest` / `RouteBackfillerTest`；读回退：`UserRouteStoreTest`。

# im-connect 4C8G 单机 30w 长连接调优指南

> 版本：2026-08-08 ｜ 基于实测（v1→v6 六轮压测迭代，最终 30w 断开 0）
> 适用：单台 4 核 7~8G（Vultr 4C7G 实测）Linux 服务器承载 30w WebSocket 长连接
> 配套脚本：`deploy-connect-30w.sh`（服务端）、`deploy-loader-30w.sh`（压测机）、`run-30w-stability.sh`（压测）

---

## 1. 目标与实测结论

| 指标 | 目标 | 实测 |
|---|---|---|
| 在线连接 | 30w | **299,985**（30w）|
| 断开数 | 0 | **0**（hold 600s 全程）|
| 心跳 | 正常续期 | 2,235 万次，队列 0 积压、0 拒绝 |
| 服务端内存 | 安全 | RSS ~2.5G / 7.8G（available ≥ 3G）|
| 服务端 CPU | 不崩 | load 峰值 ~11（4 核过载但功能稳定，60s 超时兜底）|

**一句话结论**：4C7G 单机 30w 长连接**可行**；40w 不现实（内存 ~7G 临界 + 4 核 CPU 过载崩溃）。核心是三层调优：内核 conntrack → JVM/Netty 配置 → 心跳批处理与超时容错。

---

## 2. 拓扑

```
A 机  10.40.96.4   B 机 10.40.96.3
├── 压测机（goload 30w 连接）        ├── im-connect（proto WS，10 端口 19000-19009）
├── 依赖容器：                       │    host 网络/直启，共享宿主 netns
│   Redis / Kafka / Nacos / PG/MinIO│    → 宿主 sysctl 直接生效
└── 压测流量走 VPC 内网 ────────────┘
```

- 压测流量与服务间调用**全程走 VPC 内网**（云商风控红线，压测不过公网）。
- 服务端 10 端口分化（19000-19009）：单源 IP → 单目标端口上限 = 源端口池（6.4w），10 端口 = 64w 容量。

---

## 3. 服务端调优（每个参数为什么）

### 3.1 内核（sysctl）

| 参数 | 值 | 为什么 |
|---|---|---|
| `fs.file-max` / `fs.nr_open` | 1048576 | 30w 连接 = 30w fd + 依赖客户端 + 日志；nr_open 是单进程硬帽 |
| `net.core.somaxconn` | 65535 | listen backlog 内核上限，须 ≥ Netty SO_BACKLOG=65535，否则建连风暴握手排队 |
| `net.core.netdev_max_backlog` | 65535 | 网卡收包队列，建连风暴防丢包 |
| `net.ipv4.tcp_max_syn_backlog` | 65535 | SYN 队列，防 SYN 风暴丢连接 |
| `net.ipv4.tcp_syncookies` | 1 | SYN flood 保护 |
| `net.ipv4.tcp_tw_reuse` / `fin_timeout` | 1 / 15 | 档间/压测后 30w TIME_WAIT 快速回收 |
| `net.ipv4.tcp_rmem/wmem` | 4096 16384 262144 | **每连接内核缓冲是内存大头**：默认 128KB×2 → 30w 连接虚拟内存 75GB 级。长连接小包场景收窄动态区间，上限保留吞吐 |
| `net.ipv4.tcp_mem` | 131072 174762 262144 | TCP 全局内存页上限 |
| `net.ipv4.tcp_slow_start_after_idle` | 0 | 空闲连接不降速（心跳延迟敏感） |
| **`net.netfilter.nf_conntrack_max`** | **3000000** | ★★★ **30w 上限的根因**：默认 262144，30w 连接 + 系统连接打满后**新 SYN 被静默丢弃**。实测 Java 客户端卡 262,123、Go 客户端卡 262,130——都是它。调大后立即突破 |
| `nf_conntrack hashsize` | 524288 | 哈希桶数，与 max 匹配减少冲突 |
| `vm.max_map_count` | 1048576 | 内存映射上限（JVM/线程安全） |

### 3.2 JVM

```
-Xms2g -Xmx3g -XX:MaxDirectMemorySize=1g
-XX:+UseG1GC -XX:MaxGCPauseMillis=200
-XX:ParallelGCThreads=4 -XX:ConcGCThreads=2 -XX:G1HeapRegionSize=2m
```

| 参数 | 为什么 |
|---|---|
| `-Xms2g -Xmx3g` | 30w 连接堆增量 ~1.4G + 固定 ~1G ≈ 2.4G。Xmx3g 够用且给 GC 留头；**Xms2g 折中**：Xms512m 会在爬坡期扩容 GC 风暴（曾致 0.84% 断开），Xms4g 启动即占满（RSS 虚高） |
| `-XX:MaxDirectMemorySize=1g` | Netty 池化 direct 缓冲（allocator 上限 8KB/连接） |
| `-XX:ParallelGCThreads=4 -XX:ConcGCThreads=2` | 4 核机器锁死 GC 线程数，避免 GC 抢占业务线程 |
| `-XX:G1HeapRegionSize=2m` | 小 region 适合大量小对象（连接对象 ~3.2KB 堆/连接） |

### 3.3 Netty（启动参数）

| 参数 | 值 | 为什么 |
|---|---|---|
| `protocol` | proto | 生产协议（json 只用于对照压测）|
| `websocket.port[0..9]` | 19000-19009 | 10 端口分化 → 容量 6.4w × 10 = 64w |
| `boss-thread-size` | 4 | accept 线程（4 核） |
| `work-thread-size` | 16 | 事件线程：16 线程比 8 线程断开 -62%（v3→v4 实测 9861→3732）|
| `so-backlog` | 65535 | 与 somaxconn 匹配 |
| `receive-allocator-initial-bytes` | 256 | 读缓冲自适应初始值（心跳小包 ~50B，256B 起步足够）|
| `receive-allocator-max-bytes` | 8192 | 读缓冲上限（原 64KB → 8KB）：**每连接堆 5.8KB → 3.2KB（-45%）** |
| `max-connections` | 500000 | 容量护栏（预检外推用）|
| `capacity-preflight-enabled` | true | 启动预检（estimated-heap 4096 + reserved 1G 覆盖护栏放行）|
| `heartbeat-refresh-batch-size` | 30000 | 续期批量上限：30w 连接心跳 2w/s → 每 200ms 批 ~4000 条 < 30000 |
| `heartbeat-refresh-flush-interval-ms` | 200 | ★ 批处理合并：20ms→200ms 后**续期零积压零拒绝**（20ms 时积压 4.8w 曾导致批量踢）|
| **`heart-beat-time`** | **60000** | ★★ 心跳超时 30s→60s：4 核 CPU 过载期心跳可能停摆 ~40s，30s 超时会**批量踢**（v5 实测 12 秒踢 4 万）；60s 后断开=0。生产 CPU 有余量时可调回 30s（僵尸清理更快）|

### 3.4 部署要点

- **setsid + env 启动**：脱离 ssh 会话（nohup 不够）；Nacos/Redis/Kafka 地址显式 env 注入（直启不继承容器 env）。
- **`--spring.config.import=optional:classpath:/nonexistent.yml`**：绕开本地 Nacos 配置中心覆盖命令行参数。
- **pkill 分步执行**：`pkill -f "app[.]jar"` 与启动命令**必须分两个 ssh**（同命令会被 pkill 匹配到自身 cmdline 杀掉 ssh，exit 255）。
- 日志：`/root/logs/lucky-cloud/im-connect/{info,warn,error}.log`；健康端点：`http://127.0.0.1:19000/health`。

---

## 4. 压测机调优（A 机）

| 参数 | 值 | 为什么 |
|---|---|---|
| **`nf_conntrack_max`** | **3000000** | ★★★ 30w **出站**连接全进 conntrack，默认 262144 打满 → 建连卡 26.2w（Java 262,123 / Go 262,130 双实测）|
| `nf_conntrack hashsize` | 524288 | 哈希桶 |
| `tcp_fin_timeout` / `tw_reuse` | 15 / 1 | 档间 30w 断开快速回收 |
| `ulimit -n` | 600000 | 客户端 fd（压测脚本内设置）|
| `ip_local_port_range` | 1024-65535 | 6.4w 源端口 × 10 服务端口 = 64w 容量（默认已够）|

**压测客户端 goload**（Go 单文件，40w 连接仅 ~1G 内存；Java 客户端 4C8G 上限 26.2w）：
- 源码：`im-connect-loadtest/goload/main.go`（纯标准库：手写 WS 握手/帧掩码 + HS256 JWT + 手写 protobuf 编码）
- 编译：`GO111MODULE=off GOOS=linux GOARCH=amd64 CGO_ENABLED=0 go build -o goload main.go`
- 已修复的坑：①并发信号量被存活连接占满（只建 1024）→ readLoop 独立 goroutine；②握手 `SetDeadline(30s)` 锁死写超时 → 30s 后心跳 write i/o timeout 自断 → 改 `SetReadDeadline`；③proto 支持（IMessageWrap 编码 + binary opcode 0x2）。

---

## 5. 压测方法与通过标准

```bash
# 服务端（B 机）
IM_REDIS_PASSWORD=xxx bash deploy-connect-30w.sh
# 压测机（A 机）
bash deploy-loader-30w.sh
bash run-30w-stability.sh 600        # 30w / ramp 1200s / hold 600s / 心跳 15s
```

**压测参数为什么这么定**：
- `ramp 1200s`（250/s 建连）：4 核 CPU 在建连风暴期过载（load 12+），过快建连 + 903 广播 + 心跳会挤压心跳处理 → 断连。平缓建连后断开大降（v3 起实测）。
- `心跳 15s`：10s 心跳 CPU 重（3w/s）、20s 心跳容错差（30s 超时仅 1.5 次机会，v2 断开 10.8% 最差）；15s = 2w/s + 60s 超时 4 次机会。
- `协议 proto`：生产协议；json 仅对照（服务端 json 模式收 proto 帧会回 WS close 1000）。

**观测指标**（`curl -s 127.0.0.1:19000/health`）：
- `nodeConnections` / `heartbeatTracked`：应 ≈ 目标连接数且保持
- `heartbeatRefreshQueue`：不持续增长（允许瞬时小积压）
- `heartbeatRefreshRejected` / `FailedBatches`：**必须为 0**
- `rejectedConnections`：未达容量上限时必为 0

**通过标准**：在线 ≥ 299,000、hold 期断开不再增长、续期 0 拒绝、服务端 available ≥ 1G。

---

## 6. 实测数据（六轮迭代）

| 轮次 | 断开 | 关键变更 |
|---|---|---|
| v1 | 27,604 (2.8%) | 基线：心跳10s / flush 20ms / ramp 240s / work 8 |
| v2 | 107,810 (10.8%) | 心跳 20s（超时余量太小，**更差**）|
| v3 | 9,861 (1.0%) | ramp 900s |
| v4 | 3,732→4,863 | +batch 30000 / flush 200ms / work 16 |
| v5 | 41,288（批量踢）| ramp 1200s + 心跳 15s，但 30s 超时扛不住 CPU 停摆 |
| **v6** | **0** | **+ heart-beat-time 60000** |

**经验教训**：
- 心跳间隔不是越小越好、也不是越大越好：**间隔 × 机会 vs CPU 代价的平衡点**在 15s（配合 60s 超时）。
- 批量踢的症状：`断开` 在单个采样点跳涨数万 → 是 CPU 停摆后超时轮批量 fire，不是渐进问题。
- 续期队列 `Rejected` 暴涨 → 批处理跟不上 → 调大 batch + 拉长 flush 间隔（合并 pipeline）。

---

## 7. 故障排查清单

| 症状 | 排查 |
|---|---|
| 客户端建连卡 ~26.2w（262,1xx）| **conntrack 满**：`cat /proc/sys/net/netfilter/nf_conntrack_count / max`，调大两机 max + hashsize |
| 断开数在一个采样点跳涨数万 | CPU 停摆 → 心跳批量超时：看 `uptime`（4 核 load >10 危险）；拉长 heart-beat-time、减心跳频率、平缓 ramp |
| 心跳续期 Rejected 暴涨 | `heartbeatRefreshQueue` 积压：调大 batch-size、拉长 flush-interval-ms |
| 新端口 connect timeout（非 refused）| 防火墙只放旧端口：`ss -tlnp` 对比 `nft list ruleset` / ufw 规则；新增端口只放压测网段 |
| B 机走 VPC 连 A 机依赖被拒 | DOCKER-USER 链限源：`nft insert rule ip filter DOCKER-USER ip saddr <vpc-cidr> counter return` + ufw 放行内网 |
| 连接 30s 后被"踢"（客户端日志无错误）| 检查压测客户端是否 `SetDeadline`（读写双 deadline）→ 只设读 deadline |
| 服务端 SSH 超时/无响应 | swap 风暴（40w 场景）：等 30min 或云面板 Power Cycle；**勿反复重试 SSH** |
| 服务端 json 模式收 proto 帧 | 服务端回 WS close 1000：`--lucky.im.connect.netty.protocol` 必须与客户端一致 |

---

## 8. 生产注意事项

1. **heart-beat-time=60000 是压测容错调优**：4C7G 下 CPU 过载是常态，建议生产保持 60s；若升级 8 核（CPU 有余量）可调回 30s 加速僵尸连接清理。
2. **每连接内存账（定规格依据）**：堆 3.2KB + 内核 ~2-4KB + Netty direct ≈ **6KB/连接** → 30w ≈ 1.8G + JVM 固定 ~1G + direct 1G + 系统 1G ≈ **5G**（7.8G 可行，40w ≈ 6.5G+ 临界）。
3. **CPU 是 4 核的硬约束**：30w 心跳 2w/s + 批处理 + 903 广播 → load 10-12（过载但功能稳定）；要 40w 或更低断开 → 升级 8 核。
4. **升级规格后**：Xmx 可按目标连接数外推（每连接 3.2KB + 固定 1G），work-thread 按核数 ×4，heart-beat-time 可回 30s。
5. **903 设备变更广播**（注册时每连接 Redis 查 broker + Kafka 发布）是建连风暴期的 CPU 大户，压测减负可加 `@ConditionalOnProperty` 开关关闭（当前版本无开关）。

---

## 9. 每连接内存优化（2026-08-08 追记：6KB → 堆 ~3KB）

### 9.1 jmap 对象归因（10w 连接口径，jmap -histo:live）

| 对象 | 每连接 | 说明 |
|---|---|---|
| DefaultChannelHandlerContext | 8→**7** 个（448→**392B**）| 每个 pipeline handler 一个 context；**合并 heartBeat+login → -1 context**（新类 `HeartbeatLoginHandler`，逻辑等价）|
| [B byte[] | ~285B | Netty 内部小缓冲（WS 帧处理/握手残留）|
| DefaultAttribute | 6 个（144B）| 4 个业务 attr + 2 个内部；attr 合并跨模块风险高（im-core 按 key 直读），未做 |
| EpollSocketChannel + Config + Unsafe | ~240B | Netty channel 本体 |
| 地址对象（InetAddress×2 + SocketAddress×2）| ~192B | remote/local 地址解析 |
| ChannelOutboundBuffer/Pipeline/Head/Tail/CloseFuture 等 | ~470B | Netty 管道结构 |
| WebSocket13FrameDecoder + ProtocolConfig + ProtocolHandler | ~168B | Netty WS 协议栈（轻量 WS 可再砍，见 skill 6.6）|
| ConnectionHeartbeatState + TimeoutState | 88B | 业务状态（心跳路由 + 超时轮）|

**可数堆合计 ~1.9KB/连接；实测堆增量 ~3KB/连接（30w 口径，含不可见部分）。**

### 9.2 已实施的优化（全部实测）

| 优化 | 效果 | 验证 |
|---|---|---|
| receive-allocator 256/4096 | 读缓冲上限 64KB→4KB（自适应分配）| 堆 5.8→3.2KB（历史数据）|
| write-water-mark 16K/32K | 出站写缓冲水位降 | 30w 稳定验证 |
| 内核 tcp_rmem/wmem 4096 8192 65536 | 每连接内核缓冲收窄 | 30w 稳定验证 |
| **heartBeat+login handler 合并** | **-1 pipeline context（-56B/连接）** | **jmap 8→7 实锤；10w/30w 断开 0** |

### 9.3 再往下（可选，按收益排序）
- **轻量 WS 接入层**（手写握手 + 帧解码，替代 WebSocketServerProtocolHandler/FrameDecoder/Utf8FrameValidator ≈ -168B/连接）：见 skill `netty-connection-loadtest` 6.6 节（历史分支 feature/lightweight-ws-optimization 实测 -280B）
- **attr 合并**（-100B）：跨模块（im-core ChannelCleanupHelper 按 key 直读）风险高，需同步改 core
- **自研 epoll 接入层**（2KB 极致目标）：需抛弃 Netty，收益 1KB×百万=1GB，风险收益比差（skill 结论）

### 9.4 激进爬坡实测（用户偏好：快）
- ramp 1200s（250/s）→ **300s（1000/s）**：60s 心跳超时兜底下**断开仍为 0**（v9 实测：30w、300s ramp、1437 万心跳、断开 0、总耗时 1073s）
- 结论：心跳超时 60s 是激进爬坡的前提；30s 超时时 240s ramp 断开 2.76%（v1），60s 超时时 300s ramp 断开 0

## 10. 40w 实测（4C7G 上限判定）+ 日志/903 优化（2026-08-08 追记 3）

### 10.1 40w 四轮实测

| 版本 | 建连 | 断开 | 稳定在线 |
|---|---|---|---|
| v1 老配置（1000/s）| 33.0w 停滞 | 3,216（1%）| ~32.7w |
| v3 日志清理 + 2000/s | 37.6w | 52,704（14%）| ~32.4w |
| v5 日志清理 + 903 关 + 2000/s | 34.7w 停滞 | **289（0.09%）** | **33.9w** |

- **判定：4C7G 单机 40w 不现实**——建连停滞在 ~34.7w（4 核 CPU 饱和：load 9-11 时 accept/注册处理耗尽，goload 并发全被慢握手占满）；**稳定上限 ~34w；30w 完全稳定（断开 0）**
- 内存全程安全（available ≥ 3.4G）——**40w 的瓶颈纯粹是 CPU**，8 核即可解

### 10.2 日志压力优化（重要：隐藏的 CPU/IO 大户）
- **调试日志删除**：WHEEL-REGISTER/RENEW（log.info，30w 连接 15s 心跳 = **每秒 2 万条日志写盘**！）、WHEEL-FIRE、CONN-CLOSED、POST-HANDSHAKE 全部移除 → info.log 零增长
- 教训：压测排查期间加的每连接/每心跳级日志必须用完即删，否则本身就是性能杀手
- 代码：HeartbeatTimeoutWheel（删 WHEEL-*）、HeartbeatLoginHandler（删 CONN-CLOSED）、WebSocketPostHandshakeHandler（删 POST-HANDSHAKE）

### 10.3 903 设备变更广播开关（新增参数）
- `--lucky.im.connect.device-change-notify-enabled=false`：关闭注册/登出时的 Redis 查 broker + Kafka 发布（建连风暴期 CPU/IO 大户）
- 效果实测：断开 52,704 → **289**（-99.5%）、稳定点 32.4w → 33.9w
- 代码：DeviceChangeNotifier 加 `@Value("${lucky.im.connect.device-change-notify-enabled:true}")` 开关；**纯连接容量压测/纯在线场景建议关闭，生产多端同步场景保持默认开**

### 10.4 git 误删事故教训
- git status 曾显示 HeartBeatHandler/LoginHandler 被 staged deletion、测试文件 import 被删（原因不明，疑似误操作）→ 测试编译失败
- 恢复：`git checkout HEAD -- <file>`；教训：改动前 `git status` 确认工作区干净，构建失败先看 git diff 是否文件被删

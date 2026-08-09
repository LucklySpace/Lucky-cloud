# im-connect 4C8G 单机 40w 长连接调优指南

> 版本：2026-08-08 ｜ 基于实测（三轮迭代，最终 **estab=400,253 稳态、hold 期断开 0**）
> 适用：单台 4 核 8G Linux（Vultr 实测，含随机 CPU steal 干扰）承载 40w WebSocket 长连接
> 前置：本文只写**相对 [TUNING-GUIDE-4C8G-30W.md](TUNING-GUIDE-4C8G-30W.md) 的增量**——内核 sysctl、JVM、批处理心跳等基础三层照抄 30w 指南，不再重复

---

## 1. 结论先行：30w 指南的「40w 不现实」判定被三个新发现推翻

30w 指南 §10 曾四轮实测判定：*"4C7G 单机 40w 不现实——建连停滞 ~34.7w，稳定上限 ~34w"*，并把停滞归因于**服务端** 4 核 CPU 饱和。本轮用 strace 抓到了真凶——**停滞在 33~34.7w 根本不是服务端问题，是压测机客户端的源端口搜索病理**（详见 §2.1）。修掉它 + 两项负载削减后，同一台 4C8G 直接爬到 40w：

| 指标 | 目标 | 实测（稳态 2min+ 采样）|
|---|---|---|
| 在线连接 | 40w | **400,253**（主力 390,835 + 补刀 9,400）|
| hold 期断开 | 0 | **0**（爬坡期唯一损失 = 登录护栏拒绝 5,069，见 §5.3）|
| 服务端 CPU | 不过载 | load 3.9~5.5，**idle 26%**（对比 30w@15s心跳时代 load 10-12）|
| 服务端内存 | 安全 | java RSS 2.5G / used 4.5G / available 3.4G |
| GC | 无风暴 | **Full GC 全程 0 次** |
| 内核 TCP 缓冲 | 安全 | <2MB（tcp_mem 上限 1GB）|
| 服务端日志 | 零噪声 | info.log **0 行/秒** |

**一句话**：40w 的钥匙不在服务端加料，而在「**20 端口摊薄客户端端口搜索 + 30s 心跳砍半负载 + 双侧日志静默**」。CPU 是唯一紧约束，内存全程富余。

---

## 2. 三个关键突破（相对 30w 配方的差异）

### 2.1 ★★★ 服务端 10 → 20 端口：治「33w 建连失速」的根

- **症状**（与 30w 指南 §10.1 的"停滞 34.7w"同源）：爬坡到 ~33w 后建连速率从 1000+/s 衰减到 <100/s，服务端却 idle 50%+ ——瓶颈不在服务端。
- **strace 实锤**：压测机 `connect()` 系统调用平均 **111ms/次**、内核态 CPU 57%。原因：单(目标IP:端口)对的源端口池 64,511 个（`ip_local_port_range 1024-65535`），10 端口时每对要塞 4w 连接（占用 62%），内核 `__inet_hash_connect` 找空闲端口的扫描+锁竞争**随占用率超线性恶化**，≥50% 后雪崩。
- **修法**：服务端 `websocket.port[0..19]=19000-19019`。40w ÷ 20 对 = 2w/对（占用 31%），实测失速区如履平地、全程 ~1150/s 匀速。
- **防火墙同步**：`ufw allow from 10.40.96.0/20 to any port 19010:19019 proto tcp`（新端口只放压测内网段，同 30w 指南 §7 的教训）。
- **外推**：50w+ 继续加端口（目标：每对占用 ≤35%），或压测机加第二个源 IP。

### 2.2 ★★ 心跳 15s → 30s：负载直接砍半

- 30w 指南 §5 的结论"15s 是平衡点"成立的前提是**当时 CPU 被日志洪流和 903 广播吃掉大半**（见 2.3）。负载源清干净后，超时容错的账变成：30s 心跳 × 60s 超时 = 2 次机会，配合已批处理的续期链路足够。
- 收益：40w@30s = **13.3k 心跳/s**，比 30w@15s（20k/s）还低 1/3——**连接数 +33% 而心跳负载 -33%**，这是 idle 从 0% 回到 26% 的最大单项来源。
- 红线：心跳间隔**严禁 ≥ heart-beat-time 的一半以上**（60s 超时下 30s 是上限，再往上一次丢包就踢线）。

### 2.3 ★★ 双侧日志静默（30w 指南 §10.2 的源码清理没救到线上 jar）

- **服务端**：部署的 jar 仍含 `WHEEL-RENEW` 逐心跳 INFO（30w 指南 §10.2 删的是源码，线上包没跟上），30w 在线时实测 **24,500 行/秒、5MB/s**，格式化在 EventLoop 上 + 4 个 AsyncAppender ≈ 白吃 1 个核。
  - 治标（不重启）：`jcmd <pid> JVMTI.agent_load /root/lvl-agent/agent.jar heartBeat=WARN`（B 机已留该 agent，运行时改 logback 级别）。
  - 治本（进启动参数，V13 已带）：`--logging.level.heartBeat=WARN`。源码级根治 = 重新构建部署含 §10.2 清理的 jar。
- **压测机 goload**：`[RECV] code=207` 逐帧打印（源码自标 `// debug`），20k/s 时把压测机打到 sy 65%、load 23、TCP 接收缓冲堆积 278MB；更致命的是输出重定向到 `/tmp`——**那是 tmpfs 内存盘**，3.9G 写满后 goload 直接猝死（24h 浸泡因此自爆过一次）。已从 main.go 删除。
  - **铁律：压测输出永远写磁盘目录（`logs/`），永远别进 `/tmp`；高频路径禁止逐帧打印**（与 30w 指南 §10.2 教训同源，两边都踩了一遍）。

---

## 3. 拓扑（仅端口数变化）

```
A 机  10.40.96.4                      B 机 10.40.96.3
├── 压测机 goload-quiet（40w 主力）    ├── im-connect V13（proto WS）
├── goload-q2（uid-offset 补刀实例）   │    20 端口 19000-19019 ★
├── 依赖容器 Redis/Kafka/Nacos/PG     │    host 网络直启
└── 压测流量走 VPC 内网 ──────────────┘
```

---

## 4. 服务端配置（V13 完全体）

内核 sysctl / JVM 参数**与 30w 指南 §3.1、§3.2 完全一致**（conntrack 3M、tcp_rmem/wmem 收窄、Xms2g/Xmx3g/G1 等），不重复。启动参数相对 30w 的差异：

| 参数 | 30w 值 | 40w 值 | 为什么 |
|---|---|---|---|
| `websocket.port[]` | 19000-19009（10）| **19000-19019（20）** | §2.1 端口搜索病理 |
| `--logging.level.heartBeat` | （无）| **WARN** | §2.3 线上 jar 仍有逐心跳 INFO |
| `work-thread-size` | 16 | **8** | 30w 时代"16 优于 8"的实测（v3→v4 断开-62%）是在日志洪流+15s 心跳的高负载下得出的；负载清干净后 4 核跑 8 线程上下文切换更少，40w 实测断开 0。两者皆可，CPU 紧张选 8 |
| `heart-beat-time` | 60000 | 60000（不变）| 仍是激进爬坡的容错底座 |
| `device-change-notify-enabled` | false | false（不变）| 30w 指南 §10.3 的 903 开关，容量压测保持关 |
| `max-concurrent-logins` | 默认 2048 | 默认 2048（**建议压测加到 8192**）| §5.3 steal 尖峰下 2000/s 爬坡会触顶拒绝 |

完整启动命令（B 机，setsid 直启；pkill 与启动必须分两个 ssh——30w 指南 §3.4 的自杀坑，本轮又验证了一次，`pgrep -f app.jar` 同样会匹配到自己的 ssh 命令行，**查进程用 `pgrep -x java`**）：

```bash
cd /opt/lucky-cloud/apps/im-connect && setsid env NACOS_SERVER_ADDR=10.40.96.4:8848 NACOS_ADDR=10.40.96.4:8848 NACOS_NAMESPACE=dev NACOS_CONFIG_GROUP=DEFAULT_GROUP \
java -Xms2g -Xmx3g -XX:MaxDirectMemorySize=1g -XX:+UseG1GC -XX:MaxGCPauseMillis=200 \
  -XX:ParallelGCThreads=4 -XX:ConcGCThreads=2 -XX:G1HeapRegionSize=2m \
  -jar app.jar --spring.profiles.active=prod \
  --spring.config.import=optional:classpath:/nonexistent.yml \
  --spring.cloud.sentinel.enabled=false \
  --spring.data.redis.host=10.40.96.4 --spring.data.redis.port=6379 --spring.data.redis.password=$IM_REDIS_PASSWORD \
  --spring.kafka.bootstrap-servers=10.40.96.4:9092 --server.port=18084 \
  --lucky.im.connect.netty.protocol=proto --lucky.im.connect.netty.websocket.path=/im \
  $(for i in $(seq 0 19); do printf -- "--lucky.im.connect.netty.websocket.port[%d]=%d " $i $((19000+i)); done) \
  --lucky.im.connect.netty.boss-thread-size=4 --lucky.im.connect.netty.work-thread-size=8 \
  --lucky.im.connect.netty.so-backlog=65535 \
  --lucky.im.connect.netty.receive-allocator-initial-bytes=256 --lucky.im.connect.netty.receive-allocator-max-bytes=4096 \
  --lucky.im.connect.netty.write-buffer-low-water-mark=16384 --lucky.im.connect.netty.write-buffer-high-water-mark=32768 \
  --lucky.im.connect.netty.max-connections=500000 --lucky.im.connect.netty.capacity-preflight-enabled=true \
  --lucky.im.connect.netty.estimated-heap-bytes-per-connection=4096 --lucky.im.connect.netty.capacity-reserved-heap-bytes=1073741824 \
  --lucky.im.connect.netty.heartbeat-refresh-batch-size=30000 --lucky.im.connect.netty.heartbeat-refresh-flush-interval-ms=200 \
  --lucky.im.connect.netty.heart-beat-time=60000 \
  --lucky.im.connect.device-change-notify-enabled=false \
  --logging.level.heartBeat=WARN \
  > /dev/null 2>&1 < /dev/null &
```

---

## 5. 压测机（A 机）

### 5.1 goload 两处必改（已进 main.go）

1. **删逐帧 `[RECV]` 打印**（§2.3）——静默版编译产物 `goload-quiet`。
2. **新增 `--uid-offset`**：uid 生成 `lt-{i+offset}`。多实例并行**必须用不相交 uid 区间**，否则第二实例同 uid 登录会被 `UserChannelMap` 同设备组顶号，把主力实例的老连接以 **WS-CLOSE 1000** 批量踢掉（实测踢了 4,096 个才定位到——`WS-CLOSE code=1000` 大量出现 = 先查 uid 撞车，不是服务端故障）。

编译（macOS 交叉编译示例，压测机无 Go 工具链）：

```bash
cd im-connect-loadtest/goload && go mod init goload 2>/dev/null; \
CGO_ENABLED=0 GOOS=linux GOARCH=amd64 go build -o goload-quiet . && rm -f go.mod
```

### 5.2 内核/环境

与 30w 指南 §4 一致（conntrack 3M ★、ulimit 600000、port_range 1024-65535），另加两条：

- **`/tmp` 是 tmpfs**：3.9G 上限即内存上限,压测日志写这里 = 既吃内存又会写满猝死。输出一律 `> logs/xxx.log`（真磁盘）。
- 压测机同时是依赖宿主（Nacos 1G + Kafka + Redis + PG），40w 时 goload RSS ~2.5G、si 26%——**这台机器本身已接近发压极限**（§9）。

### 5.3 已知损耗：登录护栏 × 宿主 steal

2000/s 爬坡时,Vultr 宿主随机 steal（实测瞬时高达 **60%**）会拖长登录处理（JWT+Redis），在途登录冲破 `max-concurrent-logins=2048` → 服务端快速拒绝（warn 日志 `登录并发已达上限`），**goload 不重连,被拒即永久缺口**（本轮损失 5,069）。三选一：

1. 服务端加 `--lucky.im.connect.netty.max-concurrent-logins=8192`（推荐,4096 在途 VT 对 Redis 无压力）；
2. 降爬坡速率（1000/s 时未触发）；
3. 接受缺口,用补刀实例补齐（§6.2）。

---

## 6. 压测方法

### 6.1 主力 40w

```bash
cd /opt/lucky-cloud/loadtest && ulimit -n 600000 && \
setsid bash -c "./goload-quiet --host 10.40.96.3 --base-port 19000 --ports 20 \
  --connections 400000 --ramp-seconds 200 --hold-seconds 3600 \
  --heartbeat-ms 30000 --connect-concurrency 512 --protocol proto \
  --report-interval 10 > logs/load-40w-$(date +%m%d-%H%M).log 2>&1" < /dev/null &
```

- `ramp 200s`（2000/s 目标）：实际速率被 `connect-concurrency × 握手延迟` 约束在 ~1150/s,实爬 ~350s;60s 心跳超时兜底下**激进爬坡断开 0**（30w 指南 §9.4 结论在 40w 继续成立）。
- 心跳 30000 / 端口 20 / concurrency 512：§2 三件套。

### 6.2 缺口补刀（可选）

主力收官后若在线 < 40w（登录护栏损耗）,起第二实例补差值,**uid-offset 必须错开**：

```bash
./goload-q2 --host 10.40.96.3 --base-port 19000 --ports 20 \
  --connections <缺口+2%> --uid-offset 600000 --ramp-seconds 30 \
  --hold-seconds 86400 --heartbeat-ms 30000 --connect-concurrency 256 \
  --protocol proto --report-interval 10 > logs/load-topup.log 2>&1
```

### 6.3 通过标准

- 服务端 `ss -s` estab ≥ **400,000** 且 hold 期不下降；
- goload `断开` 数在爬坡结束后**冻结不再增长**（爬坡期护栏拒绝可接受,记入缺口）；
- 服务端 idle ≥ 15%、available ≥ 1.5G、`heartbeatRefreshRejected=0`、info.log 增速 ≈ 0；
- 观测命令同 30w 指南 §5（`curl 127.0.0.1:19000/health`）。

---

## 7. 实测数据（三轮迭代）

| 轮次 | 配置 | 结果 | 定位到的瓶颈 |
|---|---|---|---|
| r1 | 10 端口 + 15s 心跳 + 带日志 jar + 带打印 goload | 33.3w 爬行（+78/s）,主动放弃 | 服务端日志洪流(24.5k行/s) + goload 打印自伤(sy 65%) |
| r2 | 10 端口 + 30s 心跳 + 静默双侧 | 34.4w 失速（connect 111ms）| **客户端源端口搜索病理**（strace 实锤,推翻"服务端 CPU 饱和"旧判定）|
| r3 | **20 端口** + 30s 心跳 + 静默双侧 + 2000/s | **394,931 一次到位**（唯一损失=护栏拒 5,069）→ 补刀后 **400,253 稳态** | 登录护栏×steal（已知损耗,§5.3）|

五个瓶颈的完整因果链：日志洪流(服务端) → 逐帧打印+tmpfs(压测机) → 端口搜索(内核) → 登录护栏×steal(爬坡) → uid 顶号(多实例)。**每修一个才露出下一个**——这类容量攻坚必须一次只改一个变量。

---

## 8. 故障排查清单（40w 新增条目,与 30w 指南 §7 叠加使用）

| 症状 | 排查 |
|---|---|
| 爬坡在 33~35w 失速,服务端却很闲 | ★ 客户端端口搜索病理：压测机 `strace -c -f -p $(pgrep -x goload-quiet)` 看 connect 平均耗时（>10ms 即中招）；`ss -s` 看 alloc/(端口对数) 占用率 >50% → 服务端加端口 |
| goload 大量 `[WS-CLOSE] code=1000` | 不是服务端故障——多实例 uid 撞车被顶号（§5.1）,或 protocol 不匹配（30w 指南 §7）|
| 爬坡初期断开跳涨几千后冻结 | 登录护栏拒绝：服务端 warn 搜 `登录并发已达上限`;对策 §5.3。与"CPU 停摆批量踢"（持续跳涨+WHEEL-FIRE）区分 |
| 压测机 load 巨高、sy >50%、TCP mem 暴涨 | goload 在逐帧打印（用静默版）或输出写进了 tmpfs;`df -h /tmp` 检查 |
| 压测进程无故消失、日志戛然而止 | `/tmp`（tmpfs）写满：`df -h /tmp`;清理 `rm /tmp/goload-*.log`,输出改写磁盘 |
| 服务端 info.log 增速 >1k 行/s | 部署 jar 含逐心跳日志：`--logging.level.heartBeat=WARN` 或 jcmd agent 热改（§2.3）|
| pkill/pgrep 后 ssh 断连 exit 255 | 匹配串出现在自己 ssh 命令行里,先杀了包装 shell;查进程用 `pgrep -x java` / `pgrep -x goload-quiet`,pkill 与启动分开两条 ssh |
| 某瞬间各项延迟集体飙升 | 宿主 steal：`top` 看 `st`（Vultr 实测瞬时 60%）;无解,躲开或换 dedicated 机型 |

---

## 9. 生产注意事项与 50w 路线

1. **内存账（40w 实测口径）**：java RSS 2.5G + 系统 used 4.5G、available 3.4G——8G 盒子 40w 富余、50w 开始贴顶（外推 +0.5G/10w）。**CPU 仍是唯一紧约束**：40w 稳态 idle 26%,其中随机 steal 吃 8~15%。
2. **心跳 30s 是压测容量配置**：生产在线场景若要更快的死连接感知,可回 15s,但需按 §2.3 确保日志静默、且接受心跳负载翻倍。
3. **50w+ 三个前提**（按优先级）：
   - **独立发压机**——A 机兼依赖宿主已到极限（goload 2.5G + si 26% + Nacos/Kafka/PG）;
   - **无 steal 的 dedicated CPU 机型**——共享 vCPU 的 steal 尖峰是爬坡期断开的最大随机源;
   - 服务端端口继续加到 30 个（每对占用 ≤35%）+ `max-concurrent-logins=8192`。
4. **接力事项**：线上 jar 重新构建部署,吃进源码级日志清理（30w 指南 §10.2）与下行「编码一次·零拷贝扇出」优化（`EncodedDownlink`,2026-08-08 已进主干）,届时 `--logging.level.heartBeat=WARN` 可从启动参数移除。

---

## 10. 50w 追记（2026-08-08 当天,同一对 4C8G 机器实测达成）

§9 的"50w 需独立发压机 + dedicated 机型"判定**偏保守**——同一对机器当天直接打穿：

| 指标 | 实测（V14,hold 2min+ 采样）|
|---|---|
| 在线连接 | **500,000 / 500,000（满编,爬坡+稳态断开 = 0）** |
| 服务端 | estab 500,018;load 5~7;idle 8%~51% 摆动（steal 依旧 17% 上下）|
| 内存 | java RSS 2.7G / avail 2.7G;老年代 93%（G1 并发周期消化,Full GC 全程 0）|
| 心跳 | 16.7k/s;`RefreshRejected=0`、`FailedBatches=0`、`rejectedConnections=0` |
| 压测机 | **贴极限**：si 40%、idle 7.5%、avail 752MB——这台真到头了 |

**V14 相对 V13 的全部差异**（三处,即 §9 前置的落地）：

1. 端口 20 → **30**（19000-19029,每对占用 500k/30 = 1.67w = 26%,远离 50% 病理区）;UFW 放行 `19020:19029`;goload `--ports 30`。
2. `--lucky.im.connect.netty.max-concurrent-logins=8192`（本轮爬坡零护栏拒绝,40w 时代的 5,069 缺口消失）。
3. `--lucky.im.connect.netty.max-connections=520000`——**注意 preflight 数学**：`max-connections × estimated-heap(4096) + reserved(1G) ≤ Xmx(3g)`,520000 是 3G 堆下的最大可配值（55w 会 preflight 拒启;要配更高需同时调低 estimated-heap 或加 Xmx）。

**修正后的结论**：
- 4C8G 纯连接容量实测天花板 **≥ 50w**（未继续探顶:压测机已到极限,服务端老年代 93% 也接近堆红线）。
- 30w 指南"40w 不现实"、40w 指南 §9"50w 三前提"两个判定都被推翻——**每一轮的"不可能"都是当时未定位瓶颈的伪装**（依次:conntrack → 日志洪流 → 端口搜索 → 登录护栏）。
- 生产水位纪律不变:按 idle ≥30% 与堆 ≤70% 留余,这对机器的推荐生产水位仍是 **30~35w**;50w 是极限证明,不是运营目标。
- 再往上（60w+）:堆红线（老年代 93%）要求 Xmx 加到 3.5g+（8G 盒子开始挤 avail 2.7G）,压测机必须独立——§9 的路线到这一档才真正生效。

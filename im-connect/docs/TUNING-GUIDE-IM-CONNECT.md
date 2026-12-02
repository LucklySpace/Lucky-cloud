# im-connect 长连接服务调优指南

> 适用：im-connect（Netty WebSocket 接入层）在 Linux 4 核 7~8G 机器上承载 30w~50w 长连接。
> 数据来源：Vultr 双机实测（A 机 10.40.96.4 压测 + 依赖，B 机 10.40.96.3 服务端，VPC 内网）。30w 六轮迭代断开归零，50w 建成 49.7w、稳定在线 46.4w、24h 长稳通过。
> 配套文件：`50W-LONG-CONNECTION-REPORT.md`（50w 实录）、`MSG-THROUGHPUT-TEST-4C8G.md`（消息吞吐）、`deploy-connect-30w.sh` / `deploy-loader-30w.sh` / `run-30w-stability.sh`（部署与压测脚本）、`goload`（Go 压测客户端）。

---

## 1. 先看结论

| 场景 | 结果 |
|---|---|
| 30w 在线，4C7G 单机 | 稳定，断开 0（hold 600s），心跳 2235 万次 0 拒绝 |
| 40w 在线，4C7G 单机 | 不现实。4 核 CPU 饱和，稳定点 ~34w。升 8 核可解 |
| 50w 在线，双 4C7G（压测机独立承担负载） | 建成 49.7w，稳定 46.4w，24h 长稳，FGC=0 |

调优分四层，按顺序做：

1. 内核（conntrack、TCP 缓冲、fd、backlog）
2. JVM（堆、GC、直接内存）
3. Netty（线程、缓冲、心跳批处理、超时）
4. 压测机（同样的内核参数 + 客户端自身内存）

缺一层都会在某个连接数上卡死或崩，而且症状往往伪装成别的问题。

---

## 2. 拓扑与容量模型

```
A 机 10.40.96.4                B 机 10.40.96.3
goload 压测客户端                im-connect 服务端
Redis / Kafka / Nacos 容器      proto WS，30 端口 19000-19029
                                max-connections=520000
```

压测流量全程走 VPC 内网。不走公网，两条原因：云商风控会封号；公网批量连接会被 ufw 挡（实测公网 4w 只建成 4998，恰好是单端口配额，其余全被防火墙拒）。

端口分化是容量的基础：单源 IP 对单目标端口，上限是源端口池大小（默认 ~2.8w，扩到 1024-65535 后 ~6.4w）。服务端多监听几个端口，四元组里 dport 分化，源端口就能跨端口复用。10 端口 = 64w 理论容量，50w 场景用了 30 个端口，富余。

每连接内存账（实测口径，定机器规格用）：

```
堆增量      ~3KB
内核缓冲    ~1.5-2KB
Netty direct ~0.5-1KB
合计        ~5.5-6.5KB/连接
固定开销    ~3G（JVM 基座 + 系统）
```

内存预算 = (总内存 - 3G) / 6.5KB。CPU 是硬约束，见 8 节。

---

## 3. 内核调优（服务端 B 机）

写进 /etc/sysctl.d/99-im-connect.conf，`sysctl --system` 生效。每项后面是为什么。

```bash
# ---- 文件句柄 ----
fs.file-max = 1048576
fs.nr_open = 1048576

# ---- accept 队列 ----
net.core.somaxconn = 65535          # 要和 Netty so-backlog 一致
net.core.netdev_max_backlog = 65535
net.ipv4.tcp_max_syn_backlog = 65535
net.ipv4.tcp_syncookies = 1

# ---- TIME_WAIT 回收（压测档间 30w 断开后快速清理）----
net.ipv4.tcp_tw_reuse = 1
net.ipv4.tcp_fin_timeout = 15

# ---- TCP 缓冲（每连接内存大头，必须收窄）----
net.ipv4.tcp_rmem = 4096 8192 65536
net.ipv4.tcp_wmem = 4096 8192 65536
net.ipv4.tcp_mem = 131072 174762 262144

# ---- 心跳延迟敏感 ----
net.ipv4.tcp_slow_start_after_idle = 0

# ---- conntrack（30w 上限的真根因）----
net.netfilter.nf_conntrack_max = 3000000
net.netfilter.nf_conntrack_buckets = 524288   # 或 echo 524288 > /sys/module/nf_conntrack/parameters/hashsize

# ---- 其他 ----
vm.max_map_count = 1048576
```

**conntrack 这条单独说。** 默认 `nf_conntrack_max=262144`，连接数到 ~26.2w 后新 SYN 被内核静默丢弃，表现是客户端建连卡死，数字永远停在 262,1xx。我们三个不同客户端（Java、Go、Rust）全都卡在同一个数，排查了很久才确认不是客户端问题。调大后同一台压测机直接建到 30w、50w 全成功。压测机和服务端**两台都要调**（出站连接和入站连接都进 conntrack）。

**TCP 缓冲是内存炸弹。** 默认 tcp_rmem/wmem 上限 32MB，40w 客户端连接 × 默认缓冲 = 内存爆炸，表现是压测机 swap 3G、load 30+、top 显示 sy 78%（内核态）。收窄到 64KB 后 goload RSS 从 3.5G 降到 2.04G，建连能力从 35w 涨到 50w。

---

## 4. JVM 调优

30w 场景实测组合：

```bash
java -Xms2g -Xmx3g \
     -XX:MaxDirectMemorySize=1g \
     -XX:+UseG1GC -XX:MaxGCPauseMillis=200 \
     -XX:ParallelGCThreads=4 -XX:ConcGCThreads=2 \
     -XX:G1HeapRegionSize=2m \
     -jar im-connect.jar ...
```

| 参数 | 为什么 |
|---|---|
| -Xms2g -Xmx3g | 30w 连接堆增量 ~1.4G + 固定 ~1G ≈ 2.4G。Xms 不能太小（512m 会在爬坡期扩容 GC 风暴，实测断开 0.84%），也不能太大（4g 启动即占满，RSS 虚高） |
| MaxDirectMemorySize=1g | Netty 池化 direct 缓冲（allocator 上限 8KB/连接） |
| ParallelGCThreads=4 / ConcGCThreads=2 | 4 核机器锁死 GC 线程数，防 GC 抢业务线程 |
| G1HeapRegionSize=2m | 小 region 适合大量小对象（连接对象 ~3KB/个） |

**GC 选择（踩过坑，结论已反转）。** 连接密集场景 G1 的 STW 停顿会拖慢心跳 ACK，超时轮误判踢连接。实测对比：ZGC + Xmx1g + 直接内存 3g → 20w 断开 3.4%；G1（Xmx3g）→ 断开 22-26%。G1 的 -XX 参数那套在 30w 场景是能用的（上面那组就是 G1 配出来的 30w 断开 0），但连接数再往上、心跳再密集，优先考虑 ZGC。**堆上限决定 RSS**：Xmx1g → 20w 时 RSS 3.6G；Xmx3g → 11w 就 8.2G 撑爆 7.7G 机器。50w 压测先算内存账再爬坡，不要一上来就 Xmx3g。

**长稳健康判据**：FGC=0 + GCT/运行时间 < 3%。看 jstat 别取错列：

```
jstat -gc <pid>
列序: S0C S1C S0U S1U EC EU OC OU MC MU CCSC CCSU YGC YGCT FGC FGCT GCT
YGC=$13  YGCT=$14  FGC=$15  FGCT=$16  GCT=$17
```

awk 取 $7-$10 会拿到 OC/OU/MC/MU，我们曾把 MC/MU 当 YGC 输出成 250 万的假数据。

---

## 5. Netty 调优

启动参数（或配置中心），关键项：

```bash
--lucky.im.connect.netty.protocol=proto          # 生产用 proto，json 只做对照
--lucky.im.connect.netty.websocket.port[0]=19000  # 30 端口分化到 19029
--lucky.im.connect.netty.boss-thread-size=4
--lucky.im.connect.netty.work-thread-size=16      # 16 比 8 断开 -62%（9861 → 3732）
--lucky.im.connect.netty.so-backlog=65535
--lucky.im.connect.netty.receive-allocator-initial-bytes=256
--lucky.im.connect.netty.receive-allocator-max-bytes=4096   # 8KB→4KB，堆每连接 -45%
--lucky.im.connect.netty.write-buffer-low-water-mark=16384
--lucky.im.connect.netty.write-buffer-high-water-mark=32768
--lucky.im.connect.netty.max-connections=500000
--lucky.im.connect.netty.heartbeat-refresh-batch-size=30000
--lucky.im.connect.netty.heartbeat-refresh-flush-interval-ms=200
--lucky.im.connect.netty.heart-beat-time=60000
--lucky.im.connect.device-change-notify-enabled=false        # 903 广播开关，压测关
```

| 参数 | 为什么 |
|---|---|
| receive-allocator-initial/max 256/4096 | 心跳小包 ~50B，256B 起步够；上限收窄是每连接内存最大头（5.8KB → 3.2KB，-45%） |
| heartbeat-refresh-batch-size 30000 + flush 200ms | 续期批处理。20ms flush 太密，每批 pipeline 小，CPU 高且队列积压/拒绝；200ms 合并大批次后零积压零拒绝 |
| heart-beat-time 60000 | 30w 达成最关键的一项。4 核 CPU 过载时心跳可能整体停摆 30s+，30s 超时 → 超时轮同 tick 批量踢（实测 12s 踢 4 万）。60s 容错后断开归零。生产 8 核 CPU 有余量可调回 30s |
| device-change-notify-enabled=false | 903 设备变更广播（注册时 Redis 查 broker + Kafka 发布）是建连风暴期 CPU 大户。压测关闭后断开 52,704 → 289（-99.5%）。生产多端同步场景保持默认开 |

**心跳间隔选 30s（50w 场景）。** 每连接 CPU 和心跳频率线性相关：50w × 15s 心跳 = 3.3w/s，30s = 1.7w/s，减半。15s 心跳时 40w 就崩（load 14-18），30s 心跳时 50w 稳（load < 7）。调容量先试降心跳频率，比升核便宜。代价是超时余量减半，所以配 heart-beat-time=60000 一起用（30s 心跳只剩 2 次续期机会）。

**日志是隐藏的 CPU 大户。** 30w 连接 15s 心跳下，每心跳一条 info 日志 = 每秒 2 万条写盘。debug 期加的逐事件日志（WHEEL-REGISTER/RENEW、CONN-CLOSED 等）必须用完即删。正式压测前全局 `--logging.level.root=warn`。30w 实测有日志 load 15.74、删日志后 9-12（+30% 的 load 都是日志写的）。

**部署两个坑：**

1. setsid 启动脱离 ssh 会话，nohup 不够。但同一 ssh 命令里 pkill 和启动不能共存——`pkill -f "app[.]jar"` 会匹配到 ssh 自身 cmdline 里的 `java -jar app.jar` 字面量，把自己杀了（exit 255）。pkill 和启动拆成两个 ssh。
2. 配置中心会覆盖命令行参数。本地 Nacos 配置中心若存有 `<app>-<profile>.yml`，会覆盖 SPRING_APPLICATION_JSON。绕开：`--spring.config.import=optional:classpath:/nonexistent.yml`。

---

## 6. 压测机调优（A 机）

压测机不只是"发连接的"，它自己也是 40w 连接的一端，内核参数要和服务端一套：

```bash
# conntrack（必须，见 3 节）
sysctl -w net.netfilter.nf_conntrack_max=3000000
echo 524288 > /sys/module/nf_conntrack/parameters/hashsize

# TCP 缓冲收窄（内存炸弹）
sysctl -w net.ipv4.tcp_rmem='4096 8192 65536'
sysctl -w net.ipv4.tcp_wmem='4096 8192 65536'

# TIME_WAIT
sysctl -w net.ipv4.tcp_fin_timeout=15
sysctl -w net.ipv4.tcp_tw_reuse=1

# 源端口池（10w 连接第一前提）
sysctl -w net.ipv4.ip_local_port_range='1024 65535'

# fd
ulimit -n 600000

# goload 内存预算（必须 GiB 后缀）
GOMEMLIMIT=3GiB
```

**goload 两个已修复的坑（都伪装成服务端问题）：**

1. 并发信号量被存活连接占满：槽位在 connect() 返回时才释放，但读循环是阻塞的，存活连接永远占着槽位 → 只建成"并发数"个连接就挂死。冒烟 1000 < 1024 恰好一批通过，掩盖了 bug。修复：读循环独立 goroutine，建连+握手+注册完成即释放槽位。**压测冒烟量必须大于并发数**（如 2w）。
2. SetDeadline 锁死读写：握手后 `SetDeadline(30s)` 同时锁读+写，30s 后心跳 write 报 i/o timeout → 客户端自断。症状：任何协议/心跳间隔下连接都在 2-3 轮心跳后断、服务端无任何日志。修复：只 `SetReadDeadline`。排查教训：先在客户端读循环加"断开路径三打印"（读错误/close 帧/心跳写失败），再怀疑服务端。

**压测日志写 /root 不写 /tmp。** /tmp 是 tmpfs（内存盘）：24h 日志 2.4G 占满 3.9G tmpfs 后，下一轮压测日志写不进，goload 行为异常（50 万次注册轰炸、连接建了就断）。长稳报告间隔用 `--report-interval 60`（10s 间隔 × 24h 会爆炸）。

**GOMEMLIMIT 格式坑**：`GOMEMLIMIT=3GB` 启动即崩（malformed GOMEMLIMIT），Go 只接受二进制单位后缀，用 `3GiB`。

---

## 7. 压测方法与参数迭代

### 7.1 压测流程

```bash
# 1. 冒烟（1k-2k，验证 JWT→握手→注册→心跳全链路）
./goload --host 10.40.96.3 --ports 10 --connections 2000 \
         --ramp-seconds 30 --heartbeat-interval 15

# 2. 分档爬坡（1w → 3w → 5w → 10w，每档 hold 后停 45s 等 TIME_WAIT 回收）
# 每档记录：建连成功 / 握手成功率 / 意外断开 / 心跳总量 / 服务端 RSS

# 3. 目标档 hold 验证
./goload --host 10.40.96.3 --ports 30 --connections 500000 \
         --ramp-seconds 600 --heartbeat-interval 30 \
         --report-interval 60 > /root/goload-50w.log 2>&1 &

# 4. 观测（服务端）
curl -s 127.0.0.1:18084/health
```

### 7.2 观测指标（health 端点）

| 字段 | 含义 | 判据 |
|---|---|---|
| nodeConnections | 业务连接数（注册成功才涨） | ≈ 目标数 |
| heartbeatTracked | 超时轮跟踪数 | ≈ nodeConnections |
| heartbeatRefreshCompleted | 累计续期数 | 持续增长 = 心跳被处理 |
| heartbeatRefreshQueue | 批次间隙瞬时积压 | 允许偶发数万 |
| heartbeatRefreshRejected | 续期拒绝数 | **必须 0**（长稳只看这个，不看 queue 瞬时值） |
| rejectedConnections | 容量拒绝 | 未达上限时必为 0 |

### 7.3 30w 迭代轨迹（每步一个变量）

| 轮次 | 断开 | 变更 |
|---|---|---|
| v1 | 27,604 (2.8%) | 基线：心跳 10s / flush 20ms / ramp 240s / work 8 |
| v2 | 107,810 (10.8%) | 心跳 20s（超时余量太小，更差） |
| v3 | 9,861 (1.0%) | ramp 900s |
| v4 | 3,732 | +batch 30000 / flush 200ms / work 16 |
| v5 | 41,288（批量踢）| ramp 1200s + 心跳 15s，但 30s 超时扛不住 CPU 停摆 |
| v6 | **0** | + heart-beat-time 60000 |

经验：心跳间隔不是越小越好也不是越大越好，15s 配 60s 超时是 30w 平衡点；批量踢的症状是断开数单采样点跳涨数万（CPU 停摆后超时轮批量 fire）；续期 Rejected 暴涨 → 调大 batch + 拉长 flush。

### 7.4 激进爬坡（用户偏好）

60s 超时兜底下，ramp 300s（1000/s 建连）断开仍为 0（30w 实测，1437 万心跳）。30s 超时时 240s ramp 断开 2.76%。**激进爬坡的前提是超时 60s**。

---

## 8. 极限测试与规格外推

### 8.1 4C7G 单机极限

- 40w 判定：建连停滞 ~34.7w（4 核 CPU 饱和，accept/注册耗尽），稳定上限 ~34w。内存全程安全（available ≥ 3.4G）——**瓶颈是 CPU 不是内存，8 核即解**。
- 心跳 30s + 内核收窄 + 903 关闭后，40w 建连断开 42（0.01%），50w 建成 49.7w、稳定 46.4w（双机组合，压测机也占一半资源）。
- 40w 崩溃恢复：双机内存耗尽 → swap 风暴 → SSH 超时 30 分钟+ → 云面板 Power Cycle。别反复重试 SSH。

### 8.2 规格外推

- CPU 是硬约束：4 核实用上限 ~33w（心跳 15s）→ 心跳 30s 再 ×1.5 ≈ 50w。16 核 ≈ 130-150w（15s 心跳）/ 200w（30s）。
- 内存 = (总内存 - 3G) / 6.5KB：16C32G ≈ 450w，不是瓶颈。
- 工程：端口分化 ≥ 连接数/6.4w（100w 需 ≥16 端口）；fs.file-max/conntrack 调 300-500w（conntrack 每条 ~300B）。
- 100w/16C32G 外推：Xmx 6-8G、work-thread 48-64（核×4）、端口 19000-19015、heart-beat-time 60s、batch 50000/flush 200ms。

---

## 9. 故障排查清单

| 症状 | 排查路径 |
|---|---|
| 建连卡 ~26.2w（262,1xx）| conntrack 满。`cat /proc/sys/net/netfilter/nf_conntrack_count / max`，两机都调大 + hashsize |
| 断开数单点跳涨数万 | CPU 停摆 → 心跳批量超时。看 uptime（4 核 load >10 危险），拉长 heart-beat-time、降心跳频率、平缓 ramp |
| 压测机 swap 涨、load 30+、sy 高 | tcp_rmem/wmem 未收窄。收窄到 64KB |
| 续期 Rejected 暴涨 | 批处理跟不上。调大 batch-size、拉长 flush-interval-ms |
| 新端口 connect timeout（非 refused）| 防火墙只放旧端口。`ss -tlnp` 对比 `nft list ruleset`/ufw；新增端口只放压测网段 |
| B 机走 VPC 连 A 机依赖被拒 | DOCKER-USER 链限源。`nft insert rule ip filter DOCKER-USER ip saddr <vpc-cidr> counter return` + ufw 放行内网 |
| 连接 2-3 轮心跳后被"踢"（客户端无错误）| goload SetDeadline 锁写超时。只设读 deadline |
| 客户端行为异常、日志写不进 | /tmp tmpfs 满。`df -h /tmp`，日志改 /root |
| 服务端 json 模式收 proto 帧 | 回 WS close 1000。两端 protocol 必须一致 |
| 服务端 SSH 超时/无响应 | swap 风暴。等 30min 或云面板 Power Cycle，勿反复重试 SSH |
| 残留压测客户端占资源 | `ps aux | grep goload`（pkill -x 杀不掉名字不同的旧客户端）|

---

## 10. 生产部署检查单（上线前逐项过）

- [ ] sysctl 全部落盘 /etc/sysctl.d/，`sysctl --system` 后 `sysctl -a | grep nf_conntrack_max` 验证
- [ ] ulimit -n 262144（容器）或 1048576（直启）
- [ ] 日志级别 root=warn；逐事件调试日志已删
- [ ] heartbeat-refresh-batch-size/flush-interval 按连接数外推（50w → 30000/200ms）
- [ ] heart-beat-time 按 CPU 余量定（4 核 60s，8 核可 30s）
- [ ] max-connections 护栏 = 目标连接数 + 余量（50w → 520000）
- [ ] 903 广播：纯在线场景关，多端同步场景开
- [ ] setsid 启动、pkill 与启动分两个 ssh
- [ ] 启动日志确认"心跳时间轮已启动: tickMs=1000, timeoutTicks=60"（timeoutTicks×tickMs=超时秒数，比翻 yml 可靠）

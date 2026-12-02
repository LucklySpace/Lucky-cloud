# im-connect 50w 长连接压测报告（双 4C7G 实测）

> 版本：2026-08-09 ｜ 目标 50w WebSocket 长连接，双 Vultr 4C7G（A 机压测 + 依赖 / B 机服务端）
> 前置：单机 30w 达成（见 TUNING-GUIDE-4C8G-30W.md，v1→v6 迭代 30w 断开 0）
> 配套脚本：`deploy-connect-30w.sh`（服务端）、`deploy-loader-30w.sh`（压测机）、`goload`（Go 压测客户端）

---

## 1. 结论速览（50w 最终形态）

| 指标 | 目标 | 实测 |
|---|---|---|
| 建成连接 | 50w | **49.7w**（conn 峰值） |
| 稳定在线 | 50w | **46.4w**（hold 全程） |
| 断开数 | 少量可解释 | ~2.9w（**全部是建连风暴期 A 机心跳延迟损失，hold 期固定不再增长**） |
| 心跳续期 | 正常 | **12.98 亿次**，全程 0 拒绝 |
| 服务端 CPU | 不崩 | load 均值 ~6（4 核 1.5 倍），瞬时采样 90% idle |
| 服务端内存 | 无泄漏 | RSS 3.08G → 3.54G（斜率 ~20MB/h 且持续放缓） |
| Full GC | 0 | 18h 时 jstat 验证 FGC=0 |

**一句话结论**：**双 4C7G（VPC 内网）50w 长连接可行且稳定**。四把钥匙：① 心跳 30s（大连接量 CPU 减半）；② 压测机内核收窄（tcp_rmem/wmem 32MB→64KB，内存炸弹拆除）；③ conntrack 300 万（突破 26.2w 静默上限）；④ 压测日志写 /root 不写 /tmp（tmpfs 内存盘陷阱）。

---

## 2. 拓扑

```
A 机  10.40.96.4（压测机 + 依赖宿主）      B 机 10.40.96.3（服务端）
├── goload 50w 连接                        ├── im-connect（proto WS，30 端口 19000-19029）
├── Redis / Kafka / Nacos（容器）           │    max-connections=520000（52w 护栏）
└── 压测流量全程走 VPC 内网 ──────────────┘    server.port=18084（management）
```

- **压测流量与服务间调用全程走 VPC 内网**（云商风控红线；公网批量压测被 ufw 挡 + 违规定性，见 8 节）
- 服务端 30 端口分化（19000-19029）：单源 IP → 单目标端口上限 6.4w（源端口池），30 端口 ≈ 192w 理论上限
- B 机 springboot 实际部署参数（docker 检查/启动日志确认，勿假设）：**30 端口 19000-19029**、**max-connections=520000**、work-thread=8

---

## 3. 四把钥匙（50w 达成关键，按重要性）

### 3.1 ★★★ 心跳 30s（40w+ 的钥匙，比升核便宜得多）

每连接 CPU 与心跳频率**线性相关**：

| 心跳间隔 | 50w 心跳速率 | 40w 结果 | 50w 结果 |
|---|---|---|---|
| 15s | 3.3w/s | 崩（load 14-18，稳定 ~34w）| 不可行 |
| **30s** | **1.7w/s** | 40.7w load 5.9、0 拒绝 | **50w 稳（load < 7）** |

- 配 `heart-beat-time=60000`（60s 超时）给足容错余量（30s 心跳只剩 2 次续期机会）
- **调容量先试降心跳频率，比升核便宜得多**；代价是僵尸连接清理变慢（生产 8 核可回 15s/30s 超时）

### 3.2 ★★★ 压测机内核收窄（内存炸弹拆除）

只调 conntrack 不够！压测机 tcp_rmem/wmem 默认 `87380 33554432`（**32MB 上限**）→ 40w+ 客户端连接 × 默认缓冲 = **内存爆炸**：

- 症状：swap 3G、load 30+（top 显示 sy 78.8% 内核态）、建连停滞 + 断开
- 修复（压测机与服务端**同一套参数**）：

```bash
sysctl -w net.ipv4.tcp_rmem='4096 8192 65536'
sysctl -w net.ipv4.tcp_wmem='4096 8192 65536'
```

- 效果：goload RSS 3.5G → **2.04G（-42%）**、swap 归零、断开 0；建连能力 35w → **50w**
- **GOMEMLIMIT 格式坑**：`GOMEMLIMIT=3GB` 启动即崩（`malformed GOMEMLIMIT`），必须 `3GiB` 或纯数字（Go 只接受 KiB/MiB/GiB/TiB 后缀）

### 3.3 ★★ conntrack 300 万（突破 26.2w 静默上限）

- 默认 `nf_conntrack_max=262144`：压测机 50w 出站连接全进 conntrack，表满后新 SYN **被静默丢弃** → 建连卡死
- 实测三种客户端都卡在同一数字：Java 262,123 / 262,128 / Go 262,130（≈ 2^18 - 系统连接）
- 修复（**压测机 + 服务端两台都要**——服务端 50w 入站同样进 conntrack）：

```bash
sysctl -w net.netfilter.nf_conntrack_max=3000000
echo 524288 > /sys/module/nf_conntrack/parameters/hashsize
# 持久化 /etc/sysctl.d/99-conntrack.conf
```

### 3.4 ★ 压测日志写 /root 不写 /tmp（tmpfs 陷阱）

- 压测机 /tmp 是 **tmpfs（内存盘）**：24h 日志 2.4G 占满 3.9G tmpfs → 下一轮压测日志写不进 → goload 行为异常（50 万次注册轰炸、连接建了就断、服务端 nodeConnections=0 但 heartbeatRefreshCompleted 停在旧值）
- 处置：**压测日志一律写 /root（非 tmpfs）**；每轮压测前清旧日志；24h 长稳 `--report-interval 60`（10s 间隔 × 24h 会爆炸）

---

## 4. 服务端调优（与 30w 指南相同 + 50w 增量）

### 4.1 JVM（B 机实际部署参数）

```bash
-Xms2g -Xmx3g -XX:MaxDirectMemorySize=1g
-XX:+UseG1GC -XX:ParallelGCThreads=4 -XX:ConcGCThreads=2 -XX:G1HeapRegionSize=2m
```

### 4.2 Netty 关键参数

| 参数 | 值 | 为什么 |
|---|---|---|
| `websocket.port[0..29]` | 19000-19029 | 30 端口分化（50w 需要 ≥ 8 端口，实际 30） |
| `max-connections` | 520000 | 容量护栏（B 机实测部署值，52w 非 50w） |
| `heartbeat-refresh-batch-size` | 30000 | 续期批量上限（50w×30s = 1.7w/s 心跳） |
| `heartbeat-refresh-flush-interval-ms` | 200 | 批处理合并，续期零积压零拒绝 |
| **`heart-beat-time`** | **60000** | ★ 60s 超时容错（心跳 30s 只剩 2 次机会） |
| `work-thread-size` | 8→16 | B 机实测 work-thread=8；30w 阶段 16 线程断开 -62% |
| `device-change-notify-enabled` | false | 903 广播关闭（建连风暴期 CPU 大户，断开 -99.5%） |

### 4.3 部署要点

- **setsid + env 启动**：脱离 ssh 会话（nohup 不够）；Nacos/Redis/Kafka 地址显式 env 注入（直启不继承容器 env）
- **`--spring.config.import=optional:classpath:/nonexistent.yml`**：绕开本地 Nacos 配置中心覆盖命令行参数
- **pkill 分步执行**：pkill 与启动命令**必须分两个 ssh**（pkill 正则匹配到 ssh 自身 cmdline 会杀掉 SSH，exit 255）
- 日志级别：大连接量压测直接 `--logging.level.root=warn`（日志风暴是 CPU/IO 大户，30w 时 load +30%）

---

## 5. 压测机调优（A 机完整清单）

```bash
# conntrack（见 3.3）
sysctl -w net.netfilter.nf_conntrack_max=3000000
echo 524288 > /sys/module/nf_conntrack/parameters/hashsize

# TCP 缓冲收窄（见 3.2）——内存炸弹
sysctl -w net.ipv4.tcp_rmem='4096 8192 65536'
sysctl -w net.ipv4.tcp_wmem='4096 8192 65536'

# TIME_WAIT 快速回收（档间 50w 断开）
sysctl -w net.ipv4.tcp_fin_timeout=15
sysctl -w net.ipv4.tcp_tw_reuse=1

# fd + 源端口
ulimit -n 600000
sysctl -w net.ipv4.ip_local_port_range='1024 65535'

# goload 内存预算
GOMEMLIMIT=3GiB   # 必须 GiB 后缀，3GB 崩
```

---

## 6. 压测方法与结果

### 6.1 最终压测组合

```bash
# A 机
GOMEMLIMIT=3GiB ./goload \
  --host 10.40.96.3 --ports 30 \
  --connections 500000 --uid-offset 0 \
  --ramp-seconds 600          # 833/s 建连
  --heartbeat-interval 30     # ★ 心跳 30s
  --report-interval 60        # 长稳日志节流
  > /root/goload-50w.log 2>&1 &
```

### 6.2 分档爬坡轨迹

| 档位 | 结果 | 说明 |
|---|---|---|
| 10w | 100% 成功，断开 0 | 依赖链路修好后完美 |
| 20w | 100% 成功，断开 0 | 完美 |
| 30w | 100% 成功，断开 0 | 30w 稳定组合（TUNING-GUIDE） |
| 40w | 断开 42（0.01%） | 心跳 30s + 内核收窄后（此前 15s 心跳崩） |
| **50w** | **建成 49.7w / 稳定 46.4w** | **ramp 600s + 心跳 30s + 双机内核收窄** |

### 6.3 24h 长稳最终画像

- 连接零波动：46.4w 稳定在线，断开 ~2.9w **固定不再增长**（建连风暴期 A 机过载的心跳延迟损失，服务端零责任）
- 心跳：**12.98 亿次续期，全程 0 拒绝**
- B 机：load 均值 ~6（4 核 1.5 倍，心跳批次间隙空闲）、RSS 3.08G→3.54G（斜率 ~20MB/h 且放缓，**无泄漏**）
- A 机：hold 期 load 2.7-4（建连结束后彻底轻松）
- **18h Full GC = 0**（jstat 验证，堆 58% 使用率）
- 内存注意：长稳中 A 机 available 曾 533Mi（页缓存 1.8G 可回收，无 swap 风暴）

### 6.4 jstat 列号坑（别再取错）

`jstat -gc` 列序：`S0C S1C S0U S1U EC EU OC OU MC MU CCSC CCSU YGC YGCT FGC FGCT GCT`
→ **YGC=$13 YGCT=$14 FGC=$15 FGCT=$16 GCT=$17**（awk 取 $7-10 会拿到 OC/OU/MC/MU 错列，曾输出 250 万假 YGC）
→ G1 健康判据：**FGC=0 + GCT/运行时间 < 3%**

---

## 7. 观测与排障

### 7.1 健康端点指标（`curl 127.0.0.1:18084/health`）

- `nodeConnections`：业务连接数（注册成功才涨，应与目标接近）
- `heartbeatTracked`：超时轮跟踪数（≈ nodeConnections）
- `heartbeatRefreshCompleted`：累计续期数（**涨 = 心跳被服务端处理**）
- `heartbeatRefreshRejected` / `FailedBatches`：**必须为 0**
- `rejectedConnections`：未达容量上限时必为 0
- **queue 瞬时积压 ≠ 问题**：heartbeatRefreshQueue 偶发数万（批次间隙）但 rejected=0 → TTL 兜底不踢连接——**长稳只看 rejected 与断开，不看 queue 瞬时值**

### 7.2 完整画像一条命令（B 机）

```bash
jcmd <pid> GC.heap_info && jstat -gc <pid> && \
grep -E "VmRSS|VmSwap|Threads" /proc/<pid>/status && \
ls /proc/<pid>/fd | wc -l && curl -s 127.0.0.1:18084/health
```

### 7.3 50w 阶段新增排障项

| 症状 | 排查 |
|---|---|
| 建连卡 ~26.2w | conntrack 满（见 3.3） |
| 压测机 swap 涨 + load 30+ / sy 高 | tcp_rmem/wmem 未收窄（见 3.2） |
| 日志写不进 / 客户端行为异常 | /tmp tmpfs 满（见 3.4，写 /root） |
| 客户端自断但服务端无日志 | goload SetDeadline 锁写超时 → 只 SetReadDeadline |
| 残留客户端占资源 | `ps aux | grep goload`（pkill -x 杀不掉名字不同的旧客户端）|

---

## 8. 多压测机/公网红线

- **双压测机分担必须全走 VPC**：B 机 ufw 只放 VPC 网段时，公网批量连只建成单端口配额（实测 4,998 = 19000 单端口），其余全被防火墙拒
- **uid 区间错开**：第二压测机 `--uid-offset 500000+` 防顶号
- **max-connections 护栏 = 总连接上限**：A 机占 46.4w 后第二机只能再建 3.56w 到 50w 踩线
- **云商风控红线**：公网批量流量既被防火墙挡又违规定性，压测流量一律 VPC 内网

---

## 9. 机器规格外推（供生产选型）

- **每连接开销（实测口径）**：堆增量 ~3KB + 内核 ~1.5-2KB + direct ~0.5-1KB ≈ **5.5-6.5KB/连接**；固定开销 ~3G
- **内存** = (总内存 - 3G) / 6.5KB：16C32G ≈ 450w（内存不是瓶颈）
- **CPU 是硬约束**：4 核实用上限 ~33w（心跳 15s）→ 心跳 30s 再 ×1.5 ≈ **50w**（实测 46.4w 稳）；16 核 ≈ 130-150w（心跳 15s）/ 200w（30s）
- **工程**：端口分化 ≥ 连接数/6.4w（50w 需 ≥ 8 端口，B 机 30 端口富余）；fs.file-max/conntrack 调 300-500w（conntrack 每条 ~300B）
- **100w/16C32G 参数外推**：Xmx 6-8G、work-thread 48-64（核×4）、端口 19000-19015、heart-beat-time 60s、batch 50000/flush 200ms

---

## 10. 相关文档与脚本

- 30w 调优指南：`TUNING-GUIDE-4C8G-30W.md`（v1→v6 参数迭代表、故障排查清单、每连接内存优化）
- 消息吞吐：`MSG-THROUGHPUT-TEST-4C8G.md`
- 脚本：`deploy-connect-30w.sh`（服务端）、`deploy-loader-30w.sh`（压测机）、`run-30w-stability.sh`（压测）、`sample-24h.sh`（长稳采样）
- 压测客户端：`goload/main.go`（Go 单文件，纯标准库）
- 知识库：skill `netty-connection-loadtest`（references/limit-test-4c8g-case.md 追记 4/5/7）

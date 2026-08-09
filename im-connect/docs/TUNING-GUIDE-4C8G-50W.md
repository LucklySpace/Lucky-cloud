# im-connect 4C8G 单机 50w 长连接 · 达成配方与 24 小时稳定性测试

> 版本：2026-08-08 ｜ 冲顶实测：**500,000/500,000 满编、爬坡+稳态断开 0、零护栏拒绝**
> 系列前作：[TUNING-GUIDE-4C8G-30W.md](TUNING-GUIDE-4C8G-30W.md)（基础三层调优）→ [TUNING-GUIDE-4C8G-40W.md](TUNING-GUIDE-4C8G-40W.md)（五瓶颈攻坚,本文只写相对 40w 的增量）
> 拓扑同 40w 指南 §3（B 机 10.40.96.3 服务端 / A 机 10.40.96.4 压测机兼依赖宿主,VPC 内网）

---

## 1. 冲顶战报（2026-08-08,V14 一次到位）

| 指标 | 实测 |
|---|---|
| 在线连接 | **500,000 / 500,000**（服务端 estab 500,018）|
| 断开 | **0**（爬坡 ~700s + 稳态全程;登录护栏拒绝也是 0,对比 40w 时代损失 5,069）|
| 心跳 | 16.7k/s;`heartbeatRefreshRejected=0`、`FailedBatches=0`、`rejectedConnections=0` |
| 服务端 CPU | load 5~7,idle 8%~51% 摆动（宿主 steal 依旧 17% 上下随机偷取）|
| 服务端内存 | java RSS 2.7G / 系统 avail 2.7G;**老年代 93%**（G1 并发周期消化,Full GC 全程 0）|
| 内核 | TCP 缓冲 5.7MB / conntrack、FD、tcp_mem 全部富余;info.log **0 行/秒** |
| 压测机 | **贴极限**：si 40%、idle 7.5%、avail 752MB —— 这对机器组合的天花板在压测机 |

**历史判定的三连推翻**：30w 指南判"40w 不现实"→ 40w 指南判"50w 需独立发压机"→ 本轮同机同日打穿 50w。母题：**每一轮的"不可能"都是当时未定位瓶颈的伪装**（conntrack → 日志洪流 → 客户端端口搜索 → 登录护栏）。

---

## 2. V14 配方（相对 40w V13 只有三处差异）

| 差异 | 值 | 为什么 |
|---|---|---|
| ★ 端口 20 → **30**（19000-19029）| `--ports 30` 双侧同步 | 50w ÷ 30 对 = 1.67w/对 = **26% 源端口占用**,远离 50% 端口搜索病理区（40w 指南 §2.1）;UFW 需放行 `19020:19029 from 10.40.96.0/20` |
| ★ `max-concurrent-logins` | **8192**（默认 2048）| steal 尖峰下爬坡登录在途数会冲破 2048 → 快速拒绝且 goload 不重连;8192 后本轮零拒绝 |
| ★ `max-connections` | **520000** | **capacity-preflight 数学上限**：`max-conn × estimated-heap(4096) + reserved(1G) ≤ Xmx(3g)` → 520000 是 3G 堆最大可配值,**55w 会 preflight 拒启**;要更高须同调 estimated-heap 或 Xmx |

其余全部继承 V13（40w 指南 §4 的完整命令）：30 端口写法 `$(for i in $(seq 0 29); do printf -- "--lucky.im.connect.netty.websocket.port[%d]=%d " $i $((19000+i)); done)`,再追加 `--lucky.im.connect.netty.max-concurrent-logins=8192`、`max-connections=520000`。

内核 sysctl / JVM 完全不变（30w 指南 §3.1/§3.2）。

---

## 3. 24 小时稳定性测试（Soak）

### 3.1 启动

```bash
# 压测机 A 机;输出必须写磁盘 logs/,严禁 /tmp(tmpfs,40w 指南 §2.3 血案)
cd /opt/lucky-cloud/loadtest && ulimit -n 600000 && \
setsid bash -c "./goload-quiet --host 10.40.96.3 --base-port 19000 --ports 30 \
  --connections 500000 --ramp-seconds 500 --hold-seconds 86400 \
  --heartbeat-ms 30000 --connect-concurrency 512 --protocol proto \
  --report-interval 60 > logs/load-50w-24h.log 2>&1" < /dev/null &
```

- `report-interval 60`：每分钟 1 行,24h ≈ 1,440 行,兼顾颗粒度与日志体积。
- 24h 心跳总量 ≈ **14.4 亿次**（500k × 2/min × 1440min）,是对续期批处理链路真正的马拉松考验。

### 3.2 巡检命令（每次值守跑一遍,或接监控脚本 15min 轮询）

```bash
# 压测机:最新一行(在线/断开) + 进程活着
tail -1 /opt/lucky-cloud/loadtest/logs/load-50w-24h.log; pgrep -x goload-quiet

# 服务端:五件套
ssh B机 'ss -s | grep estab; top -bn1 | grep "%Cpu"; free -m | sed -n 2p; \
  curl -s 127.0.0.1:19000/health; \
  A=$(wc -l < /root/logs/lucky-cloud/im-connect/info.log); sleep 5; \
  B=$(wc -l < /root/logs/lucky-cloud/im-connect/info.log); echo "info $(((B-A)/5))/s"'
```

### 3.3 24h 通过标准

| 维度 | 标准 | 说明 |
|---|---|---|
| 在线数 | estab ≥ 499,000 全程保持 | 允许 <0.2% 的偶发抖动重连缺口（goload 无重连,断开即永久,故实际要求断开 ≤ ~1000）|
| 断开曲线 | **无单点跳涨**（一个采样点 +数千 = 批量踢,直接判负）| 渐进小增长可容忍,跳涨说明 CPU 停摆超 60s 心跳超时 |
| 续期链路 | `RefreshRejected=0`、`FailedBatches=0` 全程 | 出现即批处理跟不上（40w 指南 §8）|
| 服务端内存 | avail ≥ 1.5G;java 老年代**不单调上涨到 100%** | 起点即 93%,盯 G1 mixed 周期是否稳定回收;若 Full GC 出现但 <5s 且不连发,可容忍 |
| 服务端日志 | info.log 增速 ≈ 0;error.log 24h 增量 < 100MB | error.log 有 Nacos 客户端周期性报错底噪,只看增速不看存量 |
| 压测机 | avail ≥ 400M;goload 进程不死 | 起点 752M,Go 进程 RSS 稳态后基本不涨 |
| 内核 | 两侧 conntrack < 60% 上限;服务端 tcp_mem < pressure | 均有巨大余量,仅例行确认 |

### 3.4 24h 特有风险与预案

1. **steal 长窗口**（最大变数）：冲顶时实测瞬时 60% 偷取。60s 心跳超时 + 30s 间隔 = 2 次机会,能扛 ~90s 的 CPU 停摆;更长的窗口会批量踢——这属于宿主机不可抗力,记录时间点即可（`top` 的 `st` 列 + 断开跳涨时间对照）。
2. **G1 老年代 93% 马拉松**：24h 里若 mixed 回收跟不上碎片化,可能出现首次 Full GC。单次 <5s 无害（60s 超时兜底）;**连续 Full GC = 堆真不够**,终止测试,下轮 Xmx 提到 3.5g 再来。
3. **压测机内存 752M 底线**：别在 A 机上再起任何东西;`/tmp`（tmpfs）保持干净。
4. **两侧日志膨胀**：goload 日志 ~1,440 行无虞;服务端 error.log 的 Nacos 底噪按 §3.3 标准盯增速。
5. **SSH 值守纪律**：查进程一律 `pgrep -x java` / `pgrep -x goload-quiet`（`-f` 会匹配自己 ssh 命令行,曾致自杀断连,40w 指南 §4）。

### 3.5 收官验收

```bash
# goload 自然退出后,总结块在日志末尾
tail -20 /opt/lucky-cloud/loadtest/logs/load-50w-24h.log
# 关注:总心跳 ≈ 14.4 亿、断开总数、"断开"最后一次变化的时间点
```

达标输出应形如：`conn=500000 在线≥499000 断开≤1000 且 hb 计数 ≈ 1.4e9`。

---

## 4. 本轮 24h 测试记录

| 项 | 值 |
|---|---|
| 开始时间 | **2026-08-08 17:03 UTC**（ramp 500s,约 17:12 满员进入 hold）|
| 预计结束 | 2026-08-09 ~17:12 UTC |
| 配置 | 服务端 V14（§2）+ goload-quiet 30 端口/30s 心跳/86400s hold |
| 起点快照 | 满员 500,000;断开 0;服务端 avail 2.7G / 老年代 93%;压测机 avail ~5.9G(发射前) |
| 结果 | ⏳ **进行中** —— 收官后按 §3.5 验收并回填本表（断开总数 / 心跳总量 / 内存终值 / Full GC 次数 / steal 事件）|

---

## 5. 50w 之后的路（60w+ 才需要的三件事）

1. **独立发压机**：A 机（兼 Nacos/Kafka/Redis/PG 宿主）在 50w 已贴死（si 40%、avail 752M）,60w 它必先死;
2. **Xmx ≥ 3.5g**：老年代 93% 是 3G 堆的红线,同时 `max-connections` 的 preflight 数学要重算;
3. **dedicated CPU 机型**：steal 是爬坡期断开的最大随机源,共享 vCPU 的账已经算到极限了。

生产水位纪律不变：**idle ≥30% + 堆 ≤70% → 这对机器推荐 30~35w 运营**;50w 是极限证明,24h 浸泡是给这个证明补上"可持续"签名。

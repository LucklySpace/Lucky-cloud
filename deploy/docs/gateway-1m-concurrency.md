# im-gateway 单机百万并发调优手册

目标：单台 `im-gateway`（Spring Cloud Gateway / Reactor Netty，WebFlux 响应式）稳定承载 **百万级并发连接**，高吞吐、低资源消耗。

> 核心认识：网关是**响应式事件循环**模型，一个连接≈几 KB 常驻内存 + 1 个文件描述符，天然适合海量连接。百万并发的瓶颈**不在业务代码**，而在四层容量：**文件描述符 / 内核网络栈 / 直接内存(Netty 缓冲) / GC 停顿**。本手册按这四层给出必设项。代码本身已是非阻塞（限流/黑名单走 Reactive Redis，WS 握手在 ignore 名单里零 Redis 开销）。

---

## 0. 架构：HTTP 网关与 WS 网关物理隔离（强烈建议）

`application.yml` 里已有 TODO。两类流量特征相反，**务必拆成两个部署**（同一份 jar，`spring.profiles.include` 切 `web` / `ws`）：

| | HTTP 网关 (`include: web`) | WS 网关 (`include: ws`) |
|---|---|---|
| 连接 | 短连接、高 RPS | 长连接、海量、低频帧 |
| 到上游 | **定长连接池**复用（`application-web.yml`） | **弹性池**，每客户端一条独立上游 WS（`application-ws.yml`）|
| FD 估算 | 连接数 ≈ 活跃请求数 | **≈ 2 × 并发连接**（入站 client + 出站 upstream 各一条）|
| 空闲回收 | `server.netty.idle-timeout: 60s` | **刻意不设 idle-timeout**（会误杀活跃长连接）|

**百万 WS ⇒ WS 网关约需 2M+ 文件描述符**（入站 1M + 出站 1M + 少量 Redis/Nacos）。这是第一硬约束。

---

## 1. 文件描述符（第一硬约束）

```bash
# /etc/security/limits.conf （或 systemd 单元 LimitNOFILE）
*  soft  nofile  2200000
*  hard  nofile  2200000

# 内核级全局上限
sysctl -w fs.file-max=3000000
sysctl -w fs.nr_open=3000000
```

systemd 部署时**必须**在 service 单元里设（limits.conf 对 systemd 拉起的进程不生效）：
```ini
[Service]
LimitNOFILE=2200000
```
启动后自检：`cat /proc/$(pgrep -f im-gateway)/limits | grep "open files"`。

---

## 2. 内核网络栈（sysctl）

```bash
# 接受队列 / 半连接队列：连接风暴时决定「每秒能接多少新连接」。
# Netty 的 SO_BACKLOG 默认取自 somaxconn —— 抬高它即可，无需改代码。
net.core.somaxconn = 65535
net.ipv4.tcp_max_syn_backlog = 65535
net.core.netdev_max_backlog = 65535

# 出站到上游需要大量临时端口（WS 网关每连接一条出站）
net.ipv4.ip_local_port_range = 1024 65535
net.ipv4.tcp_tw_reuse = 1
net.ipv4.tcp_fin_timeout = 15

# TIME_WAIT / 孤儿连接上限（海量连接下必须抬高）
net.ipv4.tcp_max_tw_buckets = 1000000
net.ipv4.tcp_max_orphans = 1000000

# TCP keepalive：更快发现死连接、回收 FD（WS 网关尤其重要）
net.ipv4.tcp_keepalive_time = 300
net.ipv4.tcp_keepalive_intvl = 30
net.ipv4.tcp_keepalive_probes = 3

# TCP 内存池（百万连接的 socket buffer 总量；单位=页(4KB)）。按机器内存调，示例约需 ≥ 数 GB。
net.ipv4.tcp_rmem = 4096 16384 4194304
net.ipv4.tcp_wmem = 4096 16384 4194304
net.ipv4.tcp_mem = 786432 1048576 1572864
```

> 每连接 socket 收发缓冲即使各 4KB，百万连接也是 ~8GB 内核内存。务必按机器规格核算 `tcp_mem`。

---

## 3. JVM / GC（决定停顿与直接内存）

Netty 缓冲走**堆外直接内存**，不是堆。百万连接下 direct memory 是关键，堆反而不必很大。

```bash
JAVA_OPTS="\
  -XX:+UseZGC -XX:+ZGenerational \    # 分代 ZGC：亚毫秒停顿，海量连接不被 GC 卡顿拖垮（JDK21）
  -Xms4g -Xmx4g \                      # 堆无需很大（响应式，几乎无大对象驻留）；固定避免抖动
  -XX:MaxDirectMemorySize=8g \         # ⭐ Netty 池化直接内存上限，按并发×每连接缓冲估算，必须显式设
  -Dio.netty.allocator.type=pooled \   # 池化分配器（默认即池化，显式声明）
  -Dio.netty.leakDetection.level=disabled \  # 生产关闭泄漏检测，省 CPU
  -Dio.netty.recycler.maxCapacityPerThread=0 \  # 可选：极端连接数下关对象池回收器，防 OOM 抖动
  -Dreactor.netty.ioWorkerCount=<核数> \   # 事件循环线程=物理核数即可（默认 2×核，海量连接下 1×更省）
  -Djava.security.egd=file:/dev/urandom"
```

- **direct memory 是最容易 OOM 的一环**：`MaxDirectMemorySize` 不设会默认等于 `-Xmx`，池化缓冲涨上去就 `OutOfDirectMemoryError`。监控 `netty` 的 `usedDirectMemory`。
- ZGC 分代版在 JDK21 是首选；若未用 ZGC，退而 `-XX:+UseG1GC -XX:MaxGCPauseMillis=100`。

---

## 4. Netty / Reactor Netty（本次已在代码/依赖层落地）

- ✅ **原生 epoll 传输**：`pom.xml` 已加 `netty-transport-native-epoll`（linux-x86_64 / aarch_64）。Reactor Netty 检测到即自动用于入站与出站，比 JDK NIO selector 在海量连接下 CPU/内存更省。启动日志确认 `Epoll` transport 生效（非 `Nio`）。
- ✅ **虚拟线程关闭**：响应式网关走事件循环，`spring.threads.virtual.enabled: false`。
- ✅ **入站建连超时**：`server.netty.connection-timeout`（web 20s / ws 30s），回收半开连接、抗 slowloris；WS 网关**不设 idle-timeout**。
- ✅ **上游连接**：HTTP 网关定长池（`max-connections/acquire-timeout/max-idle-time/max-life-time`）；WS 网关**弹性池**（fixed 会把并发 WS 卡死在池上限）。
- ✅ **WS 单帧上限** 64KB，防超大帧打爆直接内存。
- ✅ **Redis 命令超时** 30min→3s，热路径快速失败（BlackListFilter 已 fail-open）。

---

## 5. 代码级增强（本次已落地并通过测试）

1. ✅ **`GatewayLogFilter` 访问日志采样**：新增 `lucky.im.gateway.access-log.enabled`(默认 true) 与
   `access-log.sample-rate`(默认 1.0，行为不变)。高 RPS/连接风暴下把 sample-rate 调到如 `0.01`，
   采样未命中直接返回、**连 IP 解析都省**（IP 解析是该过滤器主要热路径开销）。
2. ✅ **`NettyServerConfig`**：`WebServerFactoryCustomizer` 显式设 `SO_BACKLOG`(默认 65535，可用
   `lucky.im.gateway.netty.so-backlog` 调)、`SO_REUSEADDR`、child `TCP_NODELAY`、`SO_KEEPALIVE`。
   SO_BACKLOG 最终生效值 = min(配置值, 内核 somaxconn)，故 §2 的 sysctl 仍需同步抬高。
3. ✅ **关闭 `discovery.locator`**：路由已在 `gateway-routes-*.yml` 全量显式声明，关闭自动路由既省
   每请求谓词匹配，又消除 `/im-auth/**` 等自动后门路径绕过限流的安全隐患。

---

## 6. 监控与压测

- **必看指标**：进程 FD 数（`/proc/<pid>/fd` 计数）、Netty `usedDirectMemory`、事件循环延迟、GC 停顿、Redis 命令 RT、上游连接池 `acquired/pending`。已暴露 Prometheus（`/actuator/prometheus`）。
- **压测**：用能开百万连接的工具（如多机 `wrk`/`gatling`/自研 Netty 压测客户端，参考 `im-connect` 的 `NettyMaxOnlineTest`/`WsLoadTest`），**分阶段爬坡**观察 FD/direct-memory 拐点，而非一次性打满。
- 单机达不到 100 万时，横向扩网关实例即可线性扩展（无状态；WS 亲和由 `NacosWebsocketClusterChooseRule` 保证 broker 粘性）。

---

## 附：本次改动清单
| 文件 | 改动 |
|---|---|
| `pom.xml` | + `netty-transport-native-epoll`（linux x86_64/aarch64）|
| `application-prod.yml` | 虚拟线程关；Redis 超时 30min→3s；上游 `connect-timeout`；关 `discovery.locator` |
| `application-web.yml` | `server.netty` 建连/空闲超时；上游 **fixed** 连接池 |
| `application-ws.yml` | `server.netty` 建连超时（不设 idle）；上游 **elastic** 池；WS 帧上限 |
| `config/NettyServerConfig.java`（新增） | SO_BACKLOG / SO_REUSEADDR / TCP_NODELAY / SO_KEEPALIVE |
| `log/GatewayLogFilter.java` | 访问日志开关 + 采样率（默认 1.0 不变行为）|
| （本文档） | OS/JVM/内核/容量模型 |

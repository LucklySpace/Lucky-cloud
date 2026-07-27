# im-connect 单机容量压测与验收

本文档记录 `im-connect-springboot` 的容量验证方法和已取得的结果。容量结论只以真实服务、真实协议、真实 Redis 链路的稳态测试为准；进程内模拟测试仅用于发现对象占用和算法退化，不作为单机百万连接证明。

## 结论状态

- 已完成：本机真实 `im-connect-springboot + Redis` 的 10,000、20,000 长连接阶梯测试。
- 已完成：登录、路由写入、10 秒心跳、Redis 路由续期、主动断连和路由清理全链路验证。
- 已完成：20,000 连接稳态在线，握手失败 0、意外断开 0、心跳批处理失败 0、断连后测试路由残留 0。
- 已调整：连接数不再写入 Nacos metadata；Nacos 只承担服务发现和稳定实例元数据。
- 未完成：Linux 目标生产机上的 1,000,000 真实连接验收。因此当前不能把“单机百万”标记为已达成。

## 2026-07-24 dev 服务器直部署验证

目标机器：`66.42.60.74`，直接 systemd 部署，不使用 Docker。`im-connect` 监听 19000、19001、19002 三个 TCP/Protobuf 端口，JVM 以 2G heap、1G direct memory 作为当前 dev 压测基线。

本轮重点修正连接数统计链路：

- `im-connect` 不再周期性把 `connection/connections/nodeConnections/onlineUsers/heartbeatTracked` 等动态指标写入 Nacos。
- Nacos 注册只保留 `netty`、`protocol` 等稳定服务发现元数据。
- `im-system` 运维监控仍从 Nacos 获取服务和节点列表，但 `im-connect` 连接数改为短缓存读取节点本机 `/health`，默认超时 500ms、缓存 2s。
- 管理页刷新不会触发高频 Nacos metadata 更新，也不会把连接数这种高频指标压到注册中心上。

直部署验证：

| 项目 | 结果 |
|---|---|
| systemd 状态 | `active` |
| 监听端口 | 19000、19001、19002 |
| `/health` | 三个端口均返回 `UP` |
| 连接关闭收敛 | 压测结束后三个端口 `connections=0` |
| Nacos 连接数发布器 | 新进程未启动 |

500 连接冒烟：

| 目标连接 | 建连成功 | 握手成功 | 稳态在线 | 握手失败 | 意外断开 | 结果 |
|---:|---:|---:|---:|---:|---:|---|
| 500 | 500 | 500 | 500 | 0 | 0 | 通过 |

1,000 / 2,000 连接阶梯：

| 目标连接 | TCP 成功 | TCP 失败 | 握手成功 | 稳态在线 | 意外断开 | 结果 |
|---:|---:|---:|---:|---:|---:|---|
| 1,000 | 1,000 | 0 | 1,000 | 1,000 | 0 | 通过 |
| 2,000 | 2,000 | 0 | 2,000 | 2,000 | 0 | 通过 |

10,000 连接阶梯没有通过，当前不能把 dev 单机标记为 1 万连接可用：

| 参数 | TCP 成功 | TCP 失败 | 握手成功 | 稳态在线 | 意外断开 | 主要失败原因 |
|---|---:|---:|---:|---:|---:|---|
| `connectConcurrency=2000`, `connectTimeoutMs=10000` | 4,936 | 5,064 | 4,936 | 4,936 | 0 | TCP connect timeout |
| `connectConcurrency=500`, `connectTimeoutMs=10000` | 4,951 | 5,049 | 4,951 | 4,951 | 0 | TCP connect timeout |
| `connectConcurrency=500`, `connectTimeoutMs=30000` | 5,937 | 4,063 | 5,937 | 1,113 | 4,824 | TCP connect timeout；长建连期间早期连接掉线 |

失败连接在 19000、19001、19002 三个端口上分布均匀。服务端压测后仍为 `active`，连接数、心跳跟踪和文件描述符均能回落；`ListenOverflows`、`ListenDrops`、`TCPReqQFullDrop` 均为 0，`rejectedConnections` 为 0。这说明失败不属于业务鉴权、握手或容量保护拒绝，而是当前压测拓扑下 TCP 建连路径不足。

本轮也修正了压测工具自身问题：原实现按 `b.connect(...).sync()` 串行建连，跨公网测试会把时间耗在单连接 RTT 上。现在改为批量并发建连，并支持 `--connectConcurrency`、`--connectTimeoutMs` 观测不同建连策略。

当前结论：这台 dev 机器在“本地 Mac 单压测源跨公网直连”条件下，可靠通过 2,000 连接，10,000 连接未通过。要验证服务端真实 10k/20k/更高连接上限，需要使用同地域独立压测机、多源 IP 或服务端内网压测，避免单客户端公网链路/NAT/运营商路径成为瓶颈。

当前发现的旁支问题：`im-connect` 仍会进行 Nacos 服务发现注册，但 dev Nacos 的 gRPC 端口 `139.180.139.212:9848` 曾出现拒绝连接。这个问题与连接数统计解耦无关，但会影响服务注册稳定性，需要在中间件服务器上确认 Nacos 9848 端口绑定、容器/进程监听和安全组。

## 2026-07-15 本机真实链路结果

测试环境：Apple Silicon macOS 26.5，JDK 26.0.1；服务 JVM 参数为 `-Xms2g -Xmx2g -XX:MaxDirectMemorySize=1g`。客户端与服务端同机运行，连接均匀分散到 19000、19001、19002 三个 TCP/Protobuf 端口；Redis 为本机 Docker 服务。

| 阶梯 | 建连窗口 | 稳态时间 | 心跳周期 | TCP 成功 | 握手成功 | 稳态在线 | 握手失败 | 意外断开 | Redis 续期失败批次 | 结果 |
|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---|
| 10,000（修复前） | 20s | 30s | 10s | 10,000 | 10,000 | 10,000 | 0 | 0 | 12,066 | 连接通过，续期实现不合格 |
| 10,000（修复后） | 20s | 30s | 10s | 10,000 | 10,000 | 10,000 | 0 | 0 | 0 | 通过 |
| 20,000（修复后） | 40s | 30s | 10s | 20,000 | 20,000 | 20,000 | 0 | 0 | 0 | 通过 |

20,000 档实测总耗时 89.544 秒，建连阶段 59.356 秒。稳态采样时心跳续期队列仅出现 11 条瞬时积压，拒绝数为 0；测试结束后队列归零。按测试用户前缀扫描 Redis，路由键残留为 0。

> 本机客户端和服务端共享 CPU、内存、网卡与源端口，因此该结果是回归基线，不是生产容量上限。

## 本轮暴露并修复的问题

原心跳批处理线程在拿到第一条任务后立即 `drainTo`。心跳均匀到达时，队列通常没有可立即提取的后续任务，导致“一条心跳一次 pipeline”。10,000 连接虽然保持在线，但断连时累计出现 12,066 个失败批次。

修复后，从第一条任务开始保留完整聚合窗口，持续收集到批次满或窗口到期，再执行一次 Redis pipeline。相同 10,000 连接场景下失败批次从 12,066 降为 0，随后 20,000 档仍为 0。新增自动化测试专门覆盖“均匀到达的 100 条心跳只产生一次 pipeline”，防止退化回归。

压测后的优雅停机还发现 Spring 会先停止 Redis，再关闭最后一批 Channel。现通过高优先级 `SmartLifecycle` 明确执行“停止接入 → 刷完心跳批次 → 等待路由清理 → 停止基础设施”的顺序，避免停机时制造僵尸路由。

## 可复现命令

启动真实服务：

```bash
mvn -q -P local -f im-connect/im-connect-springboot/pom.xml spring-boot:run \
  '-Dspring-boot.run.arguments=--server.port=18084' \
  '-Dspring-boot.run.jvmArguments=-Xms2g -Xmx2g -XX:MaxDirectMemorySize=1g'
```

10,000 连接阶梯：

```bash
./im-connect/scripts/ws_pressure_test.sh \
  --host=127.0.0.1 --port=19000 --ports=3 --protocol=proto \
  --connections=10000 --rampSeconds=20 --holdSeconds=30 \
  --heartbeatIntervalMs=10000 --ioThreads=12 \
  --userPrefix=lt10k-v2- --strict=true \
  --minHandshakeSuccessRate=0.999 --maxUnexpectedDisconnectRate=0.001
```

20,000 连接阶梯：

```bash
./im-connect/scripts/ws_pressure_test.sh \
  --host=127.0.0.1 --port=19000 --ports=3 --protocol=proto \
  --connections=20000 --rampSeconds=40 --holdSeconds=30 \
  --heartbeatIntervalMs=10000 --ioThreads=16 \
  --userPrefix=lt20k-v2- --strict=true \
  --minHandshakeSuccessRate=0.999 --maxUnexpectedDisconnectRate=0.001
```

压测期间和结束后检查服务指标：

```bash
curl -sS http://127.0.0.1:19000/health
```

必须重点关注：

- `nodeConnections`：本节点业务连接数。
- `heartbeatTracked`：心跳时间轮跟踪数，应与业务连接数接近。
- `heartbeatRefreshQueue`：续期队列，不应持续增长。
- `heartbeatRefreshRejected`：必须为 0。
- `heartbeatRefreshFailedBatches`：必须为 0。
- `rejectedConnections`：容量保护拒绝数；未达到配置上限时必须为 0。

## 单机百万正式验收条件

百万连接测试必须使用 Linux 目标规格机器和至少一台独立压测机。单台压测机受源端口上限约束，通常需要多个源 IP 或多台客户端。服务端必须先完成如下基线：

```bash
ulimit -n 2200000
sysctl -w fs.file-max=4000000
sysctl -w net.core.somaxconn=65535
sysctl -w net.ipv4.ip_local_port_range='1024 65535'
```

生产参数应以 `application-prod.yml` 为基线，并按物理内存调整 JVM heap、direct memory、Netty worker 数和 Redis 连接能力。不要在未经测量时照搬某个堆大小；一百万连接的 native/direct memory、socket buffer 和 Channel 对象往往比 Java heap 更早成为约束。

建议依次执行 50k、100k、200k、400k、600k、800k、1,000k 阶梯。每档至少稳态 30 分钟，百万档至少稳态 2 小时，并执行一次 10% 客户端集中重连和一次 Redis 30 秒故障注入。

正式通过标准：

- 握手成功率 `>= 99.9%`。
- 非预期断开率 `<= 0.1%`。
- 稳态在线连接 `>= 1,000,000`，且不存在持续下降。
- 心跳续期拒绝和失败批次为 0，队列不存在持续增长。
- EventLoop 不执行同步 Redis/RabbitMQ I/O；无持续 Full GC。
- CPU、heap、direct memory、文件描述符均至少保留 20% 余量。
- 断连后本地 Channel、心跳跟踪和 Redis 路由都能收敛清零。
- 重连风暴期间服务不崩溃，恢复后指标回到稳态。

## 回归测试

```bash
mvn -q -pl im-connect/im-connect-springboot -am test -DskipITs
```

每次修改连接注册、心跳、Redis 路由、Channel 清理、Netty pipeline 或线程池配置后，都必须运行完整回归和至少 10,000 真实连接快速阶梯。

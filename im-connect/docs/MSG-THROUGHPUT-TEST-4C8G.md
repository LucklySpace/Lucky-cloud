# im-connect 上行消息吞吐压测报告（66 服务器）

- 日期：2026-08-18 22:40 ~ 23:40（+08:00）
- 服务端：B 机 66.42.60.74（Vultr 4C7.8G，VPC 10.40.96.3），im-connect Spring Boot 版（PID 838028，Xmx1536m→压测 override Xmx3g），proto 协议，压测期 10 端口 19000-19009
- 压测机：A 机 139.180.139.212（Vultr 4C7.8G，VPC 10.40.96.4），msglord（Go 自研客户端）+ Kafka/Redis 容器宿主
- 链路：客户端 WS(proto) → im-connect(Netty) → Jackson 序列化 → Kafka im.message.upstream(64 分区, publishConfirmed) → ACK_RESP(301) 回执
- 前置：im-connect 已切压测 override（Kafka/Nacos/Redis 全走 VPC 内网 10.40.96.4，防风控），测后已恢复生产配置（公网依赖 + 3 端口）

## 测量口径（三重验证）
1. 客户端发送条数/秒（msglord 计数）
2. 客户端收到 ACK_RESP(301) 速率 = 服务端完整处理速率（Netty→Kafka 确认→回执）
3. Kafka im.message.upstream 各分区 offset 增量（服务端实际落盘速率，权威口径）

每档：建连 ramp + hold 稳态；档间 B 机 load/内存采样。

## 结果总表

| 档位 | 请求目标 | 客户端实际发送 | ACK | ACK率 | FAILED(304) | 延迟p50 | 延迟p99 | B机load | Kafka落盘=ACK |
|---|---|---|---|---|---|---|---|---|---|
| 100连接(冒烟) | 4k/s | 4k/s | 240,207/240,207 | 100% | 0 | 7ms | 43ms | ~2 | 240,207 ✓ |
| 250连接 | 10k/s | 10k/s | 1,050,904/1,050,904 | 100% | 0 | 19ms | 124ms | ~19 | ✓ |
| 500连接 | 20k/s | 20k/s | 2,104,322/2,104,322 | 100% | 0 | 166ms | 200ms+ | ~22 | ✓ |
| 1000连接 | 40k/s | 24.8k/s* | 18.2k/s | 73.6% | 1.62% | 200ms+ | 200ms+ | ~22 | 部分落盘ACK被背压丢弃 |
| 2000连接 | 80k/s | 28k/s* | 11.4k/s | 40.6% | 1.34% | 200ms+ | 200ms+ | ~23 | — |

*客户端实际发送 < 目标：服务端消化慢 → TCP 写缓冲背压 → 客户端 Write 阻塞自然限速（非客户端能力不足）。

## 核心结论

**B 机（4 核 7.8G，且同时运行 im-business/gateway/database/leaf 等 5 个服务）上行消息处理能力：**

1. **稳定服务上限 ≈ 20,000 条/s**：100% ACK（Kafka 全量落盘）、0 失败，延迟 p50 64-166ms（20k/s 时已临界）
2. **硬上限 ≈ 23,000-25,000 条/s**：超过后 ACK 率断崖（73%→40%）、延迟顶格 200ms+、FAILED(304) 出现
3. **瓶颈定位：B 机 CPU**（load 持续 20+，4 核 ≈ 5 倍过载）与内存（峰值 7.5G/7.9G，可用最低 ~400M，JVM Xmx3g + 其他服务）
4. **非瓶颈**：Kafka（A 机，20k/s 落盘轻松，producer 无失败）、客户端（batch 模式发送能力 ≥80k/s）、频控（40/s/连接聚合 20k/s 未触发，FAILED 来源是过载时 Kafka 发布超时）
5. 每连接 40 条/s 频控限制下，聚合吞吐 = 连接数 × 40。20k/s 需 500 连接

## 调优方向（如需提升上限）
- **加核**：8 核预期 40-50k/s（CPU 线性瓶颈）；16 核预期 80-100k/s
- **减负**：B 机同跑 5 个其他服务，im-connect 独占或迁移其他服务可 +30-50%
- **内存**：Xmx3g 峰值仍可用紧张，8C16G 规格 + Xmx4-6g
- **Kafka 内网化**：压测已证明 VPC 内网链路（10.40.96.4:9092）吞吐无损耗，生产可考虑内网依赖（防风控 + 更低延迟）

# 消息链路调优实验（2026-08-18 第二轮，严谨验证）

## 瓶颈画像（压测 20k/s 时全进程 CPU）
- im-connect: 152-209%（Netty worker×8 ≈185% 最大头，inbound 分片×4 ≈68%，kafka-producer ≈23%，**GC≈0 非瓶颈**）
- im-message: 100-154%（**Kafka 消费端涓流空转**——producer linger=0 时消息逐条到达）
- 其他 6 服务各 ~9%；内核态 sy+si 28-33%
- 4 核全忙（id 0-4.5%），load 20+ 根因 = im-connect + im-message 双 1.5 核 + 内核 1 核 + 其他服务

## 实验矩阵（每项独立压测验证 500 连接 20k/s）

| 实验 | 变更 | ACK率 | 延迟p50 | im-connect CPU | im-message CPU | 结论 |
|---|---|---|---|---|---|---|
| 基线 | 生产默认(linger=0) | 100% | 98-130ms | 150-163% | 127-175% | 参照 |
| **A** | **producer linger=10ms+batch=32KB** | 99.98% | 101-153ms | 153-159% | **6%** | **✅ 采纳：im-message CPU -90%+，延迟持平** |
| B | A + work-thread 8→4 | 100% | 141ms | 144% | 6% | ❌ 回滚：CPU -7% 但延迟 +40%（worker 排队） |
| D | A 配置下 750 连接 30k/s 目标 | 89.5% | 200ms+ | — | — | 上限提升：同量级 22-25k/s 请求 ACK 73.6%→89.5% |

## 调优结论（已真实压测验证）
1. **Kafka producer 批量（linger=10ms/batch=32KB）是本链路最高性价比调优**：消息成批到达，im-message 消费端不再涓流空转，CPU 1.5 核 → 0.06 核（-90%+）；im-connect 与端到端延迟基本不变（p50 101-153ms 持平基线）；生产同样适用（生产也是 linger=0）
2. **work-thread 保持 8**（4 核上 4 线程虽省切换但 worker 排队延迟恶化）
3. **GC 无需调**（G1 正常，压测时 GC 线程 ≈0）
4. **剩余硬瓶颈 = im-connect 自身 CPU**（Netty worker 帧解码 + 分片 Jackson/Kafka send + 内核 syscall 30%），单消息成本 ~77μs，4 核共享环境下稳定上限 ~20k/s、峰值 23-25k/s；突破需加核或减服务

## 生产采纳建议
- 将 `SPRING_KAFKA_PRODUCER_LINGER_MS=10`、`SPRING_KAFKA_PRODUCER_BATCH_SIZE=32768` 写入生产 compose（im-connect 与 im-message 双侧受益）
- 其余保持现状（work-thread 8、G1、Xmx1536m 生产值）

## 压测工具链沉淀
- `im-connect/msglord/`（Go，纯标准库）：ws+proto 压测客户端
  - 连接/注册/心跳复用 goload 逻辑；新增消息发送（SINGLE_MESSAGE code=1000）+ ACK(301)/FAILED(304) 统计 + 延迟采样直方图
  - `--batch-size N`：每 tick 拼 N 个完整 WS 帧单次 Write（发送能力 10 倍提升）；批量必须拼独立帧，payload 拼接会被服务端当 1 条消息
  - 已踩坑并修复：①并发写帧交错（单次 Write）②裸 payload 当 WS 帧（fragmented control frame）③payload 拼接批量（ACK=发送/N）④ACK code 是 301 非 300
- 服务器上：`/opt/lucky-cloud/loadtest/msglord`（A 机）、`msgtest-levels.sh`（分档脚本）、`/tmp/msglord-level-*.log`（各档日志）、B 机 `/tmp/tcpdump-*.log`

## 环境恢复
- im-connect 已恢复生产 compose（公网依赖 139.180.139.212:9092、3 端口 19000-19002、Xmx1536m、proto）
- 压测 override 保留在 `/opt/lucky-cloud/apps/im-connect-loadtest.override.yml`（备份 `.bak-msgtest`），下次压测直接复用（proto 版）
- A 机残留：msglord 二进制 + 压测日志（保留供复查）

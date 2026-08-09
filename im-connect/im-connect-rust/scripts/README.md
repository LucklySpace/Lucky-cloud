# im-connect-rust 一致性测试

保证 im-connect-rust 与 **im-connect-springboot** 功能一致的两层测试。

## 1. 跨语言分区一致性（单测，无需外部依赖）

会话保序的分片/分区必须与 springboot 逐值一致，否则同一会话跨 rust/springboot 节点会落到不同 Kafka
分区、破坏顺序。`src/upstream.rs` 的单测用 **真实 Java `String.hashCode` + 真实 Kafka
`Utils.murmur2` + 真实 `ConversationKeyResolver`/`SessionPartitionResolver`** 生成的 golden 值锁定：

```bash
cargo test upstream          # java_string_hash / murmur2 / resolve_shard / 端到端分区 全部对齐 golden
```

golden 值由 `gen_shard_golden.java` 生成（改分片逻辑后重跑刷新）：

```bash
JH=$(/usr/libexec/java_home -v 21)
CP=~/.m2/repository/org/apache/kafka/kafka-clients/3.9.1/kafka-clients-3.9.1.jar
CP=$CP:$(find ~/.m2 -name 'slf4j-api-*.jar' | head -1)
CORE=../../../im-framework/im-starter-core/src/main/java/com/xy/lucky/core/shard
$JH/bin/javac -cp "$CP" -d /tmp/jr $CORE/ConversationKeyResolver.java $CORE/SessionPartitionResolver.java gen_shard_golden.java
$JH/bin/java -cp "$CP:/tmp/jr" GenShardGolden      # 输出粘进 upstream.rs 的 golden 断言
```

## 2. 行为一致性集成测试（对运行中的服务）

`parity_test.py` 覆盖连接生命周期 / 下行投递 / 上行转发 / 安全负例共 17 例，
纯标准库（手写 WS + HS256 JWT + protobuf 编解码）。

前置（本地）：Redis(:6379 密码 lucky) / Kafka(:9092) / 服务实例，Docker 容器
`lucky-cloud-kafka`、`lucky-cloud-redis`。

```bash
cargo build --release
./target/release/im-connect-rust \
  --redis-url 'redis://:lucky@127.0.0.1:6379/' --kafka-bootstrap '127.0.0.1:9092' \
  --ports 19000 --device-change-notify-enabled false --nacos-server-addr 'disabled:0' \
  --upstream-partition-count 64 &
python3 scripts/parity_test.py     # 期望 17/17 通过
```

覆盖点：握手 JWT（合法/篡改/错密钥/过期）、/health、心跳 pong、注册写 Redis 路由、登出清理、
设备顶替下线、多端共存、下行全通道/按槽推/离线跳过 + data 各类型还原、上行 enrich(fromId 防伪造)/
ACK_RESP/未注册忽略。

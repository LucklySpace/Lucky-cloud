# 基础设施集群部署（deploy/cluster）

单机基础设施在 `deploy/docker/docker-compose.yml`（开发默认）；本目录是各组件的**集群形态**，
按组件独立成套（compose + 配置 + `.env.example` + `smoke.sh` 冒烟脚本），可单独启用、与单机版**二选一**。
所有宿主机端口默认避开单机版端口（可共存做迁移演练），默认只绑 `127.0.0.1`。

```
cluster/
├── postgres/    1 主 + 1 从（异步流复制，复制槽防 WAL 回收）
├── redis/       1 主 + 2 从 + 3 哨兵（quorum=2；可选 HAProxy 单端点）
├── kafka/       3 节点 KRaft（RF=3 / min.insync=2）
└── rabbitmq/    3 节点集群（classic_config 对等发现，pause_minority）
```

每套的用法一致：

```bash
cd deploy/cluster/<组件>
cp .env.example .env        # 改密码/端口
docker compose -f docker-compose.<组件>-cluster.yml --env-file .env up -d
./smoke.sh                  # 冒烟验证（redis 另有 ./smoke.sh --failover 切换演练）
```

## 应用侧接线（对应 nacos prod 配置的环境变量）

| 组件 | 应用侧变量 | 集群指向 | 说明 |
| --- | --- | --- | --- |
| PostgreSQL | `DB_HOST` / `DB_PORT` | 主库 `127.0.0.1:15432` | 写走主库；从库（15433）只读，供读扩展/备份/故障提升 |
| Redis | `REDIS_HOST` / `REDIS_PORT` | HAProxy `127.0.0.1:16379`（`--profile endpoint`） | 零应用改动的接法；或改用哨兵原生接法（见下） |
| Kafka | `KAFKA_BOOTSTRAP_SERVERS` | `127.0.0.1:19092,127.0.0.1:19192,127.0.0.1:19292` | 逗号列表天然多节点，无需 LB |
| RabbitMQ | `RABBITMQ_HOST` / `RABBITMQ_PORT` | 任一节点（15672/15673/15674）或前置 LB | Spring 亦可用 `spring.rabbitmq.addresses` 三地址列表 |

### Redis 哨兵原生接法（可替代 HAProxy）

应用配置改为（Lettuce / Redisson 均支持）：

```yaml
spring:
  data:
    redis:
      sentinel:
        master: mymaster
        nodes: 127.0.0.1:26379,127.0.0.1:26380,127.0.0.1:26381
      password: ${REDIS_PASSWORD}
```

> 注意：全项目现有 nacos 配置都是 `host:` 单端点写法，改哨兵接法要动每个服务的
> nacos yml；HAProxy 端点方案不动应用、代价是多一跳与一个组件。

## 语义边界（如实说明，勿高估）

- **PostgreSQL**：异步复制——主库确认不等从库，故障切换存在丢尾部事务的窗口；
  提升从库是**手动**操作（`pg_ctl promote`），未内置自动 failover（那需要 Patroni/repmgr 级方案）。
- **Redis**：哨兵自动切换约 5–15s（`down-after` 5s + 选举），窗口内写请求失败，
  切换瞬间可能丢最近写入（异步复制固有）。
- **Kafka**：`min.insync=2` + RF=3，单 broker 宕机不停服不丢已确认消息；
  controller 与 broker 合并部署，节点数固定 3（扩容需改 voters 与滚动重启）。
- **RabbitMQ**：集群提供连接 HA 与元数据同步；**classic 队列内容不跨节点复制**
  （本项目代码声明的均为 classic），内容级 HA 需应用侧声明 quorum 队列。
  connect 的下行队列本就是 autoDelete/exclusive 瞬态队列，不受影响。

## 监控

`deploy/monitoring` 的 Prometheus 抓取目标在 `prometheus/targets/infra-exporters.json`，
集群实例就位后把各节点 exporter 地址补进去即可（postgres_exporter / redis_exporter /
kafka_exporter / rabbitmq 自带 prometheus 插件）。

# Lucky Sharding Starter

集成 ShardingSphere JDBC，并通过标准 SPI 提供 `LUCKY_MODULO` 算法。算法不假设
`ds_0`、`table_0` 等固定命名，而是先稳定排序可用目标，再按分片键选择目标；范围查询广播到全部目标。

```yaml
rules:
  - !SHARDING
    shardingAlgorithms:
      message-modulo:
        type: LUCKY_MODULO
        props:
          salt: "message:"
```

数据源、逻辑表、actual-data-nodes 等仍由 ShardingSphere 官方 YAML/JDBC 配置维护，starter 不复制配置模型。

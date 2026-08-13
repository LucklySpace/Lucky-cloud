# Lucky Distributed Transaction Starter

基于 Spring Cloud Alibaba Seata，保留 `seata.*` 作为唯一连接与事务配置源。除原生
`@GlobalTransactional` 外，模块提供 `DistributedTransactionExecutor`，用于消息处理器、
动态任务等不适合注解代理的边界；检测到已有 XID 时直接加入当前全局事务。

```yaml
seata:
  enabled: true
lucky:
  im:
    transaction:
      timeout: 60s
      name-prefix: lucky-im
```

模块本身不会开启任何业务事务；只有显式使用注解或 executor 才会创建全局事务。

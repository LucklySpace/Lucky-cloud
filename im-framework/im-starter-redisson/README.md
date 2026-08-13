# Lucky Redisson Starter

本模块建立在 `im-starter-redis` 之上，只增加 Redisson 分布式锁与分布式对象能力，
不维护第二套 Redis 连接参数。业务模块需要 Redisson 时只引入本 Starter，无需重复声明
`im-starter-redis`。

普通单机、哨兵和集群连接统一使用 Spring Boot 的标准配置：

```yaml
spring:
  data:
    redis:
      host: 127.0.0.1
      port: 6379
      password: ${REDIS_PASSWORD}
      database: 0
      connect-timeout: 2s
      timeout: 3s
```

普通 `requirepass` 模式不要配置 `username`；只有 Redis ACL 确实启用了命名用户时，
才配置 `spring.data.redis.username`。

Redisson 会直接读取同一个 `DataRedisConnectionDetails`，因此 Lettuce/Spring Data Redis 与
`RedissonClient` 的地址、ACL 用户名、密码、TLS、哨兵及集群配置保持一致。

项目禁止使用独立 Redisson YAML 覆盖连接凭证。连接池等高级参数如确有需要，应通过
`RedissonAutoConfigurationCustomizer` 调整，并且不得修改地址、用户名和密码。

不要使用 `spring.data.redis.redisson.address`。该属性不属于 Redisson Spring Boot Starter
配置模型，会被忽略，并造成看似配置了 Redisson、实际仍从另一处读取认证信息的错觉。

## `WRONGPASS` 排查

`RedisWrongPasswordException` 说明 Redis 地址可达，但服务端拒绝了当前用户名或密码。依次核对：

1. 实际生效的 Spring Profile 与 Nacos Data ID；
2. 容器环境变量、启动参数是否覆盖了 `spring.data.redis.username/password`；
3. Redis 6+ ACL 场景是否同时提供了正确用户名；
4. 配置更新后是否重启了仍持有旧连接参数的进程。

日志和诊断输出不得打印 Redis 密码。

# Lucky Resilience4j Starter

为第三方出口调用提供统一的 Resilience4j `CircuitBreaker` 与信号量 `Bulkhead`。

- 一个逻辑通道一个稳定名称，例如 `sms-aliyun`、`push-fcm`；禁止把用户、手机号或设备 ID 放入名称。
- 不提供隐式 Retry/TimeLimiter。写操作由客户端超时约束，跨进程重试交给 Outbox 或任务表。
- Resilience4j/Micrometer 指标由官方自动配置暴露；服务需要自行引入 Actuator 和监控 registry。
- 实例参数使用官方 `resilience4j.circuitbreaker`、`resilience4j.bulkhead` 配置，不另造配置协议。

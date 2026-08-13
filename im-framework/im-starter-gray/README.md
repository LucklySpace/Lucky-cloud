# Lucky Gray Starter

提供可独立启用的 Spring Cloud Gateway 灰度命中与 LoadBalancer 实例隔离能力。默认关闭，
不会扫描业务包，也不会在未启用时注册过滤器。

```yaml
lucky:
  im:
    gray:
      enabled: true
      version: canary-2026-08
      percentage: 10
      user-whitelist: ["10001"]
      metadata-key: gray-version
      fallback-to-stable: true
```

请求在网关按显式头、用户白名单、稳定百分比依次命中；LoadBalancer 根据服务发现元数据
`gray-version` 隔离实例。找不到目标泳道时默认回退稳定实例，且稳定请求不会误入灰度实例。

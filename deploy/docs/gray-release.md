# Lucky Cloud · 灰度 / 金丝雀发布手册

> 端到端泳道:给一次请求打「灰度标签」,标签贯穿 **HTTP → 网关负载均衡 → 下游服务 → 多跳 Dubbo RPC**,
> 灰度流量始终落到灰度实例;**无灰度实例时自动回退稳定版**,灰度永不打断服务。
> 默认全关 / 标签为空 —— 不部署灰度实例时零行为变化。

---

## 一图看懂

```
                     ┌───────────────── 命中判定(规则:显式头/白名单/比例)
客户端 ── HTTP ──► im-gateway
                     │  命中 → 注入下游头 X-Gray-Tag: gray
                     ▼
              GrayServiceInstanceListSupplier(按 Nacos 元数据 gray-version 筛实例)
                     │  灰度请求→灰度实例(缺则回退稳定);稳定请求→只稳定实例
        ┌────────────┴───────────────┐
        ▼                            ▼
  im-message(稳定)            im-message-gray(灰度, gray-version=gray)
        │  服务间 Dubbo 调用 ───────────────────────────────┐
        ▼                                                  ▼
  GrayTagRoutingFilter(ClusterFilter):MDC.grayTag → invocation dubbo.tag=gray
        │  Dubbo 内建 TagStateRouter 静态标签路由(无匹配自动 failover 无标签 provider)
        ▼
  im-business(稳定) / im-business-gray(灰度, dubbo.tag=gray)
```

**标签怎么一路透传**:入口 `TraceIdFilter` 读 `X-Gray-Tag` 头 → MDC `grayTag`;跨 Dubbo 由 `TraceContextFilter`
随 attachment 透传并在 provider 侧回填 MDC;每次对外 Dubbo 调用由 `GrayTagRoutingFilter` 据 MDC 重新打 `dubbo.tag`。
故多跳 RPC 每一跳都能保持在同一泳道。

---

## 落地清单(代码位置)

| 层 | 职责 | 文件 |
|---|---|---|
| 网关判定 | 据规则命中并注入 `X-Gray-Tag` | [`GrayGlobalFilter`](../../im-gateway/src/main/java/com/xy/lucky/gateway/gray/GrayGlobalFilter.java) · [`GrayProperties`](../../im-gateway/src/main/java/com/xy/lucky/gateway/gray/GrayProperties.java) |
| 网关选实例 | 按 `gray-version` 元数据筛实例、缺则回退 | [`GrayServiceInstanceListSupplier`](../../im-gateway/src/main/java/com/xy/lucky/gateway/lb/GrayServiceInstanceListSupplier.java) · [`GrayLoadBalancerConfig`](../../im-gateway/src/main/java/com/xy/lucky/gateway/lb/GrayLoadBalancerConfig.java) |
| 上下文透传 | `X-Gray-Tag` → MDC `grayTag` → 跨 RPC | [`TraceIdFilter`](../../im-framework/im-starter-logging/src/main/java/com/xy/lucky/logging/trace/TraceIdFilter.java) · [`TraceContextFilter`](../../im-framework/im-starter-dubbo/src/main/java/com/xy/lucky/framework/dubbo/trace/TraceContextFilter.java) |
| RPC 标签路由(消费端) | MDC `grayTag` → Dubbo `dubbo.tag` | [`GrayTagRoutingFilter`](../../im-framework/im-starter-dubbo/src/main/java/com/xy/lucky/framework/dubbo/gray/GrayTagRoutingFilter.java) |
| 实例打标(HTTP) | Nacos `metadata.gray-version` | 各服务 `application.yml`(env `LUCKY_GRAY_VERSION` 驱动,默认空) |
| 实例打标(provider) | ProviderConfig `dubbo.tag` 参数 | [`GrayProviderTagBeanPostProcessor`](../../im-framework/im-starter-dubbo/src/main/java/com/xy/lucky/framework/dubbo/gray/GrayProviderTagBeanPostProcessor.java)(同 env 驱动) |
| 部署 | 金丝雀 overlay | [`docker-compose.gray.yml`](../docker/apps/docker-compose.gray.yml) |

**为什么零 Nacos 规则也能路由**:Dubbo 的 `TagStateRouter` 即便没有任何动态 tag 规则,也会执行「静态标签组」——
请求带 `dubbo.tag` → 只选 provider URL 参数 `dubbo.tag` 相同的实例,无匹配且未强制时 failover 到无标签(稳定)provider。
这正是金丝雀语义,开箱即用。

---

## 命中规则(网关配置 `lucky.im.gray.*`)

托管到 Nacos 配置(`im-gateway-${profile}.yml`)以便改比例热更、无需重启。默认见
[`application-web.yml`](../../im-gateway/src/main/resources/application-web.yml)。

```yaml
lucky:
  im:
    gray:
      enabled: true          # 总开关
      version: gray          # 灰度批次标签,须与灰度实例 LUCKY_GRAY_VERSION 一致
      gray-header: X-Gray    # 显式定向:带此头(非 false/0/no/off)即进灰度,供 QA/内测
      uid-whitelist:         # 白名单 uid 进灰度(内部员工/种子用户)
        - "10001"
        - "10002"
      percentage: 5          # 按 uid 哈希放量 5%(逐步调大即渐进放量)
```

命中优先级:**显式头 → 白名单 → 比例**。匿名请求(无 uid,如登录接口)只认显式头,不参与白名单/比例,恒走稳定版。
显式头可指定泳道:`X-Gray: true` 用当前 `version`;`X-Gray: v2` 直接进 `v2` 泳道(需有 `gray-version=v2` 的实例)。

**uid 来源(含长连接)**:HTTP 路由取网关认证注入的 `X-User-Id`;而 im-connect/im-live 的 `/im`、`/live` 鉴权下沉到
Netty 握手、在网关鉴权白名单内(无 `X-User-Id` 头),故网关改从 WS 握手的查询参数 `?uid=xxx`(`lucky.im.gray.uid-param`)
取 uid —— 白名单/比例灰度对 WebSocket 长连接同样生效,灰度用户的连接被路由到灰度 im-connect/im-live 实例。

---

## 操作流程

### 1. 部署金丝雀
```bash
# 新版本 jar 放到与稳定版物理隔离的目录(overlay 挂载 apps-gray/)
mkdir -p /opt/lucky-cloud/apps-gray/im-message
cp target/im-message.jar /opt/lucky-cloud/apps-gray/im-message/app.jar

docker compose -f /opt/lucky-cloud/apps/docker-compose.gray.yml -p lucky-cloud-gray up -d
```
金丝雀以 `LUCKY_GRAY_VERSION=gray` 注册,`enabled` 仍为 false 时**不接任何流量**(先在 Nacos 里看到实例、健康检查通过即可)。

### 2. 冒烟(只放 QA 自己)
Nacos 里网关配置 `lucky.im.gray.enabled: true`(其余规则留空)。QA 请求带头 `X-Gray: true` 验证新版本;
线上真实用户无此头,全部走稳定版,零影响。

### 3. 渐进放量
调大 `percentage`(或加白名单),Nacos 保存即热更(网关约秒级重绑定):
```
percentage: 5   →   20   →   50   →   100
```
观察金丝雀实例的错误率 / P99 / 业务指标(Grafana),异常随时回退。

### 4. 提升为稳定(转正)
把新版本 jar 部署到稳定容器并滚动重启(`docker-compose.apps.yml`),稳定版即变为新版本;
随后下线金丝雀(见回滚),并把 `percentage` 归 0 / `enabled` 关。

### 5. 回滚(任意时刻)
```bash
# 立即停止导流 —— 二选一
#  a) Nacos 改 lucky.im.gray.enabled: false(或 percentage: 0)
#  b) 直接下线金丝雀容器
docker compose -f /opt/lucky-cloud/apps/docker-compose.gray.yml -p lucky-cloud-gray down
```
下线灰度实例后,即使仍有灰度请求命中,Dubbo/网关也会**自动回退稳定版**,链路不断。

---

## 验证

```bash
# 灰度请求 → 命中灰度实例(看响应/日志中 grayTag、dubbo.tag)
curl -H "X-Gray: true" https://<域名>/message/xxx

# 稳定请求 → 只走稳定实例
curl https://<域名>/message/xxx
```
- 网关日志(debug):`灰度命中:uid=..., tag=gray`。
- 金丝雀服务 MDC 日志带 `grayTag=gray`;稳定服务无此字段。
- Nacos 控制台:im-message 有两个实例,灰度实例 metadata `gray-version=gray`。
- Dubbo:灰度 provider URL 带 `dubbo.tag=gray`(Dubbo Admin 或 QoS `ls` 可见)。

---

## 边界与注意

- **长连接(im-connect / im-live)**:WebSocket 的灰度按**建连时**的 `?uid=` 一次性生效——灰度用户握手被路由到灰度实例,
  连上后不迁移;重连(percentage 调整后)才会重新判定。适合无状态灰度,不适合要求连接中途切版本的场景。
  · im-connect 不发起 Dubbo 调用(靠 Kafka/Redis),其灰度即「连接落到灰度实例」,无下游 RPC 泳道问题。
  · im-live 的 Dubbo 调用(通话鉴权 / CDR 落库)打到共享的 im-database 等基础设施,默认走稳定版(这些通常不灰度);
  如需连通话链路也进灰度,需在 Netty 握手把 `X-Gray-Tag` 落到会话并在信令处理线程设 MDC `grayTag`,属更大改造,当前未做。
- **回退优先于强制**:未设置 `dubbo.force.tag`,故缺灰度实例一律回退稳定版(可用性优先)。若确需「灰度隔离、宁缺毋回退」,
  再引入强制标签(会牺牲可用性,谨慎)。
- **比例基于 uid 哈希**:同一 uid 稳定命中同一版本(不会一会灰度一会稳定),但哈希分布非严格均匀,小流量时比例有偏差。
- **数据兼容**:金丝雀与稳定版共享同一套 DB / Redis / MQ,新版本的库表/协议变更必须对旧版本**向后兼容**(灰度期两版本并存)。
- **规则改动**:`lucky.im.gray.*` 经 Spring ConfigurationProperties 重绑定热更,与 `GatewayAuthProperties` 同机制,无需重启网关。

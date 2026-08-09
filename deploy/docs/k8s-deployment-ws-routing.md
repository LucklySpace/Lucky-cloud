# K8s 部署：多区域 WS 节点路由

VM 版（[cloud-deployment-ws-routing.md](cloud-deployment-ws-routing.md)）靠「每节点一个子域 + 手工 DNS」。
K8s 下这套会打架——pod 是短命动态 IP，不该手工管每 pod 的 IP/DNS。好在**这套路由在 K8s 上反而更简单**，
因为一个关键事实：

> **下行投递靠 `brokerId` 路由，不靠客户端连的是哪个 pod。**
> Redis 存用户的 `brokerId` → im-message 发 `im.connect.downlink.{brokerId}` → 该节点消费并推送
> （[KafkaMessageBrokerService](../../im-connect/im-connect-springboot/src/main/java/com/xy/lucky/connect/mq/KafkaMessageBrokerService.java) /
> [KafkaMessageBrokerPublisher](../../im-message/im-message-service/src/main/java/com/xy/lucky/message/mq/KafkaMessageBrokerPublisher.java)）。
> 节点在 register 时把**自己的 brokerId** 写进 Redis——所以客户端**怎么到达**这个节点无所谓。

推论：**唯一硬要求是 `brokerId` 稳定唯一 → 用 StatefulSet（不是 Deployment）。公网怎么寻址是选择题。**

---

## 方案 A（K8s 原生，推荐）：一区一 Service，pod 级不对外寻址

每个区域 = 1 个 StatefulSet + 1 个 LB/Ingress + 1 个域名 `ws-<region>.luckyweb.net`。
客户端连区域 LB → 落到该区某个 pod → 该 pod 写自己 brokerId → 下行跟着 brokerId 走。**不需要 per-pod DNS/Ingress。**

- 扩缩容 = `kubectl scale statefulset im-connect --replicas=N`，**全自动**：新 pod 拿到稳定 `im-connect-3`
  → brokerId `im-connect-3` → 新下行 topic `im.connect.downlink.im-connect-3` → 注册 Nacos → 被 HRW 纳入。
  DNS/Ingress **一行都不用动**（域名是区域级、不随 pod 变）。
- 代价：丢了「同用户恒定同 pod」的黏性——但**正确性不依赖它**（下行按 brokerId）。需要黏性时给
  Service 开 `sessionAffinity: ClientIP` 即可。
- 登录 HRW：同区所有 pod 注册**相同** `publicWsEndpoint=wss://ws-<region>.luckyweb.net/im`，
  director 返回该区域端点，fallback 为**其它区域**端点（跨区容灾），区域内 pod 级故障转移由 LB 兜。

### A.1 StatefulSet（关键：POD_NAME→brokerId，POD_IP→Nacos 上报）

```yaml
apiVersion: apps/v1
kind: StatefulSet
metadata: { name: im-connect, namespace: im }
spec:
  serviceName: im-connect-hl          # 配套 headless Service（稳定网络标识）
  replicas: 3
  podManagementPolicy: Parallel
  selector: { matchLabels: { app: im-connect } }
  template:
    metadata: { labels: { app: im-connect } }
    spec:
      terminationGracePeriodSeconds: 120     # 给在途连接迁移的时间（见 §A.4 优雅下线）
      containers:
        - name: im-connect
          image: your-registry/im-connect:latest
          ports: [{ containerPort: 19000, name: ws }]
          env:
            # ↓ 稳定身份：StatefulSet 保证 POD_NAME = im-connect-0/1/2…（重启不变）
            - name: POD_NAME
              valueFrom: { fieldRef: { fieldPath: metadata.name } }
            - name: POD_IP
              valueFrom: { fieldRef: { fieldPath: status.podIP } }
            # brokerId = pod 名（稳定唯一 → 下行 topic 稳定）
            - name: IM_CONNECT_BROKER_ID
              value: "$(POD_NAME)"
            # Nacos 上报 pod IP（集群内可达，仅作健康检查+元数据载体；客户端永不用它）
            - name: SPRING_CLOUD_NACOS_DISCOVERY_IP
              value: "$(POD_IP)"
          envFrom:
            - configMapRef: { name: im-connect-region }   # 区域级配置，见 A.2
          lifecycle:
            preStop:
              exec: { command: ["sh","-c","sleep 15"] }    # 先让 LB 摘流，再收 SIGTERM
          readinessProbe:
            httpGet: { path: /health, port: 19000 }
            periodSeconds: 5
```

> `$(POD_NAME)` 引用同一 env 列表里先定义的变量，K8s 原生支持。若镜像用启动参数注入 brokerId，
> 则在 `command`/`args` 里写 `--brokerId=$(POD_NAME)`——效果等价（app 读 `${brokerId:${IM_CONNECT_BROKER_ID:}}`）。

### A.2 区域配置（一个集群/一个区一份，同区所有 pod 共享）

```yaml
apiVersion: v1
kind: ConfigMap
metadata: { name: im-connect-region, namespace: im }
data:
  IM_CONNECT_REGION: "ap-sg"
  IM_CONNECT_PUBLIC_WS_ENDPOINT: "wss://ws-sg.luckyweb.net/im"   # ← 区域级域名，非 per-pod
  IM_CONNECT_WS_PATH: "/im"
  NACOS_SERVER_ADDR: "nacos.im.svc:8848"
```

JP 集群就是另一份：`ap-jp` + `wss://ws-jp.luckyweb.net/im`。

### A.3 对外：区域 Service + Ingress（每区一条 host 规则）

```yaml
apiVersion: v1
kind: Service
metadata: { name: im-connect-ws, namespace: im }
spec:
  selector: { app: im-connect }      # 负载均衡到该区所有 connect pod
  sessionAffinity: ClientIP          # 可选：同 IP 黏同 pod（减少多端分散）
  ports: [{ port: 19000, targetPort: ws }]
---
apiVersion: networking.k8s.io/v1
kind: Ingress
metadata:
  name: im-connect-ws
  namespace: im
  annotations:
    nginx.ingress.kubernetes.io/proxy-read-timeout: "120"   # > 心跳 30s（关键，见 §通用）
    nginx.ingress.kubernetes.io/proxy-send-timeout: "120"
spec:
  ingressClassName: nginx
  tls: [{ hosts: ["ws-sg.luckyweb.net"], secretName: wildcard-luckyweb-tls }]
  rules:
    - host: ws-sg.luckyweb.net
      http:
        paths:
          - path: /im
            pathType: Prefix
            backend: { service: { name: im-connect-ws, port: { number: 19000 } } }
```

- TLS 用一张 `*.luckyweb.net` 通配符证书（cert-manager DNS-01 自动签/续，见下），
  `ws-sg`/`ws-jp` 各区共用同一 secret。
- DNS：`ws-sg.luckyweb.net` A/CNAME 指向该集群的 Ingress LB（云商 LoadBalancer 的公网 IP）。
  **区域级、固定**——扩 pod 不改它。

### A.4 优雅下线（K8s pod 终止时不丢连接）

pod 被删/缩容时序：Endpoint 摘除（LB 停止发新连接）→ `preStop sleep 15`（等 LB 生效）→ SIGTERM
→ Spring 关闭时**自动从 Nacos 注销**（im-auth 立刻不再定向到它）→ 在途连接在
`terminationGracePeriodSeconds` 内断开，客户端重连被 HRW 导到别的 pod。**下行不丢**：断连期间的消息
由 im-message outbox/离线库兜底，重连按 sequence 补齐。

---

## 方案 B（per-pod 可寻址）：只有确需 pod 级黏性才用

若一定要「登录返回具体 pod、客户端恒连该 pod」（复刻 VM 版 `ws-sg-01/02`），则：

- 每 pod 一个 Service（selector `statefulset.kubernetes.io/pod-name: im-connect-0`）+ Ingress host
  `ws-sg-01.luckyweb.net → im-connect-0`。
- 每 pod 的 `IM_CONNECT_PUBLIC_WS_ENDPOINT` 按 ordinal 派生（initContainer 从 POD_NAME 算出
  `ws-sg-0{ordinal+1}` 写进共享 env 文件）。
- 扩容需**同步新增 per-pod Service+Ingress+DNS**——不再全自动，需一个小 operator 或预留固定上限
  （如每区 10 pod，预建 10 条规则，`*.luckyweb.net` 通配 DNS 覆盖）。

**结论：K8s 下默认走 A。** 现有 director 代码对 A/B 都支持（区别只在同区 pod 注册的 publicWsEndpoint
是「区域域名」还是「per-pod 域名」），无需改代码。

---

## 通用要点（A/B 都适用）

1. **connect 必须 StatefulSet**，不能 Deployment——Deployment 的随机 pod 名会让 brokerId 漂移、
   下行 topic 每次重建、im-message 路由错位。
2. **Kafka 下行 topic 随 brokerId 动态产生**：开 `auto.create.topics.enable=true`，或在 pod 启动
   initContainer 里 `kafka-topics --create im.connect.downlink.$(POD_NAME)`（幂等）。
3. **Nacos 是集群内控制面**：建议 in-cluster StatefulSet 3 副本，或用云托管。所有区域 connect 注册到
   同一 Nacos。客户端**永不碰 Nacos**（只碰 `ws-<region>.luckyweb.net` 公网入口）。
4. **超时链不变**：心跳间隔(30s) < Ingress `proxy-read-timeout`(120s) < 服务端 `heart-beat-time` 判死。
   Ingress 忘了配读超时 → 空闲连接被 100/60s 默认值掐掉，是最常见的「连上就断」坑。
5. **通配证书**：cert-manager + `Certificate{ dnsNames: ["*.luckyweb.net","luckyweb.net"] }` +
   Cloudflare DNS-01 solver，自动签发续期，各区 Ingress 引用同一 secret。
6. **HPA 可选**：按 connect 的 `nodeConnections`（Prometheus 指标）自动扩缩；每次扩缩仅 ~1/N 用户
   经 HRW 重定向，其余无感。

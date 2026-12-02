# 03 · 业务模块接入闸门 & 端到端 测试设计

> 被测：`AuthRiskGuard`(im-auth)、`MessageRiskGuard`+`MessageRiskFeatures`(im-message)、`BusinessRiskGuard`(im-business)、`FileUploadRiskGuard`(im-oss)、`CallStartRiskGuard`(im-live)，及三条端到端链路。
> 方法：场景×动作矩阵 + 降级/熔断 + 端到端。

## 1. Guard 通用契约（所有接入点必测）

所有 Guard 统一：`@DubboReference(check=false, lazy=true, timeout=30, retries=0)`；调用失败→**打开 5s 熔断窗口**（`unavailableUntil`），窗口内直接放行/降级，30s 限频告警。**拦截动作集合**＝{CHALLENGE, REVIEW, THROTTLE, REJECT, BAN}。

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| RISK-GRD-001 | P0 D | 风控服务不可达 | 触发一次 check 抛异常 | 打开熔断；后续 5s 内 check 直接放行（不再 RPC），主链路不被旁路故障放大 |
| RISK-GRD-002 | P1 D | 熔断打开中 | 等待 > 5s | 熔断自动关闭，恢复正常 RPC |
| RISK-GRD-003 | P1 D | 连续失败 | 观察日志 | 30s 内只告警一次（`nextLogAt` CAS 限频） |
| RISK-GRD-004 | P0 F | 决策=ALLOW/RECORD | check | 放行（RECORD 仅记录不拦截） |

## 2. 场景 × 动作 端到端矩阵

对每个 scene 造出各档决策（借助处罚/规则），验证 Guard 的拦截语义与返回码：

| 场景 | Guard | ALLOW/RECORD | CHALLENGE | THROTTLE/REJECT | BAN |
|---|---|---|---|---|---|
| LOGIN | AuthRiskGuard | 放行 | `requiresChallenge`→触发二次验证（不抛异常） | `assertLoginAllowed`→`AUTH_RATE_LIMITED` | `AUTH_RATE_LIMITED` |
| SMS_SEND | AuthRiskGuard.checkSms | 放行 | 任何拦截档→`AUTH_RATE_LIMITED` | `AUTH_RATE_LIMITED` | `AUTH_RATE_LIMITED` |
| MESSAGE_SEND | MessageRiskGuard | 放行 | `TOO_MANY_REQUESTS` | `TOO_MANY_REQUESTS` | `TOO_MANY_REQUESTS` |
| FRIEND/GROUP*/REPORT | BusinessRiskGuard | 放行 | `TOO_MANY_REQUESTS` | `TOO_MANY_REQUESTS` | `TOO_MANY_REQUESTS` |
| FILE_UPLOAD | FileUploadRiskGuard | 放行 | 拦截档→`TOO_MANY_REQUESTS` | 同 | 同 |
| CALL_START | CallStartRiskGuard | 放行 | 拦截档→信令 `CODE_REJECTED`/SEND_FAILED | 同 | 同 |

### 关键用例
| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| RISK-GRD-010 | P0 F | 登录频控触发 CHALLENGE | 登录 | `requiresChallenge`=true，走既有二次验证流程（**不**抛 AUTH_RATE_LIMITED） |
| RISK-GRD-011 | P0 F | 登录触发 REJECT/BAN | 登录 | `assertLoginAllowed` 抛 `AUTH_RATE_LIMITED` |
| RISK-GRD-012 | P0 F | 短信频控（种子：ACCOUNT 3/60s 触 CHALLENGE） | 1 分钟内第 4 条 | `checkSms` 抛 `AUTH_RATE_LIMITED` |
| RISK-GRD-013 | P0 F | 消息秒级限流（种子：USER 20/10s THROTTLE） | 10s 内第 21 条 | `TOO_MANY_REQUESTS` |
| RISK-GRD-014 | P1 F | 相同内容跨会话群发（USER_CONTENT 12/60s） | 跨会话发相同内容第 13 条 | 命中拦截 |
| RISK-GRD-015 | P0 F | 好友申请反骚扰（USER 30/3600s） | 1h 第 31 次加好友 | `TOO_MANY_REQUESTS` |
| RISK-GRD-016 | P1 F | 建群频控（USER 5/86400s） | 一天第 6 次建群 | 拦截 |
| RISK-GRD-017 | P1 F | 文件上传频控（USER 60/60s） | 1 分钟第 61 次上传 | `TOO_MANY_REQUESTS`（FileUploadRiskGuard 生效） |
| RISK-GRD-018 | P1 F | 举报提交频控（USER 20/3600s） | 1h 第 21 次举报 | 拦截（防举报入口被滥用） |
| RISK-GRD-019 | P0 D | 上传/通话热路径风控挂 | check 抛异常 | 熔断放行，上传/通话不被阻断 |

## 3. 消息特征抽取（MessageRiskFeatures）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| RISK-GRD-030 | P1 F | 文本含 URL | 发消息 | features.hasUrl=true → 命中 `MESSAGE_URL_SIGNAL`（RECORD 记录，不单独拦截） |
| RISK-GRD-031 | P1 F | 相同内容 | 发两条相同文本 | contentHash 相同 → 供 USER_CONTENT 维度识别 |
| RISK-GRD-032 | P2 F | 单聊 vs 群聊 | 各发一条 | conversationType/recipientCount 正确（单聊 SINGLE、群 GROUP） |
| RISK-GRD-033 | P2 B | 超长 eventId | messageTempId 拼出 >64 | `normalizeEventId` 归一为 UUID，不越界 |

## 4. 端到端链路 A：处置生效（结案/后台处罚 → 各端被拦）

| ID | 优先级/类型 | 步骤 | 预期 |
|---|---|---|---|
| RISK-E2E-001 | P0 F | 后台对用户 P 下 MUTE 处罚 → reload → P 发消息 | P 发消息被 `TOO_MANY_REQUESTS` 拦；正常用户 A 不受影响 |
| RISK-E2E-002 | P0 F | 结案 VIOLATION + TEMP_BAN 72h → P 登录/发消息/加好友/建群/通话 | 全场景被拦（BAN 覆盖全 scene）；72h 后自动恢复 |
| RISK-E2E-003 | P0 F | 结案 PERM_BAN → P 重登 | 账号停用（`im:user:disabled`）+ 引擎 BAN 双重拦截 |
| RISK-E2E-004 | P0 F | 申诉 APPROVED 解除处罚 → reload → P 重试 | 恢复放行 |
| RISK-E2E-005 | P1 F | LIMIT_FRIEND 处罚 | P 仍可发消息、但加好友被拦（scene 精确） |

## 5. 端到端链路 B：配置开关

| ID | 优先级/类型 | 步骤 | 预期 |
|---|---|---|---|
| RISK-CFG-010 | P0 F | `im.risk.report.enabled=false` 发布 → 重新登录两端 | clientConfig 下发 false → 两端隐藏举报入口 |
| RISK-CFG-011 | P0 S | 开关 false 时，客户端**绕过 UI 直接**调 `POST /risk/reports` | im-business 读同键 → `FORBIDDEN`「举报功能当前已关闭」（服务端强拦截，不可绕过） |
| RISK-CFG-012 | P0 F | `im.risk.appeal.enabled=false` | 两端隐藏申诉入口；直接调 `/risk/appeals` → `FORBIDDEN` |
| RISK-CFG-013 | P1 F | 开关重新置 true | 无需重启，快照发布后即时恢复（本地 5s 缓存后收敛） |
| RISK-CFG-014 | P2 B | clientConfig 缺失该键（老快照） | 客户端默认 true（与后端 `getBoolean(...,true)` 口径一致） |

## 6. 端到端链路 C：举报→审核→处置→申诉（全闭环冒烟）

| ID | 优先级/类型 | 步骤 | 预期 |
|---|---|---|---|
| RISK-E2E-010 | P0 F | A 举报 P 的违规消息 → 后台出现案件 → 审核员认领 → 结案 VIOLATION+MUTE 24h → P 被禁言 → P 在「账号限制」看到处罚 → P 申诉 → 审核员 APPROVED → P 恢复 | 全链路状态与数据一致，证据可查，处罚可解除 |

## 7. 自动化映射

- 已有：`FileUploadRiskGuardTest`、`CallStartRiskGuardTest`、`CallSignalRouterTest`（+2）。
- 建议补：各 Guard 的熔断/降级单测（RISK-GRD-001/019）为 P0；端到端 A/B/C 建议纳入版本回归脚本（真机全栈），至少 RISK-CFG-011（开关绕过）、RISK-E2E-003（PERM_BAN 停号）必测。

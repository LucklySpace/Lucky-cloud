# 06 · 非功能专项 & 追溯矩阵

> 覆盖：性能、并发、安全、可靠性/降级、幂等、可观测、兼容/回归；末尾为需求 ↔ 用例 ↔ 自动化 追溯矩阵。

## 1. 性能（Performance）

| ID | 优先级 | 指标 | 目标 | 方法 |
|---|---|---|---|---|
| RISK-NFR-P01 | P0 | 单次决策耗时 | 引擎评估 P95 ≤ 数百微秒（`decision.elapsedMicros` / `im.risk.decision` Timer） | 压测 + Micrometer 直方图 |
| RISK-NFR-P02 | P0 | 决策吞吐 | 满足消息热路径 QPS，热路径新增 RPC 不显著抬升发送 P95 | 对比接入前后消息发送压测 |
| RISK-NFR-P03 | P1 | 审计写入 | 异步批量不阻塞决策；峰值下 `im.risk.audit.dropped` 可控 | 高频决策注入 |
| RISK-NFR-P04 | P1 | 快照重载 | 重载不阻塞在线决策（读快照原子引用），大规则集重载耗时可接受 | 大数据量规则重载计时 |
| RISK-NFR-P05 | P1 | dashboard 查询 | 24h 聚合查询在索引下响应可接受（BRIN/复合索引命中） | explain + 大数据量查询 |

## 2. 并发（Concurrency）

| ID | 优先级 | 场景 | 预期 |
|---|---|---|---|
| RISK-NFR-C01 | P0 | 频控计数并发 | Redis Lua 原子，`eventId` 幂等；高并发下计数不丢不重 |
| RISK-NFR-C02 | P0 | 案件并发认领 | 只一人成功（原子条件更新） |
| RISK-NFR-C03 | P0 | 结案并发 / 申诉并发复核 | 条件更新保证单次生效，其余明确失败 |
| RISK-NFR-C04 | P1 | 举报并发同 requestId | advisory 锁串行，唯一约束兜底 |
| RISK-NFR-C05 | P1 | 处置写入 + 引擎读快照 | 处罚落库与 reload 之间窗口内行为一致（reload 后即时；≤3s 兜底） |

## 3. 安全（Security）

| ID | 优先级 | 威胁 | 预期 |
|---|---|---|---|
| RISK-NFR-S01 | P0 | 越权举报 | 不能举报自己；不能举报无权访问的私聊消息（证据不泄露） |
| RISK-NFR-S02 | P0 | 越权申诉 | 不能申诉他人处罚 |
| RISK-NFR-S03 | P0 | 开关绕过 | 开关关闭时服务端 `FORBIDDEN` 强拦截，客户端隐藏仅为体验层 |
| RISK-NFR-S04 | P0 | 后台越权 | 无 `im:risk` 权限/未登录不能访问 admin 端点；operator 身份不可伪造 |
| RISK-NFR-S05 | P1 | 处罚视图最小暴露 | `RiskPunishmentView` 不含操作人/内部证据/审核信息 |
| RISK-NFR-S06 | P1 | 注入 | 举报说明/申诉理由/规则条件的 SQL/JSON 注入防护（参数化 + JSONB 类型校验 + 长度约束） |
| RISK-NFR-S07 | P1 | 证据不可篡改 | 举报后撤回消息/改资料不影响已固化证据（content_hash 校验） |
| RISK-NFR-S08 | P2 | 速率滥用 | REPORT_SUBMIT 频控防止利用举报入口骚扰审核系统 |

## 4. 可靠性 / 降级（Reliability & Chaos）

| ID | 优先级 | 故障注入 | 预期 |
|---|---|---|---|
| RISK-NFR-D01 | P0 | 风控服务不可达 | 各 Guard 熔断放行（登录 CHALLENGE fail-closed 例外），主链路不挂 |
| RISK-NFR-D02 | P0 | Redis 不可用 | 计数降级：登录 fail-closed→CHALLENGE，其余 fail-open→RECORD |
| RISK-NFR-D03 | P1 | PostgreSQL 抖动 | 审计/关系写失败回队列重试，不影响决策；快照沿用旧值 |
| RISK-NFR-D04 | P1 | 快照发布延迟 | 处置/开关最终一致（周期刷新兜底），无长期不一致 |
| RISK-NFR-D05 | P2 | 队列积压 | 丢弃计数可观测，热路径不阻塞 |

## 5. 幂等（Idempotency）

| ID | 优先级 | 点 | 预期 |
|---|---|---|---|
| RISK-NFR-I01 | P0 | 决策 eventId | 同 eventId 重复不重复计数 |
| RISK-NFR-I02 | P0 | 举报 requestId | 同 (reporter,requestId) 返回同一 report |
| RISK-NFR-I03 | P0 | 申诉 requestId / pending 唯一 | 不重复生成申诉 |
| RISK-NFR-I04 | P1 | 案件唯一未结 | 相同 target 未结案唯一（`uk_im_risk_case_open_target`） |
| RISK-NFR-I05 | P1 | 审计 event_id 唯一 | 批写部分成功后重试仍幂等 |

## 6. 可观测（Observability）

| ID | 优先级 | 指标/信号 | 校验 |
|---|---|---|---|
| RISK-NFR-O01 | P1 | Micrometer | `im.risk.decision`(Timer)、`.degraded`、`im.risk.audit.dropped/write.failed`、`im.risk.association.*` 正常上报 |
| RISK-NFR-O02 | P1 | 审计表 | 决策/处置/申诉可追溯（im_risk_event / im_risk_punishment.case_id / im_risk_appeal） |
| RISK-NFR-O03 | P2 | 结构化日志 | `event=system.risk action= status=` 约定；异常 WARN 不打栈、意外 ERROR 带栈 |

## 7. 兼容 / 回归（Compatibility）

| ID | 优先级 | 点 | 预期 |
|---|---|---|---|
| RISK-NFR-X01 | P1 | 迁移幂等 | 三个 migration 可重复执行不报错 |
| RISK-NFR-X02 | P1 | 新老快照 | clientConfig 缺键时客户端默认 true，与后端一致 |
| RISK-NFR-X03 | P1 | 既有链路无回归 | 接入风控后，登录/发消息/加好友/建群/上传/通话主流程通过率不下降 |
| RISK-NFR-X04 | P2 | 两端一致性 | 见 05 §8 桌面↔移动一致性表 |

---

## 8. 需求 ↔ 用例 ↔ 自动化 追溯矩阵

| 需求 | 关键用例 | 现有自动化 | 缺口/建议 |
|---|---|---|---|
| 决策引擎正确评估（顺序/边界/分数） | RISK-ENG-001..036 | RiskEngineTest, RiskProfilesTest, IpNetworkTest | 补频控边界 020/021（Testcontainers） |
| 计数幂等/多窗口 | RISK-ENG-020..025, NFR-I01 | — | P0 补 RedisRiskCounter 集成测 |
| 降级/开关 | RISK-ENG-040..044, NFR-D01/D02 | — | P0 补降级分支单测 |
| 快照重载 | RISK-ENG-050..055 | RuleSnapshotManagerTest | 覆盖充分 |
| 举报/证据/越权 | RISK-RPT-001..007, NFR-S01/S07 | RiskReportServiceIntegrationTest | 补越权 003/004（P0） |
| 申诉/我的处罚 | RISK-RPT-010..015 | RiskReportServiceIntegrationTest | 补 activePunishments 过滤 011 |
| 案件工单状态机 | RISK-ADM-001..008, NFR-C02 | RiskWorkflowAdminServiceTest | 补并发 002（真实 DB） |
| **结案即处置闭环** | RISK-ADM-020..029 | RiskWorkflowAdminServiceTest（3 例） | 补 PERM_BAN 停号 023（P0） |
| 申诉复核 | RISK-ADM-040..044 | RiskWorkflowAdminServiceTest | 补并发 043 |
| 策略 CRUD + reload | RISK-ADM-060..068 | — | 补集成测（P1） |
| 权限 | RISK-ADM-100..102, NFR-S04 | — | 补权限拦截测（P0） |
| 场景接入矩阵 | RISK-GRD-010..019 | FileUploadRiskGuardTest, CallStartRiskGuardTest | 补 auth/message/business Guard 熔断（P0/P1） |
| 处置生效端到端 | RISK-E2E-001..005, 010 | — | 版本回归脚本（P0） |
| 配置开关端到端 | RISK-CFG-010..014, NFR-S03 | — | 补开关绕过 011（P0） |
| 桌面举报/申诉 | RISK-DTP-001..052 | vue-tsc, i18nKeys.spec | 补 ReportDialog/RiskAppeal 组件测 |
| 移动举报/申诉 | RISK-MOB-001..052 | flutter analyze | 补模型/widget 测 |
| 非功能门禁 | RISK-NFR-* | Micrometer 指标 | 压测 + 混沌演练纳入里程碑 |

### 覆盖缺口 P0 汇总（优先补齐）
1. 频控计数边界 + 幂等（RISK-ENG-020/021/022, NFR-I01）。
2. 降级分支（RISK-ENG-040/041）。
3. 举报越权 + 证据不泄露（RISK-RPT-003/004, NFR-S01）。
4. PERM_BAN 停号 republish（RISK-ADM-023, RISK-E2E-003）。
5. 开关服务端强拦截绕过（RISK-CFG-011, NFR-S03）。
6. 后台权限拦截（RISK-ADM-100/101, NFR-S04）。

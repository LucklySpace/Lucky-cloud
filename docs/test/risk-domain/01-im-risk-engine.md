# 01 · im-risk 决策引擎 测试设计

> 被测：`RiskEngine`、`RedisRiskCounter`、`RuleSnapshotManager`、`RiskRuleRepository`、`RiskAuditSink`、`RiskProfileAggregator`、`RiskReportService`（受理层）。
> 方法：等价类 + 边界值 + 判定表 + 状态迁移。

## 1. 决策评估顺序（判定表基线）

引擎按**固定短路顺序**裁决，前序命中即返回。测试须逐层验证「命中即短路」与「未命中下探」。

| 序 | 条件 | 结果 action | reasonCode |
|---|---|---|---|
| 1 | 命中生效处罚（匹配当前 scene，取最强） | 处罚.action | `ACTIVE_PUNISHMENT` |
| 2 | 用户封禁且 `banType(scene)` 命中 | `BAN` | `USER_BANNED` |
| 3 | 命中 IP 白名单 | `ALLOW` | `IP_WHITELIST` |
| 4 | 命中 IP 黑名单 | 规则.action | `IP_BLACKLIST` |
| 5 | 频控/特征/画像综合 | 见 §3 | `RATE_LIMIT_EXCEEDED`/`FEATURE_RULE_MATCHED`/`RISK_PROFILE_MATCHED`/`BELOW_THRESHOLD`/`NO_RULE_MATCHED` |

### 用例
| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| RISK-ENG-001 | P0 F | 用户 P 有生效 MUTE 处罚（action REJECT，覆盖 MESSAGE_SEND） | check(MESSAGE_SEND, P) | action=REJECT，reason=ACTIVE_PUNISHMENT，matchedRuleIds=[处罚id] |
| RISK-ENG-002 | P0 F | 同上处罚仅覆盖 MESSAGE_SEND | check(**FRIEND_REQUEST**, P) | 不命中处罚，下探至频控层 |
| RISK-ENG-003 | P0 F | 用户 P 有多条处罚（REVIEW + BAN 均匹配 scene） | check | 取**最强** action=BAN（severity 最大） |
| RISK-ENG-004 | P0 F | 用户 P 封禁 ban_type=2（发言） | check(MESSAGE_SEND, P) | action=BAN，reason=USER_BANNED |
| RISK-ENG-005 | P1 F | 用户 P 封禁 ban_type=1（登录）；scene=MESSAGE_SEND | check | **不命中**（banType(MESSAGE)=2≠1），下探 |
| RISK-ENG-006 | P0 F | IP 命中白名单 且 同 IP 又在黑名单 | check | **白名单优先**→ALLOW，reason=IP_WHITELIST |
| RISK-ENG-007 | P1 F | IP 命中黑名单（action BAN），无白名单 | check | action=BAN，reason=IP_BLACKLIST |
| RISK-ENG-008 | P1 B | IP 为 CIDR 网段规则 10.0.0.0/24；请求 IP=10.0.0.255 / 10.0.1.0 | check ×2 | 前者命中、后者不命中（边界网段） |
| RISK-ENG-009 | P2 B | 请求 IP 为合法 IPv6 / 非法 IP 串 | check ×2 | IPv6 正常匹配；非法串跳过 IP 层不报错 |

## 2. 频控计数（RedisRiskCounter · 边界值 + 幂等）

规则：窗口内计数 `> threshold` 才算命中（注意是**严格大于**）。同一 `eventId` 重复提交只读计数、不重复累加。

| ID | 优先级/类型 | 规则(threshold=N, window=W) | 步骤 | 预期 |
|---|---|---|---|---|
| RISK-ENG-020 | P0 B | N=20 | 同主体连发第 N 次 | count=N ≤ N → **不命中**（放行） |
| RISK-ENG-021 | P0 B | N=20 | 第 N+1 次 | count=N+1 > N → 命中，动作按规则（如 THROTTLE），retryAfterMillis=W×1000 |
| RISK-ENG-022 | P0 F | 任意 | 用**相同 eventId** 重复 check 3 次 | 计数只 +1；后两次读到相同 count，不放大 |
| RISK-ENG-023 | P1 F | 多规则不同维度（USER/IP/USER_TARGET） | 一次 check 触发多窗口 | Lua 一次原子返回全部计数，各自独立判定 |
| RISK-ENG-024 | P1 B | window=W | 计数达 N+1 后等待 > W | 窗口过期后计数归零，恢复放行 |
| RISK-ENG-025 | P2 B | dimension 缺主体键（如无 deviceId 的 DEVICE 维度） | check | 该规则 subjectKey=null → 跳过，不误命中 |

## 3. 特征 + 画像 + 分数映射（判定表）

`score = 画像基分 + Σ命中特征分`（封顶 100）；`action = max(特征动作, 频控动作, actionForScore(score, scene))`。

`actionForScore`：

| score 区间 | LOGIN/SMS_SEND | 其他场景 |
|---|---|---|
| ≥90 | CHALLENGE | REJECT |
| 70–89 | CHALLENGE | REVIEW |
| 50–69 | THROTTLE | THROTTLE |
| 20–49 | RECORD | RECORD |
| <20 | ALLOW | ALLOW |

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| RISK-ENG-030 | P0 F | 特征规则 hasUrl=true→score20 RECORD | check(MESSAGE_SEND, features{hasUrl:true}) | 命中，score≥20，reason=FEATURE_RULE_MATCHED |
| RISK-ENG-031 | P0 F | 特征 contentRiskScore≥70→REVIEW | features{contentRiskScore:"75"} | action≥REVIEW，tags 含 CONTENT_RISK |
| RISK-ENG-032 | P1 B | 画像基分=45 + 特征+30 | check | score=75 → 其他场景 REVIEW（映射边界） |
| RISK-ENG-033 | P1 B | 画像基分=50 边界 | check(LOGIN) vs check(MESSAGE) | LOGIN→THROTTLE，MESSAGE→THROTTLE（50 段一致） |
| RISK-ENG-034 | P1 F | 特征 REVIEW + 频控 THROTTLE 同时命中 | check | 取最强=REVIEW/THROTTLE 中 severity 更高者，动作合并正确 |
| RISK-ENG-035 | P2 B | score 累加超 100 | 多特征命中 | score 封顶 100，不越界 |
| RISK-ENG-036 | P2 F | 该 scene 无任何规则 | check | reason=NO_RULE_MATCHED，action=ALLOW |

## 4. 降级与开关（状态迁移 + 降级）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| RISK-ENG-040 | P0 D | Redis 计数不可用；scene=LOGIN；`failClosedForLogin=true` | check | action=CHALLENGE，score≥70，reason=COUNTER_UNAVAILABLE（**登录 fail-closed**） |
| RISK-ENG-041 | P0 D | Redis 不可用；scene=MESSAGE_SEND | check | action=RECORD，score≥20，reason=COUNTER_DEGRADED（**非登录 fail-open**） |
| RISK-ENG-042 | P1 D | `failClosedForLogin=false`；LOGIN；Redis 挂 | check | 走 RECORD/COUNTER_DEGRADED（可配置验证） |
| RISK-ENG-043 | P0 F | `lucky.im.risk.enabled=false` | check（任意） | action=ALLOW，reason=RISK_DISABLED，仍写审计采样 |
| RISK-ENG-044 | P1 F | degraded 计数器 Micrometer | 触发降级 | `im.risk.decision.degraded` 计数 +1 |

## 5. 快照管理（RuleSnapshotManager · 状态迁移）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| RISK-ENG-050 | P0 F | 启动 | 观察 | PostConstruct 加载快照，version=1 |
| RISK-ENG-051 | P0 F | 修改任一策略表 update_time | 等 3s（fixedDelay） | revision 变化触发 reload，version 递增 |
| RISK-ENG-052 | P1 F | 策略表内容未变（revision 同） | 定时触发 | 不重建（`hasSameRules` 返回 previous） |
| RISK-ENG-053 | P1 F | 管理端显式 reload | 调 `reload()` | **绕过 revision** 强制重载，用于故障恢复 |
| RISK-ENG-054 | P1 B | 分钟桶淘汰 | 处罚/名单到 expire | 下个分钟桶 revision 变化 → 过期项被淘汰 |
| RISK-ENG-055 | P2 N | 非法规则行（conditions 非法 JSON / 未知 scene） | 加载 | 忽略该行并 WARN，不影响其余规则加载 |

## 6. 审计（RiskAuditSink）

| ID | 优先级/类型 | 场景 | 预期 |
|---|---|---|---|
| RISK-ENG-060 | P1 F | 非 ALLOW 决策 | 全量异步入 `im_risk_event`，`event_id` 唯一去重 |
| RISK-ENG-061 | P2 F | ALLOW 决策 + 采样 basisPoints | 按采样率入库（0 则不入，10000 则全入） |
| RISK-ENG-062 | P1 D | 批写失败 | 回队列重试，`im.risk.audit.write.failed` 计数，30s 限频日志 |
| RISK-ENG-063 | P2 B | 队列满 | `im.risk.audit.dropped` 计数，不阻塞决策热路径 |

## 7. 契约校验（RiskCheckCommand）

| ID | 优先级/类型 | 输入 | 预期 |
|---|---|---|---|
| RISK-ENG-070 | P1 N | eventId 空 / >64 字符 | IllegalArgumentException |
| RISK-ENG-071 | P1 N | scene / subject 为 null | NPE（Objects.requireNonNull 明确消息） |
| RISK-ENG-072 | P2 N | account>256 / deviceId>128 / ip>64 / targetId>128 | 长度校验异常 |
| RISK-ENG-073 | P2 F | attributes 传 null | 归一为 `Map.of()`，不 NPE |

## 8. 受理层：举报 / 申诉 / 我的处罚（RiskReportService）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| RISK-RPT-001 | P0 F | 用户 A 举报消息 M | submit | 生成 report + 聚合 case（相同 target 未结案唯一）+ 固化证据快照（含 content_hash） |
| RISK-RPT-002 | P0 F | 同 A 用**相同 requestId** 重复 submit | submit ×2 | 幂等：返回同一 reportId，不重复入库（`uk_im_report_request`） |
| RISK-RPT-003 | P0 S | A 举报**自己** | submit(USER, A) | 拒绝「不能举报自己」 |
| RISK-RPT-004 | P0 S | A 举报**无权访问**的私聊消息（A 非收发方） | submit(PRIVATE_MESSAGE) | 「举报对象不存在或无权访问」，证据不泄露 |
| RISK-RPT-005 | P1 S | A 举报所在群的群消息 | submit(GROUP_MESSAGE) | 成功（群成员可举报本群消息） |
| RISK-RPT-006 | P1 F | 相同 target 多人举报 | submit ×N | 同一未结 case，report_count 累加，priority 取最高 |
| RISK-RPT-007 | P1 B | reason=FRAUD/ILLEGAL_CONTENT | submit | case.priority=4（判定表：FRAUD/ILLEGAL=4, HARASS/IMPERS=3, SPAM=2, OTHER=1） |
| RISK-RPT-010 | P0 F | 用户 P 有生效处罚 | GET punishments/mine | 返回处罚列表（含 appealStatus、expire 毫秒/null=永久），**不含操作人/内部证据** |
| RISK-RPT-011 | P1 F | 处罚已过期 / status=0 | GET | 不返回（仅 status=1 且在有效窗口） |
| RISK-RPT-012 | P0 F | P 对处罚发起申诉 | appeal | 生成 PENDING 申诉 + 处罚 appeal_status=PENDING |
| RISK-RPT-013 | P0 S | P 申诉**不属于自己**的处罚 | appeal | 「处罚记录不存在或不属于当前用户」 |
| RISK-RPT-014 | P1 F | P 对同一处罚重复申诉（已有 PENDING） | appeal ×2 | 返回既有 PENDING，不重复（`uk_im_risk_appeal_pending`） |
| RISK-RPT-015 | P1 C | 并发 submit 同 requestId | 2 线程 | advisory 锁串行化，只成功一条 |

## 9. 自动化映射

- 已有：`RiskEngineTest`、`RuleSnapshotManagerTest`、`RiskProfilesTest`、`IpNetworkTest`、`RiskReportServiceIntegrationTest`。
- 缺口补测优先级：RISK-ENG-020/021（频控边界）、040/041（降级分支）、RISK-RPT-002/003/004（幂等+越权）为 P0，建议 Testcontainers 覆盖 Redis/pg 真实行为。

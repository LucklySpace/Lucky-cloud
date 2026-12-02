# 02 · im-system 风控后台 测试设计

> 被测：`RiskAdminController`、`RiskAdminService`、`RiskWorkflowAdminService`、`RiskDashboardService`、`RiskEventAdminService`、`RiskAssociationAdminService`、`RiskAdminConvert`、im-config 开关管理。
> 端点前缀：`/api/{version}/im-admin/risk`，权限 `@RequirePermission("im:risk")`。
> 方法：状态迁移 + 判定表 + 边界 + 负向 + 并发。

## 1. 举报案件工单 状态机（核心）

状态：`OPEN → PROCESSING → RESOLVED → CLOSED`。每次跃迁均为**条件原子更新**（防并发）。

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| RISK-ADM-001 | P0 F | 案件 OPEN | handleCase(PROCESSING) | 认领成功：status=PROCESSING、assignee=当前审核员；关联 PENDING 举报→PROCESSING |
| RISK-ADM-002 | P0 C | 案件 OPEN | 两审核员同时认领 | 仅一人成功（`eq status=OPEN AND assignee_id IS NULL` 原子），另一人「已被其他审核员认领」 |
| RISK-ADM-003 | P0 F | 案件 PROCESSING（本人认领） | handleCase(RESOLVED, VIOLATION, 说明) | status=RESOLVED、verdict/resolution/resolvedAt 写入；关联举报→RESOLVED |
| RISK-ADM-004 | P0 S | 案件 PROCESSING（**他人**认领） | handleCase(RESOLVED) | 「只能由当前认领人结案」（`eq assignee_id=operator`） |
| RISK-ADM-005 | P1 F | 结案 NO_VIOLATION | handleCase(RESOLVED, NO_VIOLATION) | 关联举报→REJECTED |
| RISK-ADM-006 | P1 N | 结案缺 verdict / 空 resolution | handleCase | 「结案必须填写有效审核结论和处置说明」 |
| RISK-ADM-007 | P1 F | 案件 RESOLVED | handleCase(CLOSED) | status=CLOSED（仅本人、仅 RESOLVED 可关） |
| RISK-ADM-008 | P2 N | 非法 status（如 OPEN） | handleCase | 「案件状态非法」 |

## 2. 结案即处置（Disposition）判定表 ★核心闭环

结案 VIOLATION 时可附 disposition，原子生成回链 `im_risk_punishment.case_id`，控制器随后 reload。

### 2.1 disposition → (action, 是否需时长, 到期, 是否停号)

| disposition | action | 需 durationHours | expireTime | 额外 |
|---|---|---|---|---|
| WARN | RECORD | 否 | null（一次性告警） | — |
| MUTE / LIMIT_MESSAGE / LIMIT_STRANGER / LIMIT_FRIEND / LIMIT_GROUP / LIMIT_UPLOAD | REJECT | **是** | now+时长 | — |
| FORCE_VERIFY | CHALLENGE | **是** | now+时长 | — |
| TEMP_BAN | BAN | **是** | now+时长 | — |
| PERM_BAN | BAN | 否 | null（永久） | **停用账号** im_user.user_status=0 + republish `im:user:disabled` |

### 2.2 用例
| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| RISK-ADM-020 | P0 F | 案件 target=USER 777，PROCESSING | RESOLVED+VIOLATION+TEMP_BAN+72h | 生成处罚 user=777、type=TEMP_BAN、action=BAN、expire=now+72h、case_id=案件id、operator=审核员 |
| RISK-ADM-021 | P0 F | 案件 target=PRIVATE_MESSAGE | RESOLVED+VIOLATION+MUTE+24h | 违规者=**证据快照 fromId**；生成 MUTE/REJECT 处罚 |
| RISK-ADM-022 | P0 F | 案件 target=GROUP | RESOLVED+VIOLATION+WARN | 违规者=证据 ownerId；WARN/RECORD、expire=null |
| RISK-ADM-023 | P0 F | disposition=PERM_BAN | RESOLVED+VIOLATION+PERM_BAN | 生成 BAN 永久处罚 **且** 账号被停用（republish 后 im-message/im-live 拦截） |
| RISK-ADM-024 | P0 N | 限时处置未填时长 | RESOLVED+VIOLATION+MUTE+(null) | 「限时处置必须指定大于 0 的持续小时数」，**不生成处罚且案件更新回滚** |
| RISK-ADM-025 | P0 N | verdict=NO_VIOLATION 但带 disposition | handleCase | 「只有违规成立的案件才能附加处置」 |
| RISK-ADM-026 | P1 N | 证据无法识别违规者（快照缺 fromId/ownerId） | 带 disposition 结案 | 「无法从案件证据识别违规用户」 |
| RISK-ADM-027 | P1 F | disposition=NONE / 留空 | RESOLVED+VIOLATION | 仅结案不生成处罚 |
| RISK-ADM-028 | P0 F | 结案带处置成功 | 观察引擎 | 控制器 reloadAfterCommit 触发，引擎快照即时含新处罚（≤3s 兜底） |
| RISK-ADM-029 | P1 F | 时长上限 | durationHours=8760 / 8761 | 8760 通过、8761 被 `@Max` 拦 |

## 3. 申诉复核 状态机

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| RISK-ADM-040 | P0 F | 申诉 PENDING | reviewAppeal(APPROVED, 意见) | 申诉=APPROVED；处罚 status=0、expire=now、appeal_status=APPROVED；控制器 reload |
| RISK-ADM-041 | P0 F | 申诉 PENDING | reviewAppeal(REJECTED, 意见) | 申诉=REJECTED；处罚保持生效、appeal_status=REJECTED |
| RISK-ADM-042 | P1 N | 复核意见为空 | reviewAppeal | 「申诉复核意见不能为空」 |
| RISK-ADM-043 | P0 C | 申诉 PENDING | 两审核员同时复核 | 原子 `eq status=PENDING` 只成功一次，另一「已被其他审核员处理」 |
| RISK-ADM-044 | P1 N | 申诉关联处罚不存在 | reviewAppeal | 「申诉关联的处罚不存在」 |

## 4. 策略 CRUD（登录/频控/IP/封禁/特征/画像/处罚）

对每类规则做等价类覆盖：新增 / 编辑 / 删除 / 批量删除 / 保存后 reload。

| ID | 优先级/类型 | 对象 | 步骤 | 预期 |
|---|---|---|---|---|
| RISK-ADM-060 | P0 F | 登录/频控/IP/封禁规则 | 新增（合法值） | 落库 status/字段正确；`reloadAfterCommit` 引擎生效 |
| RISK-ADM-061 | P1 N | 频控规则 | dimension 非法 / threshold≤0 / window≤0 / score 越界 / action 非法 | Bean Validation 拦截（`@Pattern`/`@Positive`/`@Min/@Max`） |
| RISK-ADM-062 | P1 N | 特征规则 | conditions 空 / 非该场景合法特征 / operator 与特征类型不匹配（如 boolean 用 GT） | 服务端二次校验拒绝 |
| RISK-ADM-063 | P1 F | 特征规则 rule_code | 编辑时 rule_code disabledOnEdit | 编辑不可改编码；新增唯一约束冲突被拒 |
| RISK-ADM-064 | P0 F | 处罚 | 新增（action 非 ALLOW） | 落库；operator=当前管理员；evidence 默认 `{}`；case_id=null（人工处罚） |
| RISK-ADM-065 | P1 B | 处罚时间 | expire ≤ start | 「处罚结束时间必须晚于开始时间」 |
| RISK-ADM-066 | P1 F | 批量删除 | ids 500 / 501 条 | 500 通过、501 被 `@Size(max=500)` 拦 |
| RISK-ADM-067 | P2 F | 删除后 | reload | 引擎不再命中已删规则 |
| RISK-ADM-068 | P0 F | 用户封禁保存 | 新增 ban | 引擎按 ban_type/scene 拦截（与 §RISK-ENG-004 呼应） |

## 5. 分页 / 过滤 / 仪表盘 / 模拟

| ID | 优先级/类型 | 对象 | 预期 |
|---|---|---|---|
| RISK-ADM-080 | P1 F | 各列表分页 | pageNum/pageSize 正确；关键字/状态/场景/动作过滤生效 |
| RISK-ADM-081 | P1 F | 案件分页排序 | 未结案（OPEN/PROCESSING）优先、priority 降序、create 升序 |
| RISK-ADM-082 | P1 F | dashboard | 24h 决策总数/拦截率/P95/待处理案件/待复核申诉/趋势/场景分布 数据正确 |
| RISK-ADM-083 | P2 B | dashboard 空数据 | 无 event 时返回 0/空数组，不报错、拦截率=0 |
| RISK-ADM-084 | P1 F | simulate | 用真实规则 + 独立 eventId 执行，**计入频控计数与审计**（文档已声明副作用） |
| RISK-ADM-085 | P1 F | runtime snapshot / reload | 返回当前快照视图；reload 立即重建 |
| RISK-ADM-086 | P2 F | 举报证据只读 | GET reports/{id}/evidence 返回不可变快照 + content_hash |

## 6. 权限与安全

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| RISK-ADM-100 | P0 S | 无 `im:risk` 权限账号 | 调任一 admin 端点 | 拒绝（@RequirePermission 拦截） |
| RISK-ADM-101 | P0 S | 未登录 | 调 admin 端点 | 拒绝（无 AdminSecurityContext） |
| RISK-ADM-102 | P1 S | 结案/申诉复核 | operatorId 从 AdminSecurityContext 取，不可伪造 | 无法冒用他人身份结案 |

## 7. 开关管理（im_config）

| ID | 优先级/类型 | 步骤 | 预期 |
|---|---|---|---|
| RISK-CFG-001 | P1 F | im-config 页把 `im.risk.report.enabled` 改 false → 发布 | `im:config:all` + `im:config:client` 更新；见 03 端到端 |
| RISK-CFG-002 | P2 F | 开关键 scope 校验 | 两键 scope=BOTH，既进 client 快照又进 all 快照 |
| RISK-CFG-003 | P2 B | 迁移幂等 | 重复执行 `20260813_risk_client_feature_switches.sql` | WHERE NOT EXISTS 保证不重复插入 |

## 8. 自动化映射

- 已有：`RiskWorkflowAdminServiceTest`（6 例：认领/并发拒绝/结案即处置生成回链处罚/限时处置校验/NO_VIOLATION 拒处置/申诉复核解除处罚）。
- 建议补：RISK-ADM-002/043（并发原子性，用真实 DB）、RISK-ADM-023（PERM_BAN 停号 republish 验证）、RISK-ADM-060/067（CRUD+reload 集成）为 P0/P1。

# 05 · 移动端 lucky-mobile（举报 / 申诉）测试设计

> 技术栈：Flutter + GetX + dio（direct，未用 retrofit codegen）+ 翻译 map（zh_CN/en_US）。
> 被测：`RiskActions.report`、`punishment_page.dart`（设置子路由）、`friend_settings_page`、`text_bubble` 长按菜单、`group_chat_info_page`、`ClientConfigStore` 开关、`ApiService` risk 方法、`RiskPunishment` 模型。
> 契约要点：`ImApiFactory.baseUrl('business') + /api/v1/risk/*`；`requestId=const Uuid().v4()`；鉴权/签名由 dio 拦截器统一注入。

## 1. 举报入口

| ID | 优先级/类型 | 入口 | 步骤 | 预期 |
|---|---|---|---|---|
| RISK-MOB-001 | P0 F | 好友设置页 `friend_settings_page` | 点「举报用户」 | 走 RiskActions.report，targetType=USER，targetId=_friendId |
| RISK-MOB-002 | P0 F | 消息长按 `text_bubble` | 长按消息→「举报」 | 单聊 `isSingleMessage`→PRIVATE_MESSAGE、群 `isGroupMessage`→GROUP_MESSAGE，targetId=messageId |
| RISK-MOB-003 | P0 F | 群资料页 `group_chat_info_page` | 点「举报群」 | targetType=GROUP，targetId=_groupId |
| RISK-MOB-004 | P1 F | 举报流程 | 选原因（bottomSheet 6 项）→填可选说明（input）→提交 | 调 `submitReport`，成功/失败 `Get.snackbar` |
| RISK-MOB-005 | P1 N | 中途取消 | 原因/说明任一步取消 | 中止流程，不发请求 |
| RISK-MOB-006 | P1 F | 说明留空 | 直接确认 | 提交时省略 description 字段（`if (isNotEmpty)`） |

## 2. 账号限制 / 申诉页（punishment_page）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| RISK-MOB-010 | P0 F | 用户有处罚 | 设置→账号限制 | 调 `myPunishments`，列出类型/原因/到期（或「永久」）/状态 chip |
| RISK-MOB-011 | P0 F | appealStatus=NONE | 点「申诉」→填理由（必填）→确认 | 调 `submitAppeal`(requestId, punishmentId=id, reason)，成功后刷新 |
| RISK-MOB-012 | P1 F | appealStatus≠NONE | 观察 | 不显示申诉按钮，展示状态文案 |
| RISK-MOB-013 | P1 F | 下拉刷新 / 空状态 | 无处罚 | 空态展示 + 可下拉刷新 |
| RISK-MOB-014 | P2 B | expireTimeEpochMillis=null | 渲染 | 显示「永久」（`isPermanent`） |
| RISK-MOB-015 | P1 F | 路由 | 从设置进入 | `/punishments`（settingChildRoutes）可达并返回 |

## 3. 开关显隐（ClientConfigStore）

| ID | 优先级/类型 | 步骤 | 预期 |
|---|---|---|---|
| RISK-MOB-020 | P0 F | `im.risk.report.enabled=false` 登录 | 三处举报入口隐藏（`getBool(...,true)` gate） |
| RISK-MOB-021 | P0 F | `im.risk.appeal.enabled=false` 登录 | 账号限制入口隐藏 |
| RISK-MOB-022 | P2 B | 键缺失 | 默认 true（与后端口径一致） |
| RISK-MOB-023 | P1 F | 多账号切换 | UserScopedStorage 分桶，开关不串号 |

## 4. 契约与模型

| ID | 优先级/类型 | 步骤 | 预期 |
|---|---|---|---|
| RISK-MOB-030 | P0 F | submitReport 抓包 | URL=.../business/api/v1/risk/reports；body 字段正确；Authorization/X-Nonce/X-Timestamp 由拦截器注入 |
| RISK-MOB-031 | P1 F | myPunishments 解析 | `RiskPunishment.fromJson` 正确解析裸数组 **与** Result 信封两种返回形态 |
| RISK-MOB-032 | P1 B | 时间字段 | epochMillis 用既有 `ApiResponse.parseEpochMillis` 解析，无精度/时区问题 |
| RISK-MOB-033 | P1 F | 401 刷新 | 提交时 token 过期 → 单飞刷新 + 重放，用户无感 |

## 5. 错误与提示

| ID | 优先级/类型 | 步骤 | 预期 |
|---|---|---|---|
| RISK-MOB-040 | P1 F | FORBIDDEN（开关关但绕过） | `res.isSuccess=false`，snackbar 提示后端消息 |
| RISK-MOB-041 | P1 F | 举报被频控 | 提示，不误报成功 |
| RISK-MOB-042 | P2 N | 弱网/超时 | 兜底提示，不崩溃 |

## 6. i18n / 兼容

| ID | 优先级/类型 | 步骤 | 预期 |
|---|---|---|---|
| RISK-MOB-050 | P0 F | 文案对齐 | `risk.*` 中英各 25 键一一对应，代码用 `.tr` 无硬编码中文 |
| RISK-MOB-051 | P2 X | 中英切换 | 全部文案随语言切换 |
| RISK-MOB-052 | P2 X | iOS / Android | 两端 UI/交互一致，long-press/bottomSheet 正常 |

## 7. 自动化

- 已有门禁：`flutter analyze`（无 error）——CI 必过。
- 建议补：`RiskPunishment.fromJson` 单测（RISK-MOB-031/032，裸数组 + 信封 + null 到期）；`punishment_page` widget test 覆盖 RISK-MOB-010/011/012。
- **手工回归重点**：RISK-MOB-002（单/群 targetType 派生）、RISK-MOB-030（路径前缀 /business）、开关显隐、iOS/Android 一致性。

## 8. 两端一致性检查（桌面 ↔ 移动）

| 维度 | 一致性预期 |
|---|---|
| 举报入口 | 均覆盖 用户 / 消息 / 群 三处 |
| 原因枚举 | SPAM/FRAUD/HARASSMENT/ILLEGAL_CONTENT/IMPERSONATION/OTHER（6 项一致） |
| 申诉 | 均有「账号限制」列表 + 仅 NONE 可申诉 |
| 开关 | 均读同两键、默认 true、同一后台开关联动 |
| 端点 | 均走 `/business/api/v1/risk/*` |
| 差异（允许） | requestId 生成方式（桌面纯数字 / 移动 UUID，各自适配本端拦截器） |

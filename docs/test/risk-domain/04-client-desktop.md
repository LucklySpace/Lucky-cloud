# 04 · 桌面端 lucky-client（举报 / 申诉）测试设计

> 技术栈：Tauri + Vue3 + Pinia + Element Plus + vue-i18n。
> 被测：`ReportDialog.vue`、`RiskAppeal.vue`（设置 Tab）、8 类气泡右键菜单（`useMessageReport`）、`UserPopover`、`ChatDetail/group.vue`、`clientConfig` 开关、`api/index.ts` risk 方法。
> 契约要点：路径经网关 `/business/api/v1/risk/*`；`requestId` **纯数字串**（规避 `normalizeApiIds` ID 白名单丢弃）；`targetId/punishmentId` 以字符串传。

## 1. 举报入口

| ID | 优先级/类型 | 入口 | 步骤 | 预期 |
|---|---|---|---|---|
| RISK-DTP-001 | P0 F | 用户资料卡 `UserPopover` | 打开非本人用户卡→点「举报」 | 弹 ReportDialog，targetType=USER，targetId=userId |
| RISK-DTP-002 | P1 F | 用户卡 | 打开**自己**的卡（isMe） | 不显示举报按钮 |
| RISK-DTP-003 | P0 F | 消息右键（文本气泡） | 右键消息→「举报」 | 弹 ReportDialog，单聊→PRIVATE_MESSAGE、群聊→GROUP_MESSAGE（由 `chatStore.isGroup` 派生），targetId=messageId |
| RISK-DTP-004 | P1 F | 8 类气泡一致性 | 对 text/audio/video/image/file/sticker/complex/ForwardCard 各右键 | 均有「举报」项且行为一致（统一 hook） |
| RISK-DTP-005 | P0 F | 群设置 `ChatDetail/group.vue` 危险区 | 点「举报群」 | targetType=GROUP，targetId=currentChat.toId |
| RISK-DTP-006 | P1 F | 事件汇聚 | 从任意气泡触发 | `MESSAGE_REPORT` 事件由 `ContentView` 单弹窗监听（不重复挂载多个弹窗） |

## 2. 举报弹窗（ReportDialog）

| ID | 优先级/类型 | 步骤 | 预期 |
|---|---|---|---|
| RISK-DTP-010 | P0 F | 选原因（6 项）+ 填描述 → 确认 | 调 `CreateReport`，body={requestId(纯数字), targetType, targetId, reason, description}；成功 `ElMessage.success` 并关闭 |
| RISK-DTP-011 | P1 B | 描述超 500 字 | maxlength=500 + show-word-limit，无法超限 |
| RISK-DTP-012 | P1 F | 描述留空 | 允许提交（description 可选） |
| RISK-DTP-013 | P1 N | 未选原因直接确认 | 校验提示/按钮禁用，不发请求 |
| RISK-DTP-014 | P0 F | requestId 契约 | 抓包确认 requestId 为纯数字且**未被拦截器丢弃**（区别于 UUID 会被丢） |
| RISK-DTP-015 | P2 F | destroyOnClose | 关闭后再开表单已重置 |

## 3. 账号限制 / 申诉 Tab（RiskAppeal）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| RISK-DTP-020 | P0 F | 用户有处罚 | 打开设置→风控 Tab | 调 `GetMyPunishments`，列出类型/动作/原因/到期（或「永久」）/申诉状态 |
| RISK-DTP-021 | P0 F | 处罚 appealStatus=NONE | 点「申诉」→填理由→确认 | 调 `CreateAppeal`（punishmentId 为字符串）；成功后刷新，状态变 PENDING |
| RISK-DTP-022 | P1 F | appealStatus=PENDING/REJECTED | 观察 | 不显示/禁用申诉按钮，展示对应状态 |
| RISK-DTP-023 | P1 N | 申诉理由为空 | 确认 | 校验拦截，不发请求 |
| RISK-DTP-024 | P2 F | 无处罚 | 打开 Tab | 空状态展示，无报错 |

## 4. 开关显隐（clientConfig）

| ID | 优先级/类型 | 步骤 | 预期 |
|---|---|---|---|
| RISK-DTP-030 | P0 F | `im.risk.report.enabled=false` 登录 | 三处举报入口全部隐藏（`reportEnabled()` gate） |
| RISK-DTP-031 | P0 F | `im.risk.appeal.enabled=false` 登录 | 风控 Tab 隐藏（`appealEnabled()` gate） |
| RISK-DTP-032 | P2 B | 键缺失 | 默认 true（`getConfigBoolean(key, true)`） |
| RISK-DTP-033 | P1 F | 切换账号 | clientConfig 按用户分桶，A/B 开关互不串号 |

## 5. 错误与提示

| ID | 优先级/类型 | 步骤 | 预期 |
|---|---|---|---|
| RISK-DTP-040 | P1 F | 服务端 FORBIDDEN（开关关但绕过） | 拦截器统一弹错误，业务不重复弹成功 |
| RISK-DTP-041 | P1 F | 举报被频控（REPORT_SUBMIT 命中） | 后端 429/TOO_MANY_REQUESTS，前端提示，不误报成功 |
| RISK-DTP-042 | P1 N | 网络异常 | try/catch 兜底，不 unhandled rejection |

## 6. i18n / 兼容

| ID | 优先级/类型 | 步骤 | 预期 |
|---|---|---|---|
| RISK-DTP-050 | P0 F | `i18nKeys.spec.ts` | 中英 `risk.*` + `common.actions.report` + `pages.settings.tabs.risk` 对齐，全部使用键定义 |
| RISK-DTP-051 | P2 X | 切换中/英 | 所有文案随语言切换，无硬编码中文 |
| RISK-DTP-052 | P2 X | 深/浅色 | 弹窗/Tab 样式适配主题变量 |

## 7. 自动化

- 已有门禁：`vue-tsc --noEmit`（类型）、`i18nKeys.spec.ts`（文案对齐）——CI 必过。
- 建议补：ReportDialog 组件测试（vitest + jsdom）覆盖 RISK-DTP-010/013/014（requestId 纯数字断言）；RiskAppeal store/组件测试覆盖 RISK-DTP-020/021。
- **手工回归重点**：RISK-DTP-014（requestId 契约，自动化易漏）、RISK-DTP-003（单/群 targetType 派生）、开关显隐。
- 已知小遗留（回归勿误判）：消息头像 popover（autoClose 5s）内联挂的举报弹窗久停会被一并关闭；右键消息/群设置/用户卡/申诉 Tab 主路径不受影响。

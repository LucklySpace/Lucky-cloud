# im-system 测试方案（短码 SYS）

> 遵循 [`../_TEMPLATE.md`](../_TEMPLATE.md)。用例编号 `SYS-<序号>`；优先级 P0–P3；类型 功能 F / 边界 B / 负向 N / 并发 C / 安全 S / 降级 D / 兼容 X / 性能 P。
> im-system 是**庞大的管理后台**（30 个 `function/*` 子域），表面积极大。本文档先立**通用后台契约**（分页 `pageNum`、鉴权 `@RequirePermission`、审计、去假数据），再为每子域给一小组代表性用例。深度按子域风险成比例，不逐字段堆砌。
> **风控子域（`function/risk`）不在此展开** —— 见 [`../risk-domain/02-im-system-admin.md`](../risk-domain/02-im-system-admin.md)（`RISK-ADM-*`）。

## 1. 模块概览

- **职责**：IM 全域运营管理后台。用户/群/关系/消息审计、系统与 IM 运行时配置、敏感词、短信、贴纸、公告、OSS、调度、通话、i18n、发布、组织/字典/RBAC、监控/分析/仪表盘、安全设备黑名单、内容审核等 CRUD 与**配置发布 Redis 快照**生效链路。
- **关键组件（框架层，全子域共用）**：
  - 鉴权：`SystemAuthController`（`POST /auth/api/v1/auth/login`、`GET /me`、`GET /permissions/catalog`、`POST /change-password`）、`AdminPermissionInterceptor`（`preHandle` 对**所有** handler 强制 `requireAuthenticated`，带 `@RequirePermission` 再校权限）、`AdminPermissionService`、`JwtAdminTokenService`、`PermissionMatcher`、`AdminLoginRateLimiter`、`AdminPasswordHashService`、`RequirePermission`（TYPE/METHOD 级）、`AdminSecurityContext`。
  - 分页契约：`AdminPage`（字段固定 `pageNum`/`pageSize`，`current()/size()` 兜底且 `MAX_PAGE_SIZE=500` 硬上限）、`AdminPageSupport.page`（MP `selectPage`，COUNT 剥 ORDER BY）。分页端点统一 `POST /.../page`（body 查询 DTO 实现 `AdminPage`）。
  - 审计：`SystemAuditLogController`（`system:audit`）+ 拦截器 `afterCompletion` 写 `AdminAuditRecord`（默认仅写非 GET；`/system/audit-logs` 自身不被审计）。
  - 配置发布：`SystemConfigCacheService`（sys_config→Redis）、`ImConfigCacheService`（im_config→Redis）、`SensitiveWordPublisher`（词库→Redis）、群策略/用户禁用发布。
- **子域控制器与鉴权键（30 个 `function/*`）**：

| 子域 | 控制器 | 路径前缀 | 权限键 |
|---|---|---|---|
| rbac | `SystemAuthController`/`SystemUserController`/`SystemRoleController`/`SystemMenuController` | `/system/{users,roles,menus}` + `/auth/api/v1/auth` | `system:user`/`system:role`/`system:menu` |
| user | `ImAdminController` | `/im-admin/users` | `im:user` |
| group | `ImGroupAdminController` | `/im-admin/groups` | `im:group` |
| relationship | `ImRelationshipAdminController` | `/im-admin/relationships` | `im:relationship` |
| message | `ImMessageAuditController` | `/im-admin/messages` | `im:message` |
| notice | `ImNoticeAdminController` | `/im-admin/notices` | `im:notice` |
| config | `SystemConfigController`/`SystemClientConfigController` | `/system/{configs,client-config}` | `system:config` |
| imconfig | `ImConfigAdminController` | `/im-admin/im-config` | `im:config` |
| content | `SensitiveWordAdminController` | `/im-admin/sensitive-words` | `im:sensitive` |
| sms | `SmsAdminController` | `/im-admin/sms` | `im:sms` |
| email | `EmailAdminController` | `/im-admin/email` | `im:email` |
| sticker | `ImStickerAdminController` | `/im-admin/stickers` | `im:sticker`/`im:user-sticker` |
| security | `SecurityAdminController` | `/im-admin/security` | `im:security` |
| review | `ContentReviewAdminController` | `/im-admin/review` | `im:review` |
| call | `ImCallAdminController` | `/im-admin/calls` | `im:call` |
| oss | `OssAdminController` | `/im-admin/oss` | `im:oss` |
| push | `PushAdminController` | `/im-admin/push` | `im:push` |
| livekit | `LivekitAdminController` | `/im-admin/livekit` | `im:livekit` |
| quartz | `QuartzAdminController` | `/im-admin/quartz` | `im:quartz` |
| leaf | `LeafAdminController` | `/im-admin/leaf` | `im:leaf` |
| monitor | `MonitorAdminController` | `/im-admin/monitor` | `im:monitor` |
| analytics | `AnalyticsAdminController` | `/im-admin/analytics` | `im:analytics` |
| dashboard | `DashboardAdminController` | `/im-admin/dashboard` | （登录即可，无权限键） |
| i18n | `I18nAdminController` | `/im-admin/i18n` | `im:i18n`（17 处方法级） |
| release | `AppReleaseAdminController`/`AppReleasePublicController` | `/im-admin/releases` + 公开 `/{apiVersion}/releases` | `im:release`（14 处）/ 公开无权限 |
| dictionary | `SystemDictionaryController` | `/system/dictionaries` | `system:dictionary` |
| organization | `SystemOrganizationController` | `/system/organization` | `system:organization` |
| audit | `SystemAuditLogController` | `/system/audit-logs` | `system:audit` |
| logging | `LogAdminController` | `/im-admin/logging` | `im:logging` |
| media | `MediaController` | `/media` | （无权限键，需核实暴露面） |
| risk | `RiskAdminController` | `/im-admin/risk` | `im:risk` → 见 risk-domain/02 |

- **上下游依赖**：PostgreSQL（im-system 管理库 + im-core 业务库跨库）、Redis（配置/词库/群策略/禁用快照 + 发布订阅）、Dubbo（quartz 泛化执行、leaf、consumer）、Nacos（监控实例）、MyBatis-Plus。
- **对外契约**：分页返回 `PageResult`（`pageNum`/`pageSize`/`total`/`records`）；CRUD 多用 `PUT`（upsert）+ `DELETE /{id}` + `POST /batch-delete`；返回码走通用 `ResultCode`；鉴权失败 `AdminSecurityExceptionHandler`（未认证/无权限）。

## 2. 测试策略（本模块）

- **通用契约层（一次写、全子域受益）**：分页 `pageNum` 边界、`@RequirePermission` 拦截、未认证拦截、审计落库、`PageResult` 结构。用参数化测试覆盖多个分页端点。
- **单元**：各 `*AdminService` 的 CRUD/校验/转换（MapStruct convert）；配置发布服务的快照组装（clientVisible 过滤、staging→RENAME）。
- **集成**：配置/词库/群策略/禁用发布 → Redis 快照 → 消费方生效（跨模块链路，Testcontainers redis + pg）。
- **安全（高风险）**：越权访问（无权限键账号）、未认证、`allow-unsigned-user-header` 仅 dev、审计不可绕过、public 端点暴露面（release/media）。
- **去假数据**：历史多子域曾用 mock（见 `MEMORY`），须断言返回来自真实 DB/Redis 而非硬编码。
- **裁剪**：低风险只读子域（dashboard/analytics/monitor/leaf）聚焦「登录鉴权 + 数据真实 + 概览聚合正确」，不堆砌。

## 3. 功能用例

### 3.0 通用后台契约（所有分页/受权端点必测）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| SYS-001 | P0 F | 任一分页端点（如 `POST /im-admin/users/page`） | body `{pageNum:2,pageSize:20}` | 返回第 2 页，`PageResult.pageNum=2`，走 MP `selectPage`（COUNT 剥 ORDER BY） |
| SYS-002 | P0 B | 同上 | `pageSize=1000`（超上限 500） | `size()` 裁剪至 `MAX_PAGE_SIZE=500`，不拖垮 DB |
| SYS-003 | P1 B | 同上 | `pageNum=0` / 负数 / 缺省 | `current()` 兜底为 1，`size()` 兜底 20 |
| SYS-004 | P1 N | 曾用 `pageNo` 的历史坑 | body 用 `pageNo` 而非 `pageNum` | 服务端按 `pageNum` 契约解析（`pageNo` 不生效，翻页不应静默回第 1 页——回归项） |
| SYS-005 | P0 S | 无 `im:user` 权限的账号 | 带其 JWT 调 `POST /im-admin/users/page` | `AdminPermissionService.require` 拒绝 → 无权限（403 语义），不返回数据 |
| SYS-006 | P0 S | 无 Authorization 头 | 调任一 handler（无 `@RequirePermission` 也算） | `preHandle` 抛「未认证」→ 拒绝（`requireAuthenticated` 对全部 handler 生效） |
| SYS-007 | P1 S | JWT tokenVersion 过期/被踢 | 用旧 token | `requireAuthenticated(userId,tokenVersion)` 校验失败 → 拒绝 |
| SYS-008 | P1 S | `allow-unsigned-user-header=false`（生产） | 仅带 `X-User-Id` 无 Bearer | 拒绝（免签头仅 dev 开；生产不可绕过） |
| SYS-009 | P1 F | 具权限账号做写操作（PUT/DELETE） | 任一非 GET | `afterCompletion` 写 `AdminAuditRecord`（含 adminUserId/module/action/permission/method/uri/ip/status/costMs） |
| SYS-010 | P2 F | GET 只读 + `log-read=false` | GET 端点 | 默认不写审计（除非开 `log-read`）；`/system/audit-logs` 永不自审计 |
| SYS-011 | P0 F | 登录 | `POST /auth/api/v1/auth/login` 正确凭证 | 返回 JWT；`GET /me` 反映身份与权限；`AdminLoginRateLimiter` 对暴破限流 |
| SYS-012 | P1 N | 登录错误密码多次 | 连续错误登录 | `AdminLoginRateLimiter` 触发限流；`AdminPasswordHashService` 校验不泄露口令 |

### 3.1 rbac（用户/角色/菜单/登录）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| SYS-020 | P0 F | `system:role` | `PUT /system/roles` 建角色并绑权限键 | 角色落库，`permissions/catalog` 可查该键 |
| SYS-021 | P0 F | 角色变更 | 给账号换角色后重新取 token | `PermissionMatcher` 按新角色放行/拒绝对应键 |
| SYS-022 | P1 F | `system:menu` | 菜单 CRUD | 菜单树落库（静态化菜单 + 权限键绑定，非 mock） |
| SYS-023 | P1 F | `system:user`（后台用户） | 后台用户增改禁 | 状态/角色更新生效，禁用后不能登录 |
| SYS-024 | P1 F | 已登录 | `POST /auth/change-password` 旧密码正确 | 改密成功，旧 token 失效（tokenVersion 递增） |

### 3.2 user（IM 用户 `im:user`）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| SYS-030 | P0 F | `im:user` | `POST /im-admin/users/page` | 返回真实 IM 用户分页（去 mock） |
| SYS-031 | P1 F | 某用户 | `GET /im-admin/users/{userId}` + `/{userId}/profile` | 返回资料，跨库读 im-core 正确 |
| SYS-032 | P0 F | 用户 U 正常 | `PUT /im-admin/users/status` 置禁用 | 落库 + **发布 `im:user:disabled` 集合** → im-message 单/群发送本地快照拦截（用户禁用生效链路，见 MEMORY user-ban-enforcement） |
| SYS-033 | P1 F | 被禁用户恢复 | `PUT /status` 置正常 | 从 `im:user:disabled` 移除，发送恢复 |
| SYS-034 | P1 F | `POST /im-admin/users/tokens/page` | 查令牌 → `PUT /tokens/revoke` | 令牌吊销，设备下线 |
| SYS-035 | P2 F | `POST /names`/`GET /options` | 批量名/下拉 | 返回真实映射（供他子域联动） |

### 3.3 group（`im:group`）+ relationship（`im:relationship`）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| SYS-040 | P0 F | `im:group` | `POST /im-admin/groups/page` + `GET /{groupId}` | 群分页/详情真实 |
| SYS-041 | P0 F | 群 G 成员 M | `PUT /im-admin/groups/members/status`（禁言/策略） | 落库 + **发布 `im:group:policy:{gid}:{uid}` Hash** → im-message 群发送 gate 拦截（群成员策略生效，见 MEMORY） |
| SYS-042 | P1 F | 入群申请 | `POST /requests/page` → `PUT /requests/handle` | 审批状态机正确（同意/拒绝） |
| SYS-043 | P1 F | 群公告 | `PUT/DELETE /notices` | 公告 CRUD 落库 |
| SYS-045 | P1 F | `im:relationship` | `POST /im-admin/relationships/page` | 好友关系分页真实 |
| SYS-046 | P1 F | 好友申请 | `POST /requests/page` → `PUT /requests/handle` | 处理生效；`batch-delete` 幂等 |

### 3.4 message 审计（`im:message`）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| SYS-050 | P0 F | `im:message` | `POST /private/page`、`/group/page`、`/sessions/page` | 私聊/群聊/会话消息分页真实（跨库读 im-core） |
| SYS-051 | P1 F | 违规消息 | `DELETE /private/{messageId}` / `batch-delete` | 消息删除生效（审计留痕） |
| SYS-052 | P2 F | 离线/outbox | `POST /offline/page`、`/outbox/page` | 离线消息与 outbox 可视化（运维排障，非 mock） |

### 3.5 notice（`im:notice`）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| SYS-055 | P1 F | `im:notice` | `POST /page` → `PUT`（新增/编辑公告） | 公告落库；`PUT /status` 上下线 |
| SYS-056 | P1 F | 系统消息 | `POST /system-messages/page` → `PUT` | 系统消息 CRUD |
| SYS-057 | P2 F | 回执 | `POST /receipts/page` | 已读回执真实统计 |

### 3.6 config —— 系统参数（`system:config`）+ 配置发布快照

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| SYS-060 | P0 F | `system:config` | `POST /system/configs`（新增）/`PUT`（改） | 落 sys_config；`publishAfterCommit` 事务提交后发布 |
| SYS-061 | P0 F | 保存后 | 观察 Redis | 写 `im:system:config:all`(Hash, 值为行 JSON) + `im:system:config:client`(仅 `clientVisible=1`) + `im:system:config:version` + pub `im:system:config:refresh` |
| SYS-062 | P0 F | 快照写入 | 校验原子性 | 走 `tmp key`→`RENAME`，读侧不会读到半份快照 |
| SYS-063 | P0 F | 客户端配置下发 | `GET /system/client-config` / 登录 `clientConfig` | 仅返回 `clientVisible` 子集，`typedValue` 按 boolean/number/json 转型正确 |
| SYS-064 | P1 D | Redis 读失败 | 缓存不可用 | `getValue` 降级直查 DB（`status=1,deleted=0`），不阻断 |
| SYS-065 | P1 F | `POST /{id}/restore-default` | 恢复默认值 | `effectiveValue` 回落 `defaultValue`，重新发布 |
| SYS-066 | P1 B | `PUT /{id}/status` 停用某项 | 停用后发布 | 该键从快照消失（`loadEnabledConfigs` 只取 status=1） |

### 3.7 imconfig —— IM 运行时配置（`im:config`）

> 与 sys_config 是**两套独立契约**：im_config 值为**裸串**，key `im:config:*`。

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| SYS-070 | P0 F | `im:config` | `GET /im-admin/im-config/list` → `PUT`（改值） | 落 im_config（业务库） |
| SYS-071 | P0 F | 保存/显式发布 | `POST /im-admin/im-config/publish` | 写 `im:config:all`(裸串) + `im:config:client`(scope∈{CLIENT,BOTH}) + `im:config:version` + pub `im:config:refresh`；staging→RENAME 原子 |
| SYS-072 | P0 F | scope=SERVER 的密钥项 | 发布后查 client 快照 | **不入** `im:config:client`（服务端专用不下发） |
| SYS-073 | P0 F | 消息类开关（scope=BOTH，如撤回/长度/图片） | 改值发布 → 客户端重登 | `SmsRuntimeConfig`/im-message reader 读同键即时生效；两端 `clientConfig` 收到（见 MEMORY im-config-scope） |
| SYS-074 | P1 D | 发布失败（Redis 抖动） | publish 抛异常 | fail-open：不阻断管理保存，消费方沿用旧快照 |

### 3.8 content —— 敏感词（`im:sensitive`）+ 词库发布

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| SYS-080 | P0 F | `im:sensitive` | `POST /words/page` → `PUT /words` 新增词 | 落库，`SensitiveWordPublisher` 发布 |
| SYS-081 | P0 F | 发布后 | 观察 Redis | 写 `im:sensitive:words` + 分级 `:block/:review/:whitelist` + `:rules:block/mask/review` + pub `im:sensitive:refresh` → im-message DFA 快照刷新（指纹门控） |
| SYS-082 | P1 F | `POST /words/import` 批量导入 | 上传词表 | 批量入库 + 一次发布；坏行报回 |
| SYS-083 | P1 F | 词分类 | `POST /types/page` → `PUT/DELETE /types` | 分类 CRUD，影响分级快照 |
| SYS-084 | P2 F | 命中统计/审计 | `GET /audit/recent`（`im:sensitive:hits`/`:audit`） | 逐条命中审计真实（非 mock） |
| SYS-085 | P1 B | 白名单覆盖 | 词同时在 block 与 whitelist | 归一化 + 白名单优先，不误杀 |

### 3.9 sms（`im:sms`）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| SYS-090 | P1 F | `im:sms` | `POST /records/page` | 短信下发记录分页真实；**无手机号过滤时不 500**（`hash(null)` 曾因 `eq(cond, col, hash(x))` 参数先求值而 NPE，已改 null 安全） |
| SYS-091 | P1 F | `GET /dashboard` | 概览 | 成功率/渠道分布真实聚合 |
| SYS-092 | P0 F | `GET /channels` | 渠道配置视图 | 返回 im_config `sms.channels` 结构化视图（**密钥掩码 `******`**）+ im-push 实时状态（`NotificationAdminRpcService`；不可达时 `statusAvailable=false`，配置仍可读写）+ 可选服务商列表（im-push 在线取其注册表） |
| SYS-093 | P0 F | `PUT /channels` | 保存 | 密钥留空/掩码 = 沿用已存值；路由链只能引用已知服务商且不得含 console；国家码 1-4 位数字；腾讯模板须给 params；写回 JSON 形状与 im-push `SmsRuntimeConfig.DbOverride` 一致（`genericHttp`、`aliyun.templates`、`tencent.templates{id,params}`）→ 发布快照 → im-push 30s 内生效（实测：后台配 generic-http 网关 → test-send → 网关收到 Bearer 与渲染正文） |
| SYS-094 | P1 N | 校验失败 | `PUT /channels` 非法路由 | HTTP 400 + `{code,message}`（`AdminBusinessExceptionHandler` 接管 BusinessException/IllegalArgumentException；此前落 Spring 默认 500 白页无 message） |

### 3.9b email（`im:email`，对齐主流邮件服务控制台）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| SYS-095 | P1 F | `im:email` | `POST /records/page` | `im_email_send_log` 分页（邮箱脱敏、无 hash、无正文）；邮箱过滤按小写归一 SHA-256 精确匹配（大小写不敏感）；无过滤不 500 |
| SYS-096 | P1 F | `GET /dashboard` | 概览 | total/sent/failed/successRate + 模板分布 + 日趋势 |
| SYS-097 | P0 F | `GET /channel` | 渠道配置 | im_config `notify.email`（密码掩码）+ im-push 实时状态（enabled/ready/host/port/ssl/from/username/passwordSet） |
| SYS-098 | P0 F | `PUT /channel` | 保存 | 密码留空/掩码沿用；端口 1-65535、启用须有 host、from 须含 @；发布快照 → im-push `EmailRuntimeConfig` 字段级覆盖 yml，热生效（实测：yml 关闭 EMAIL，后台配 SMTP 桩 → test-send → SMTP 桩收到 HTML 邮件 → 记录 SENT） |
| SYS-099 | P1 F | 模板/测试发送 | 复用 `PushAdminController /templates/*`（channel=EMAIL） | 与 SMS/PUSH 同一套模板与测试发送弹层 |

### 3.10 sticker（`im:sticker` / `im:user-sticker`）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| SYS-095 | P1 F | `im:sticker` | `POST /packs/page` → `PUT /packs` → `DELETE /packs/{id}` | 表情包 CRUD；`batch-delete` 幂等 |
| SYS-096 | P1 F | 包内表情 | `POST /items/page` → `PUT /items` | 表情项 CRUD |
| SYS-097 | P1 S | 仅 `im:sticker` 无 `im:user-sticker` | 调 `POST /user/items/page` | 方法级 `@RequirePermission("im:user-sticker")` 拒绝（细粒度权限） |
| SYS-098 | P2 F | 发布后 | 客户端拉取 | 表情失效/更新链路（im-platform 发布主动失效，见 MEMORY sticker） |

### 3.11 security（设备/黑名单 `im:security`）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| SYS-100 | P1 F | `im:security` | `POST /devices/page` → `PUT /devices/status` | 设备列表真实；禁用设备生效 |
| SYS-101 | P1 F | 黑名单 | `POST /blacklist/page` → `PUT /blacklist` → `DELETE /{id}` | 黑名单 CRUD；`batch-delete` 幂等 |
| SYS-102 | P2 S | 黑名单命中 | 加黑某 IP/账号后其请求 | 命中拦截（与风控 IP 名单区分职责：此为登录安全设备维度） |

### 3.12 review 内容审核（`im:review`）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| SYS-105 | P1 F | `im:review` | `POST /tasks/page` → `PUT /tasks`（处置） | 审核任务状态机（通过/驳回）落库 |
| SYS-106 | P2 F | 批量 | `POST /tasks/batch-delete` | 批量幂等 |

### 3.13 call 通话记录（`im:call`）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| SYS-110 | P1 F | `im:call` | `POST /page` + `POST /participants/page` | 通话/参与者分页真实（读 im-live 记录） |
| SYS-111 | P2 F | 清理 | `DELETE /{id}` / `batch-delete` | 记录删除幂等 |

### 3.14 oss / push / livekit / quartz / leaf（运维配置类）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| SYS-115 | P1 F | `im:oss` | OSS 配置查看/统计 | 桶/用量真实；密钥不明文回显 |
| SYS-118 | P2 F | `im:push` | 推送厂商配置/记录 | 多厂商配置真实 |
| SYS-120 | P2 F | `im:livekit` | LiveKit 配置 | 房间/密钥配置生效（服务端 scope） |
| SYS-122 | P1 F | `im:quartz` | 任务列表 → 触发/暂停 | Dubbo 泛化执行调度（对标 xxl-job，见 MEMORY im-quartz），库在 im-system 管理库 |
| SYS-123 | P1 F | quartz 集群 | 并发触发同任务 | qrtz 行锁保证单实例执行 |
| SYS-125 | P1 F | `im:leaf` | `POST` 段查询（`LeafSegmentQuery` 分页） | 号段状态真实（分布式 ID） |

### 3.15 monitor / analytics / dashboard（只读观测类）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| SYS-127 | P1 F | `im:monitor` | 服务实例分页（`ServiceInstancePageQuery`） | 从 Nacos 拉真实实例（`MonitorAdminServiceTest` 覆盖） |
| SYS-130 | P1 F | `im:analytics` | `GET /overview` + `POST /daily/page` | 统计概览/日报真实聚合（去 mock） |
| SYS-133 | P1 F | 登录即可（无权限键） | `GET /im-admin/dashboard/overview` | `selectCount` 概览真实（用户/群/消息数），仍需登录（SYS-006） |

### 3.16 i18n（`im:i18n`）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| SYS-135 | P1 F | `im:i18n` | 语言/词条 CRUD（17 处方法级权限） | 词条落库，发布后端/客户端可取 |
| SYS-136 | P2 F | 缺失 key | 查未翻译项 | 返回缺失清单（供补全） |
| SYS-137 | P2 S | 无 `im:i18n` | 调任一 i18n 写端点 | 方法级权限逐一拒绝 |

### 3.17 release 发布（`im:release` 后台 + 公开端点）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| SYS-140 | P1 F | `im:release`（14 处细分权限） | 版本 CRUD + 灰度/发布 | 版本落库；`ReleaseVersion` 比较正确（`ReleaseVersionTest`） |
| SYS-141 | P0 S | **公开端点** `GET /{apiVersion}/releases` | 未登录调用 | 允许（检查更新公开），但**仅暴露发布版元数据**，不泄露草稿/内部字段 |
| SYS-142 | P1 F | 客户端检查更新 | 公开端点返回最新版 | 版本/下载地址/强更标记正确（`AppReleaseServiceTest`） |
| SYS-143 | P2 X | 版本号边界 | 预发/回滚版本比较 | 语义化比较不误判（`ReleaseVersionTest`） |

### 3.18 dictionary / organization / audit / logging / media（system 域基础）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| SYS-146 | P1 F | `system:dictionary` | 字典项 CRUD | 落库（`SystemDictionaryServiceTest`），供下拉联动 |
| SYS-149 | P1 F | `system:organization` | 组织树 CRUD | 树结构正确（`SystemOrganizationServiceTest`） |
| SYS-152 | P0 F | `system:audit` | `GET /system/audit-logs` 查审计 | 返回拦截器写入的操作审计；该端点自身不产审计（避免自噪声） |
| SYS-153 | P1 S | 审计不可绕过 | 任意写操作 | 无论权限键有无，非 GET 均落审计（SYS-009 强化） |
| SYS-155 | P2 F | `im:logging` | 日志级别/查询 | 中心日志投递级别可调（`lucky.im.logging.http-level`，见 MEMORY logging） |
| SYS-157 | P1 S | `MediaController` `/media` **无权限键** | 直接访问媒体端点 | 核实暴露面：是否需登录/签名；若可无鉴权取任意媒体记为 S1 待评估 |

### 3.19 risk 风控子域 →（不在此展开）

`function/risk`（`RiskAdminController` `/im-admin/risk`，权限键 `im:risk`）的规则/名单/画像/处罚 CRUD、案件工单、**结案即处置**闭环、申诉复核、模拟、reload、开关管理，全部见 [`../risk-domain/02-im-system-admin.md`](../risk-domain/02-im-system-admin.md)（`RISK-ADM-001..102`）。本文档不重复。

## 4. 非功能（裁剪）

| ID | 优先级/类型 | 关注点 | 预期 |
|---|---|---|---|
| SYS-170 | P0 S | 越权/未认证矩阵 | 遍历各子域首个写端点：无权限键→拒绝、无 token→拒绝；`allow-unsigned-user-header` 仅 dev |
| SYS-171 | P0 C | 配置发布并发 | 并发保存同键 → 发布 | staging→RENAME 保证读侧原子；最终快照与 DB 一致 |
| SYS-172 | P1 D | Redis 不可用 | 各发布服务 publish 失败 | fail-open：管理保存不阻断，消费方沿用旧快照/兜底（SYS-064/074） |
| SYS-173 | P1 P | 大分页/大表 | `pageSize=500` + 大数据量 | COUNT+LIMIT 命中索引，响应可接受；不越 500 |
| SYS-174 | P1 S | 敏感回显 | OSS/SMS/LiveKit 密钥类配置 | 列表/详情不明文回显密钥（scope=SERVER 不下发客户端） |
| SYS-175 | P1 X | 跨库一致 | 读 im-core（user/group/message/call）| 跨库查询字段映射正确（`@TableField` vs resultType，见 MEMORY im-database） |
| SYS-176 | P2 F | 去假数据回归 | 各曾用 mock 子域 | 断言返回来自真实 DB/Redis，无硬编码假数据（analytics/monitor/6 页等） |
| SYS-177 | P2 F | 审计完整性 | 高频操作 | 审计不丢关键字段（costMs/status/ip/traceId），失败操作也记 `ex.getMessage()` |

## 5. 现有自动化基线 + 缺口

- **已有测试类**（im-system `src/test`）：
  - 框架/契约：`AdminPermissionServiceTest`（权限校验）、`SystemMybatisConfigurationTest`（MP 分页/类型处理器装配）、`ConfigScopeTest`（scope 解析）。
  - 配置发布：`ImConfigCacheServiceTest`（im_config→Redis 快照）。
  - 敏感词：`SensitiveWordAdminServiceTest`、`SensitiveWordAdminRequestValidationTest`、`SensitiveWordPublisherTest`、`SensitiveWordHitStatsTest`。
  - 发布：`AppReleaseServiceTest`、`ReleaseVersionTest`。
  - 审核/组织/字典/监控：`ContentReviewAdminServiceTest`、`SystemOrganizationServiceTest`、`SystemDictionaryServiceTest`、`MonitorAdminServiceTest`。
  - 风控后台：`RiskAdminServiceTest`、`RiskWorkflowAdminServiceTest`（详见 risk-domain/02）。
- **P0/P1 缺口（补测建议）**：
  1. **P0 通用鉴权/分页契约参数化测**（SYS-005/006/007/002）：现仅 `AdminPermissionServiceTest` 覆盖服务层，缺**拦截器级**（未认证/无权限/免签头仅 dev）与分页上限裁剪的端到端断言。
  2. **P0 SystemConfigCacheService 发布测**（SYS-061/062/063）：已有 imconfig 版，缺 sys_config 版（clientVisible 过滤、typedValue 转型、staging→RENAME）。
  3. **P0 用户禁用 / 群策略发布生效链路**（SYS-032/041）：缺 im-system 发布 → Redis 断言的集成测。
  4. **P1 release 公开端点暴露面**（SYS-141）与 **media 无鉴权暴露面**（SYS-157）安全调查。
  5. **P1 去假数据回归**（SYS-176）：analytics/dashboard/6 页等断言真实来源。
  6. **P1 跨库读一致**（SYS-175）：message/user/group/call 审计字段映射。

## 6. 追溯

| 需求 | 用例 ID | 现有自动化 | 缺口/建议 |
|---|---|---|---|
| 分页 pageNum 契约 + 上限 | SYS-001..004, 173 | SystemMybatisConfigurationTest（部分） | P0 补拦截器/端到端分页测 |
| 鉴权/权限/免签头/限流 | SYS-005..012, 170 | AdminPermissionServiceTest | P0 补拦截器级越权/未认证测 |
| 审计落库/不可绕过 | SYS-009/010/152/153/177 | — | P1 补审计写入断言 |
| sys_config 发布快照 | SYS-060..066 | ConfigScopeTest | P0 补 SystemConfigCacheService 发布测 |
| im_config 发布快照 | SYS-070..074 | ImConfigCacheServiceTest | 覆盖较好；补 SERVER/CLIENT 过滤 |
| 敏感词发布 | SYS-080..085 | SensitiveWord*Test（4） | 覆盖充分 |
| 用户禁用 / 群策略生效 | SYS-032, 041 | — | P0 补发布→Redis 集成测 |
| 用户/群/关系/消息 CRUD | SYS-030..052 | — | P1 补 service 单测 + 跨库读 |
| 短信/贴纸/安全/审核/通话 | SYS-090..111 | ContentReviewAdminServiceTest、`SmsChannelConfigServiceTest`（5+1）、`EmailAdminServiceTest`（4） | P1 补各 AdminService 单测 |
| release 后台 + 公开端点 | SYS-140..143 | AppReleaseServiceTest, ReleaseVersionTest | P1 补公开端点暴露面（S） |
| 字典/组织/监控/字段字典 | SYS-127..149 | SystemDictionaryServiceTest, SystemOrganizationServiceTest, MonitorAdminServiceTest | 覆盖较好 |
| i18n / logging / media | SYS-135..157 | — | P1 补 media 暴露面调查 |
| 去假数据 | SYS-176 | — | P1 各子域真实来源断言 |
| 配置发布 fail-open / 并发 | SYS-171/172 | ImConfigCacheServiceTest（部分） | P1 补并发 + 降级 |
| 风控后台 | 见 risk-domain/02 | RiskAdminServiceTest, RiskWorkflowAdminServiceTest | 见 risk-domain/02 §追溯 |

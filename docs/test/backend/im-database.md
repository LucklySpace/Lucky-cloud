# im-database 测试方案（短码 DB）

> 遵循 [`_TEMPLATE.md`](../_TEMPLATE.md)。用例编号 `DB-<序号>`；优先级 P0–P3；类型 F/B/N/C/S/D/X/P。
> 数据访问基座，聚焦 **PO/Mapper 映射契约 + @TableId/@TableField 陷阱 + Schema 契约 + Dubbo 数据服务**。

## 1. 模块概览

- **职责**：全域统一数据访问服务。集中承载领域 PO、MyBatis-Plus/手写 Mapper、按域拆分的 Dubbo 数据服务，屏蔽各业务模块直连库；分片模式下引导基表。
- **关键组件**：
  - `im-database-domain`：`BasePo`（公共审计/软删/乐观锁列）+ 29 个 `@TableName` PO（`ImUserPo`/`ImPrivateMessagePo`/`ImGroupMessagePo`/`ImSessionReadCursorPo`…）+ 类型处理器 `PgJsonTypeHandler`/`PgInetTypeHandler` + 视图支持类。
  - `im-database-rpc-api`：按域拆分的 Dubbo 接口（`ImUserDubboService`/`ImPrivateMessageDubboService`/`ImOutboxDubboService`/`ImSessionReadCursorDubboService`… 约 30 个）。
  - `im-database-service`：`MybatisPlusConfig`（`MetaObjectHandler` 填充 + 可选 SQL 日志）、`SecurityInnerAspect`（内部调用闸门）、`ShardTableAutoCreator`（分片引导）、`GlobalExceptionHandler`、各域 `*Service` + `*Mapper`（含 10 份手写 `*Mapper.xml`）。
- **上下游依赖**：PostgreSQL（im-core / im-system 双库）、可选 ShardingSphere（`sharding-config.yaml`）、Dubbo（对上游全部业务模块）、Leaf（ID 由 `im-starter-core` 约定，PK 多为外部雪花）。
- **对外契约**：
  - `@TableId` id-type 全局约定：yml `mybatis-plus.global-config.db-config.id-type=auto`。
  - 内部接口安全：`@SecurityInner` 方法要求 `Authorization == IMConstant.INTERNAL_CALL_FLAG`，否则 `ForbiddenException(DB_INNER_FORBIDDEN)`。
  - `ResultCode`（模块 13）：`DB_INNER_FORBIDDEN(1301403)`、`DB_OPERATION_FAILED(1301500)`、`DB_SHARD_INIT_FAILED(1301501)`、`DB_DATA_CONVERT_FAILED(1301502)`。

## 2. 测试策略（本模块）

- **契约**（主）：`SqlSchemaContractTest` 守 PO ↔ 建表脚本一致；PO 的 `@TableId` id-type 规则；手写 Mapper `resultType` 列名 ↔ PO 驼峰映射。
- **单元**：`MybatisPlusConfig` 填充逻辑（`fillIfNull` 只补空）；`PgJsonTypeHandler` 序列化往返；`SecurityInnerAspect` 放行/拦截；`GlobalExceptionHandler` 异常 → `ResultCode` 映射。
- **集成**：真库（或 Testcontainers pg）验 MP `save()` INSERT 列集、软删/乐观锁、手写 XML 查询字段填充；分片模式 `ShardTableAutoCreator` 引导基表。
- **高风险区**：① int8 雪花代理主键漏写 `ASSIGN_ID`（INSERT 缺 id → not-null 违约）；② 手写 XML `resultType` 列名不匹配 PO → 字段读出 null；③ `insertFill` 覆盖业务 `shardKey`；④ Schema 漂移（PO 改了脚本没跟上）；⑤ 内部接口越权访问。

## 3. 功能用例（按子域分表）

### 3.1 @TableId id-type 约定（雪花代理主键须 ASSIGN_ID）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| DB-001 | P0 S | 全局 `id-type=auto` | int8 雪花代理主键 PO 经 MP `save()` 插入 | PO 必须显式 `@TableId(type=IdType.ASSIGN_ID)`；否则继承 `auto` → MP 把 id 排除出 INSERT → 写入 null 违反 not-null |
| DB-002 | P0 X | — | 校验已标 `ASSIGN_ID` 的 7 个 PO | `ImFriendBlacklistPo`/`ImFriendshipPo`/`ImFriendshipRequestPo`/`ImGroupMemberPo`/`ImGroupInviteRequestPo`/`ImSessionReadCursorPo`/`ImSystemNoticeUserPo` 走 MP `save()` 且 int8 雪花 PK → 均显式 `@TableId(type=IdType.ASSIGN_ID)` |
| DB-003 | P1 X | — | bigserial 自增表 PO | 保留 `auto`（DB 自增，MP 不参与 id 赋值）正确 |
| DB-004 | P1 X | — | 贴纸 UUID / `im_outbox` PO | 各自策略：贴纸 UUID、outbox `NONE`（显式赋值），不误用 auto |
| DB-005 | P1 F | 消息经手写 XML `insert`（显式列含 `message_id`） | 插入私聊/群消息 | id 由列清单显式写入，不受 id-type 影响（区别于 MP `save()` 路径）|

### 3.2 @TableField vs resultType 映射（手写 XML 陷阱）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| DB-010 | P0 N | 手写 `<select resultType="...Po">` | 列名与 PO 驼峰属性不一致（如 `from_user_id` vs `fromId`）| MyBatis 自动映射**不认** `@TableField` 别名 → 读出 null；**必须**在 SQL 中 `AS` 别名到驼峰或改 `resultMap` |
| DB-011 | P0 F | `ImPrivateMessageMapper.selectBySession` | 查历史消息 | `from_id`/`to_id`/`session_id` 等字段非空（列名已对齐 PO，历史响应不再全空）|
| DB-012 | P1 X | 10 份手写 `*Mapper.xml` | 静态扫描每个 `resultType=PO` 的 `<select>` | 其 SELECT 列（或别名）覆盖 PO 全部 `@TableField` 驼峰属性，无隐式漏映射 |

### 3.3 MetaObjectHandler 填充（MybatisPlusConfig）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| DB-020 | P0 F | INSERT | 保存新 PO 未设审计字段 | `fillIfNull` 补 `creator/updater=""`、`createTime/updateTime=UTC now`、`deleted=false`、`version=0`、`shardKey=0L` |
| DB-021 | P0 N | INSERT，业务已显式设 `shardKey`（如 outbox 用 sessionId） | 保存 | **不覆盖**业务值（`fillIfNull` 只补空）；否则 `markSent` 按 (id,shardKey) 匹配不到行 → 静默失效 + 全量补投 |
| DB-022 | P1 F | UPDATE，无用户上下文（内部/RPC） | `updateById` | `updateFill` 刷新 `updateTime`；`updater` 为空时兜底 `"system"`，避免部分更新写 null 违反 NOT NULL |
| DB-023 | P1 F | 软删 | 逻辑删除 | `@TableLogic` 置 `deleted=true`，查询默认过滤已删；`@Version` 乐观锁并发更新冲突可检出 |

### 3.4 Schema 契约（SqlSchemaContractTest）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| DB-030 | P0 X | — | 解析 `im-database-domain` 全部 `@TableName` PO 的 `@TableId`/`@TableField` 列 | 每张表每一列都存在于**引导脚本** `im-database .../sql/schema.sql`（分片空库引导用）|
| DB-031 | P0 X | — | 同上 | 每张表每一列都存在于**权威部署脚本** `deploy/sql/*.sql`（顶层文件列并集；不递归 `manual/`、`migration/`，与 initdb 只执行顶层一致）|
| DB-032 | P1 N | PO 新增/改列 | 只改 PO 不改脚本 | 契约测试失败并汇总缺失表/列，阻止 Schema 漂移 |

### 3.5 内部调用安全（SecurityInnerAspect）

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| DB-040 | P0 S | `@SecurityInner(true)` 方法 | 请求头 `Authorization == INTERNAL_CALL_FLAG` | 放行 |
| DB-041 | P0 S | 同上 | 请求头不匹配/缺失（外部直连） | `ForbiddenException(DB_INNER_FORBIDDEN 1301403)` |
| DB-042 | P2 F | `@SecurityInner(false)` | 请求 | 不校验内部标记 |

### 3.6 Dubbo 数据服务 / 类型处理器 / 分片

| ID | 优先级/类型 | 前置 | 步骤 | 预期 |
|---|---|---|---|---|
| DB-050 | P1 F | Dubbo 消费方 | 调 `ImUserDubboService`/`ImPrivateMessageDubboService`/`ImOutboxDubboService` 等 | 出入参与 rpc-api 接口签名一致，返回 PO 字段完整（含手写查询字段）|
| DB-051 | P1 F | `PgJsonTypeHandler` | 存/取 JSON 列（消息体/extra） | 对象 ↔ JSON 往返无损（`PgJsonTypeHandlerTest`）；异常 → `DB_DATA_CONVERT_FAILED` |
| DB-052 | P2 F | `PgInetTypeHandler` | 存/取 inet 列 | IP 类型正确读写 |
| DB-053 | P1 D | 分片模式空库 | 启动 `ShardTableAutoCreator` | 依 `schema.sql` 引导基表；失败 → `DB_SHARD_INIT_FAILED` |
| DB-054 | P2 F | `GlobalExceptionHandler` | 触发持久化异常 | 归一化为 `DB_OPERATION_FAILED` + 明细，不裸抛栈到调用方 |

## 4. 非功能（按模块裁剪）

| ID | 优先级/类型 | 场景 | 预期 |
|---|---|---|---|
| DB-060 | P1 C | 乐观锁并发 | 并发 `updateById` 同行，`@Version` 使后到者失败，无丢更新 |
| DB-061 | P2 P | 批量写 | `MybatisBatchExecutor` 批量插入性能优于逐条；`insertFill` 每行正确 |
| DB-062 | P2 X | 双库归属 | `im_*` 前缀表落 im-core、`sys_*` 落 im-system，脚本编号命名与库归属一致（见 SQL 部署布局约定）|

## 5. 现有自动化基线 + 缺口

**已有测试类**（`im-database-service/src/test`）：

| 测试类 | 覆盖 |
|---|---|
| `SqlSchemaContractTest` | PO ↔ 引导脚本 + 部署脚本列并集双向契约（DB-030~032）|
| `PgJsonTypeHandlerTest` | JSON 类型处理器往返（DB-051）|
| `GlobalExceptionHandlerTest` | 异常 → ResultCode 映射（DB-054 部分）|

**缺口与补测建议**：
- **P0**：`@TableId` id-type 约定无静态守护 → 补 DB-001/002（扫描全部 int8 雪花 PK PO 是否显式 `ASSIGN_ID`，防回归再犯 null 违约）。
- **P0**：手写 XML `resultType` ↔ PO 驼峰无契约测 → 补 DB-010/012（静态解析 10 份 `*Mapper.xml` 的 SELECT 列/别名覆盖 PO `@TableField`）。
- **P0**：`MybatisPlusConfig.insertFill` 的 `shardKey` 不覆盖逻辑无测 → 补 DB-020/021（这是 outbox markSent 失效的根因，须回归守护）。
- **P1**：`SecurityInnerAspect` 无测 → 补 DB-040/041（内部接口越权）。
- **P1**：Dubbo 数据服务契约无系统性断言 → 补 DB-050（rpc-api 签名 + 字段完整性）。

## 6. 追溯

| 需求 | 用例 ID | 自动化 |
|---|---|---|
| id-type 约定（ASSIGN_ID）| DB-001~005 | 缺（补）|
| @TableField vs resultType 映射 | DB-010~012 | 缺（补）|
| MetaObjectHandler 填充 | DB-020~023 | 缺（补）|
| Schema 契约 | DB-030~032 | `SqlSchemaContractTest` |
| 内部调用安全 | DB-040~042 | 缺（补）|
| Dubbo 服务/类型处理器/分片 | DB-050~054 | `PgJsonTypeHandlerTest`/`GlobalExceptionHandlerTest`（部分）|
| 并发/批量/双库（NFR）| DB-060~062 | 缺 |

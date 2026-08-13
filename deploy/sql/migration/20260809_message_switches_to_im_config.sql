-- ============================================================
-- 迁移：消息类开关 sys_config(管理库 im-system) → im_config(业务库 im-core)，统一为一张表
--
--   背景：消息发送链路的运行时开关此前散落在管理库 sys_config（快照 im:system:config:all，行包装
--   JSON），im-message/im-business 的 SystemRuntimeConfigReader 读取。现统一到业务库 im_config
--   （快照 im:config:all，config_value 裸串），并加 scope：BOTH 者随登录 clientConfig 下发客户端。
--
--   ⚠ 本文件跨两个库，请用**能同时连 im-core 与 im-system 的账号**（部署超管）一次执行：
--        psql -h <host> -U <superuser> -f 20260809_message_switches_to_im_config.sql
--   文件内用 \c 在两库间切换；\c 会重连，故无法跨库 SELECT。已折进基表 deploy/sql/19-core-config.sql
--   （im_config 种子）与 92-seed-system-admin-menus.sql（sys_config 已移除对应行），本文件供**已初始化**的库增量执行。
--
--   幂等：im_config 侧 INSERT ... WHERE NOT EXISTS；sys_config 侧 UPDATE ... WHERE deleted = 0。可重复执行。
--   ⚠ 值保留：本迁移把 im_config 侧种子为**默认值**（cross-DB 无法读取 sys_config 现值）。若运维曾在后台
--     改过这些开关（如把 max-length 调成 1000），执行后请在「IM 运行时配置」后台把改过的值重新填一次。
-- ============================================================

-- ------------------------------------------------------------
-- Part 1 / 业务库 im-core：把 8 个消息类开关灌入 im_config（默认值，幂等）
-- ------------------------------------------------------------

BEGIN;

-- 存量库可能只有旧版 im_config；必须先补齐表结构，再写入带 scope 的配置。
-- 异常旧值按最小暴露原则收敛为 SERVER，避免配置被错误下发到客户端。
ALTER TABLE "public"."im_config"
    ADD COLUMN IF NOT EXISTS "scope" varchar(16) NOT NULL DEFAULT 'SERVER';
ALTER TABLE "public"."im_config"
    ALTER COLUMN "scope" SET DEFAULT 'SERVER';

UPDATE "public"."im_config"
SET "scope" = 'SERVER'
WHERE "scope" IS NULL
   OR "scope" NOT IN ('SERVER', 'CLIENT', 'BOTH');

ALTER TABLE "public"."im_config"
    ALTER COLUMN "scope" SET NOT NULL;

ALTER TABLE "public"."im_config"
    DROP CONSTRAINT IF EXISTS "ck_im_config_scope";
ALTER TABLE "public"."im_config"
    ADD CONSTRAINT "ck_im_config_scope"
        CHECK ("scope" IN ('SERVER', 'CLIENT', 'BOTH'));

INSERT INTO "public"."im_config" (config_key, config_name, config_value, value_type, scope, enabled, description)
SELECT v.config_key, v.config_name, v.config_value, v.value_type, v.scope, true, v.description
FROM (VALUES
    ('im.message.max-length', '单条消息最大长度', '500', 'number', 'BOTH',
        '文本消息最大字符数：发送链路强校验，客户端输入框据此拦截超长。'),
    ('im.message.image.enabled', '图片消息开关', 'true', 'boolean', 'BOTH',
        '图片消息发送能力：关闭后服务端拒收、客户端隐藏图片入口。'),
    ('im.message.voice.enabled', '语音消息开关', 'true', 'boolean', 'BOTH',
        '语音消息发送能力：关闭后服务端拒收、客户端隐藏语音入口。'),
    ('im.message.recall.enabled', '消息撤回开关', 'true', 'boolean', 'BOTH',
        '普通消息是否允许撤回：关闭后客户端隐藏撤回菜单、服务端拒绝撤回。'),
    ('message.recall.timeout-sec', '消息撤回时限', '120', 'number', 'BOTH',
        '普通消息允许撤回的时间窗口（秒）；群聊可被群扩展 recall_timeout_sec 覆盖。'),
    ('im.message.read-receipt.enabled', '消息已读回执', 'true', 'boolean', 'BOTH',
        '会话已读回执能力：平台与客户端同源开关。'),
    ('im.group.max-members', '最大群组人数', '500', 'number', 'BOTH',
        '群聊最大成员数：服务端强校验，客户端用于创建/邀请提示。'),
    ('im.message.sensitive-filter.enabled', '消息敏感词过滤', 'true', 'boolean', 'SERVER',
        '消息发送链路是否执行敏感词过滤（服务端专用）。')
) AS v(config_key, config_name, config_value, value_type, scope, description)
WHERE NOT EXISTS (
    SELECT 1 FROM "public"."im_config" c WHERE c.config_key = v.config_key AND c.deleted = false
);

COMMIT;

-- ------------------------------------------------------------
-- Part 2 / 管理库 im-system：软删 sys_config 中已迁走的消息类开关行
--   （仅 8 个已迁移键；history-retention-days / send-rate-limit-per-minute / image.max-size-mb
--    仍由服务端消费，保留不动）
-- ------------------------------------------------------------

BEGIN;

UPDATE sys_config
SET deleted = 1,
    updated_at = NOW()
WHERE deleted = 0
  AND config_key IN (
      'im.message.max-length',
      'im.message.image.enabled',
      'im.message.voice.enabled',
      'im.message.recall.enabled',
      'message.recall.timeout-sec',
      'im.message.read-receipt.enabled',
      'im.group.max-members',
      'im.message.sensitive-filter.enabled'
  );

COMMIT;

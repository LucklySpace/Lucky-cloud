-- ============================================================
-- Lucky Cloud · 业务 · IM 运行时配置（im_config）
-- 目标库：im-core（docker initdb 默认库 POSTGRES_DB，无需切库）
-- 列注释：业务含义[：码值][（单位…）]；默认值/必填见 DDL。
--
-- 与管理库 im-system 的 sys_config（后台系统参数）分离：本表在**业务库 im-core**，
-- 承载 IM 运行链路的结构化配置（如短信渠道 sms.channels），由 im-system 后台
-- （经 im 数据源）管理，保存后发布 Redis 快照 im:config:all（Hash，field=config_key、
-- value=config_value 裸串），im-auth 等 IM 服务只读快照、不直连库。
-- ============================================================
-- ----------------------------
-- Table structure for im_config
-- ----------------------------
CREATE TABLE IF NOT EXISTS "public"."im_config" (
    "id" BIGSERIAL PRIMARY KEY,
    "config_key" varchar(128) COLLATE "pg_catalog"."default" NOT NULL,
    "config_name" varchar(128) COLLATE "pg_catalog"."default" NOT NULL,
    "config_value" text COLLATE "pg_catalog"."default" NOT NULL DEFAULT '{}',
    "value_type" varchar(32) COLLATE "pg_catalog"."default" NOT NULL DEFAULT 'json',
    "scope" varchar(16) COLLATE "pg_catalog"."default" NOT NULL DEFAULT 'SERVER',
    "enabled" bool NOT NULL DEFAULT true,
    "description" varchar(1024) COLLATE "pg_catalog"."default",
    "create_time" timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "update_time" timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "deleted" bool NOT NULL DEFAULT false
)
;

-- 存量库补列（顶层权威 DDL 用 CREATE IF NOT EXISTS 不会给旧库加列，故幂等 ALTER 兜底）
ALTER TABLE "public"."im_config" ADD COLUMN IF NOT EXISTS "scope" varchar(16) NOT NULL DEFAULT 'SERVER';
-- 可见范围只允许三值：坏值在入库层即被拒，杜绝把服务端密钥误标成客户端可见
ALTER TABLE "public"."im_config" DROP CONSTRAINT IF EXISTS "ck_im_config_scope";
ALTER TABLE "public"."im_config" ADD CONSTRAINT "ck_im_config_scope" CHECK ("scope" IN ('SERVER','CLIENT','BOTH'));

CREATE UNIQUE INDEX IF NOT EXISTS "uk_im_config_key" ON "public"."im_config" ("config_key") WHERE deleted = false;

COMMENT ON COLUMN "public"."im_config"."id" IS '主键';
COMMENT ON COLUMN "public"."im_config"."config_key" IS '配置键（如 sms.channels，唯一）';
COMMENT ON COLUMN "public"."im_config"."config_name" IS '配置名称（后台展示）';
COMMENT ON COLUMN "public"."im_config"."config_value" IS '配置值（value_type=json 时为 JSON 串）';
COMMENT ON COLUMN "public"."im_config"."value_type" IS '值类型：json/string/number/boolean';
COMMENT ON COLUMN "public"."im_config"."scope" IS '可见范围：SERVER=平台专用(不下发客户端)/CLIENT=客户端专用/BOTH=平台+客户端共享。默认 SERVER=拒绝下发，凭证类天然不外泄';
COMMENT ON COLUMN "public"."im_config"."enabled" IS '是否启用：禁用行不发布到 Redis 快照';
COMMENT ON COLUMN "public"."im_config"."description" IS '配置说明（含 JSON 结构约定）';
COMMENT ON COLUMN "public"."im_config"."create_time" IS '创建时间';
COMMENT ON COLUMN "public"."im_config"."update_time" IS '更新时间';
COMMENT ON COLUMN "public"."im_config"."deleted" IS '逻辑删除';
COMMENT ON TABLE "public"."im_config" IS 'IM 运行时配置表（im-system 后台管理，经 Redis 快照 im:config:all 下发）';

-- ----------------------------
-- Seed: 短信多渠道配置（im-push 通知中心 SMS 渠道消费；im-auth 登录验证码经 NotificationRpcService 委托到 im-push）
-- config_value 完整示例（字段与 im-push lucky.im.notify.sms 同形；厂商模板按通知模板 code 映射）：
-- {
--   "defaultCountryCode": "86",
--   "routes": {"domestic": ["aliyun", "tencent"], "international": ["twilio", "vonage"]},
--   "aliyun":  {"accessKeyId": "LTAI...", "accessKeySecret": "...", "signName": "Lucky",
--               "templates": {"verify.code": "SMS_123"}},
--   "tencent": {"secretId": "AKID...", "secretKey": "...", "sdkAppId": "1400...", "signName": "Lucky", "region": "ap-guangzhou",
--               "templates": {"verify.code": {"id": "123456", "params": ["code", "minutes"]}}},
--   "twilio":  {"accountSid": "AC...", "authToken": "...", "from": "+15005550006"},
--   "vonage":  {"apiKey": "...", "apiSecret": "...", "from": "Lucky"},
--   "genericHttp": {"endpoint": "https://sms-gw.example.com/send", "apiKey": "...", "phoneField": "phone", "textField": "text"},
--   "console": {"enabled": false}
-- }
-- 国际渠道/通用网关直接发通知模板渲染后的正文（正文在 im_push_template，不在此配置）。
-- 空对象 {} = 全走 im-push yml 兜底；出现的段整段覆盖 yml 同名段。
-- ----------------------------
INSERT INTO "public"."im_config" (config_key, config_name, config_value, value_type, enabled, description)
SELECT 'sms.channels', '短信渠道配置', '{}', 'json', true,
       '短信多渠道(国内 aliyun/tencent、国际 twilio/vonage、通用 genericHttp)凭证/路由/厂商模板映射，im-push 通知中心 SMS 渠道消费(登录验证码亦经此)。JSON 段整段覆盖 im-push yml 兜底；空对象 {} 表示全走 yml。结构见 deploy/sql/19-core-config.sql 注释。'
WHERE NOT EXISTS (
    SELECT 1 FROM "public"."im_config" WHERE config_key = 'sms.channels' AND deleted = false
);

-- ----------------------------
-- Seed: 邮件渠道配置（im-push 通知中心 EMAIL 渠道消费，覆盖 im-push yml lucky.im.notify.email）
-- config_value 示例：
-- {"enabled": true, "host": "smtp.example.com", "port": 587, "ssl": false,
--  "username": "noreply@example.com", "password": "...", "from": "Lucky <noreply@example.com>"}
-- 空对象 {} = 全走 im-push yml 兜底；出现的字段覆盖 yml 同名字段（后台保存时密码留空 = 沿用已存值）。
-- ----------------------------
INSERT INTO "public"."im_config" (config_key, config_name, config_value, value_type, enabled, description)
SELECT 'notify.email', '邮件渠道配置', '{}', 'json', true,
       '通知中心 EMAIL 渠道 SMTP 配置(host/port/ssl/username/password/from/enabled)，im-push 消费。字段覆盖 im-push yml 兜底；空对象 {} 表示全走 yml。'
WHERE NOT EXISTS (
    SELECT 1 FROM "public"."im_config" WHERE config_key = 'notify.email' AND deleted = false
);

-- ----------------------------
-- Seed: 地图供应商配置（im-lbs 消费,键 lbs.map）
-- config_value 示例：{"provider":"amap","amap":{"key":"你的高德key"}}
-- 空对象 {} = 全走 im-lbs yml 兜底(未配 amap key 时自动降级 osm)。
-- ----------------------------
INSERT INTO "public"."im_config" (config_key, config_name, config_value, value_type, enabled, description)
SELECT 'lbs.map', '地图供应商配置', '{}', 'json', true,
       '地图数据供应商(amap 主/osm 兜底)与 key。JSON 段整段覆盖 im-lbs yml；空对象 {} 表示全走 yml。结构见 deploy/sql/19-core-config.sql 注释。'
WHERE NOT EXISTS (
    SELECT 1 FROM "public"."im_config" WHERE config_key = 'lbs.map' AND deleted = false
);

-- ----------------------------
-- Seed: 客户端功能开关（scope=CLIENT，仅下发客户端，随登录响应 clientConfig 返回）
-- 示例：控制客户端 UI 的功能可见性，属非敏感、纯客户端消费的配置。
-- 平台需强制的策略应另建 scope=BOTH 的配置（平台读+客户端读同源）。
-- ----------------------------
INSERT INTO "public"."im_config" (config_key, config_name, config_value, value_type, scope, enabled, description)
SELECT 'client.features', '客户端功能开关', '{"voiceCall":true,"videoCall":true,"moments":true,"translate":true}', 'json', 'CLIENT', true,
       '客户端 UI 功能可见性开关（非敏感），登录时经 clientConfig 下发；平台不据此鉴权。'
WHERE NOT EXISTS (
    SELECT 1 FROM "public"."im_config" WHERE config_key = 'client.features' AND deleted = false
);

-- ----------------------------
-- Seed: 消息类运行时开关（原在管理库 sys_config，2026-08 迁入本表统一为一张表）
--   · scope=BOTH：平台强校验 + 客户端可感知（随登录 clientConfig 下发），两侧读同源，语义一致
--   · scope=SERVER：仅服务端消费（敏感词过滤），不下发客户端
--   config_value 为裸串（'true'/'500'…），im-message/im-business 的 SystemRuntimeConfigReader
--   读快照 im:config:all 直接按 boolean/number 解析；value_type 仅供后台展示与客户端自解析。
--   只迁移「消息发送链路真正消费」的开关；service 专用项（history-retention-days /
--   send-rate-limit-per-minute）与 im-system OSS 自读的 image.max-size-mb 仍留在 sys_config。
--   存量库迁移见 deploy/sql/migration/20260809_message_switches_to_im_config.sql。
-- ----------------------------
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
    ('im.risk.report.enabled', '用户举报功能开关', 'true', 'boolean', 'BOTH',
     '用户举报能力：关闭后客户端隐藏举报入口、服务端拒绝举报提交。'),
    ('im.risk.appeal.enabled', '处罚申诉功能开关', 'true', 'boolean', 'BOTH',
     '处罚申诉能力：关闭后客户端隐藏申诉入口、服务端拒绝申诉提交。'),
    ('im.message.sensitive-filter.enabled', '消息敏感词过滤', 'true', 'boolean', 'SERVER',
        '消息发送链路是否执行敏感词过滤（服务端专用）。')
) AS v(config_key, config_name, config_value, value_type, scope, description)
WHERE NOT EXISTS (
    SELECT 1 FROM "public"."im_config" c WHERE c.config_key = v.config_key AND c.deleted = false
);

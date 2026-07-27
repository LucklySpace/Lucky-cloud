-- ============================================================
-- Lucky Cloud · 业务 · IM 运行时配置（im_config）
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
    "enabled" bool NOT NULL DEFAULT true,
    "description" varchar(1024) COLLATE "pg_catalog"."default",
    "create_time" timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "update_time" timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "deleted" bool NOT NULL DEFAULT false
)
;

CREATE UNIQUE INDEX IF NOT EXISTS "uk_im_config_key" ON "public"."im_config" ("config_key") WHERE deleted = false;

COMMENT ON COLUMN "public"."im_config"."id" IS '主键';
COMMENT ON COLUMN "public"."im_config"."config_key" IS '配置键（如 sms.channels，唯一）';
COMMENT ON COLUMN "public"."im_config"."config_name" IS '配置名称（后台展示）';
COMMENT ON COLUMN "public"."im_config"."config_value" IS '配置值（value_type=json 时为 JSON 串）';
COMMENT ON COLUMN "public"."im_config"."value_type" IS '值类型：json/string/number/boolean';
COMMENT ON COLUMN "public"."im_config"."enabled" IS '是否启用：禁用行不发布到 Redis 快照';
COMMENT ON COLUMN "public"."im_config"."description" IS '配置说明（含 JSON 结构约定）';
COMMENT ON COLUMN "public"."im_config"."create_time" IS '创建时间';
COMMENT ON COLUMN "public"."im_config"."update_time" IS '更新时间';
COMMENT ON COLUMN "public"."im_config"."deleted" IS '逻辑删除';
COMMENT ON TABLE "public"."im_config" IS 'IM 运行时配置表（im-system 后台管理，经 Redis 快照 im:config:all 下发）';

-- ----------------------------
-- Seed: 短信多渠道配置（im-auth 消费）
-- config_value 完整示例：
-- {
--   "defaultCountryCode": "86",
--   "routes": {"domestic": ["aliyun", "tencent"], "international": ["twilio", "vonage"]},
--   "aliyun":  {"accessKeyId": "LTAI...", "accessKeySecret": "...", "signName": "Lucky", "templateCode": "SMS_123"},
--   "tencent": {"secretId": "AKID...", "secretKey": "...", "sdkAppId": "1400...", "signName": "Lucky", "templateId": "123456", "region": "ap-guangzhou"},
--   "twilio":  {"accountSid": "AC...", "authToken": "...", "from": "+15005550006"},
--   "vonage":  {"apiKey": "...", "apiSecret": "...", "from": "Lucky"},
--   "console": {"enabled": false}
-- }
-- 空对象 {} = 全走 im-auth yml 兜底；出现的段整段覆盖 yml 同名段。
-- ----------------------------
INSERT INTO "public"."im_config" (config_key, config_name, config_value, value_type, enabled, description)
SELECT 'sms.channels', '短信渠道配置', '{}', 'json', true,
       '短信多渠道(国内 aliyun/tencent、国际 twilio/vonage)凭证与路由。JSON 段整段覆盖 im-auth yml 兜底；空对象 {} 表示全走 yml。结构见 deploy/sql/19-business-config.sql 注释。'
WHERE NOT EXISTS (
    SELECT 1 FROM "public"."im_config" WHERE config_key = 'sms.channels' AND deleted = false
);

-- ----------------------------
-- Seed: 地图供应商配置（im-lbs 消费,键 lbs.map）
-- config_value 示例：{"provider":"amap","amap":{"key":"你的高德key"}}
-- 空对象 {} = 全走 im-lbs yml 兜底(未配 amap key 时自动降级 osm)。
-- ----------------------------
INSERT INTO "public"."im_config" (config_key, config_name, config_value, value_type, enabled, description)
SELECT 'lbs.map', '地图供应商配置', '{}', 'json', true,
       '地图数据供应商(amap 主/osm 兜底)与 key。JSON 段整段覆盖 im-lbs yml；空对象 {} 表示全走 yml。结构见 deploy/sql/19-business-config.sql 注释。'
WHERE NOT EXISTS (
    SELECT 1 FROM "public"."im_config" WHERE config_key = 'lbs.map' AND deleted = false
);

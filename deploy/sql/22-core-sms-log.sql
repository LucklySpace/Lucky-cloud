-- ============================================================
-- Lucky Cloud · 业务 · 短信发送记录（im-push 通知中心 SMS 渠道落库，im-system 后台查询/统计/运维）
-- 目标库：im-core（docker initdb 默认库 POSTGRES_DB，无需切库）
-- 列注释：业务含义[：码值][（单位…）]；默认值/必填见 DDL。
--
-- 手机号只存 SHA-256 摘要（查询用）+ 脱敏串（展示用），永不落明文；验证码永不入表。
-- 审计表：顺序写、只增不改主键，故用 bigserial 自增（不依赖发号服务）。
-- ============================================================

-- ----------------------------
-- Table structure for im_sms_send_log
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_sms_send_log";
CREATE TABLE "public"."im_sms_send_log" (
    "id"           bigserial    NOT NULL,
    "task_id"      varchar(64)  COLLATE "pg_catalog"."default" NOT NULL,
    "phone_hash"   varchar(64)  COLLATE "pg_catalog"."default" NOT NULL,
    "phone_masked" varchar(20)  COLLATE "pg_catalog"."default" NOT NULL,
    "country_code" varchar(8)   COLLATE "pg_catalog"."default",
    "scene"        varchar(32)  COLLATE "pg_catalog"."default" NOT NULL DEFAULT 'LOGIN',
    "lane"         varchar(16)  COLLATE "pg_catalog"."default",
    "channel"      varchar(32)  COLLATE "pg_catalog"."default",
    "status"       varchar(16)  COLLATE "pg_catalog"."default" NOT NULL DEFAULT 'ACCEPTED',
    "attempts"     int4         NOT NULL DEFAULT 0,
    "error_code"   varchar(64)  COLLATE "pg_catalog"."default",
    "error_msg"    varchar(256) COLLATE "pg_catalog"."default",
    "client_ip"    varchar(64)  COLLATE "pg_catalog"."default",
    "device_id"    varchar(128) COLLATE "pg_catalog"."default",
    "accepted_at"  timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "sent_at"      timestamp(3),
    "shard_key"    int8         NOT NULL DEFAULT 0,
    "creator"      varchar(64)  COLLATE "pg_catalog"."default" NOT NULL DEFAULT ''::character varying,
    "create_time"  timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "updater"      varchar(64)  COLLATE "pg_catalog"."default" NOT NULL DEFAULT ''::character varying,
    "update_time"  timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "deleted"      bool         NOT NULL DEFAULT false,
    CONSTRAINT "pk_im_sms_send_log" PRIMARY KEY ("id")
);

-- 受理时以 task_id 落 ACCEPTED，投递终态按 task_id 回改，故须唯一
CREATE UNIQUE INDEX "uk_im_sms_send_log_task" ON "public"."im_sms_send_log" ("task_id");
-- 按手机号查历史（脱敏展示但用哈希精确定位）
CREATE INDEX "idx_im_sms_send_log_phone" ON "public"."im_sms_send_log" ("phone_hash", "create_time" DESC);
-- 统计看板：按状态/渠道/时间聚合
CREATE INDEX "idx_im_sms_send_log_status" ON "public"."im_sms_send_log" ("status", "create_time" DESC);
CREATE INDEX "idx_im_sms_send_log_channel" ON "public"."im_sms_send_log" ("channel", "create_time" DESC);
CREATE INDEX "idx_im_sms_send_log_time" ON "public"."im_sms_send_log" ("create_time" DESC);

COMMENT ON COLUMN "public"."im_sms_send_log"."id" IS '主键ID（自增）';
COMMENT ON COLUMN "public"."im_sms_send_log"."task_id" IS '发送任务ID（outbox 任务，贯穿受理/投递审计主线索）';
COMMENT ON COLUMN "public"."im_sms_send_log"."phone_hash" IS '手机号 SHA-256 摘要（查询定位用，不落明文）';
COMMENT ON COLUMN "public"."im_sms_send_log"."phone_masked" IS '脱敏手机号（如 138****8000，展示用）';
COMMENT ON COLUMN "public"."im_sms_send_log"."country_code" IS '国家码（不含 +，如 86 / 1）';
COMMENT ON COLUMN "public"."im_sms_send_log"."scene" IS '业务场景：LOGIN 等';
COMMENT ON COLUMN "public"."im_sms_send_log"."lane" IS '泳道：domestic 国内 / international 国际';
COMMENT ON COLUMN "public"."im_sms_send_log"."channel" IS '实际发送（或最后尝试）渠道：aliyun/tencent/twilio/vonage/console';
COMMENT ON COLUMN "public"."im_sms_send_log"."status" IS '状态：ACCEPTED 受理/SENT 已发出/FAILED 失败重试中/DEAD 终态失败/EXPIRED 过期弃投';
COMMENT ON COLUMN "public"."im_sms_send_log"."attempts" IS '投递尝试轮数';
COMMENT ON COLUMN "public"."im_sms_send_log"."error_code" IS '失败错误码（渠道 HTTP 状态或业务码）';
COMMENT ON COLUMN "public"."im_sms_send_log"."error_msg" IS '失败原因（脱敏，不含凭证）';
COMMENT ON COLUMN "public"."im_sms_send_log"."client_ip" IS '请求客户端 IP';
COMMENT ON COLUMN "public"."im_sms_send_log"."device_id" IS '请求设备 ID';
COMMENT ON COLUMN "public"."im_sms_send_log"."accepted_at" IS '受理时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_sms_send_log"."sent_at" IS '发出时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_sms_send_log"."shard_key" IS '分片键预留';
COMMENT ON TABLE "public"."im_sms_send_log" IS '短信发送记录（im-push 通知中心落库，后台查询/统计/运维）';

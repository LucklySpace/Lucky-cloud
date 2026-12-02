-- ============================================================
-- Lucky Cloud · 业务 · 邮件发送记录（im-push 通知中心 EMAIL 渠道落库，im-system 后台查询/统计）
-- 目标库：im-core（docker initdb 默认库 POSTGRES_DB，无需切库）
-- 列注释：业务含义[：码值][（单位…）]；默认值/必填见 DDL。
--
-- 邮箱只存 SHA-256 摘要（查询用）+ 脱敏串（展示用），永不落明文；正文（含验证码）永不入表，只落主题。
-- 审计表：一次投递一行（EMAIL 渠道同步 SMTP 投递、无重试轮次），bigserial 自增（不依赖发号服务）。
-- ============================================================

-- ----------------------------
-- Table structure for im_email_send_log
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_email_send_log";
CREATE TABLE "public"."im_email_send_log" (
    "id"            bigserial    NOT NULL,
    "task_id"       varchar(64)  COLLATE "pg_catalog"."default" NOT NULL,
    "email_hash"    varchar(64)  COLLATE "pg_catalog"."default" NOT NULL,
    "email_masked"  varchar(128) COLLATE "pg_catalog"."default" NOT NULL,
    "template_code" varchar(64)  COLLATE "pg_catalog"."default",
    "scene"         varchar(32)  COLLATE "pg_catalog"."default" NOT NULL DEFAULT 'NOTIFY',
    "subject"       varchar(255) COLLATE "pg_catalog"."default",
    "status"        varchar(16)  COLLATE "pg_catalog"."default" NOT NULL DEFAULT 'SENT',
    "error_msg"     varchar(256) COLLATE "pg_catalog"."default",
    "sent_at"       timestamp(3),
    "shard_key"     int8         NOT NULL DEFAULT 0,
    "creator"       varchar(64)  COLLATE "pg_catalog"."default" NOT NULL DEFAULT ''::character varying,
    "create_time"   timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "updater"       varchar(64)  COLLATE "pg_catalog"."default" NOT NULL DEFAULT ''::character varying,
    "update_time"   timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "deleted"       bool         NOT NULL DEFAULT false,
    CONSTRAINT "pk_im_email_send_log" PRIMARY KEY ("id")
);

CREATE UNIQUE INDEX "uk_im_email_send_log_task" ON "public"."im_email_send_log" ("task_id");
CREATE INDEX "idx_im_email_send_log_email" ON "public"."im_email_send_log" ("email_hash", "create_time" DESC);
CREATE INDEX "idx_im_email_send_log_status" ON "public"."im_email_send_log" ("status", "create_time" DESC);
CREATE INDEX "idx_im_email_send_log_time" ON "public"."im_email_send_log" ("create_time" DESC);

COMMENT ON COLUMN "public"."im_email_send_log"."id" IS '主键ID（自增）';
COMMENT ON COLUMN "public"."im_email_send_log"."task_id" IS '投递任务ID（通知中心生成，唯一）';
COMMENT ON COLUMN "public"."im_email_send_log"."email_hash" IS '邮箱 SHA-256 摘要（小写归一后计算，查询定位用，不落明文）';
COMMENT ON COLUMN "public"."im_email_send_log"."email_masked" IS '脱敏邮箱（如 a***e@example.com，展示用）';
COMMENT ON COLUMN "public"."im_email_send_log"."template_code" IS '通知模板 code（如 verify.code）';
COMMENT ON COLUMN "public"."im_email_send_log"."scene" IS '业务场景：调用方 context.scene，缺省 NOTIFY';
COMMENT ON COLUMN "public"."im_email_send_log"."subject" IS '邮件主题（渲染后，正文不落库）';
COMMENT ON COLUMN "public"."im_email_send_log"."status" IS '状态：SENT 已提交 SMTP/FAILED 投递失败';
COMMENT ON COLUMN "public"."im_email_send_log"."error_msg" IS '失败原因（脱敏，不含凭证）';
COMMENT ON COLUMN "public"."im_email_send_log"."sent_at" IS '发出时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_email_send_log"."shard_key" IS '分片键预留';
COMMENT ON TABLE "public"."im_email_send_log" IS '邮件发送记录（im-push 通知中心落库，后台查询/统计）';

-- 通知中心后台对齐：① im_config 增 notify.email（EMAIL 渠道 SMTP 热配，im-push 消费）② 邮件发送记录表 im_email_send_log
-- 幂等可重复执行；权威 DDL 见 deploy/sql/19-core-config.sql、24-core-email-log.sql。
INSERT INTO "public"."im_config" (config_key, config_name, config_value, value_type, enabled, description)
SELECT 'notify.email', '邮件渠道配置', '{}', 'json', true,
       '通知中心 EMAIL 渠道 SMTP 配置(host/port/ssl/username/password/from/enabled)，im-push 消费。字段覆盖 im-push yml 兜底；空对象 {} 表示全走 yml。'
WHERE NOT EXISTS (SELECT 1 FROM "public"."im_config" WHERE config_key = 'notify.email' AND deleted = false);

CREATE TABLE IF NOT EXISTS "public"."im_email_send_log" (
    "id"            bigserial    NOT NULL,
    "task_id"       varchar(64)  NOT NULL,
    "email_hash"    varchar(64)  NOT NULL,
    "email_masked"  varchar(128) NOT NULL,
    "template_code" varchar(64),
    "scene"         varchar(32)  NOT NULL DEFAULT 'NOTIFY',
    "subject"       varchar(255),
    "status"        varchar(16)  NOT NULL DEFAULT 'SENT',
    "error_msg"     varchar(256),
    "sent_at"       timestamp(3),
    "shard_key"     int8         NOT NULL DEFAULT 0,
    "creator"       varchar(64)  NOT NULL DEFAULT '',
    "create_time"   timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "updater"       varchar(64)  NOT NULL DEFAULT '',
    "update_time"   timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "deleted"       bool         NOT NULL DEFAULT false,
    CONSTRAINT "pk_im_email_send_log" PRIMARY KEY ("id")
);
CREATE UNIQUE INDEX IF NOT EXISTS "uk_im_email_send_log_task" ON "public"."im_email_send_log" ("task_id");
CREATE INDEX IF NOT EXISTS "idx_im_email_send_log_email" ON "public"."im_email_send_log" ("email_hash", "create_time" DESC);
CREATE INDEX IF NOT EXISTS "idx_im_email_send_log_status" ON "public"."im_email_send_log" ("status", "create_time" DESC);
CREATE INDEX IF NOT EXISTS "idx_im_email_send_log_time" ON "public"."im_email_send_log" ("create_time" DESC);
COMMENT ON TABLE "public"."im_email_send_log" IS '邮件发送记录（im-push 通知中心落库，后台查询/统计）';

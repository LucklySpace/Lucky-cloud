-- im-risk 在线决策服务增量迁移；目标库 im-core；幂等可重复执行。
BEGIN;

ALTER TABLE "public"."im_risk_login_rule"
    ADD COLUMN IF NOT EXISTS "dimension" varchar(32) NOT NULL DEFAULT 'ACCOUNT',
    ADD COLUMN IF NOT EXISTS "score" int2 NOT NULL DEFAULT 30;

ALTER TABLE "public"."im_risk_rate_limit_rule"
    ADD COLUMN IF NOT EXISTS "dimension" varchar(32) NOT NULL DEFAULT 'USER',
    ADD COLUMN IF NOT EXISTS "score" int2 NOT NULL DEFAULT 50;

CREATE TABLE IF NOT EXISTS "public"."im_risk_event" (
    "id"               bigserial     PRIMARY KEY,
    "event_id"         varchar(64)   NOT NULL,
    "scene"            varchar(32)   NOT NULL,
    "user_id"          int8,
    "device_id"        varchar(128),
    "ip"               varchar(64),
    "target_id"        varchar(128),
    "action"           varchar(16)   NOT NULL,
    "risk_level"       varchar(16)   NOT NULL,
    "score"            int2          NOT NULL DEFAULT 0,
    "reason_code"      varchar(64)   NOT NULL,
    "risk_tags"        varchar(512)  NOT NULL DEFAULT '[]',
    "matched_rule_ids" varchar(512)  NOT NULL DEFAULT '[]',
    "decision_micros"  int8          NOT NULL DEFAULT 0,
    "create_time"      timestamp(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    CONSTRAINT "uk_im_risk_event_id" UNIQUE ("event_id"),
    CONSTRAINT "ck_im_risk_event_score" CHECK ("score" BETWEEN 0 AND 100)
);

ALTER TABLE "public"."im_risk_event"
    ADD COLUMN IF NOT EXISTS "risk_tags" varchar(512) NOT NULL DEFAULT '[]';

CREATE TABLE IF NOT EXISTS "public"."im_risk_rule" (
    "id" bigserial PRIMARY KEY,
    "rule_code" varchar(64) NOT NULL UNIQUE,
    "rule_name" varchar(128) NOT NULL,
    "biz_scene" varchar(32) NOT NULL,
    "conditions" jsonb NOT NULL,
    "score" int2 NOT NULL DEFAULT 0,
    "action" varchar(16) NOT NULL DEFAULT 'RECORD',
    "risk_tags" text[] NOT NULL DEFAULT '{}',
    "priority" int4 NOT NULL DEFAULT 0,
    "rule_version" int8 NOT NULL DEFAULT 1,
    "status" int2 NOT NULL DEFAULT 1,
    "description" varchar(500),
    "create_time" timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "update_time" timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "deleted" bool NOT NULL DEFAULT false,
    CONSTRAINT "ck_im_risk_rule_score" CHECK ("score" BETWEEN 0 AND 100),
    CONSTRAINT "ck_im_risk_rule_action" CHECK ("action" IN ('ALLOW','RECORD','CHALLENGE','REVIEW','THROTTLE','REJECT','BAN')),
    CONSTRAINT "ck_im_risk_rule_conditions" CHECK (jsonb_typeof("conditions") = 'array')
);

CREATE TABLE IF NOT EXISTS "public"."im_risk_profile" (
    "id" bigserial PRIMARY KEY,
    "subject_type" varchar(16) NOT NULL,
    "subject_key" varchar(128) NOT NULL,
    "risk_score" int2 NOT NULL DEFAULT 0,
    "risk_tags" text[] NOT NULL DEFAULT '{}',
    "feature_data" jsonb NOT NULL DEFAULT '{}',
    "expire_at" timestamp(3),
    "status" int2 NOT NULL DEFAULT 1,
    "create_time" timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "update_time" timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    CONSTRAINT "uk_im_risk_profile_subject" UNIQUE ("subject_type", "subject_key"),
    CONSTRAINT "ck_im_risk_profile_type" CHECK ("subject_type" IN ('USER','DEVICE','IP','GROUP')),
    CONSTRAINT "ck_im_risk_profile_score" CHECK ("risk_score" BETWEEN 0 AND 100)
);

CREATE TABLE IF NOT EXISTS "public"."im_risk_punishment" (
    "id" bigserial PRIMARY KEY,
    "user_id" int8 NOT NULL,
    "punishment_type" varchar(32) NOT NULL,
    "action" varchar(16) NOT NULL,
    "start_time" timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "expire_time" timestamp(3),
    "reason" varchar(500) NOT NULL,
    "rule_id" int8,
    "operator_id" int8,
    "evidence" jsonb NOT NULL DEFAULT '{}',
    "appeal_status" varchar(16) NOT NULL DEFAULT 'NONE',
    "status" int2 NOT NULL DEFAULT 1,
    "create_time" timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "update_time" timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    CONSTRAINT "ck_im_risk_punishment_action" CHECK ("action" IN ('RECORD','CHALLENGE','REVIEW','THROTTLE','REJECT','BAN')),
    CONSTRAINT "ck_im_risk_punishment_time" CHECK ("expire_time" IS NULL OR "expire_time" > "start_time")
);

CREATE INDEX IF NOT EXISTS "idx_im_risk_rule_scene" ON "public"."im_risk_rule" ("biz_scene", "priority" DESC) WHERE "status" = 1 AND "deleted" = false;
CREATE INDEX IF NOT EXISTS "idx_im_risk_profile_active" ON "public"."im_risk_profile" ("subject_type", "risk_score" DESC) WHERE "status" = 1 AND "risk_score" > 0;
CREATE INDEX IF NOT EXISTS "idx_im_risk_punishment_user" ON "public"."im_risk_punishment" ("user_id", "expire_time") WHERE "status" = 1;

CREATE TABLE IF NOT EXISTS "public"."im_risk_case" (
    "id" bigserial PRIMARY KEY,
    "case_no" varchar(64) NOT NULL UNIQUE,
    "target_type" varchar(32) NOT NULL,
    "target_id" varchar(128) NOT NULL,
    "priority" int2 NOT NULL DEFAULT 2 CHECK ("priority" BETWEEN 1 AND 4),
    "status" varchar(16) NOT NULL DEFAULT 'OPEN' CHECK ("status" IN ('OPEN','PROCESSING','RESOLVED','CLOSED')),
    "report_count" int4 NOT NULL DEFAULT 1 CHECK ("report_count" > 0),
    "assignee_id" int8,
    "verdict" varchar(32),
    "resolution" varchar(500),
    "resolved_at" timestamp(3),
    "create_time" timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "update_time" timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
);
CREATE UNIQUE INDEX IF NOT EXISTS "uk_im_risk_case_open_target" ON "public"."im_risk_case" ("target_type", "target_id")
    WHERE "status" IN ('OPEN','PROCESSING');
CREATE INDEX IF NOT EXISTS "idx_im_risk_case_queue" ON "public"."im_risk_case" ("status", "priority" DESC, "create_time");

CREATE TABLE IF NOT EXISTS "public"."im_report" (
    "id" bigserial PRIMARY KEY,
    "request_id" varchar(64) NOT NULL,
    "reporter_id" int8 NOT NULL,
    "target_type" varchar(32) NOT NULL CHECK ("target_type" IN ('USER','PRIVATE_MESSAGE','GROUP_MESSAGE','GROUP')),
    "target_id" varchar(128) NOT NULL,
    "reason_code" varchar(32) NOT NULL CHECK ("reason_code" IN ('SPAM','FRAUD','HARASSMENT','ILLEGAL_CONTENT','IMPERSONATION','OTHER')),
    "description" varchar(500),
    "case_id" int8 NOT NULL,
    "status" varchar(16) NOT NULL DEFAULT 'PENDING' CHECK ("status" IN ('PENDING','PROCESSING','RESOLVED','REJECTED')),
    "create_time" timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "update_time" timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    CONSTRAINT "uk_im_report_request" UNIQUE ("reporter_id", "request_id")
);
CREATE INDEX IF NOT EXISTS "idx_im_report_case" ON "public"."im_report" ("case_id", "create_time");
CREATE INDEX IF NOT EXISTS "idx_im_report_reporter" ON "public"."im_report" ("reporter_id", "create_time" DESC);

CREATE TABLE IF NOT EXISTS "public"."im_report_evidence" (
    "id" bigserial PRIMARY KEY,
    "report_id" int8 NOT NULL UNIQUE,
    "evidence_type" varchar(32) NOT NULL,
    "snapshot" jsonb NOT NULL,
    "content_hash" varchar(64) NOT NULL,
    "create_time" timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
);

CREATE TABLE IF NOT EXISTS "public"."im_risk_appeal" (
    "id" bigserial PRIMARY KEY,
    "request_id" varchar(64) NOT NULL,
    "punishment_id" int8 NOT NULL,
    "appellant_id" int8 NOT NULL,
    "reason" varchar(1000) NOT NULL,
    "status" varchar(16) NOT NULL DEFAULT 'PENDING' CHECK ("status" IN ('PENDING','APPROVED','REJECTED','CANCELLED')),
    "reviewer_id" int8,
    "review_comment" varchar(1000),
    "reviewed_at" timestamp(3),
    "create_time" timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "update_time" timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    CONSTRAINT "uk_im_risk_appeal_request" UNIQUE ("appellant_id", "request_id")
);
CREATE UNIQUE INDEX IF NOT EXISTS "uk_im_risk_appeal_pending" ON "public"."im_risk_appeal" ("punishment_id", "appellant_id")
    WHERE "status" = 'PENDING';
CREATE INDEX IF NOT EXISTS "idx_im_risk_appeal_queue" ON "public"."im_risk_appeal" ("status", "create_time");

CREATE INDEX IF NOT EXISTS "idx_im_risk_event_scene_time" ON "public"."im_risk_event" ("scene", "create_time" DESC);
CREATE INDEX IF NOT EXISTS "idx_im_risk_event_user_time" ON "public"."im_risk_event" ("user_id", "create_time" DESC) WHERE "user_id" IS NOT NULL;
CREATE INDEX IF NOT EXISTS "idx_im_risk_event_action_time" ON "public"."im_risk_event" ("action", "create_time" DESC);
CREATE INDEX IF NOT EXISTS "idx_im_risk_event_time_brin" ON "public"."im_risk_event" USING BRIN ("create_time");

CREATE TABLE IF NOT EXISTS "public"."im_risk_association" (
    "id" bigserial PRIMARY KEY,
    "source_type" varchar(16) NOT NULL CHECK ("source_type" IN ('USER','DEVICE','IP','GROUP')),
    "source_key" varchar(128) NOT NULL,
    "target_type" varchar(16) NOT NULL CHECK ("target_type" IN ('USER','DEVICE','IP','GROUP')),
    "target_key" varchar(128) NOT NULL,
    "first_seen" timestamp(3) NOT NULL,
    "last_seen" timestamp(3) NOT NULL,
    "event_count" int8 NOT NULL DEFAULT 1 CHECK ("event_count" > 0),
    CONSTRAINT "uk_im_risk_association" UNIQUE ("source_type", "source_key", "target_type", "target_key")
);
CREATE INDEX IF NOT EXISTS "idx_im_risk_association_source" ON "public"."im_risk_association"
    ("source_type", "source_key", "last_seen" DESC);
CREATE INDEX IF NOT EXISTS "idx_im_risk_association_target" ON "public"."im_risk_association"
    ("target_type", "target_key", "last_seen" DESC);

-- 快照 revision 查询只读取 B-Tree 首项，避免高频扫描全部策略和画像表。
CREATE INDEX IF NOT EXISTS "idx_im_risk_login_rule_updated" ON "public"."im_risk_login_rule" ("update_time" DESC);
CREATE INDEX IF NOT EXISTS "idx_im_risk_rate_limit_rule_updated" ON "public"."im_risk_rate_limit_rule" ("update_time" DESC);
CREATE INDEX IF NOT EXISTS "idx_im_risk_ip_rule_updated" ON "public"."im_risk_ip_rule" ("update_time" DESC);
CREATE INDEX IF NOT EXISTS "idx_im_risk_user_ban_updated" ON "public"."im_risk_user_ban" ("update_time" DESC);
CREATE INDEX IF NOT EXISTS "idx_im_risk_rule_updated" ON "public"."im_risk_rule" ("update_time" DESC);
CREATE INDEX IF NOT EXISTS "idx_im_risk_profile_updated" ON "public"."im_risk_profile" ("update_time" DESC);
CREATE INDEX IF NOT EXISTS "idx_im_risk_punishment_updated" ON "public"."im_risk_punishment" ("update_time" DESC);

INSERT INTO "public"."im_risk_rate_limit_rule"
    (rule_name, biz_scene, dimension, threshold, window_seconds, score, action_type, status, description)
SELECT v.rule_name, v.biz_scene, v.dimension, v.threshold, v.window_seconds, v.score, v.action_type, 1, v.description
FROM (VALUES
    ('短信账号分钟限流', 'SMS_SEND', 'ACCOUNT', 3, 60, 30, 2, '超过阈值触发人机校验'),
    ('短信 IP 小时限流', 'SMS_SEND', 'IP', 30, 3600, 50, 3, '抑制共享出口下的大规模短信轰炸'),
    ('消息用户秒级限流', 'MESSAGE_SEND', 'USER', 20, 10, 50, 3, '抑制脚本刷屏与客户端失控重试'),
    ('相同内容跨会话群发', 'MESSAGE_SEND', 'USER_CONTENT', 12, 60, 70, 3, '识别相同内容跨会话批量传播'),
    ('单会话消息突发保护', 'MESSAGE_SEND', 'USER_TARGET', 30, 10, 50, 3, '限制单会话突发刷屏'),
    ('好友申请反骚扰', 'FRIEND_REQUEST', 'USER', 30, 3600, 50, 3, '限制批量添加陌生人'),
    ('高频建群限制', 'GROUP_CREATE', 'USER', 5, 86400, 50, 3, '限制营销号批量建群'),
    ('群邀请反刷', 'GROUP_INVITE', 'USER_TARGET', 100, 3600, 50, 3, '限制批量拉人'),
    ('文件上传频控', 'FILE_UPLOAD', 'USER', 60, 60, 50, 3, '保护对象存储和内容审核链路'),
    ('举报提交频控', 'REPORT_SUBMIT', 'USER', 20, 3600, 50, 3, '防止利用举报入口骚扰审核系统')
) AS v(rule_name, biz_scene, dimension, threshold, window_seconds, score, action_type, description)
WHERE NOT EXISTS (
    SELECT 1 FROM "public"."im_risk_rate_limit_rule" r
    WHERE r.biz_scene = v.biz_scene AND r.deleted = false
);

INSERT INTO "public"."im_risk_rule"
    (rule_code, rule_name, biz_scene, conditions, score, action, risk_tags, priority, description)
VALUES
    ('MESSAGE_URL_SIGNAL', '消息包含 URL', 'MESSAGE_SEND',
     '[{"feature":"hasUrl","operator":"EQ","value":"true"}]',
     20, 'RECORD', ARRAY['URL_PRESENT'], 100, '记录 URL 信号，供画像和离线聚合使用，不凭单一信号拦截'),
    ('MESSAGE_HIGH_CONTENT_RISK', '高内容风险消息', 'MESSAGE_SEND',
     '[{"feature":"contentRiskScore","operator":"GTE","value":"70"}]',
     70, 'REVIEW', ARRAY['CONTENT_RISK'], 200, '接收内容审核或模型输出的标准化风险分')
ON CONFLICT ("rule_code") DO NOTHING;

COMMIT;

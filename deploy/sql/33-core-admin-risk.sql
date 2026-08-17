-- ============================================================
-- Lucky Cloud · 管理 · 风控域（登录风控 / 频控 / IP 名单 / 用户封禁）
-- 目标库：im-core（docker initdb 默认库 POSTGRES_DB，无需切库）
-- 列注释：业务含义[：码值][（单位…）]；默认值/必填见 DDL。
-- 码值口径与管理后台 im-system-ui 一致。
-- ============================================================


-- ----------------------------
-- Table structure for im_risk_login_rule（登录风控规则：阈值+时间窗触发处置）
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_risk_login_rule";
CREATE TABLE "public"."im_risk_login_rule" (
    "id"             bigserial    NOT NULL,
    "rule_name"      varchar(128) COLLATE "pg_catalog"."default" NOT NULL,
    "rule_type"      int2         NOT NULL DEFAULT 1,
    "dimension" varchar(32) NOT NULL DEFAULT 'ACCOUNT',
    "threshold"      int4         NOT NULL DEFAULT 5,
    "window_seconds" int4         NOT NULL DEFAULT 300,
    "score"     int2        NOT NULL DEFAULT 30,
    "action_type"    int2         NOT NULL DEFAULT 1,
    "status"         int2         NOT NULL DEFAULT 1,
    "description"    varchar(500) COLLATE "pg_catalog"."default",
    "create_time"    timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "update_time"    timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "deleted"        bool         NOT NULL DEFAULT false,
    CONSTRAINT "pk_im_risk_login_rule" PRIMARY KEY ("id"),
    CONSTRAINT "ck_im_risk_login_rule_threshold" CHECK ("threshold" > 0),
    CONSTRAINT "ck_im_risk_login_rule_window" CHECK ("window_seconds" > 0),
    CONSTRAINT "ck_im_risk_login_rule_score" CHECK ("score" BETWEEN 0 AND 100),
    CONSTRAINT "ck_im_risk_login_rule_action" CHECK ("action_type" IN (1, 2, 3, 4)),
    CONSTRAINT "ck_im_risk_login_rule_status" CHECK ("status" IN (0, 1))
);
COMMENT ON TABLE "public"."im_risk_login_rule" IS '登录风控规则';
COMMENT ON CONSTRAINT "ck_im_risk_login_rule_threshold" ON "public"."im_risk_login_rule" IS '登录风控阈值必须大于 0';
COMMENT ON CONSTRAINT "ck_im_risk_login_rule_window" ON "public"."im_risk_login_rule" IS '登录风控统计窗口必须大于 0 秒';
COMMENT ON CONSTRAINT "ck_im_risk_login_rule_action" ON "public"."im_risk_login_rule" IS '登录风控处置动作枚举约束';
COMMENT ON CONSTRAINT "ck_im_risk_login_rule_status" ON "public"."im_risk_login_rule" IS '登录风控状态枚举约束';
COMMENT ON COLUMN "public"."im_risk_login_rule"."id" IS '主键ID（自增）';
COMMENT ON COLUMN "public"."im_risk_login_rule"."rule_name" IS '规则名称';
COMMENT ON COLUMN "public"."im_risk_login_rule"."rule_type" IS '规则类型（后台自定义数值，无固定枚举）';
COMMENT
ON COLUMN "public"."im_risk_login_rule"."threshold" IS '触发阈值：时间窗内允许的最大次数，超过后触发处置（单位：次）';
COMMENT ON COLUMN "public"."im_risk_login_rule"."window_seconds" IS '统计时间窗（单位：秒）';
COMMENT ON COLUMN "public"."im_risk_login_rule"."action_type" IS '处置动作：1记录/2验证码/3限流/4封禁';
COMMENT ON COLUMN "public"."im_risk_login_rule"."status" IS '规则状态：0停用/1启用';
COMMENT ON COLUMN "public"."im_risk_login_rule"."description" IS '规则说明';
COMMENT ON COLUMN "public"."im_risk_login_rule"."create_time" IS '创建时间';
COMMENT ON COLUMN "public"."im_risk_login_rule"."update_time" IS '更新时间';
COMMENT ON COLUMN "public"."im_risk_login_rule"."deleted" IS '是否删除（软删除）';
CREATE INDEX "idx_im_risk_login_rule_status" ON "public"."im_risk_login_rule" ("status", "update_time" DESC) WHERE "deleted" = false;
CREATE INDEX "idx_im_risk_login_rule_updated" ON "public"."im_risk_login_rule" ("update_time" DESC);
COMMENT ON INDEX "public"."idx_im_risk_login_rule_status" IS '按状态查启用规则索引';

-- ----------------------------
-- Table structure for im_risk_rate_limit_rule（业务频控规则：按业务场景限流）
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_risk_rate_limit_rule";
CREATE TABLE "public"."im_risk_rate_limit_rule" (
    "id"             bigserial    NOT NULL,
    "rule_name"      varchar(128) COLLATE "pg_catalog"."default" NOT NULL,
    "biz_scene"      varchar(64)  COLLATE "pg_catalog"."default" NOT NULL,
    "dimension" varchar(32) NOT NULL DEFAULT 'USER',
    "threshold"      int4         NOT NULL DEFAULT 20,
    "window_seconds" int4         NOT NULL DEFAULT 60,
    "score"     int2        NOT NULL DEFAULT 50,
    "action_type"    int2         NOT NULL DEFAULT 3,
    "status"         int2         NOT NULL DEFAULT 1,
    "description"    varchar(500) COLLATE "pg_catalog"."default",
    "create_time"    timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "update_time"    timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "deleted"        bool         NOT NULL DEFAULT false,
    CONSTRAINT "pk_im_risk_rate_limit_rule" PRIMARY KEY ("id"),
    CONSTRAINT "ck_im_risk_rate_limit_threshold" CHECK ("threshold" > 0),
    CONSTRAINT "ck_im_risk_rate_limit_window" CHECK ("window_seconds" > 0),
    CONSTRAINT "ck_im_risk_rate_limit_score" CHECK ("score" BETWEEN 0 AND 100),
    CONSTRAINT "ck_im_risk_rate_limit_action" CHECK ("action_type" IN (1, 2, 3, 4)),
    CONSTRAINT "ck_im_risk_rate_limit_status" CHECK ("status" IN (0, 1))
);
COMMENT ON TABLE "public"."im_risk_rate_limit_rule" IS '业务频控规则';
COMMENT ON CONSTRAINT "ck_im_risk_rate_limit_threshold" ON "public"."im_risk_rate_limit_rule" IS '反刷阈值必须大于 0';
COMMENT ON CONSTRAINT "ck_im_risk_rate_limit_window" ON "public"."im_risk_rate_limit_rule" IS '反刷统计窗口必须大于 0 秒';
COMMENT ON CONSTRAINT "ck_im_risk_rate_limit_action" ON "public"."im_risk_rate_limit_rule" IS '反刷处置动作枚举约束';
COMMENT ON CONSTRAINT "ck_im_risk_rate_limit_status" ON "public"."im_risk_rate_limit_rule" IS '反刷状态枚举约束';
COMMENT ON COLUMN "public"."im_risk_rate_limit_rule"."id" IS '主键ID（自增）';
COMMENT ON COLUMN "public"."im_risk_rate_limit_rule"."rule_name" IS '规则名称';
COMMENT ON COLUMN "public"."im_risk_rate_limit_rule"."biz_scene" IS '业务场景标识（如发消息、加好友；由业务侧约定的场景 key）';
COMMENT ON COLUMN "public"."im_risk_rate_limit_rule"."threshold" IS '触发阈值：时间窗内允许的最大次数（单位：次）';
COMMENT ON COLUMN "public"."im_risk_rate_limit_rule"."window_seconds" IS '统计时间窗（单位：秒）';
COMMENT ON COLUMN "public"."im_risk_rate_limit_rule"."action_type" IS '处置动作：1记录/2验证码/3限流/4封禁';
COMMENT ON COLUMN "public"."im_risk_rate_limit_rule"."status" IS '规则状态：0停用/1启用';
COMMENT ON COLUMN "public"."im_risk_rate_limit_rule"."description" IS '规则说明';
COMMENT ON COLUMN "public"."im_risk_rate_limit_rule"."create_time" IS '创建时间';
COMMENT ON COLUMN "public"."im_risk_rate_limit_rule"."update_time" IS '更新时间';
COMMENT ON COLUMN "public"."im_risk_rate_limit_rule"."deleted" IS '是否删除（软删除）';
CREATE INDEX "idx_im_risk_rate_limit_scene" ON "public"."im_risk_rate_limit_rule" ("biz_scene", "status") WHERE "deleted" = false;
CREATE INDEX "idx_im_risk_rate_limit_rule_updated" ON "public"."im_risk_rate_limit_rule" ("update_time" DESC);
COMMENT ON INDEX "public"."idx_im_risk_rate_limit_scene" IS '按业务场景查启用规则索引';

-- ----------------------------
-- Table structure for im_risk_ip_rule（IP 黑白名单）
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_risk_ip_rule";
CREATE TABLE "public"."im_risk_ip_rule" (
    "id"          bigserial    NOT NULL,
    "ip_value"    varchar(64)  COLLATE "pg_catalog"."default" NOT NULL,
    "ip_type"     int2         NOT NULL DEFAULT 1,
    "action_type" int2         NOT NULL DEFAULT 4,
    "expire_at"   timestamp(3),
    "reason"      varchar(500) COLLATE "pg_catalog"."default",
    "status"      int2         NOT NULL DEFAULT 1,
    "create_time" timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "update_time" timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "deleted"     bool         NOT NULL DEFAULT false,
    CONSTRAINT "pk_im_risk_ip_rule" PRIMARY KEY ("id"),
    CONSTRAINT "ck_im_risk_ip_rule_type" CHECK ("ip_type" IN (1, 2)),
    CONSTRAINT "ck_im_risk_ip_rule_action" CHECK ("action_type" IN (1, 2, 3, 4)),
    CONSTRAINT "ck_im_risk_ip_rule_status" CHECK ("status" IN (0, 1))
);
COMMENT ON TABLE "public"."im_risk_ip_rule" IS 'IP 黑白名单规则';
COMMENT ON CONSTRAINT "ck_im_risk_ip_rule_type" ON "public"."im_risk_ip_rule" IS 'IP 名单类型枚举约束';
COMMENT ON CONSTRAINT "ck_im_risk_ip_rule_action" ON "public"."im_risk_ip_rule" IS 'IP 风控处置动作枚举约束';
COMMENT ON CONSTRAINT "ck_im_risk_ip_rule_status" ON "public"."im_risk_ip_rule" IS 'IP 风控状态枚举约束';
COMMENT ON COLUMN "public"."im_risk_ip_rule"."id" IS '主键ID（自增）';
COMMENT ON COLUMN "public"."im_risk_ip_rule"."ip_value" IS 'IP 或网段';
COMMENT ON COLUMN "public"."im_risk_ip_rule"."ip_type" IS '名单类型：1黑名单/2白名单';
COMMENT ON COLUMN "public"."im_risk_ip_rule"."action_type" IS '处置动作：1记录/2验证码/3限流/4封禁';
COMMENT ON COLUMN "public"."im_risk_ip_rule"."expire_at" IS '规则失效时间；NULL 表示永久';
COMMENT ON COLUMN "public"."im_risk_ip_rule"."reason" IS '加入名单的原因';
COMMENT ON COLUMN "public"."im_risk_ip_rule"."status" IS '规则状态：0停用/1启用';
COMMENT ON COLUMN "public"."im_risk_ip_rule"."create_time" IS '创建时间';
COMMENT ON COLUMN "public"."im_risk_ip_rule"."update_time" IS '更新时间';
COMMENT ON COLUMN "public"."im_risk_ip_rule"."deleted" IS '是否删除（软删除）';
CREATE INDEX "idx_im_risk_ip_rule_value" ON "public"."im_risk_ip_rule" ("ip_value", "status") WHERE "deleted" = false;
COMMENT ON INDEX "public"."idx_im_risk_ip_rule_value" IS '按 IP 命中名单索引';
CREATE INDEX "idx_im_risk_ip_rule_expire" ON "public"."im_risk_ip_rule" ("expire_at") WHERE "deleted" = false;
CREATE INDEX "idx_im_risk_ip_rule_updated" ON "public"."im_risk_ip_rule" ("update_time" DESC);
COMMENT ON INDEX "public"."idx_im_risk_ip_rule_expire" IS '过期清理索引';

-- ----------------------------
-- Table structure for im_risk_user_ban（用户封禁：按能力维度封禁到期解除）
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_risk_user_ban";
CREATE TABLE "public"."im_risk_user_ban" (
    "id"          bigserial    NOT NULL,
    "user_id"     int8         NOT NULL,
    "ban_type"    int2         NOT NULL DEFAULT 1,
    "ban_scope"   int2         NOT NULL DEFAULT 1,
    "ban_until"   timestamp(3),
    "reason"      varchar(500) COLLATE "pg_catalog"."default",
    "status"      int2         NOT NULL DEFAULT 1,
    "operator_id" int8,
    "create_time" timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "update_time" timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "deleted"     bool         NOT NULL DEFAULT false,
    CONSTRAINT "pk_im_risk_user_ban" PRIMARY KEY ("id"),
    CONSTRAINT "ck_im_risk_user_ban_type" CHECK ("ban_type" IN (1, 2, 3, 4)),
    CONSTRAINT "ck_im_risk_user_ban_status" CHECK ("status" IN (0, 1))
);
COMMENT ON TABLE "public"."im_risk_user_ban" IS '用户封禁记录';
COMMENT ON CONSTRAINT "ck_im_risk_user_ban_type" ON "public"."im_risk_user_ban" IS '用户封禁能力枚举约束';
COMMENT ON CONSTRAINT "ck_im_risk_user_ban_status" ON "public"."im_risk_user_ban" IS '用户封禁状态枚举约束';
COMMENT ON COLUMN "public"."im_risk_user_ban"."id" IS '主键ID（自增）';
COMMENT ON COLUMN "public"."im_risk_user_ban"."user_id" IS '被封禁用户ID';
COMMENT ON COLUMN "public"."im_risk_user_ban"."ban_type" IS '封禁能力：1登录/2发言/3建群/4上传';
COMMENT ON COLUMN "public"."im_risk_user_ban"."ban_scope" IS '封禁范围（后台自定义数值，无固定枚举）';
COMMENT ON COLUMN "public"."im_risk_user_ban"."ban_until" IS '封禁到期时间；NULL 表示永久封禁';
COMMENT ON COLUMN "public"."im_risk_user_ban"."reason" IS '封禁原因';
COMMENT ON COLUMN "public"."im_risk_user_ban"."status" IS '封禁状态：0已解除/1生效中';
COMMENT ON COLUMN "public"."im_risk_user_ban"."operator_id" IS '操作人（管理员）ID';
COMMENT ON COLUMN "public"."im_risk_user_ban"."create_time" IS '创建时间';
COMMENT ON COLUMN "public"."im_risk_user_ban"."update_time" IS '更新时间';
COMMENT ON COLUMN "public"."im_risk_user_ban"."deleted" IS '是否删除（软删除）';
CREATE INDEX "idx_im_risk_user_ban_user" ON "public"."im_risk_user_ban" ("user_id", "status") WHERE "deleted" = false;
COMMENT ON INDEX "public"."idx_im_risk_user_ban_user" IS '按用户查生效封禁索引';
CREATE INDEX "idx_im_risk_user_ban_until" ON "public"."im_risk_user_ban" ("ban_until") WHERE "deleted" = false;
CREATE INDEX "idx_im_risk_user_ban_updated" ON "public"."im_risk_user_ban" ("update_time" DESC);
COMMENT ON INDEX "public"."idx_im_risk_user_ban_until" IS '到期解封扫描索引';

-- ----------------------------
-- 结构化特征规则：conditions 在加载期编译，热路径不执行脚本解释器。
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_risk_rule";
CREATE TABLE "public"."im_risk_rule"
(
    "id"           bigserial PRIMARY KEY,
    "rule_code"    varchar(64)  NOT NULL UNIQUE,
    "rule_name"    varchar(128) NOT NULL,
    "biz_scene"    varchar(32)  NOT NULL,
    "conditions"   jsonb        NOT NULL,
    "score"        int2         NOT NULL DEFAULT 0,
    "action"       varchar(16)  NOT NULL DEFAULT 'RECORD',
    "risk_tags"    text[]       NOT NULL DEFAULT '{}',
    "priority"     int4         NOT NULL DEFAULT 0,
    "rule_version" int8         NOT NULL DEFAULT 1,
    "status"       int2         NOT NULL DEFAULT 1,
    "description"  varchar(500),
    "create_time"  timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "update_time"  timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "deleted"      bool         NOT NULL DEFAULT false,
    CONSTRAINT "ck_im_risk_rule_score" CHECK ("score" BETWEEN 0 AND 100),
    CONSTRAINT "ck_im_risk_rule_action" CHECK ("action" IN
                                               ('ALLOW', 'RECORD', 'CHALLENGE', 'REVIEW', 'THROTTLE', 'REJECT', 'BAN')),
    CONSTRAINT "ck_im_risk_rule_status" CHECK ("status" IN (0, 1)),
    CONSTRAINT "ck_im_risk_rule_conditions" CHECK (jsonb_typeof("conditions") = 'array')
);
CREATE INDEX "idx_im_risk_rule_scene" ON "public"."im_risk_rule" ("biz_scene", "priority" DESC) WHERE "status" = 1 AND "deleted" = false;
CREATE INDEX "idx_im_risk_rule_updated" ON "public"."im_risk_rule" ("update_time" DESC);

-- 仅保存有风险信号的稀疏画像，避免正常主体占用运行时内存。
DROP TABLE IF EXISTS "public"."im_risk_profile";
CREATE TABLE "public"."im_risk_profile"
(
    "id"           bigserial PRIMARY KEY,
    "subject_type" varchar(16)  NOT NULL,
    "subject_key"  varchar(128) NOT NULL,
    "risk_score"   int2         NOT NULL DEFAULT 0,
    "risk_tags"    text[]       NOT NULL DEFAULT '{}',
    "feature_data" jsonb        NOT NULL DEFAULT '{}',
    "expire_at"    timestamp(3),
    "status"       int2         NOT NULL DEFAULT 1,
    "create_time"  timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "update_time"  timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    CONSTRAINT "uk_im_risk_profile_subject" UNIQUE ("subject_type", "subject_key"),
    CONSTRAINT "ck_im_risk_profile_type" CHECK ("subject_type" IN ('USER', 'DEVICE', 'IP', 'GROUP')),
    CONSTRAINT "ck_im_risk_profile_score" CHECK ("risk_score" BETWEEN 0 AND 100),
    CONSTRAINT "ck_im_risk_profile_status" CHECK ("status" IN (0, 1))
);
CREATE INDEX "idx_im_risk_profile_active" ON "public"."im_risk_profile" ("subject_type", "risk_score" DESC) WHERE "status" = 1 AND "risk_score" > 0;
CREATE INDEX "idx_im_risk_profile_updated" ON "public"."im_risk_profile" ("update_time" DESC);

DROP TABLE IF EXISTS "public"."im_risk_punishment";
CREATE TABLE "public"."im_risk_punishment"
(
    "id"              bigserial PRIMARY KEY,
    "user_id"         int8         NOT NULL,
    "punishment_type" varchar(32)  NOT NULL,
    "action"          varchar(16)  NOT NULL,
    "start_time"      timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "expire_time"     timestamp(3),
    "reason"          varchar(500) NOT NULL,
    "rule_id"         int8,
    "case_id"         int8,
    "operator_id"     int8,
    "evidence"        jsonb        NOT NULL DEFAULT '{}',
    "appeal_status"   varchar(16)  NOT NULL DEFAULT 'NONE',
    "status"          int2         NOT NULL DEFAULT 1,
    "create_time"     timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "update_time"     timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    CONSTRAINT "ck_im_risk_punishment_action" CHECK ("action" IN
                                                     ('RECORD', 'CHALLENGE', 'REVIEW', 'THROTTLE', 'REJECT', 'BAN')),
    CONSTRAINT "ck_im_risk_punishment_status" CHECK ("status" IN (0, 1)),
    CONSTRAINT "ck_im_risk_punishment_time" CHECK ("expire_time" IS NULL OR "expire_time" > "start_time")
);
COMMENT
ON COLUMN "public"."im_risk_punishment"."rule_id" IS '触发处罚的风控规则ID；管理员手工处罚可为空';
COMMENT
ON COLUMN "public"."im_risk_punishment"."case_id" IS '来源举报案件ID：结案即处置写入，串起举报→审核→处置闭环；引擎主动处罚为空';
CREATE INDEX "idx_im_risk_punishment_user" ON "public"."im_risk_punishment" ("user_id", "expire_time") WHERE "status" = 1;
CREATE INDEX "idx_im_risk_punishment_updated" ON "public"."im_risk_punishment" ("update_time" DESC);
CREATE INDEX "idx_im_risk_punishment_case" ON "public"."im_risk_punishment" ("case_id") WHERE "case_id" IS NOT NULL;

-- 举报案件聚合。相同目标的未结案件只有一条，避免审核队列被重复举报冲散。
DROP TABLE IF EXISTS "public"."im_risk_case";
CREATE TABLE "public"."im_risk_case"
(
    "id"           bigserial PRIMARY KEY,
    "case_no"      varchar(64)  NOT NULL UNIQUE,
    "target_type"  varchar(32)  NOT NULL,
    "target_id"    varchar(128) NOT NULL,
    "priority"     int2         NOT NULL DEFAULT 2,
    "status"       varchar(16)  NOT NULL DEFAULT 'OPEN',
    "report_count" int4         NOT NULL DEFAULT 1,
    "assignee_id"  int8,
    "verdict"      varchar(32),
    "resolution"   varchar(500),
    "resolved_at"  timestamp(3),
    "create_time"  timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "update_time"  timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    CONSTRAINT "ck_im_risk_case_priority" CHECK ("priority" BETWEEN 1 AND 4),
    CONSTRAINT "ck_im_risk_case_status" CHECK ("status" IN ('OPEN', 'PROCESSING', 'RESOLVED', 'CLOSED')),
    CONSTRAINT "ck_im_risk_case_count" CHECK ("report_count" > 0)
);
CREATE UNIQUE INDEX "uk_im_risk_case_open_target" ON "public"."im_risk_case" ("target_type", "target_id") WHERE "status" IN ('OPEN','PROCESSING');
CREATE INDEX "idx_im_risk_case_queue" ON "public"."im_risk_case" ("status", "priority" DESC, "create_time");

DROP TABLE IF EXISTS "public"."im_report";
CREATE TABLE "public"."im_report"
(
    "id"          bigserial PRIMARY KEY,
    "request_id"  varchar(64)  NOT NULL,
    "reporter_id" int8         NOT NULL,
    "target_type" varchar(32)  NOT NULL,
    "target_id"   varchar(128) NOT NULL,
    "reason_code" varchar(32)  NOT NULL,
    "description" varchar(500),
    "case_id"     int8         NOT NULL,
    "status"      varchar(16)  NOT NULL DEFAULT 'PENDING',
    "create_time" timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "update_time" timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    CONSTRAINT "uk_im_report_request" UNIQUE ("reporter_id", "request_id"),
    CONSTRAINT "ck_im_report_target" CHECK ("target_type" IN ('USER', 'PRIVATE_MESSAGE', 'GROUP_MESSAGE', 'GROUP')),
    CONSTRAINT "ck_im_report_reason" CHECK ("reason_code" IN
                                            ('SPAM', 'FRAUD', 'HARASSMENT', 'ILLEGAL_CONTENT', 'IMPERSONATION',
                                             'OTHER')),
    CONSTRAINT "ck_im_report_status" CHECK ("status" IN ('PENDING', 'PROCESSING', 'RESOLVED', 'REJECTED'))
);
CREATE INDEX "idx_im_report_case" ON "public"."im_report" ("case_id", "create_time");
CREATE INDEX "idx_im_report_reporter" ON "public"."im_report" ("reporter_id", "create_time" DESC);

-- 证据在举报提交时由服务端读取并固化；消息撤回或资料修改不会破坏审核依据。
DROP TABLE IF EXISTS "public"."im_report_evidence";
CREATE TABLE "public"."im_report_evidence"
(
    "id"            bigserial PRIMARY KEY,
    "report_id"     int8         NOT NULL UNIQUE,
    "evidence_type" varchar(32)  NOT NULL,
    "snapshot"      jsonb        NOT NULL,
    "content_hash"  varchar(64)  NOT NULL,
    "create_time"   timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
);

DROP TABLE IF EXISTS "public"."im_risk_appeal";
CREATE TABLE "public"."im_risk_appeal"
(
    "id"             bigserial PRIMARY KEY,
    "request_id"     varchar(64)   NOT NULL,
    "punishment_id"  int8          NOT NULL,
    "appellant_id"   int8          NOT NULL,
    "reason"         varchar(1000) NOT NULL,
    "status"         varchar(16)   NOT NULL DEFAULT 'PENDING',
    "reviewer_id"    int8,
    "review_comment" varchar(1000),
    "reviewed_at"    timestamp(3),
    "create_time"    timestamp(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "update_time"    timestamp(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    CONSTRAINT "uk_im_risk_appeal_request" UNIQUE ("appellant_id", "request_id"),
    CONSTRAINT "ck_im_risk_appeal_status" CHECK ("status" IN ('PENDING', 'APPROVED', 'REJECTED', 'CANCELLED'))
);
CREATE UNIQUE INDEX "uk_im_risk_appeal_pending" ON "public"."im_risk_appeal" ("punishment_id", "appellant_id") WHERE "status" = 'PENDING';
CREATE INDEX "idx_im_risk_appeal_queue" ON "public"."im_risk_appeal" ("status", "create_time");

-- ----------------------------
-- Table structure for im_risk_event（在线决策审计，热路径异步批量写入）
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_risk_event";
CREATE TABLE "public"."im_risk_event"
(
    "id"               bigserial    NOT NULL,
    "event_id"         varchar(64)  NOT NULL,
    "scene"            varchar(32)  NOT NULL,
    "user_id"          int8,
    "device_id"        varchar(128),
    "ip"               varchar(64),
    "target_id"        varchar(128),
    "action"           varchar(16)  NOT NULL,
    "risk_level"       varchar(16)  NOT NULL,
    "score"            int2         NOT NULL DEFAULT 0,
    "reason_code"      varchar(64)  NOT NULL,
    "risk_tags"        varchar(512) NOT NULL DEFAULT '[]',
    "matched_rule_ids" varchar(512) NOT NULL DEFAULT '[]',
    "decision_micros"  int8         NOT NULL DEFAULT 0,
    "create_time"      timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    CONSTRAINT "pk_im_risk_event" PRIMARY KEY ("id"),
    CONSTRAINT "uk_im_risk_event_id" UNIQUE ("event_id"),
    CONSTRAINT "ck_im_risk_event_score" CHECK ("score" BETWEEN 0 AND 100)
);
CREATE INDEX "idx_im_risk_event_scene_time" ON "public"."im_risk_event" ("scene", "create_time" DESC);
CREATE INDEX "idx_im_risk_event_user_time" ON "public"."im_risk_event" ("user_id", "create_time" DESC) WHERE "user_id" IS NOT NULL;
CREATE INDEX "idx_im_risk_event_action_time" ON "public"."im_risk_event" ("action", "create_time" DESC);
CREATE INDEX "idx_im_risk_event_time_brin" ON "public"."im_risk_event" USING BRIN ("create_time");
COMMENT
ON TABLE "public"."im_risk_event" IS '在线风控决策审计；ALLOW 按配置采样，其余动作全量记录';

-- 设备/IP/账号/群关系边。仅作为画像特征，不允许以单条关联直接定罪。
DROP TABLE IF EXISTS "public"."im_risk_association";
CREATE TABLE "public"."im_risk_association"
(
    "id"          bigserial PRIMARY KEY,
    "source_type" varchar(16)  NOT NULL,
    "source_key"  varchar(128) NOT NULL,
    "target_type" varchar(16)  NOT NULL,
    "target_key"  varchar(128) NOT NULL,
    "first_seen"  timestamp(3) NOT NULL,
    "last_seen"   timestamp(3) NOT NULL,
    "event_count" int8         NOT NULL DEFAULT 1,
    CONSTRAINT "uk_im_risk_association" UNIQUE ("source_type", "source_key", "target_type", "target_key"),
    CONSTRAINT "ck_im_risk_association_source" CHECK ("source_type" IN ('USER', 'DEVICE', 'IP', 'GROUP')),
    CONSTRAINT "ck_im_risk_association_target" CHECK ("target_type" IN ('USER', 'DEVICE', 'IP', 'GROUP')),
    CONSTRAINT "ck_im_risk_association_count" CHECK ("event_count" > 0)
);
CREATE INDEX "idx_im_risk_association_source" ON "public"."im_risk_association"
    ("source_type", "source_key", "last_seen" DESC);
CREATE INDEX "idx_im_risk_association_target" ON "public"."im_risk_association"
    ("target_type", "target_key", "last_seen" DESC);

-- 首批规则不是演示数据：覆盖认证、消息、关系链、群组和上传核心入口。
INSERT INTO "public"."im_risk_rate_limit_rule"
(rule_name, biz_scene, dimension, threshold, window_seconds, score, action_type, status, description)
SELECT v.rule_name,
       v.biz_scene,
       v.dimension,
       v.threshold,
       v.window_seconds,
       v.score,
       v.action_type,
       1,
       v.description
FROM (VALUES ('短信账号分钟限流', 'SMS_SEND', 'ACCOUNT', 3, 60, 30, 2, '超过阈值触发人机校验'),
             ('短信 IP 小时限流', 'SMS_SEND', 'IP', 30, 3600, 50, 3, '抑制共享出口下的大规模短信轰炸'),
             ('消息用户秒级限流', 'MESSAGE_SEND', 'USER', 20, 10, 50, 3, '抑制脚本刷屏与客户端失控重试'),
             ('相同内容跨会话群发', 'MESSAGE_SEND', 'USER_CONTENT', 12, 60, 70, 3, '识别相同内容跨会话批量传播'),
             ('单会话消息突发保护', 'MESSAGE_SEND', 'USER_TARGET', 30, 10, 50, 3, '限制单会话突发刷屏'),
             ('好友申请反骚扰', 'FRIEND_REQUEST', 'USER', 30, 3600, 50, 3, '限制批量添加陌生人'),
             ('高频建群限制', 'GROUP_CREATE', 'USER', 5, 86400, 50, 3, '限制营销号批量建群'),
             ('群邀请反刷', 'GROUP_INVITE', 'USER_TARGET', 100, 3600, 50, 3, '限制批量拉人'),
             ('文件上传频控', 'FILE_UPLOAD', 'USER', 60, 60, 50, 3, '保护对象存储和内容审核链路'),
             ('举报提交频控', 'REPORT_SUBMIT', 'USER', 20, 3600, 50, 3, '防止利用举报入口骚扰审核系统')) AS v(rule_name,
                                                                                                              biz_scene,
                                                                                                              dimension,
                                                                                                              threshold,
                                                                                                              window_seconds,
                                                                                                              score,
                                                                                                              action_type,
                                                                                                              description)
WHERE NOT EXISTS (SELECT 1
                  FROM "public"."im_risk_rate_limit_rule" r
                  WHERE r.biz_scene = v.biz_scene
                    AND r.deleted = false);

INSERT INTO "public"."im_risk_rule"
(rule_code, rule_name, biz_scene, conditions, score, action, risk_tags, priority, description)
VALUES ('MESSAGE_URL_SIGNAL', '消息包含 URL', 'MESSAGE_SEND',
        '[
          {
            "feature": "hasUrl",
            "operator": "EQ",
            "value": "true"
          }
        ]',
        20, 'RECORD', ARRAY['URL_PRESENT'], 100, '记录 URL 信号，供画像和离线聚合使用，不凭单一信号拦截'),
       ('MESSAGE_HIGH_CONTENT_RISK', '高内容风险消息', 'MESSAGE_SEND',
        '[
          {
            "feature": "contentRiskScore",
            "operator": "GTE",
            "value": "70"
          }
        ]',
        70, 'REVIEW', ARRAY['CONTENT_RISK'], 200,
        '接收内容审核或模型输出的标准化风险分') ON CONFLICT ("rule_code") DO NOTHING;

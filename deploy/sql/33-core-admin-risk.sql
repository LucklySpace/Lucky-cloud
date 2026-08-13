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
    "threshold"      int4         NOT NULL DEFAULT 5,
    "window_seconds" int4         NOT NULL DEFAULT 300,
    "action_type"    int2         NOT NULL DEFAULT 1,
    "status"         int2         NOT NULL DEFAULT 1,
    "description"    varchar(500) COLLATE "pg_catalog"."default",
    "create_time"    timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "update_time"    timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "deleted"        bool         NOT NULL DEFAULT false,
    CONSTRAINT "pk_im_risk_login_rule" PRIMARY KEY ("id"),
    CONSTRAINT "ck_im_risk_login_rule_threshold" CHECK ("threshold" > 0),
    CONSTRAINT "ck_im_risk_login_rule_window" CHECK ("window_seconds" > 0),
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
COMMENT ON COLUMN "public"."im_risk_login_rule"."threshold" IS '触发阈值：时间窗内命中次数达到该值即触发处置（单位：次）';
COMMENT ON COLUMN "public"."im_risk_login_rule"."window_seconds" IS '统计时间窗（单位：秒）';
COMMENT ON COLUMN "public"."im_risk_login_rule"."action_type" IS '处置动作：1记录/2验证码/3限流/4封禁';
COMMENT ON COLUMN "public"."im_risk_login_rule"."status" IS '规则状态：0停用/1启用';
COMMENT ON COLUMN "public"."im_risk_login_rule"."description" IS '规则说明';
COMMENT ON COLUMN "public"."im_risk_login_rule"."create_time" IS '创建时间';
COMMENT ON COLUMN "public"."im_risk_login_rule"."update_time" IS '更新时间';
COMMENT ON COLUMN "public"."im_risk_login_rule"."deleted" IS '是否删除（软删除）';
CREATE INDEX "idx_im_risk_login_rule_status" ON "public"."im_risk_login_rule" ("status", "update_time" DESC) WHERE "deleted" = false;
COMMENT ON INDEX "public"."idx_im_risk_login_rule_status" IS '按状态查启用规则索引';

-- ----------------------------
-- Table structure for im_risk_rate_limit_rule（业务频控规则：按业务场景限流）
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_risk_rate_limit_rule";
CREATE TABLE "public"."im_risk_rate_limit_rule" (
    "id"             bigserial    NOT NULL,
    "rule_name"      varchar(128) COLLATE "pg_catalog"."default" NOT NULL,
    "biz_scene"      varchar(64)  COLLATE "pg_catalog"."default" NOT NULL,
    "threshold"      int4         NOT NULL DEFAULT 20,
    "window_seconds" int4         NOT NULL DEFAULT 60,
    "action_type"    int2         NOT NULL DEFAULT 3,
    "status"         int2         NOT NULL DEFAULT 1,
    "description"    varchar(500) COLLATE "pg_catalog"."default",
    "create_time"    timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "update_time"    timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "deleted"        bool         NOT NULL DEFAULT false,
    CONSTRAINT "pk_im_risk_rate_limit_rule" PRIMARY KEY ("id"),
    CONSTRAINT "ck_im_risk_rate_limit_threshold" CHECK ("threshold" > 0),
    CONSTRAINT "ck_im_risk_rate_limit_window" CHECK ("window_seconds" > 0),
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
COMMENT ON INDEX "public"."idx_im_risk_user_ban_until" IS '到期解封扫描索引';

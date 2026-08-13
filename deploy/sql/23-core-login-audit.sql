-- ============================================================
-- Lucky Cloud · 业务 · 登录审计（im-auth 落库，账号安全/ITDR 的信号地基）
-- 目标库：im-core（docker initdb 默认库 POSTGRES_DB，无需切库）
-- 列注释：业务含义[：码值][（单位…）]；默认值/必填见 DDL。
--
-- 每次登录评估落一行（成功/挑战/失败）。登录标识只存 SHA-256 摘要，密码/验证码永不入表。
-- 审计表：顺序写、只增，用 bigserial 自增。
-- ============================================================

-- ----------------------------
-- Table structure for im_login_audit
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_login_audit";
CREATE TABLE "public"."im_login_audit" (
    "id"             bigserial    NOT NULL,
    "user_id"        int8,
    "principal_hash" varchar(64)  COLLATE "pg_catalog"."default",
    "auth_type"      varchar(16)  COLLATE "pg_catalog"."default",
    "result"         varchar(16)  COLLATE "pg_catalog"."default" NOT NULL,
    "fail_code"      varchar(32)  COLLATE "pg_catalog"."default",
    "client_ip"      varchar(64)  COLLATE "pg_catalog"."default",
    "region_id"      int4,
    "device_key"     varchar(128) COLLATE "pg_catalog"."default",
    "device_name"    varchar(128) COLLATE "pg_catalog"."default",
    "device_type"    varchar(16)  COLLATE "pg_catalog"."default",
    "risk_level"     varchar(16)  COLLATE "pg_catalog"."default" NOT NULL DEFAULT 'LOW',
    "anomalies"      varchar(256) COLLATE "pg_catalog"."default",
    "login_time"     timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "shard_key"      int8         NOT NULL DEFAULT 0,
    "creator"        varchar(64)  COLLATE "pg_catalog"."default" NOT NULL DEFAULT ''::character varying,
    "create_time"    timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "updater"        varchar(64)  COLLATE "pg_catalog"."default" NOT NULL DEFAULT ''::character varying,
    "update_time"    timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "deleted"        bool         NOT NULL DEFAULT false,
    CONSTRAINT "pk_im_login_audit" PRIMARY KEY ("id")
);

-- 用户登录历史（自助/后台查会话与设备）
CREATE INDEX "idx_im_login_audit_user" ON "public"."im_login_audit" ("user_id", "create_time" DESC);
-- 密码喷洒排障：按 IP 聚合
CREATE INDEX "idx_im_login_audit_ip" ON "public"."im_login_audit" ("client_ip", "create_time" DESC);
-- 风险台账：按风险等级/结果筛选
CREATE INDEX "idx_im_login_audit_risk" ON "public"."im_login_audit" ("risk_level", "create_time" DESC);
CREATE INDEX "idx_im_login_audit_result" ON "public"."im_login_audit" ("result", "create_time" DESC);
CREATE INDEX "idx_im_login_audit_time" ON "public"."im_login_audit" ("create_time" DESC);

COMMENT ON COLUMN "public"."im_login_audit"."id" IS '主键ID（自增）';
COMMENT ON COLUMN "public"."im_login_audit"."user_id" IS '登录用户ID（失败无法确定时为空）';
COMMENT ON COLUMN "public"."im_login_audit"."principal_hash" IS '登录标识 SHA-256 摘要（账号/手机号，喷洒关联用，不落明文）';
COMMENT ON COLUMN "public"."im_login_audit"."auth_type" IS '认证方式：form/sms/scan/oauth';
COMMENT ON COLUMN "public"."im_login_audit"."result" IS '结果：SUCCESS 成功/CHALLENGE 触发二次验证/FAIL 失败';
COMMENT ON COLUMN "public"."im_login_audit"."fail_code" IS '失败结果码（result=FAIL 时）';
COMMENT ON COLUMN "public"."im_login_audit"."client_ip" IS '客户端 IP';
COMMENT ON COLUMN "public"."im_login_audit"."region_id" IS 'IP 归属省级区划 ID（内网/解析失败为空）';
COMMENT ON COLUMN "public"."im_login_audit"."device_key" IS '设备身份键（客户端指纹优先，退化为设备ID）';
COMMENT ON COLUMN "public"."im_login_audit"."device_name" IS '设备展示名';
COMMENT ON COLUMN "public"."im_login_audit"."device_type" IS '设备类型：desktop/mobile/web';
COMMENT ON COLUMN "public"."im_login_audit"."risk_level" IS '风险等级：LOW/MEDIUM/HIGH（异常检测结果）';
COMMENT ON COLUMN "public"."im_login_audit"."anomalies" IS '命中的异常类型（逗号分隔）：NEW_DEVICE/NEW_REGION/IMPOSSIBLE_TRAVEL/PASSWORD_SPRAY';
COMMENT ON COLUMN "public"."im_login_audit"."login_time" IS '登录时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_login_audit"."shard_key" IS '分片键预留';
COMMENT ON TABLE "public"."im_login_audit" IS '登录审计（im-auth 落库，账号安全/ITDR 信号地基）';

-- ============================================================
-- Lucky Cloud · 管理 · 元数据（schema 版本）
-- 列注释：业务含义[：码值][（单位…）]；默认值/必填见 DDL。
-- ============================================================
-- ----------------------------
-- Table structure for im_schema_version
-- ----------------------------

DROP TABLE IF EXISTS "public"."im_schema_version";
CREATE TABLE "public"."im_schema_version" (
    "version_tag" varchar(64) COLLATE "pg_catalog"."default" NOT NULL,
    "applied_at" timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "description" varchar(255) COLLATE "pg_catalog"."default" NOT NULL DEFAULT ''::character varying
)
;

COMMENT ON COLUMN "public"."im_schema_version"."version_tag" IS '版本标识（建议使用固定前缀+日期，如 im_pgsql_v2_20260512）';
COMMENT ON COLUMN "public"."im_schema_version"."applied_at" IS '版本写入时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_schema_version"."description" IS '版本说明';
COMMENT ON TABLE "public"."im_schema_version" IS 'IM 数据库结构版本表';
INSERT INTO "public"."im_schema_version" ("version_tag", "applied_at", "description") VALUES ('im_pgsql_v2_20260512', '2026-05-12 14:17:52.889', 'IM 核心数据模型（PGSQL）：好友/群组/敏感词/会话/消息/离线/投递/系统通知');

-- ----------------------------
-- Primary Key structure for table im_schema_version
-- ----------------------------
ALTER TABLE "public"."im_schema_version" ADD CONSTRAINT "im_schema_version_pkey" PRIMARY KEY ("version_tag");

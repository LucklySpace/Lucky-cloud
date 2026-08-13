-- ============================================================
-- ----------------------------
-- 目标库：im-core（docker initdb 默认库 POSTGRES_DB，无需切库）
-- Table structure for id_meta_info
-- ----------------------------

CREATE TABLE IF NOT EXISTS "public"."id_meta_info" (
    "id" varchar(128) COLLATE "pg_catalog"."default" NOT NULL,
    "max_id" int8 NOT NULL DEFAULT 0,
    "step" int4 NOT NULL DEFAULT 1000,
    "update_time" timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "version" int4 NOT NULL DEFAULT 0,
    CONSTRAINT "pk_id_meta_info" PRIMARY KEY ("id")
);

CREATE INDEX IF NOT EXISTS "idx_id_meta_info_update_time"
    ON "public"."id_meta_info" USING btree ("update_time");

COMMENT ON TABLE "public"."id_meta_info" IS 'Leaf 号段元数据（分布式 ID 发号）';
COMMENT ON COLUMN "public"."id_meta_info"."id" IS '业务标识（每种业务一个号段，如 message/user）';
COMMENT ON COLUMN "public"."id_meta_info"."max_id" IS '当前已分配到的最大 ID（下一号段的起点）';
COMMENT ON COLUMN "public"."id_meta_info"."step" IS '号段步长：一次分配的 ID 个数（单位：个）';
COMMENT ON COLUMN "public"."id_meta_info"."update_time" IS '更新时间';
COMMENT ON COLUMN "public"."id_meta_info"."version" IS '版本号（乐观锁，防号段并发重复分配）';
COMMENT ON INDEX "public"."idx_id_meta_info_update_time" IS '按更新时间巡检索引';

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

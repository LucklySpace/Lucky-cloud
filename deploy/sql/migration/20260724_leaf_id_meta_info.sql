-- Leaf 号段元数据表迁移
-- 用于已有 im-core 数据库；全新初始化已包含在 im-database schema.sql。

CREATE TABLE IF NOT EXISTS "public"."id_meta_info" (
    "id"          varchar(128) COLLATE "pg_catalog"."default" NOT NULL,
    "max_id"      int8         NOT NULL DEFAULT 0,
    "step"        int4         NOT NULL DEFAULT 1000,
    "update_time" timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "version"     int4         NOT NULL DEFAULT 0,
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

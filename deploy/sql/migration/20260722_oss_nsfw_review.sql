-- OSS 图片 NSFW 审核字段迁移
-- 用于已有数据库；全新初始化已包含在 17-business-file.sql 与 im-database schema.sql。

ALTER TABLE "public"."im_oss_file_image"
    ADD COLUMN IF NOT EXISTS "review_status" varchar(32) COLLATE "pg_catalog"."default",
    ADD COLUMN IF NOT EXISTS "review_provider" varchar(64) COLLATE "pg_catalog"."default",
    ADD COLUMN IF NOT EXISTS "review_label" varchar(64) COLLATE "pg_catalog"."default",
    ADD COLUMN IF NOT EXISTS "review_score" double precision,
    ADD COLUMN IF NOT EXISTS "review_detail" text COLLATE "pg_catalog"."default",
    ADD COLUMN IF NOT EXISTS "review_time" timestamp(3);

ALTER TABLE "public"."im_oss_file_image"
    ALTER COLUMN "review_score" TYPE double precision USING "review_score"::double precision;

CREATE INDEX IF NOT EXISTS "idx_im_oss_file_image_review_status"
    ON "public"."im_oss_file_image" USING btree ("review_status", "review_time");

COMMENT ON COLUMN "public"."im_oss_file_image"."review_status" IS '图片审核状态：SKIPPED跳过/PASS通过/REVIEW待复核/BLOCK阻断/ERROR异常';
COMMENT ON COLUMN "public"."im_oss_file_image"."review_provider" IS '图片审核服务提供方';
COMMENT ON COLUMN "public"."im_oss_file_image"."review_label" IS '图片审核最高风险标签';
COMMENT ON COLUMN "public"."im_oss_file_image"."review_score" IS '图片审核最高风险分数';
COMMENT ON COLUMN "public"."im_oss_file_image"."review_detail" IS '图片审核原始明细';
COMMENT ON COLUMN "public"."im_oss_file_image"."review_time" IS '图片审核时间';

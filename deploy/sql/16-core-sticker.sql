-- ============================================================
-- Lucky Cloud · 业务 · 表情域（表情包 / 表情 / 用户收藏）
-- 目标库：im-core（docker initdb 默认库 POSTGRES_DB，无需切库）
-- 列注释：业务含义[：码值][（单位…）]；默认值/必填见 DDL。
-- ============================================================
-- ----------------------------
-- Table structure for im_sticker_pack
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_sticker";
DROP TABLE IF EXISTS "public"."im_sticker_pack";
CREATE TABLE "public"."im_sticker_pack" (
    "id" varchar(64) COLLATE "pg_catalog"."default" NOT NULL,
    "code" varchar(64) COLLATE "pg_catalog"."default" NOT NULL,
    "name" varchar(128) COLLATE "pg_catalog"."default" NOT NULL,
    "description" varchar(512) COLLATE "pg_catalog"."default",
    "bucket" varchar(128) COLLATE "pg_catalog"."default",
    "object_key" varchar(512) COLLATE "pg_catalog"."default",
    "url" varchar(1024) COLLATE "pg_catalog"."default",
    "enabled" bool NOT NULL DEFAULT true,
    "heat" int8 NOT NULL DEFAULT 0,
    "create_time" timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "update_time" timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
)
;

COMMENT ON COLUMN "public"."im_sticker_pack"."id" IS '表情包ID';
COMMENT ON COLUMN "public"."im_sticker_pack"."code" IS '表情包编码';
COMMENT ON COLUMN "public"."im_sticker_pack"."name" IS '表情包名称';
COMMENT ON COLUMN "public"."im_sticker_pack"."description" IS '表情包描述';
COMMENT ON COLUMN "public"."im_sticker_pack"."bucket" IS '封面所在桶';
COMMENT ON COLUMN "public"."im_sticker_pack"."object_key" IS '封面对象Key';
COMMENT ON COLUMN "public"."im_sticker_pack"."url" IS '封面访问URL';
COMMENT ON COLUMN "public"."im_sticker_pack"."enabled" IS '是否启用';
COMMENT ON COLUMN "public"."im_sticker_pack"."heat" IS '热度';
COMMENT ON COLUMN "public"."im_sticker_pack"."create_time" IS '创建时间';
COMMENT ON COLUMN "public"."im_sticker_pack"."update_time" IS '更新时间';
COMMENT ON TABLE "public"."im_sticker_pack" IS '表情包表';

-- ----------------------------
-- Table structure for im_sticker
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_sticker";
CREATE TABLE "public"."im_sticker" (
    "id" varchar(64) COLLATE "pg_catalog"."default" NOT NULL,
    "pack_id" varchar(64) COLLATE "pg_catalog"."default" NOT NULL,
    "name" varchar(128) COLLATE "pg_catalog"."default" NOT NULL,
    "tags" varchar(512) COLLATE "pg_catalog"."default",
    "bucket" varchar(128) COLLATE "pg_catalog"."default",
    "object_key" varchar(512) COLLATE "pg_catalog"."default",
    "url" varchar(1024) COLLATE "pg_catalog"."default",
    "sort" int4 NOT NULL DEFAULT 0,
    "content_type" varchar(128) COLLATE "pg_catalog"."default",
    "file_size" int8,
    "create_time" timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "update_time" timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
)
;

COMMENT ON COLUMN "public"."im_sticker"."id" IS '表情ID';
COMMENT ON COLUMN "public"."im_sticker"."pack_id" IS '所属表情包ID';
COMMENT ON COLUMN "public"."im_sticker"."name" IS '表情名称';
COMMENT ON COLUMN "public"."im_sticker"."tags" IS '标签，逗号分隔';
COMMENT ON COLUMN "public"."im_sticker"."bucket" IS '对象所在桶';
COMMENT ON COLUMN "public"."im_sticker"."object_key" IS '对象Key';
COMMENT ON COLUMN "public"."im_sticker"."url" IS '访问URL';
COMMENT ON COLUMN "public"."im_sticker"."sort" IS '包内排序';
COMMENT ON COLUMN "public"."im_sticker"."content_type" IS '内容类型';
COMMENT ON COLUMN "public"."im_sticker"."file_size" IS '文件大小，单位字节';
COMMENT ON COLUMN "public"."im_sticker"."create_time" IS '创建时间';
COMMENT ON COLUMN "public"."im_sticker"."update_time" IS '更新时间';
COMMENT ON TABLE "public"."im_sticker" IS '表情条目表';

-- ----------------------------
-- Table structure for im_user_sticker（用户收藏表情）
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_user_sticker";
CREATE TABLE "public"."im_user_sticker" (
    "id" varchar(64) COLLATE "pg_catalog"."default" NOT NULL,
    "user_id" int8 NOT NULL,
    "name" varchar(128) COLLATE "pg_catalog"."default",
    "bucket" varchar(128) COLLATE "pg_catalog"."default",
    "object_key" varchar(512) COLLATE "pg_catalog"."default",
    "url" varchar(1024) COLLATE "pg_catalog"."default" NOT NULL,
    "content_type" varchar(128) COLLATE "pg_catalog"."default",
    "file_size" int8,
    "sort" int4 NOT NULL DEFAULT 0,
    "create_time" timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    CONSTRAINT "pk_im_user_sticker" PRIMARY KEY ("id")
)
;
CREATE INDEX IF NOT EXISTS "idx_user_sticker_user" ON "public"."im_user_sticker" ("user_id", "sort");
COMMENT ON TABLE "public"."im_user_sticker" IS '用户收藏表情表';

-- ----------------------------
-- Table structure for im_user_sticker_pack（用户收藏的表情包）
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_user_sticker_pack";
CREATE TABLE "public"."im_user_sticker_pack" (
    "id" varchar(64) COLLATE "pg_catalog"."default" NOT NULL,
    "user_id" int8 NOT NULL,
    "pack_id" varchar(64) COLLATE "pg_catalog"."default" NOT NULL,
    "sort" int4 NOT NULL DEFAULT 0,
    "create_time" timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    CONSTRAINT "pk_im_user_sticker_pack" PRIMARY KEY ("id"),
    CONSTRAINT "uk_user_sticker_pack" UNIQUE ("user_id", "pack_id")
)
;
CREATE INDEX IF NOT EXISTS "idx_user_sticker_pack_user" ON "public"."im_user_sticker_pack" ("user_id", "sort");
COMMENT ON TABLE "public"."im_user_sticker_pack" IS '用户收藏的表情包表';

-- ----------------------------
-- Primary Key structure for table im_sticker_pack
-- ----------------------------
ALTER TABLE "public"."im_sticker_pack" ADD CONSTRAINT "pk_im_sticker_pack" PRIMARY KEY ("id");

-- ----------------------------
-- Primary Key structure for table im_sticker
-- ----------------------------
ALTER TABLE "public"."im_sticker" ADD CONSTRAINT "pk_im_sticker" PRIMARY KEY ("id");

-- ----------------------------
-- Indexes structure for table im_sticker_pack
-- ----------------------------
CREATE UNIQUE INDEX "uk_im_sticker_pack_code" ON "public"."im_sticker_pack" USING btree (
    "code" COLLATE "pg_catalog"."default" "pg_catalog"."text_ops" ASC NULLS LAST
);
COMMENT ON INDEX "public"."uk_im_sticker_pack_code" IS '表情包编码唯一索引';
CREATE INDEX "idx_im_sticker_pack_enabled_heat" ON "public"."im_sticker_pack" USING btree (
    "enabled" "pg_catalog"."bool_ops" ASC NULLS LAST,
    "heat" "pg_catalog"."int8_ops" DESC NULLS LAST
);
COMMENT ON INDEX "public"."idx_im_sticker_pack_enabled_heat" IS '表情包启用状态与热度索引';

-- ----------------------------
-- Indexes structure for table im_sticker
-- ----------------------------
CREATE UNIQUE INDEX "uk_im_sticker_pack_name" ON "public"."im_sticker" USING btree (
    "pack_id" COLLATE "pg_catalog"."default" "pg_catalog"."text_ops" ASC NULLS LAST,
    "name" COLLATE "pg_catalog"."default" "pg_catalog"."text_ops" ASC NULLS LAST
);
COMMENT ON INDEX "public"."uk_im_sticker_pack_name" IS '同一表情包内表情名称唯一索引';
CREATE INDEX "idx_im_sticker_pack_sort" ON "public"."im_sticker" USING btree (
    "pack_id" COLLATE "pg_catalog"."default" "pg_catalog"."text_ops" ASC NULLS LAST,
    "sort" "pg_catalog"."int4_ops" ASC NULLS LAST,
    "id" COLLATE "pg_catalog"."default" "pg_catalog"."text_ops" ASC NULLS LAST
);
COMMENT ON INDEX "public"."idx_im_sticker_pack_sort" IS '按表情包与排序查询表情索引';

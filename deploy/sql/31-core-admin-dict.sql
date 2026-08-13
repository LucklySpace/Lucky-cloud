-- ============================================================
-- Lucky Cloud · 管理 · 枚举字典（各业务码值的权威出处）
-- 目标库：im-core（docker initdb 默认库 POSTGRES_DB，无需切库）
-- 列注释：业务含义[：码值][（单位…）]；默认值/必填见 DDL。
-- ============================================================


-- ============================================================
-- Lucky Cloud · 管理/配置库 Schema（后台可配：枚举字典、敏感词；运维：schema 版本）
-- 列注释格式：业务含义[：码值][（单位…）]；默认值/必填见 DDL 的 DEFAULT/NOT NULL。
-- ============================================================
-- ----------------------------
-- Table structure for im_enum_dict
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_enum_dict";
CREATE TABLE "public"."im_enum_dict"
(
    "dict_id"      int8                                        NOT NULL,
    "dict_code"    varchar(64) COLLATE "pg_catalog"."default"  NOT NULL,
    "dict_name"    varchar(128) COLLATE "pg_catalog"."default" NOT NULL,
    "status"       int2                                        NOT NULL DEFAULT 1,
    "description"  varchar(255) COLLATE "pg_catalog"."default",
    "shard_key"    int8                                        NOT NULL DEFAULT 0,
    "creator"      varchar(64) COLLATE "pg_catalog"."default"  NOT NULL DEFAULT ''::character varying,
    "create_time"  timestamp(3)                                NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "updater"      varchar(64) COLLATE "pg_catalog"."default"  NOT NULL DEFAULT ''::character varying,
    "update_time"  timestamp(3)                                NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "deleted"      bool                                        NOT NULL DEFAULT false,
    "deleted_time" timestamp(3),
    "deleter"      varchar(64) COLLATE "pg_catalog"."default",
    "version"      int4                                        NOT NULL DEFAULT 0
)
;

COMMENT ON COLUMN "public"."im_enum_dict"."dict_id" IS '字典ID（雪花ID）';
COMMENT ON COLUMN "public"."im_enum_dict"."dict_code" IS '字典编码（如 friend_relation_status）';
COMMENT ON COLUMN "public"."im_enum_dict"."dict_name" IS '字典名称';
COMMENT ON COLUMN "public"."im_enum_dict"."status" IS '字典状态：0禁用/1启用';
COMMENT ON COLUMN "public"."im_enum_dict"."description" IS '字典描述';
COMMENT ON COLUMN "public"."im_enum_dict"."shard_key" IS '分片键预留（用于分库分表路由）';
COMMENT ON COLUMN "public"."im_enum_dict"."creator" IS '创建者';
COMMENT ON COLUMN "public"."im_enum_dict"."create_time" IS '创建时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_enum_dict"."updater" IS '更新者';
COMMENT ON COLUMN "public"."im_enum_dict"."update_time" IS '更新时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_enum_dict"."deleted" IS '是否删除（软删除）';
COMMENT ON COLUMN "public"."im_enum_dict"."deleted_time" IS '删除时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_enum_dict"."deleter" IS '删除人';
COMMENT ON COLUMN "public"."im_enum_dict"."version" IS '版本号（乐观锁）';
COMMENT ON TABLE "public"."im_enum_dict" IS '枚举字典表（为 tinyint/smallint 枚举提供统一字典）';

-- ----------------------------
-- Table structure for im_enum_dict_item
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_enum_dict_item";
CREATE TABLE "public"."im_enum_dict_item" (
    "item_id" int8 NOT NULL,
    "dict_id" int8 NOT NULL,
    "item_value" int2 NOT NULL,
    "item_code" varchar(64) COLLATE "pg_catalog"."default" NOT NULL,
    "item_name" varchar(128) COLLATE "pg_catalog"."default" NOT NULL,
    "sort" int4 NOT NULL DEFAULT 0,
    "status" int2 NOT NULL DEFAULT 1,
    "description" varchar(255) COLLATE "pg_catalog"."default",
    "shard_key" int8 NOT NULL DEFAULT 0,
    "creator" varchar(64) COLLATE "pg_catalog"."default" NOT NULL DEFAULT ''::character varying,
    "create_time" timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "updater" varchar(64) COLLATE "pg_catalog"."default" NOT NULL DEFAULT ''::character varying,
    "update_time" timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "deleted" bool NOT NULL DEFAULT false,
    "deleted_time" timestamp(3),
    "deleter" varchar(64) COLLATE "pg_catalog"."default",
    "version" int4 NOT NULL DEFAULT 0
)
;

COMMENT ON COLUMN "public"."im_enum_dict_item"."item_id" IS '字典项ID（雪花ID）';
COMMENT ON COLUMN "public"."im_enum_dict_item"."dict_id" IS '字典ID';
COMMENT ON COLUMN "public"."im_enum_dict_item"."item_value" IS '枚举数值';
COMMENT ON COLUMN "public"."im_enum_dict_item"."item_code" IS '枚举编码';
COMMENT ON COLUMN "public"."im_enum_dict_item"."item_name" IS '枚举名称（中文）';
COMMENT ON COLUMN "public"."im_enum_dict_item"."sort" IS '排序值';
COMMENT ON COLUMN "public"."im_enum_dict_item"."status" IS '字典项状态：0禁用/1启用';
COMMENT ON COLUMN "public"."im_enum_dict_item"."description" IS '字典项描述';
COMMENT ON COLUMN "public"."im_enum_dict_item"."shard_key" IS '分片键预留';
COMMENT ON COLUMN "public"."im_enum_dict_item"."creator" IS '创建者';
COMMENT ON COLUMN "public"."im_enum_dict_item"."create_time" IS '创建时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_enum_dict_item"."updater" IS '更新者';
COMMENT ON COLUMN "public"."im_enum_dict_item"."update_time" IS '更新时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_enum_dict_item"."deleted" IS '是否删除（软删除）';
COMMENT ON COLUMN "public"."im_enum_dict_item"."deleted_time" IS '删除时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_enum_dict_item"."deleter" IS '删除人';
COMMENT ON COLUMN "public"."im_enum_dict_item"."version" IS '版本号（乐观锁）';
COMMENT ON TABLE "public"."im_enum_dict_item" IS '枚举字典项表';

-- ----------------------------
-- Uniques structure for table im_enum_dict
-- ----------------------------
ALTER TABLE "public"."im_enum_dict" ADD CONSTRAINT "uk_im_enum_dict_code" UNIQUE ("dict_code");

-- ----------------------------
-- Primary Key structure for table im_enum_dict
-- ----------------------------
ALTER TABLE "public"."im_enum_dict" ADD CONSTRAINT "pk_im_enum_dict" PRIMARY KEY ("dict_id");

-- ----------------------------
-- Indexes structure for table im_enum_dict_item
-- ----------------------------
CREATE INDEX "idx_im_enum_dict_item_dict_status" ON "public"."im_enum_dict_item" USING btree (
    "dict_id" "pg_catalog"."int8_ops" ASC NULLS LAST,
    "status" "pg_catalog"."int2_ops" ASC NULLS LAST
    );
COMMENT ON INDEX "public"."idx_im_enum_dict_item_dict_status" IS '字典项按字典与状态查询索引';

-- ----------------------------
-- Uniques structure for table im_enum_dict_item
-- ----------------------------
ALTER TABLE "public"."im_enum_dict_item" ADD CONSTRAINT "uk_im_enum_dict_item_value" UNIQUE ("dict_id", "item_value");
ALTER TABLE "public"."im_enum_dict_item" ADD CONSTRAINT "uk_im_enum_dict_item_code" UNIQUE ("dict_id", "item_code");

-- ----------------------------
-- Primary Key structure for table im_enum_dict_item
-- ----------------------------
ALTER TABLE "public"."im_enum_dict_item" ADD CONSTRAINT "pk_im_enum_dict_item" PRIMARY KEY ("item_id");
ALTER TABLE "public"."im_enum_dict_item" ADD CONSTRAINT "fk_im_enum_dict_item_dict" FOREIGN KEY ("dict_id") REFERENCES "public"."im_enum_dict" ("dict_id") ON DELETE NO ACTION ON UPDATE NO ACTION;
COMMENT ON CONSTRAINT "fk_im_enum_dict_item_dict" ON "public"."im_enum_dict_item" IS '字典项归属字典外键';

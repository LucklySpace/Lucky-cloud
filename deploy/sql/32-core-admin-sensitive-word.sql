-- ============================================================
-- Lucky Cloud · 管理 · 敏感词（类型 / 词条）
-- 目标库：im-core（docker initdb 默认库 POSTGRES_DB，无需切库）
-- 列注释：业务含义[：码值][（单位…）]；默认值/必填见 DDL。
-- ============================================================


-- ----------------------------
-- Table structure for im_sensitive_word
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_sensitive_word";
CREATE TABLE "public"."im_sensitive_word" (
     "id" int8 NOT NULL,
     "word" varchar(128) COLLATE "pg_catalog"."default" NOT NULL,
     "type_id" int8 NOT NULL,
     "match_type" int2 NOT NULL DEFAULT 1,
     "replace_word" varchar(128) COLLATE "pg_catalog"."default",
     "status" int2 NOT NULL DEFAULT 1,
     "hit_count" int8 NOT NULL DEFAULT 0,
     "shard_key" int8 NOT NULL DEFAULT 0,
     "creator" varchar(64) COLLATE "pg_catalog"."default" NOT NULL DEFAULT ''::character varying,
     "create_time" timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
     "updater" varchar(64) COLLATE "pg_catalog"."default" NOT NULL DEFAULT ''::character varying,
     "update_time" timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
     "deleted" bool NOT NULL DEFAULT false,
     "deleted_time" timestamp(3),
     "deleter" varchar(64) COLLATE "pg_catalog"."default",
     "version" int4 NOT NULL DEFAULT 0,
     CONSTRAINT "ck_im_sensitive_word_match_type" CHECK ("match_type" BETWEEN 1 AND 2)
)
;

COMMENT ON COLUMN "public"."im_sensitive_word"."id" IS '主键ID（雪花ID）';
COMMENT ON COLUMN "public"."im_sensitive_word"."word" IS '敏感词内容';
COMMENT ON COLUMN "public"."im_sensitive_word"."type_id" IS '类型ID';
COMMENT ON COLUMN "public"."im_sensitive_word"."match_type" IS '匹配方式：1精确/2模糊反规避';
COMMENT ON COLUMN "public"."im_sensitive_word"."replace_word" IS '替换词（如 ***）';
COMMENT ON COLUMN "public"."im_sensitive_word"."status" IS '状态：0禁用/1启用';
COMMENT ON COLUMN "public"."im_sensitive_word"."hit_count" IS '命中次数（统计用）（单位：次）';
COMMENT ON COLUMN "public"."im_sensitive_word"."shard_key" IS '分片键预留';
COMMENT ON COLUMN "public"."im_sensitive_word"."creator" IS '创建者';
COMMENT ON COLUMN "public"."im_sensitive_word"."create_time" IS '创建时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_sensitive_word"."updater" IS '更新者';
COMMENT ON COLUMN "public"."im_sensitive_word"."update_time" IS '更新时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_sensitive_word"."deleted" IS '是否删除（软删除）';
COMMENT ON COLUMN "public"."im_sensitive_word"."deleted_time" IS '删除时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_sensitive_word"."deleter" IS '删除人';
COMMENT ON COLUMN "public"."im_sensitive_word"."version" IS '版本号（乐观锁）';
COMMENT ON TABLE "public"."im_sensitive_word" IS '敏感词主表';

-- ----------------------------
-- Table structure for im_sensitive_word_type
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_sensitive_word_type";
CREATE TABLE "public"."im_sensitive_word_type" (
      "id" int8 NOT NULL,
      "type_code" varchar(32) COLLATE "pg_catalog"."default" NOT NULL,
      "type_name" varchar(64) COLLATE "pg_catalog"."default" NOT NULL,
      "action_type" int2 NOT NULL,
      "level" int4 NOT NULL DEFAULT 1,
      "description" varchar(255) COLLATE "pg_catalog"."default",
      "status" int2 NOT NULL DEFAULT 1,
      "shard_key" int8 NOT NULL DEFAULT 0,
      "creator" varchar(64) COLLATE "pg_catalog"."default" NOT NULL DEFAULT ''::character varying,
      "create_time" timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
      "updater" varchar(64) COLLATE "pg_catalog"."default" NOT NULL DEFAULT ''::character varying,
      "update_time" timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
      "deleted" bool NOT NULL DEFAULT false,
      "deleted_time" timestamp(3),
      "deleter" varchar(64) COLLATE "pg_catalog"."default",
      "version" int4 NOT NULL DEFAULT 0,
      CONSTRAINT "ck_im_sensitive_word_type_action_type" CHECK ("action_type" BETWEEN 1 AND 3)
)
;

COMMENT ON COLUMN "public"."im_sensitive_word_type"."id" IS '主键ID（雪花ID）';
COMMENT ON COLUMN "public"."im_sensitive_word_type"."type_code" IS '类型编码（如 AD/PORN/POLITICS）';
COMMENT ON COLUMN "public"."im_sensitive_word_type"."type_name" IS '类型名称';
COMMENT ON COLUMN "public"."im_sensitive_word_type"."action_type" IS '处理策略：1拦截/2替换/3审核';
COMMENT ON COLUMN "public"."im_sensitive_word_type"."level" IS '风险等级：1低/2中/3高';
COMMENT ON COLUMN "public"."im_sensitive_word_type"."description" IS '描述';
COMMENT ON COLUMN "public"."im_sensitive_word_type"."status" IS '状态：0禁用/1启用';
COMMENT ON COLUMN "public"."im_sensitive_word_type"."shard_key" IS '分片键预留';
COMMENT ON COLUMN "public"."im_sensitive_word_type"."creator" IS '创建者';
COMMENT ON COLUMN "public"."im_sensitive_word_type"."create_time" IS '创建时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_sensitive_word_type"."updater" IS '更新者';
COMMENT ON COLUMN "public"."im_sensitive_word_type"."update_time" IS '更新时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_sensitive_word_type"."deleted" IS '是否删除（软删除）';
COMMENT ON COLUMN "public"."im_sensitive_word_type"."deleted_time" IS '删除时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_sensitive_word_type"."deleter" IS '删除人';
COMMENT ON COLUMN "public"."im_sensitive_word_type"."version" IS '版本号（乐观锁）';
COMMENT ON TABLE "public"."im_sensitive_word_type" IS '敏感词类型表';

-- ----------------------------
-- Indexes structure for table im_sensitive_word
-- ----------------------------
CREATE INDEX "idx_im_sensitive_word_status" ON "public"."im_sensitive_word" USING btree (
    "status" "pg_catalog"."int2_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_sensitive_word_status" IS '按状态查询敏感词索引';
CREATE INDEX "idx_im_sensitive_word_type_id" ON "public"."im_sensitive_word" USING btree (
    "type_id" "pg_catalog"."int8_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_sensitive_word_type_id" IS '按类型查询敏感词索引';
CREATE UNIQUE INDEX "uk_im_sensitive_word_word" ON "public"."im_sensitive_word" USING btree (
    "word" COLLATE "pg_catalog"."default" "pg_catalog"."text_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."uk_im_sensitive_word_word" IS '敏感词唯一索引（软删除可复用）';

-- ----------------------------
-- Triggers structure for table im_sensitive_word
-- ----------------------------
CREATE TRIGGER "trg_im_sensitive_word_set_update_time" BEFORE UPDATE ON "public"."im_sensitive_word"
    FOR EACH ROW
    EXECUTE PROCEDURE "public"."fn_im_set_update_time"();

-- ----------------------------
-- Primary Key structure for table im_sensitive_word
-- ----------------------------
ALTER TABLE "public"."im_sensitive_word" ADD CONSTRAINT "pk_im_sensitive_word" PRIMARY KEY ("id");

-- ----------------------------
-- Triggers structure for table im_sensitive_word_type
-- ----------------------------
CREATE TRIGGER "trg_im_sensitive_word_type_set_update_time" BEFORE UPDATE ON "public"."im_sensitive_word_type"
    FOR EACH ROW
    EXECUTE PROCEDURE "public"."fn_im_set_update_time"();

-- ----------------------------
-- Uniques structure for table im_sensitive_word_type
-- ----------------------------
ALTER TABLE "public"."im_sensitive_word_type" ADD CONSTRAINT "uk_im_sensitive_word_type_code" UNIQUE ("type_code");

-- ----------------------------
-- Primary Key structure for table im_sensitive_word_type
-- ----------------------------
ALTER TABLE "public"."im_sensitive_word_type" ADD CONSTRAINT "pk_im_sensitive_word_type" PRIMARY KEY ("id");
ALTER TABLE "public"."im_sensitive_word" ADD CONSTRAINT "fk_im_sensitive_word_type" FOREIGN KEY ("type_id") REFERENCES "public"."im_sensitive_word_type" ("id") ON DELETE NO ACTION ON UPDATE NO ACTION;
COMMENT ON CONSTRAINT "fk_im_sensitive_word_type" ON "public"."im_sensitive_word" IS '敏感词类型外键';

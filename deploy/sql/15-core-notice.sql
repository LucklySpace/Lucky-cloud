-- ============================================================
-- Lucky Cloud · 业务 · 系统通知域（通知 / 用户通知关联）
-- 目标库：im-core（docker initdb 默认库 POSTGRES_DB，无需切库）
-- 列注释：业务含义[：码值][（单位…）]；默认值/必填见 DDL。
-- ============================================================
-- ----------------------------
-- Table structure for im_system_notice
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_system_notice";
CREATE TABLE "public"."im_system_notice" (
                                             "notice_id" int8 NOT NULL,
                                             "notice_type" int2 NOT NULL,
                                             "title" varchar(256) COLLATE "pg_catalog"."default",
                                             "content" text COLLATE "pg_catalog"."default" NOT NULL,
                                             "payload" json,
                                             "priority" int2 NOT NULL DEFAULT 0,
                                             "notice_status" int2 NOT NULL DEFAULT 1,
                                             "publish_time" timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
                                             "expire_time" timestamp(3),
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

COMMENT ON COLUMN "public"."im_system_notice"."notice_id" IS '通知ID（雪花ID）';
COMMENT ON COLUMN "public"."im_system_notice"."notice_type" IS '通知类型';
COMMENT ON COLUMN "public"."im_system_notice"."title" IS '通知标题';
COMMENT ON COLUMN "public"."im_system_notice"."content" IS '通知内容';
COMMENT ON COLUMN "public"."im_system_notice"."payload" IS '附加负载（JSON）';
COMMENT ON COLUMN "public"."im_system_notice"."priority" IS '优先级：0普通/1重要/2紧急';
COMMENT ON COLUMN "public"."im_system_notice"."notice_status" IS '状态：0下线/1上线';
COMMENT ON COLUMN "public"."im_system_notice"."publish_time" IS '发布时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_system_notice"."expire_time" IS '过期时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_system_notice"."shard_key" IS '分片键预留';
COMMENT ON COLUMN "public"."im_system_notice"."creator" IS '创建者';
COMMENT ON COLUMN "public"."im_system_notice"."create_time" IS '创建时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_system_notice"."updater" IS '更新者';
COMMENT ON COLUMN "public"."im_system_notice"."update_time" IS '更新时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_system_notice"."deleted" IS '是否删除（软删除）';
COMMENT ON COLUMN "public"."im_system_notice"."deleted_time" IS '删除时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_system_notice"."deleter" IS '删除人';
COMMENT ON COLUMN "public"."im_system_notice"."version" IS '版本号（乐观锁）';
COMMENT ON TABLE "public"."im_system_notice" IS '系统通知表（全站公告/运营通知/安全提醒等）';

-- ----------------------------
-- Table structure for im_system_notice_user
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_system_notice_user";
CREATE TABLE "public"."im_system_notice_user" (
                                                  "id" int8 NOT NULL,
                                                  "notice_id" int8 NOT NULL,
                                                  "user_id" int8 NOT NULL,
                                                  "read_status" int2 NOT NULL DEFAULT 0,
                                                  "read_time" timestamp(3),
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

COMMENT ON COLUMN "public"."im_system_notice_user"."id" IS '主键ID（雪花ID）';
COMMENT ON COLUMN "public"."im_system_notice_user"."notice_id" IS '通知ID';
COMMENT ON COLUMN "public"."im_system_notice_user"."user_id" IS '用户ID';
COMMENT ON COLUMN "public"."im_system_notice_user"."read_status" IS '已读状态：0未读/1已读';
COMMENT ON COLUMN "public"."im_system_notice_user"."read_time" IS '已读时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_system_notice_user"."shard_key" IS '分片键预留';
COMMENT ON COLUMN "public"."im_system_notice_user"."creator" IS '创建者';
COMMENT ON COLUMN "public"."im_system_notice_user"."create_time" IS '创建时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_system_notice_user"."updater" IS '更新者';
COMMENT ON COLUMN "public"."im_system_notice_user"."update_time" IS '更新时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_system_notice_user"."deleted" IS '是否删除（软删除）';
COMMENT ON COLUMN "public"."im_system_notice_user"."deleted_time" IS '删除时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_system_notice_user"."deleter" IS '删除人';
COMMENT ON COLUMN "public"."im_system_notice_user"."version" IS '版本号（乐观锁）';
COMMENT ON TABLE "public"."im_system_notice_user" IS '系统通知-用户表（已读状态/已读时间）';

-- ----------------------------
-- Indexes structure for table im_system_notice
-- ----------------------------
CREATE INDEX "idx_im_system_notice_status_time" ON "public"."im_system_notice" USING btree (
    "notice_status" "pg_catalog"."int2_ops" ASC NULLS LAST,
    "publish_time" "pg_catalog"."timestamp_ops" DESC NULLS FIRST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_system_notice_status_time" IS '通知按状态与发布时间索引';

-- ----------------------------
-- Triggers structure for table im_system_notice
-- ----------------------------
CREATE TRIGGER "trg_im_system_notice_set_update_time" BEFORE UPDATE ON "public"."im_system_notice"
    FOR EACH ROW
    EXECUTE PROCEDURE "public"."fn_im_set_update_time"();

-- ----------------------------
-- Primary Key structure for table im_system_notice
-- ----------------------------
ALTER TABLE "public"."im_system_notice" ADD CONSTRAINT "pk_im_system_notice" PRIMARY KEY ("notice_id");

-- ----------------------------
-- Indexes structure for table im_system_notice_user
-- ----------------------------
CREATE INDEX "idx_im_system_notice_user_user_status" ON "public"."im_system_notice_user" USING btree (
    "user_id" "pg_catalog"."int8_ops" ASC NULLS LAST,
    "read_status" "pg_catalog"."int2_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_system_notice_user_user_status" IS '用户通知按已读状态索引';

-- ----------------------------
-- Triggers structure for table im_system_notice_user
-- ----------------------------
CREATE TRIGGER "trg_im_system_notice_user_set_update_time" BEFORE UPDATE ON "public"."im_system_notice_user"
    FOR EACH ROW
    EXECUTE PROCEDURE "public"."fn_im_set_update_time"();

-- ----------------------------
-- Uniques structure for table im_system_notice_user
-- ----------------------------
ALTER TABLE "public"."im_system_notice_user" ADD CONSTRAINT "uk_im_system_notice_user" UNIQUE ("notice_id", "user_id");

-- ----------------------------
-- Primary Key structure for table im_system_notice_user
-- ----------------------------
ALTER TABLE "public"."im_system_notice_user" ADD CONSTRAINT "pk_im_system_notice_user" PRIMARY KEY ("id");

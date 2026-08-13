-- ============================================================
-- Lucky Cloud · 业务 · 会话域（会话 / 会话视图 / 已读游标）
-- 目标库：im-core（docker initdb 默认库 POSTGRES_DB，无需切库）
-- 列注释：业务含义[：码值][（单位…）]；默认值/必填见 DDL。
-- ============================================================
-- ----------------------------
-- Table structure for im_chat
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_chat";
CREATE TABLE "public"."im_chat" (
                                    "chat_id" int8 NOT NULL,
                                    "owner_id" int8 NOT NULL,
                                    "session_id" int8 NOT NULL,
                                    "is_mute" int2 NOT NULL DEFAULT 0,
                                    "is_top" int2 NOT NULL DEFAULT 0,
                                    "last_message_id" int8,
                                    "sequence" int8 NOT NULL DEFAULT 0,
                                    "read_seq" int8 NOT NULL DEFAULT 0,
                                    "unread_count" int8 NOT NULL DEFAULT 0,
                                    "last_chat_time" timestamp(3),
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

COMMENT ON COLUMN "public"."im_chat"."chat_id" IS '会话视图ID（雪花ID）';
COMMENT ON COLUMN "public"."im_chat"."owner_id" IS '用户ID';
COMMENT ON COLUMN "public"."im_chat"."session_id" IS '会话ID';
COMMENT ON COLUMN "public"."im_chat"."is_mute" IS '是否免打扰：0否/1是';
COMMENT ON COLUMN "public"."im_chat"."is_top" IS '是否置顶：0否/1是';
COMMENT ON COLUMN "public"."im_chat"."last_message_id" IS '最后消息ID';
COMMENT ON COLUMN "public"."im_chat"."sequence" IS '最后消息序列（单位：条）';
COMMENT ON COLUMN "public"."im_chat"."read_seq" IS '已读消息序列（单位：条）';
COMMENT ON COLUMN "public"."im_chat"."unread_count" IS '未读消息数（单位：条）';
COMMENT ON COLUMN "public"."im_chat"."last_chat_time" IS '最近聊天时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_chat"."shard_key" IS '分片键预留';
COMMENT ON COLUMN "public"."im_chat"."creator" IS '创建者';
COMMENT ON COLUMN "public"."im_chat"."create_time" IS '创建时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_chat"."updater" IS '更新者';
COMMENT ON COLUMN "public"."im_chat"."update_time" IS '更新时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_chat"."deleted" IS '是否删除（软删除）';
COMMENT ON COLUMN "public"."im_chat"."deleted_time" IS '删除时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_chat"."deleter" IS '删除人';
COMMENT ON COLUMN "public"."im_chat"."version" IS '版本号（乐观锁）';
COMMENT ON TABLE "public"."im_chat" IS '会话-用户视角表（会话列表/置顶/免打扰/未读数/已读游标）';

-- ----------------------------
-- Table structure for im_session
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_session";
CREATE TABLE "public"."im_session" (
                                       "session_id" int8 NOT NULL,
                                       "chat_type" int2 NOT NULL,
                                       "user_a_id" int8,
                                       "user_b_id" int8,
                                       "group_id" int8,
                                       "session_status" int2 NOT NULL DEFAULT 1,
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

COMMENT ON COLUMN "public"."im_session"."session_id" IS '会话ID（雪花ID）';
COMMENT ON COLUMN "public"."im_session"."chat_type" IS '会话类型：1单聊/2群聊';
COMMENT ON COLUMN "public"."im_session"."user_a_id" IS '单聊用户A';
COMMENT ON COLUMN "public"."im_session"."user_b_id" IS '单聊用户B';
COMMENT ON COLUMN "public"."im_session"."group_id" IS '群聊群ID';
COMMENT ON COLUMN "public"."im_session"."session_status" IS '会话状态：0禁用/1正常';
COMMENT ON COLUMN "public"."im_session"."shard_key" IS '分片键预留';
COMMENT ON COLUMN "public"."im_session"."creator" IS '创建者';
COMMENT ON COLUMN "public"."im_session"."create_time" IS '创建时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_session"."updater" IS '更新者';
COMMENT ON COLUMN "public"."im_session"."update_time" IS '更新时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_session"."deleted" IS '是否删除（软删除）';
COMMENT ON COLUMN "public"."im_session"."deleted_time" IS '删除时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_session"."deleter" IS '删除人';
COMMENT ON COLUMN "public"."im_session"."version" IS '版本号（乐观锁）';
COMMENT ON TABLE "public"."im_session" IS '会话主表（统一承载单聊/群聊的消息序列与路由）';

-- ----------------------------
-- Table structure for im_session_read_cursor
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_session_read_cursor";
CREATE TABLE "public"."im_session_read_cursor" (
                                                   "id" int8 NOT NULL,
                                                   "owner_id" int8 NOT NULL,
                                                   "session_id" int8 NOT NULL,
                                                   "read_seq" int8 NOT NULL DEFAULT 0,
                                                   "last_read_time" timestamp(3),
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

COMMENT ON COLUMN "public"."im_session_read_cursor"."id" IS '主键ID（雪花ID）';
COMMENT ON COLUMN "public"."im_session_read_cursor"."owner_id" IS '用户ID';
COMMENT ON COLUMN "public"."im_session_read_cursor"."session_id" IS '会话ID';
COMMENT ON COLUMN "public"."im_session_read_cursor"."read_seq" IS '已读消息序列（单位：条）';
COMMENT ON COLUMN "public"."im_session_read_cursor"."last_read_time" IS '最后已读时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_session_read_cursor"."shard_key" IS '分片键预留';
COMMENT ON COLUMN "public"."im_session_read_cursor"."creator" IS '创建者';
COMMENT ON COLUMN "public"."im_session_read_cursor"."create_time" IS '创建时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_session_read_cursor"."updater" IS '更新者';
COMMENT ON COLUMN "public"."im_session_read_cursor"."update_time" IS '更新时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_session_read_cursor"."deleted" IS '是否删除（软删除）';
COMMENT ON COLUMN "public"."im_session_read_cursor"."deleted_time" IS '删除时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_session_read_cursor"."deleter" IS '删除人';
COMMENT ON COLUMN "public"."im_session_read_cursor"."version" IS '版本号（乐观锁）';
COMMENT ON TABLE "public"."im_session_read_cursor" IS '已读游标表（用于快速记录用户在会话内的已读位置）';

-- ----------------------------
-- Indexes structure for table im_chat
-- ----------------------------
CREATE INDEX "idx_im_chat_user_last_chat_time" ON "public"."im_chat" USING btree (
    "owner_id" "pg_catalog"."int8_ops" ASC NULLS LAST,
    "last_chat_time" "pg_catalog"."timestamp_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_chat_user_last_chat_time" IS '会话列表按用户最近时间索引';
CREATE UNIQUE INDEX "uk_im_chat_user_session" ON "public"."im_chat" USING btree (
    "owner_id" "pg_catalog"."int8_ops" ASC NULLS LAST,
    "session_id" "pg_catalog"."int8_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."uk_im_chat_user_session" IS '用户-会话唯一索引（软删除可复用）';

-- ----------------------------
-- Triggers structure for table im_chat
-- ----------------------------
CREATE TRIGGER "trg_im_chat_set_update_time" BEFORE UPDATE ON "public"."im_chat"
    FOR EACH ROW
    EXECUTE PROCEDURE "public"."fn_im_set_update_time"();

-- ----------------------------
-- Primary Key structure for table im_chat
-- ----------------------------
ALTER TABLE "public"."im_chat" ADD CONSTRAINT "pk_im_chat" PRIMARY KEY ("chat_id");

-- ----------------------------
-- Indexes structure for table im_session
-- ----------------------------
CREATE UNIQUE INDEX "uk_im_session_group_id" ON "public"."im_session" USING btree (
    "group_id" "pg_catalog"."int8_ops" ASC NULLS LAST
    ) WHERE chat_type = 2 AND group_id IS NOT NULL AND deleted = false;
COMMENT ON INDEX "public"."uk_im_session_group_id" IS '群聊会话按群唯一索引（软删除可复用）';
CREATE UNIQUE INDEX "uk_im_session_single_pair" ON "public"."im_session" USING btree (
    LEAST(user_a_id, user_b_id) "pg_catalog"."int8_ops" ASC NULLS LAST,
    GREATEST(user_a_id, user_b_id) "pg_catalog"."int8_ops" ASC NULLS LAST
    ) WHERE chat_type = 1 AND deleted = false;
COMMENT ON INDEX "public"."uk_im_session_single_pair" IS '单聊会话按用户对唯一索引（软删除可复用）';

-- ----------------------------
-- Triggers structure for table im_session
-- ----------------------------
CREATE TRIGGER "trg_im_session_set_update_time" BEFORE UPDATE ON "public"."im_session"
    FOR EACH ROW
    EXECUTE PROCEDURE "public"."fn_im_set_update_time"();

-- ----------------------------
-- Checks structure for table im_session
-- ----------------------------
ALTER TABLE "public"."im_session" ADD CONSTRAINT "ck_im_session_type_target" CHECK (chat_type = 1 AND user_a_id IS NOT NULL AND user_b_id IS NOT NULL AND group_id IS NULL OR chat_type = 2 AND group_id IS NOT NULL AND user_a_id IS NULL AND user_b_id IS NULL);
COMMENT ON CONSTRAINT "ck_im_session_type_target" ON "public"."im_session" IS '会话类型与目标一致性约束';

-- ----------------------------
-- Primary Key structure for table im_session
-- ----------------------------
ALTER TABLE "public"."im_session" ADD CONSTRAINT "pk_im_session" PRIMARY KEY ("session_id");

-- ----------------------------
-- Indexes structure for table im_session_read_cursor
-- ----------------------------
CREATE INDEX "idx_im_session_read_cursor_user" ON "public"."im_session_read_cursor" USING btree (
    "owner_id" "pg_catalog"."int8_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_session_read_cursor_user" IS '按用户查询已读游标索引';

-- ----------------------------
-- Triggers structure for table im_session_read_cursor
-- ----------------------------
CREATE TRIGGER "trg_im_session_read_cursor_set_update_time" BEFORE UPDATE ON "public"."im_session_read_cursor"
    FOR EACH ROW
    EXECUTE PROCEDURE "public"."fn_im_set_update_time"();

-- ----------------------------
-- Uniques structure for table im_session_read_cursor
-- ----------------------------
ALTER TABLE "public"."im_session_read_cursor" ADD CONSTRAINT "uk_im_session_read_cursor_user_session" UNIQUE ("owner_id", "session_id");

-- ----------------------------
-- Primary Key structure for table im_session_read_cursor
-- ----------------------------
ALTER TABLE "public"."im_session_read_cursor" ADD CONSTRAINT "pk_im_session_read_cursor" PRIMARY KEY ("id");

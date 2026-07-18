-- ============================================================
-- Lucky Cloud · 业务 · 好友域（关系 / 扩展 / 申请 / 黑名单）
-- 列注释：业务含义[：码值][（单位…）]；默认值/必填见 DDL。
-- ============================================================
-- ----------------------------
-- Table structure for im_friend_apply
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_friend_apply";
CREATE TABLE "public"."im_friend_apply" (
                                            "id" int8 NOT NULL,
                                            "apply_id" int8 NOT NULL,
                                            "user_id" int8 NOT NULL,
                                            "target_id" int8 NOT NULL,
                                            "apply_reason" varchar(255) COLLATE "pg_catalog"."default",
                                            "apply_source" int2,
                                            "apply_source_id" varchar(64) COLLATE "pg_catalog"."default",
                                            "verify_type" int2 NOT NULL DEFAULT 1,
                                            "verify_question" varchar(255) COLLATE "pg_catalog"."default",
                                            "verify_answer" varchar(255) COLLATE "pg_catalog"."default",
                                            "apply_status" int2 NOT NULL DEFAULT 0,
                                            "handle_time" timestamp(3),
                                            "handle_id" int8,
                                            "handle_remark" varchar(255) COLLATE "pg_catalog"."default",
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

COMMENT ON COLUMN "public"."im_friend_apply"."id" IS '主键ID（雪花ID）';
COMMENT ON COLUMN "public"."im_friend_apply"."apply_id" IS '申请单号（全局唯一，雪花ID）';
COMMENT ON COLUMN "public"."im_friend_apply"."user_id" IS '申请人ID';
COMMENT ON COLUMN "public"."im_friend_apply"."target_id" IS '被申请人ID';
COMMENT ON COLUMN "public"."im_friend_apply"."apply_reason" IS '申请理由';
COMMENT ON COLUMN "public"."im_friend_apply"."apply_source" IS '申请来源：1搜索添加/2手机号/3群聊/4名片/5二维码';
COMMENT ON COLUMN "public"."im_friend_apply"."apply_source_id" IS '来源ID';
COMMENT ON COLUMN "public"."im_friend_apply"."verify_type" IS '验证类型：1需要验证/2无需验证/3回答问题';
COMMENT ON COLUMN "public"."im_friend_apply"."verify_question" IS '验证问题';
COMMENT ON COLUMN "public"."im_friend_apply"."verify_answer" IS '验证答案';
COMMENT ON COLUMN "public"."im_friend_apply"."apply_status" IS '状态：0待处理/1已同意/2已拒绝/3已过期/4已撤销';
COMMENT ON COLUMN "public"."im_friend_apply"."handle_time" IS '处理时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_friend_apply"."handle_id" IS '处理人ID';
COMMENT ON COLUMN "public"."im_friend_apply"."handle_remark" IS '处理备注';
COMMENT ON COLUMN "public"."im_friend_apply"."expire_time" IS '过期时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_friend_apply"."shard_key" IS '分片键预留';
COMMENT ON COLUMN "public"."im_friend_apply"."creator" IS '创建者';
COMMENT ON COLUMN "public"."im_friend_apply"."create_time" IS '创建时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_friend_apply"."updater" IS '更新者';
COMMENT ON COLUMN "public"."im_friend_apply"."update_time" IS '更新时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_friend_apply"."deleted" IS '是否删除（软删除）';
COMMENT ON COLUMN "public"."im_friend_apply"."deleted_time" IS '删除时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_friend_apply"."deleter" IS '删除人';
COMMENT ON COLUMN "public"."im_friend_apply"."version" IS '版本号（乐观锁）';
COMMENT ON TABLE "public"."im_friend_apply" IS '好友申请表';

-- ----------------------------
-- Table structure for im_friend_blacklist
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_friend_blacklist";
CREATE TABLE "public"."im_friend_blacklist" (
                                                "id" int8 NOT NULL,
                                                "user_id" int8 NOT NULL,
                                                "target_id" int8 NOT NULL,
                                                "black_reason" varchar(255) COLLATE "pg_catalog"."default",
                                                "black_source" int2,
                                                "black_until" timestamp(3),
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

COMMENT ON COLUMN "public"."im_friend_blacklist"."id" IS '主键ID（雪花ID）';
COMMENT ON COLUMN "public"."im_friend_blacklist"."user_id" IS '拉黑人ID';
COMMENT ON COLUMN "public"."im_friend_blacklist"."target_id" IS '被拉黑人ID';
COMMENT ON COLUMN "public"."im_friend_blacklist"."black_reason" IS '拉黑原因';
COMMENT ON COLUMN "public"."im_friend_blacklist"."black_source" IS '来源：1手动/2系统风控/3投诉触发';
COMMENT ON COLUMN "public"."im_friend_blacklist"."black_until" IS '拉黑截止时间（NULL 表示永久）（单位：毫秒）';
COMMENT ON COLUMN "public"."im_friend_blacklist"."shard_key" IS '分片键预留';
COMMENT ON COLUMN "public"."im_friend_blacklist"."creator" IS '创建者';
COMMENT ON COLUMN "public"."im_friend_blacklist"."create_time" IS '创建时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_friend_blacklist"."updater" IS '更新者';
COMMENT ON COLUMN "public"."im_friend_blacklist"."update_time" IS '更新时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_friend_blacklist"."deleted" IS '是否删除（软删除）';
COMMENT ON COLUMN "public"."im_friend_blacklist"."deleted_time" IS '删除时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_friend_blacklist"."deleter" IS '删除人';
COMMENT ON COLUMN "public"."im_friend_blacklist"."version" IS '版本号（乐观锁）';
COMMENT ON TABLE "public"."im_friend_blacklist" IS '好友黑名单表';

-- ----------------------------
-- Table structure for im_friend_relation
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_friend_relation";
CREATE TABLE "public"."im_friend_relation" (
                                               "id" int8 NOT NULL,
                                               "user_id" int8 NOT NULL,
                                               "friend_id" int8 NOT NULL,
                                               "relation_status" int2 NOT NULL DEFAULT 1,
                                               "source_type" int2,
                                               "source_id" varchar(64) COLLATE "pg_catalog"."default",
                                               "remark" varchar(64) COLLATE "pg_catalog"."default",
                                               "friend_since_time" timestamp(3),
                                               "last_chat_time" timestamp(3),
                                               "last_read_sequence" int8 NOT NULL DEFAULT 0,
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

COMMENT ON COLUMN "public"."im_friend_relation"."id" IS '主键ID（雪花ID）';
COMMENT ON COLUMN "public"."im_friend_relation"."user_id" IS '当前用户ID';
COMMENT ON COLUMN "public"."im_friend_relation"."friend_id" IS '好友用户ID';
COMMENT ON COLUMN "public"."im_friend_relation"."relation_status" IS '关系状态：1正常好友/2已删除/3已拉黑/4已屏蔽';
COMMENT ON COLUMN "public"."im_friend_relation"."source_type" IS '来源类型：1搜索添加/2手机号/3群聊/4名片/5二维码/6系统推荐';
COMMENT ON COLUMN "public"."im_friend_relation"."source_id" IS '来源ID（如群ID/名片ID/推荐ID等）';
COMMENT ON COLUMN "public"."im_friend_relation"."remark" IS '好友备注（私有：仅 user_id 本人可见，NULL 表示未设置）';
COMMENT ON COLUMN "public"."im_friend_relation"."friend_since_time" IS '成为好友时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_friend_relation"."last_chat_time" IS '最近聊天时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_friend_relation"."last_read_sequence" IS '该好友会话已读消息序号（单位：条）';
COMMENT ON COLUMN "public"."im_friend_relation"."shard_key" IS '分片键预留';
COMMENT ON COLUMN "public"."im_friend_relation"."creator" IS '创建者';
COMMENT ON COLUMN "public"."im_friend_relation"."create_time" IS '创建时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_friend_relation"."updater" IS '更新者';
COMMENT ON COLUMN "public"."im_friend_relation"."update_time" IS '更新时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_friend_relation"."deleted" IS '是否删除（软删除）';
COMMENT ON COLUMN "public"."im_friend_relation"."deleted_time" IS '删除时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_friend_relation"."deleter" IS '删除人';
COMMENT ON COLUMN "public"."im_friend_relation"."version" IS '版本号（乐观锁）';
COMMENT ON TABLE "public"."im_friend_relation" IS '好友关系主表';

-- ----------------------------
-- Table structure for im_friend_relation_ext
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_friend_relation_ext";
CREATE TABLE "public"."im_friend_relation_ext" (
                                                   "id" int8 NOT NULL,
                                                   "user_id" int8 NOT NULL,
                                                   "friend_id" int8 NOT NULL,
                                                   "remark_name" varchar(64) COLLATE "pg_catalog"."default",
                                                   "remark_mobile" varchar(32) COLLATE "pg_catalog"."default",
                                                   "remark_description" varchar(255) COLLATE "pg_catalog"."default",
                                                   "friend_group_id" int8,
                                                   "friend_group_name" varchar(64) COLLATE "pg_catalog"."default",
                                                   "is_star" int2 NOT NULL DEFAULT 0,
                                                   "is_disturb" int2 NOT NULL DEFAULT 0,
                                                   "is_top" int2 NOT NULL DEFAULT 0,
                                                   "is_hidden" int2 NOT NULL DEFAULT 0,
                                                   "label_ids" varchar(255) COLLATE "pg_catalog"."default",
                                                   "extension_json" json,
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

COMMENT ON COLUMN "public"."im_friend_relation_ext"."id" IS '主键ID（雪花ID）';
COMMENT ON COLUMN "public"."im_friend_relation_ext"."user_id" IS '当前用户ID';
COMMENT ON COLUMN "public"."im_friend_relation_ext"."friend_id" IS '好友用户ID';
COMMENT ON COLUMN "public"."im_friend_relation_ext"."remark_name" IS '好友备注名';
COMMENT ON COLUMN "public"."im_friend_relation_ext"."remark_mobile" IS '备注手机号';
COMMENT ON COLUMN "public"."im_friend_relation_ext"."remark_description" IS '备注说明';
COMMENT ON COLUMN "public"."im_friend_relation_ext"."friend_group_id" IS '好友分组ID';
COMMENT ON COLUMN "public"."im_friend_relation_ext"."friend_group_name" IS '好友分组名称';
COMMENT ON COLUMN "public"."im_friend_relation_ext"."is_star" IS '特别关心：0否/1是';
COMMENT ON COLUMN "public"."im_friend_relation_ext"."is_disturb" IS '消息免打扰：0否/1是';
COMMENT ON COLUMN "public"."im_friend_relation_ext"."is_top" IS '置顶：0否/1是';
COMMENT ON COLUMN "public"."im_friend_relation_ext"."is_hidden" IS '是否隐藏：0否/1是';
COMMENT ON COLUMN "public"."im_friend_relation_ext"."label_ids" IS '标签ID集合';
COMMENT ON COLUMN "public"."im_friend_relation_ext"."extension_json" IS '扩展信息JSON';
COMMENT ON COLUMN "public"."im_friend_relation_ext"."shard_key" IS '分片键预留';
COMMENT ON COLUMN "public"."im_friend_relation_ext"."creator" IS '创建者';
COMMENT ON COLUMN "public"."im_friend_relation_ext"."create_time" IS '创建时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_friend_relation_ext"."updater" IS '更新者';
COMMENT ON COLUMN "public"."im_friend_relation_ext"."update_time" IS '更新时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_friend_relation_ext"."deleted" IS '是否删除（软删除）';
COMMENT ON COLUMN "public"."im_friend_relation_ext"."deleted_time" IS '删除时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_friend_relation_ext"."deleter" IS '删除人';
COMMENT ON COLUMN "public"."im_friend_relation_ext"."version" IS '版本号（乐观锁）';
COMMENT ON TABLE "public"."im_friend_relation_ext" IS '好友关系扩展表';

-- ----------------------------
-- Indexes structure for table im_friend_apply
-- ----------------------------
CREATE INDEX "idx_im_friend_apply_target_status" ON "public"."im_friend_apply" USING btree (
    "target_id" "pg_catalog"."int8_ops" ASC NULLS LAST,
    "apply_status" "pg_catalog"."int2_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_friend_apply_target_status" IS '被申请人+状态索引';
CREATE INDEX "idx_im_friend_apply_target_time" ON "public"."im_friend_apply" USING btree (
    "target_id" "pg_catalog"."int8_ops" ASC NULLS LAST,
    "create_time" "pg_catalog"."timestamp_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_friend_apply_target_time" IS '被申请人+时间索引';
CREATE INDEX "idx_im_friend_apply_user_time" ON "public"."im_friend_apply" USING btree (
    "user_id" "pg_catalog"."int8_ops" ASC NULLS LAST,
    "create_time" "pg_catalog"."timestamp_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_friend_apply_user_time" IS '申请人+时间索引';

-- ----------------------------
-- Triggers structure for table im_friend_apply
-- ----------------------------
CREATE TRIGGER "trg_im_friend_apply_set_update_time" BEFORE UPDATE ON "public"."im_friend_apply"
    FOR EACH ROW
    EXECUTE PROCEDURE "public"."fn_im_set_update_time"();

-- ----------------------------
-- Uniques structure for table im_friend_apply
-- ----------------------------
ALTER TABLE "public"."im_friend_apply" ADD CONSTRAINT "uk_im_friend_apply_apply_id" UNIQUE ("apply_id");
COMMENT ON CONSTRAINT "uk_im_friend_apply_apply_id" ON "public"."im_friend_apply" IS '申请单号唯一约束';

-- ----------------------------
-- Primary Key structure for table im_friend_apply
-- ----------------------------
ALTER TABLE "public"."im_friend_apply" ADD CONSTRAINT "pk_im_friend_apply" PRIMARY KEY ("id");

-- ----------------------------
-- Indexes structure for table im_friend_blacklist
-- ----------------------------
CREATE INDEX "idx_im_friend_blacklist_target_id" ON "public"."im_friend_blacklist" USING btree (
    "target_id" "pg_catalog"."int8_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_friend_blacklist_target_id" IS '按被拉黑人查询索引';
CREATE INDEX "idx_im_friend_blacklist_user_time" ON "public"."im_friend_blacklist" USING btree (
    "user_id" "pg_catalog"."int8_ops" ASC NULLS LAST,
    "create_time" "pg_catalog"."timestamp_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_friend_blacklist_user_time" IS '按用户与创建时间查询索引';
CREATE UNIQUE INDEX "uk_im_friend_blacklist_user_target" ON "public"."im_friend_blacklist" USING btree (
    "user_id" "pg_catalog"."int8_ops" ASC NULLS LAST,
    "target_id" "pg_catalog"."int8_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."uk_im_friend_blacklist_user_target" IS '用户-黑名单目标唯一索引（软删除可复用）';

-- ----------------------------
-- Triggers structure for table im_friend_blacklist
-- ----------------------------
CREATE TRIGGER "trg_im_friend_blacklist_set_update_time" BEFORE UPDATE ON "public"."im_friend_blacklist"
    FOR EACH ROW
    EXECUTE PROCEDURE "public"."fn_im_set_update_time"();

-- ----------------------------
-- Primary Key structure for table im_friend_blacklist
-- ----------------------------
ALTER TABLE "public"."im_friend_blacklist" ADD CONSTRAINT "pk_im_friend_blacklist" PRIMARY KEY ("id");

-- ----------------------------
-- Indexes structure for table im_friend_relation
-- ----------------------------
CREATE INDEX "idx_im_friend_relation_user_last_chat_time" ON "public"."im_friend_relation" USING btree (
    "user_id" "pg_catalog"."int8_ops" ASC NULLS LAST,
    "last_chat_time" "pg_catalog"."timestamp_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_friend_relation_user_last_chat_time" IS '按用户最近聊天时间排序索引';
CREATE INDEX "idx_im_friend_relation_user_status" ON "public"."im_friend_relation" USING btree (
    "user_id" "pg_catalog"."int8_ops" ASC NULLS LAST,
    "relation_status" "pg_catalog"."int2_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_friend_relation_user_status" IS '按用户与关系状态查询索引';
CREATE UNIQUE INDEX "uk_im_friend_relation_user_friend" ON "public"."im_friend_relation" USING btree (
    "user_id" "pg_catalog"."int8_ops" ASC NULLS LAST,
    "friend_id" "pg_catalog"."int8_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."uk_im_friend_relation_user_friend" IS '用户-好友唯一索引（软删除可复用）';

-- ----------------------------
-- Triggers structure for table im_friend_relation
-- ----------------------------
CREATE TRIGGER "trg_im_friend_relation_set_update_time" BEFORE UPDATE ON "public"."im_friend_relation"
    FOR EACH ROW
    EXECUTE PROCEDURE "public"."fn_im_set_update_time"();

-- ----------------------------
-- Primary Key structure for table im_friend_relation
-- ----------------------------
ALTER TABLE "public"."im_friend_relation" ADD CONSTRAINT "pk_im_friend_relation" PRIMARY KEY ("id");

-- ----------------------------
-- Indexes structure for table im_friend_relation_ext
-- ----------------------------
CREATE INDEX "idx_im_friend_relation_ext_group" ON "public"."im_friend_relation_ext" USING btree (
    "friend_group_id" "pg_catalog"."int8_ops" ASC NULLS LAST
    ) WHERE friend_group_id IS NOT NULL AND deleted = false;
COMMENT ON INDEX "public"."idx_im_friend_relation_ext_group" IS '好友分组查询索引';
CREATE INDEX "idx_im_friend_relation_ext_user" ON "public"."im_friend_relation_ext" USING btree (
    "user_id" "pg_catalog"."int8_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_friend_relation_ext_user" IS '按用户查询好友扩展索引';
CREATE UNIQUE INDEX "uk_im_friend_relation_ext_user_friend" ON "public"."im_friend_relation_ext" USING btree (
    "user_id" "pg_catalog"."int8_ops" ASC NULLS LAST,
    "friend_id" "pg_catalog"."int8_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."uk_im_friend_relation_ext_user_friend" IS '用户-好友扩展唯一索引（软删除可复用）';

-- ----------------------------
-- Triggers structure for table im_friend_relation_ext
-- ----------------------------
CREATE TRIGGER "trg_im_friend_relation_ext_set_update_time" BEFORE UPDATE ON "public"."im_friend_relation_ext"
    FOR EACH ROW
    EXECUTE PROCEDURE "public"."fn_im_set_update_time"();

-- ----------------------------
-- Primary Key structure for table im_friend_relation_ext
-- ----------------------------
ALTER TABLE "public"."im_friend_relation_ext" ADD CONSTRAINT "pk_im_friend_relation_ext" PRIMARY KEY ("id");
COMMENT ON CONSTRAINT "fk_im_friend_relation_friend" ON "public"."im_friend_relation" IS '好友关系指向好友用户外键';
COMMENT ON CONSTRAINT "fk_im_friend_relation_user" ON "public"."im_friend_relation" IS '好友关系归属用户外键';

-- ============================================================
-- Lucky Cloud · 业务 · 消息域（单聊 / 群聊 / 系统消息 / 投递 / 离线 / outbox）
-- 目标库：im-core（docker initdb 默认库 POSTGRES_DB，无需切库）
-- 列注释：业务含义[：码值][（单位…）]；默认值/必填见 DDL。
-- ============================================================
-- ----------------------------
-- Table structure for im_message_delivery
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_message_delivery";
CREATE TABLE "public"."im_message_delivery" (
                                                "id" int8 NOT NULL,
                                                "message_id" int8 NOT NULL,
                                                "user_id" int8 NOT NULL,
                                                "broker_id" varchar(128) COLLATE "pg_catalog"."default" NOT NULL,
                                                "status" int2 NOT NULL DEFAULT 0,
                                                "attempts" int4 NOT NULL DEFAULT 0,
                                                "last_attempt_time" timestamp(3),
                                                "delivered_time" timestamp(3),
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

COMMENT ON COLUMN "public"."im_message_delivery"."id" IS '主键ID（雪花ID）';
COMMENT ON COLUMN "public"."im_message_delivery"."message_id" IS '消息ID（雪花ID，对应私聊/群聊/系统消息分表）';
COMMENT ON COLUMN "public"."im_message_delivery"."user_id" IS '接收用户ID';
COMMENT ON COLUMN "public"."im_message_delivery"."broker_id" IS '投递到的 im-connect 实例ID';
COMMENT ON COLUMN "public"."im_message_delivery"."status" IS '投递状态：0待投递/1已发送/2已送达/3失败';
COMMENT ON COLUMN "public"."im_message_delivery"."attempts" IS '投递尝试次数（单位：次）';
COMMENT ON COLUMN "public"."im_message_delivery"."last_attempt_time" IS '最后一次尝试时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_message_delivery"."delivered_time" IS '客户端确认接收时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_message_delivery"."shard_key" IS '分片键预留';
COMMENT ON COLUMN "public"."im_message_delivery"."creator" IS '创建者';
COMMENT ON COLUMN "public"."im_message_delivery"."create_time" IS '创建时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_message_delivery"."updater" IS '更新者';
COMMENT ON COLUMN "public"."im_message_delivery"."update_time" IS '更新时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_message_delivery"."deleted" IS '是否删除（软删除）';
COMMENT ON COLUMN "public"."im_message_delivery"."deleted_time" IS '删除时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_message_delivery"."deleter" IS '删除人';
COMMENT ON COLUMN "public"."im_message_delivery"."version" IS '版本号（乐观锁）';
COMMENT ON TABLE "public"."im_message_delivery" IS '消息投递状态表（按用户记录投递流程与状态）';

-- ----------------------------
-- Table structure for im_offline_message
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_offline_message";
CREATE TABLE "public"."im_offline_message" (
                                               "id" int8 NOT NULL,
                                               "user_id" int8 NOT NULL,
                                               "message_id" int8 NOT NULL,
                                               "payload" json NOT NULL,
                                               "delivery_status" int2 NOT NULL DEFAULT 0,
                                               "lock_token" varchar(128) COLLATE "pg_catalog"."default",
                                               "locked_until" timestamp(3),
                                               "attempts" int4 NOT NULL DEFAULT 0,
                                               "last_error" text COLLATE "pg_catalog"."default",
                                               "created_time" timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
                                               "expire_time" timestamp(3) NOT NULL,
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

COMMENT ON COLUMN "public"."im_offline_message"."id" IS '主键ID（雪花ID）';
COMMENT ON COLUMN "public"."im_offline_message"."user_id" IS '离线用户ID';
COMMENT ON COLUMN "public"."im_offline_message"."message_id" IS '消息ID（雪花ID，对应私聊/群聊/系统消息分表）';
COMMENT ON COLUMN "public"."im_offline_message"."payload" IS '离线消息负载（JSON，可裁剪为路由+message_id）';
COMMENT ON COLUMN "public"."im_offline_message"."delivery_status" IS '离线消息投递状态：0待投递/1投递中';
COMMENT ON COLUMN "public"."im_offline_message"."lock_token" IS '离线消息 claim 锁令牌';
COMMENT ON COLUMN "public"."im_offline_message"."locked_until" IS 'claim 锁过期时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_offline_message"."attempts" IS '补发尝试次数（单位：次）';
COMMENT ON COLUMN "public"."im_offline_message"."last_error" IS '最近一次补发错误';
COMMENT ON COLUMN "public"."im_offline_message"."created_time" IS '入库时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_offline_message"."expire_time" IS '过期时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_offline_message"."shard_key" IS '分片键预留';
COMMENT ON COLUMN "public"."im_offline_message"."creator" IS '创建者';
COMMENT ON COLUMN "public"."im_offline_message"."create_time" IS '创建时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_offline_message"."updater" IS '更新者';
COMMENT ON COLUMN "public"."im_offline_message"."update_time" IS '更新时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_offline_message"."deleted" IS '是否删除（软删除）';
COMMENT ON COLUMN "public"."im_offline_message"."deleted_time" IS '删除时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_offline_message"."deleter" IS '删除人';
COMMENT ON COLUMN "public"."im_offline_message"."version" IS '版本号（乐观锁）';
COMMENT ON TABLE "public"."im_offline_message" IS '离线消息持久化表';

-- ----------------------------
-- Table structure for im_outbox
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_outbox";
CREATE TABLE "public"."im_outbox" (
                                      "id" int8 NOT NULL,
                                      "message_id" int8 NOT NULL,
                                      "payload" json NOT NULL,
                                      "exchange" varchar(128) COLLATE "pg_catalog"."default" NOT NULL,
                                      "routing_key" varchar(128) COLLATE "pg_catalog"."default" NOT NULL,
                                      "attempts" int4 NOT NULL DEFAULT 0,
                                      "outbox_status" int2 NOT NULL DEFAULT 0,
                                      "last_error" text COLLATE "pg_catalog"."default",
                                      "next_try_time" timestamp(3),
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

COMMENT ON COLUMN "public"."im_outbox"."id" IS '主键ID（雪花ID）';
COMMENT ON COLUMN "public"."im_outbox"."message_id" IS '消息ID（雪花ID，对应私聊/群聊/系统消息分表）';
COMMENT ON COLUMN "public"."im_outbox"."payload" IS '投递负载（JSON）';
COMMENT ON COLUMN "public"."im_outbox"."exchange" IS '目标交换机名称';
COMMENT ON COLUMN "public"."im_outbox"."routing_key" IS '目标路由键/队列名';
COMMENT ON COLUMN "public"."im_outbox"."attempts" IS '累积投递次数（单位：次）';
COMMENT ON COLUMN "public"."im_outbox"."outbox_status" IS '投递状态：0待投递/1已确认/2失败/3死信';
COMMENT ON COLUMN "public"."im_outbox"."last_error" IS '错误信息';
COMMENT ON COLUMN "public"."im_outbox"."next_try_time" IS '下一次重试时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_outbox"."shard_key" IS '分片键预留';
COMMENT ON COLUMN "public"."im_outbox"."creator" IS '创建者';
COMMENT ON COLUMN "public"."im_outbox"."create_time" IS '创建时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_outbox"."updater" IS '更新者';
COMMENT ON COLUMN "public"."im_outbox"."update_time" IS '更新时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_outbox"."deleted" IS '是否删除（软删除）';
COMMENT ON COLUMN "public"."im_outbox"."deleted_time" IS '删除时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_outbox"."deleter" IS '删除人';
COMMENT ON COLUMN "public"."im_outbox"."version" IS '版本号（乐观锁）';
COMMENT ON TABLE "public"."im_outbox" IS 'Outbox 表（持久化要投递到 MQ 的消息，支持重试/幂等/确认回写）';

-- ----------------------------
-- Table structure for im_private_message
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_private_message" CASCADE;
CREATE TABLE "public"."im_private_message" (
    "message_id" int8 NOT NULL,
    "session_id" int8 NOT NULL,
    "from_id" int8 NOT NULL,
    "to_id" int8 NOT NULL,
    "message_content_type" int2 NOT NULL,
    "message" text NOT NULL,
    "message_time" timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "sequence" int8 NOT NULL,
    "message_temp_id" varchar(64) COLLATE "pg_catalog"."default" NOT NULL,
    "reply_to_message_id" int8,
    "extra" text,
    "shard_key" int8 NOT NULL DEFAULT 0,
    "creator" varchar(64) COLLATE "pg_catalog"."default" NOT NULL DEFAULT ''::character varying,
    "create_time" timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "updater" varchar(64) COLLATE "pg_catalog"."default" NOT NULL DEFAULT ''::character varying,
    "update_time" timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "deleted" bool NOT NULL DEFAULT false,
    "deleted_time" timestamp(3),
    "deleter" varchar(64) COLLATE "pg_catalog"."default",
    "version" int4 NOT NULL DEFAULT 0
);

COMMENT ON COLUMN "public"."im_private_message"."message_id" IS '消息ID';
COMMENT ON COLUMN "public"."im_private_message"."session_id" IS '会话ID';
COMMENT ON COLUMN "public"."im_private_message"."from_id" IS '发送者用户ID';
COMMENT ON COLUMN "public"."im_private_message"."to_id" IS '接收者用户ID';
COMMENT ON COLUMN "public"."im_private_message"."message_content_type" IS '消息内容类型：0系统提示/1文本/2Markdown/3富文本/100图片/101动图/110视频/120语音/130贴纸/200文件/201压缩包/202文档/300位置/310名片/320链接预览/421群操作/451编辑/452删除/453撤回';
COMMENT ON COLUMN "public"."im_private_message"."message" IS '消息内容';
COMMENT ON COLUMN "public"."im_private_message"."message_time" IS '发送时间';
COMMENT ON COLUMN "public"."im_private_message"."sequence" IS '会话内递增序列';
COMMENT ON COLUMN "public"."im_private_message"."message_temp_id" IS '客户端请求ID（requestId，历史字段名保留；同发送人内幂等）';
COMMENT ON COLUMN "public"."im_private_message"."reply_to_message_id" IS '引用消息ID';
COMMENT ON COLUMN "public"."im_private_message"."extra" IS '扩展字段';
COMMENT ON COLUMN "public"."im_private_message"."shard_key" IS '分片键预留';
COMMENT ON COLUMN "public"."im_private_message"."creator" IS '创建者';
COMMENT ON COLUMN "public"."im_private_message"."create_time" IS '创建时间';
COMMENT ON COLUMN "public"."im_private_message"."updater" IS '更新者';
COMMENT ON COLUMN "public"."im_private_message"."update_time" IS '更新时间';
COMMENT ON COLUMN "public"."im_private_message"."deleted" IS '是否删除';
COMMENT ON COLUMN "public"."im_private_message"."deleted_time" IS '删除时间';
COMMENT ON COLUMN "public"."im_private_message"."deleter" IS '删除人';
COMMENT ON COLUMN "public"."im_private_message"."version" IS '版本号';
COMMENT ON TABLE "public"."im_private_message" IS '私聊消息表';

-- ----------------------------
-- Table structure for im_group_message
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_group_message" CASCADE;
CREATE TABLE "public"."im_group_message" (
    "message_id" int8 NOT NULL,
    "session_id" int8 NOT NULL,
    "from_id" int8 NOT NULL,
    "group_id" int8 NOT NULL,
    "message_content_type" int2 NOT NULL,
    "message" text NOT NULL,
    "message_time" timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "sequence" int8 NOT NULL,
    "message_temp_id" varchar(64) COLLATE "pg_catalog"."default" NOT NULL,
    "reply_to_message_id" int8,
    "extra" text,
    "shard_key" int8 NOT NULL DEFAULT 0,
    "creator" varchar(64) COLLATE "pg_catalog"."default" NOT NULL DEFAULT ''::character varying,
    "create_time" timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "updater" varchar(64) COLLATE "pg_catalog"."default" NOT NULL DEFAULT ''::character varying,
    "update_time" timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "deleted" bool NOT NULL DEFAULT false,
    "deleted_time" timestamp(3),
    "deleter" varchar(64) COLLATE "pg_catalog"."default",
    "version" int4 NOT NULL DEFAULT 0
);

COMMENT ON COLUMN "public"."im_group_message"."message_id" IS '消息ID';
COMMENT ON COLUMN "public"."im_group_message"."session_id" IS '会话ID';
COMMENT ON COLUMN "public"."im_group_message"."from_id" IS '发送者用户ID';
COMMENT ON COLUMN "public"."im_group_message"."group_id" IS '群组ID';
COMMENT ON COLUMN "public"."im_group_message"."message_content_type" IS '消息内容类型：0系统提示/1文本/2Markdown/3富文本/100图片/101动图/110视频/120语音/130贴纸/200文件/201压缩包/202文档/300位置/310名片/320链接预览/421群操作/451编辑/452删除/453撤回';
COMMENT ON COLUMN "public"."im_group_message"."message" IS '消息内容';
COMMENT ON COLUMN "public"."im_group_message"."message_time" IS '发送时间';
COMMENT ON COLUMN "public"."im_group_message"."sequence" IS '会话内递增序列';
COMMENT ON COLUMN "public"."im_group_message"."message_temp_id" IS '客户端请求ID（requestId，历史字段名保留；同发送人内幂等）';
COMMENT ON COLUMN "public"."im_group_message"."reply_to_message_id" IS '引用消息ID';
COMMENT ON COLUMN "public"."im_group_message"."extra" IS '扩展字段';
COMMENT ON COLUMN "public"."im_group_message"."shard_key" IS '分片键预留';
COMMENT ON COLUMN "public"."im_group_message"."creator" IS '创建者';
COMMENT ON COLUMN "public"."im_group_message"."create_time" IS '创建时间';
COMMENT ON COLUMN "public"."im_group_message"."updater" IS '更新者';
COMMENT ON COLUMN "public"."im_group_message"."update_time" IS '更新时间';
COMMENT ON COLUMN "public"."im_group_message"."deleted" IS '是否删除';
COMMENT ON COLUMN "public"."im_group_message"."deleted_time" IS '删除时间';
COMMENT ON COLUMN "public"."im_group_message"."deleter" IS '删除人';
COMMENT ON COLUMN "public"."im_group_message"."version" IS '版本号';
COMMENT ON TABLE "public"."im_group_message" IS '群聊消息表';

-- ----------------------------
-- Table structure for im_system_message
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_system_message" CASCADE;
CREATE TABLE "public"."im_system_message" (
    "message_id" int8 NOT NULL,
    "to_id" int8 NOT NULL,
    "message_content_type" int2 NOT NULL,
    "message" text NOT NULL,
    "message_time" timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "message_temp_id" varchar(64) COLLATE "pg_catalog"."default",
    "extra" text,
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

COMMENT ON COLUMN "public"."im_system_message"."message_id" IS '消息ID';
COMMENT ON COLUMN "public"."im_system_message"."to_id" IS '接收用户ID';
COMMENT ON COLUMN "public"."im_system_message"."message_content_type" IS '消息内容类型：0系统提示/1文本/2Markdown/3富文本/100图片/101动图/110视频/120语音/130贴纸/200文件/201压缩包/202文档/300位置/310名片/320链接预览/421群操作/451编辑/452删除/453撤回';
COMMENT ON COLUMN "public"."im_system_message"."message" IS '消息内容';
COMMENT ON COLUMN "public"."im_system_message"."message_time" IS '发送时间';
COMMENT ON COLUMN "public"."im_system_message"."message_temp_id" IS '客户端临时消息ID';
COMMENT ON COLUMN "public"."im_system_message"."extra" IS '扩展字段';
COMMENT ON COLUMN "public"."im_system_message"."shard_key" IS '分片键预留';
COMMENT ON COLUMN "public"."im_system_message"."creator" IS '创建者';
COMMENT ON COLUMN "public"."im_system_message"."create_time" IS '创建时间';
COMMENT ON COLUMN "public"."im_system_message"."updater" IS '更新者';
COMMENT ON COLUMN "public"."im_system_message"."update_time" IS '更新时间';
COMMENT ON COLUMN "public"."im_system_message"."deleted" IS '是否删除';
COMMENT ON COLUMN "public"."im_system_message"."deleted_time" IS '删除时间';
COMMENT ON COLUMN "public"."im_system_message"."deleter" IS '删除人';
COMMENT ON COLUMN "public"."im_system_message"."version" IS '版本号';
COMMENT ON TABLE "public"."im_system_message" IS '系统消息表';

-- ----------------------------
-- Uniques structure for table im_private_message
-- ----------------------------
ALTER TABLE "public"."im_private_message" ADD CONSTRAINT "uk_im_private_message_session_seq" UNIQUE ("session_id", "sequence");
COMMENT ON CONSTRAINT "uk_im_private_message_session_seq" ON "public"."im_private_message" IS '会话序列唯一约束';
ALTER TABLE "public"."im_private_message" ADD CONSTRAINT "uk_im_private_message_sender_request" UNIQUE ("from_id", "message_temp_id");
COMMENT ON CONSTRAINT "uk_im_private_message_sender_request" ON "public"."im_private_message" IS '发送请求幂等唯一约束';

-- ----------------------------
-- Primary Key structure for table im_private_message
-- ----------------------------
ALTER TABLE "public"."im_private_message" ADD CONSTRAINT "pk_im_private_message" PRIMARY KEY ("message_id");

-- ----------------------------
-- Indexes structure for table im_private_message
-- ----------------------------
CREATE INDEX "idx_im_private_message_session" ON "public"."im_private_message" USING btree (
    "session_id" "pg_catalog"."int8_ops" ASC NULLS LAST
    );
COMMENT ON INDEX "public"."idx_im_private_message_session" IS '按会话查询私聊消息索引';

-- ----------------------------
-- Uniques structure for table im_group_message
-- ----------------------------
ALTER TABLE "public"."im_group_message" ADD CONSTRAINT "uk_im_group_message_session_seq" UNIQUE ("session_id", "sequence");
COMMENT ON CONSTRAINT "uk_im_group_message_session_seq" ON "public"."im_group_message" IS '会话序列唯一约束';
ALTER TABLE "public"."im_group_message" ADD CONSTRAINT "uk_im_group_message_sender_request" UNIQUE ("from_id", "message_temp_id");
COMMENT ON CONSTRAINT "uk_im_group_message_sender_request" ON "public"."im_group_message" IS '发送请求幂等唯一约束';

-- ----------------------------
-- Primary Key structure for table im_group_message
-- ----------------------------
ALTER TABLE "public"."im_group_message" ADD CONSTRAINT "pk_im_group_message" PRIMARY KEY ("message_id");

-- ----------------------------
-- Indexes structure for table im_group_message
-- ----------------------------
CREATE INDEX "idx_im_group_message_session" ON "public"."im_group_message" USING btree (
    "session_id" "pg_catalog"."int8_ops" ASC NULLS LAST
    );
COMMENT ON INDEX "public"."idx_im_group_message_session" IS '按会话查询群聊消息索引';

-- ----------------------------
-- Primary Key structure for table im_system_message
-- ----------------------------
ALTER TABLE "public"."im_system_message" ADD CONSTRAINT "pk_im_system_message" PRIMARY KEY ("message_id");

-- ----------------------------
-- Indexes structure for table im_message_delivery
-- ----------------------------
CREATE INDEX "idx_im_message_delivery_message_id" ON "public"."im_message_delivery" USING btree (
    "message_id" "pg_catalog"."int8_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_message_delivery_message_id" IS '按消息查询投递索引';
CREATE INDEX "idx_im_message_delivery_status" ON "public"."im_message_delivery" USING btree (
    "status" "pg_catalog"."int2_ops" ASC NULLS LAST,
    "update_time" "pg_catalog"."timestamp_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_message_delivery_status" IS '按状态与更新时间查询索引（重试/巡检）';
CREATE INDEX "idx_im_message_delivery_user_id" ON "public"."im_message_delivery" USING btree (
    "user_id" "pg_catalog"."int8_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_message_delivery_user_id" IS '按用户查询投递索引';

-- ----------------------------
-- Triggers structure for table im_message_delivery
-- ----------------------------
CREATE TRIGGER "trg_im_message_delivery_set_update_time" BEFORE UPDATE ON "public"."im_message_delivery"
    FOR EACH ROW
    EXECUTE PROCEDURE "public"."fn_im_set_update_time"();

-- ----------------------------
-- Uniques structure for table im_message_delivery
-- ----------------------------
ALTER TABLE "public"."im_message_delivery" ADD CONSTRAINT "uk_im_message_delivery_message_user" UNIQUE ("message_id", "user_id");

-- ----------------------------
-- Primary Key structure for table im_message_delivery
-- ----------------------------
ALTER TABLE "public"."im_message_delivery" ADD CONSTRAINT "pk_im_message_delivery" PRIMARY KEY ("id");

-- ----------------------------
-- Indexes structure for table im_offline_message
-- ----------------------------
CREATE INDEX "idx_im_offline_message_expire_time" ON "public"."im_offline_message" USING btree (
    "expire_time" "pg_catalog"."timestamp_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_offline_message_expire_time" IS '离线消息过期清理索引';
CREATE INDEX "idx_im_offline_message_user_created_time" ON "public"."im_offline_message" USING btree (
    "user_id" "pg_catalog"."int8_ops" ASC NULLS LAST,
    "created_time" "pg_catalog"."timestamp_ops" DESC NULLS FIRST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_offline_message_user_created_time" IS '按用户拉取离线消息索引';
CREATE INDEX "idx_im_offline_message_claim" ON "public"."im_offline_message" USING btree (
    "user_id" "pg_catalog"."int8_ops" ASC NULLS LAST,
    "delivery_status" "pg_catalog"."int2_ops" ASC NULLS LAST,
    "locked_until" "pg_catalog"."timestamp_ops" ASC NULLS LAST,
    "created_time" "pg_catalog"."timestamp_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_offline_message_claim" IS '按用户 claim 可补发离线消息索引';

-- ----------------------------
-- Triggers structure for table im_offline_message
-- ----------------------------
CREATE TRIGGER "trg_im_offline_message_set_update_time" BEFORE UPDATE ON "public"."im_offline_message"
    FOR EACH ROW
    EXECUTE PROCEDURE "public"."fn_im_set_update_time"();

-- ----------------------------
-- Primary Key structure for table im_offline_message
-- ----------------------------
ALTER TABLE "public"."im_offline_message" ADD CONSTRAINT "pk_im_offline_message" PRIMARY KEY ("id");

-- ----------------------------
-- Indexes structure for table im_outbox
-- ----------------------------
CREATE INDEX "idx_im_outbox_message_id" ON "public"."im_outbox" USING btree (
    "message_id" "pg_catalog"."int8_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_outbox_message_id" IS '按消息查询 outbox 索引';
CREATE INDEX "idx_im_outbox_status_next_try" ON "public"."im_outbox" USING btree (
    "outbox_status" "pg_catalog"."int2_ops" ASC NULLS LAST,
    "next_try_time" "pg_catalog"."timestamp_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_outbox_status_next_try" IS '按状态与重试时间索引（调度重试）';

-- ----------------------------
-- Triggers structure for table im_outbox
-- ----------------------------
CREATE TRIGGER "trg_im_outbox_set_update_time" BEFORE UPDATE ON "public"."im_outbox"
    FOR EACH ROW
    EXECUTE PROCEDURE "public"."fn_im_set_update_time"();

-- ----------------------------
-- Primary Key structure for table im_outbox
-- ----------------------------
ALTER TABLE "public"."im_outbox" ADD CONSTRAINT "pk_im_outbox" PRIMARY KEY ("id");

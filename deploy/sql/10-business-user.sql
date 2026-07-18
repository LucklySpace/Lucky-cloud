-- ============================================================
-- Lucky Cloud · 业务 · 用户域（账号 / 资料 / 设备 / 认证令牌）
-- 列注释：业务含义[：码值][（单位…）]；默认值/必填见 DDL。
-- ============================================================
-- ============================================================
-- Lucky Cloud · 业务库 Schema（IM 运行时：用户/好友/群/会话/消息/表情/文件/音视频）
-- 列注释格式：业务含义[：码值][（单位…）]；默认值/必填见 DDL 的 DEFAULT/NOT NULL。
-- ============================================================
-- ============================================================
-- Lucky Cloud - Database Schema
-- ============================================================


-- ----------------------------
-- Table structure for im_auth_token
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_auth_token";
CREATE TABLE "public"."im_auth_token" (
                                          "token_id" int8 NOT NULL,
                                          "user_id" int8 NOT NULL,
                                          "device_id" int8,
                                          "client_ip" inet,
                                          "user_agent" varchar(500) COLLATE "pg_catalog"."default",
                                          "access_token_hash" varchar(128) COLLATE "pg_catalog"."default" NOT NULL,
                                          "refresh_token_hash" varchar(128) COLLATE "pg_catalog"."default" NOT NULL,
                                          "token_version" int8 NOT NULL DEFAULT 0,
                                          "token_family_id" varchar(64) COLLATE "pg_catalog"."default",
                                          "sequence_number" int4 NOT NULL DEFAULT 0,
                                          "issued_at" timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
                                          "access_expires_at" timestamp(3) NOT NULL,
                                          "absolute_expires_at" timestamp(3),
                                          "is_used" bool NOT NULL DEFAULT false,
                                          "revoked_at" timestamp(3),
                                          "revoke_reason" varchar(255) COLLATE "pg_catalog"."default",
                                          "grant_type" varchar(50) COLLATE "pg_catalog"."default",
                                          "scope" varchar(255) COLLATE "pg_catalog"."default",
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

COMMENT ON COLUMN "public"."im_auth_token"."token_id" IS '令牌记录ID（雪花ID）';
COMMENT ON COLUMN "public"."im_auth_token"."user_id" IS '用户ID';
COMMENT ON COLUMN "public"."im_auth_token"."device_id" IS '设备ID';
COMMENT ON COLUMN "public"."im_auth_token"."client_ip" IS '客户端IP';
COMMENT ON COLUMN "public"."im_auth_token"."user_agent" IS 'User-Agent';
COMMENT ON COLUMN "public"."im_auth_token"."access_token_hash" IS '访问令牌哈希';
COMMENT ON COLUMN "public"."im_auth_token"."refresh_token_hash" IS '刷新令牌哈希';
COMMENT ON COLUMN "public"."im_auth_token"."token_version" IS '令牌版本';
COMMENT ON COLUMN "public"."im_auth_token"."token_family_id" IS '令牌族ID';
COMMENT ON COLUMN "public"."im_auth_token"."sequence_number" IS '令牌在族中的序号';
COMMENT ON COLUMN "public"."im_auth_token"."issued_at" IS '签发时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_auth_token"."access_expires_at" IS '访问令牌过期时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_auth_token"."absolute_expires_at" IS '绝对过期时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_auth_token"."is_used" IS '刷新令牌是否已使用';
COMMENT ON COLUMN "public"."im_auth_token"."revoked_at" IS '撤销时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_auth_token"."revoke_reason" IS '撤销原因';
COMMENT ON COLUMN "public"."im_auth_token"."grant_type" IS '授权类型';
COMMENT ON COLUMN "public"."im_auth_token"."scope" IS '授权范围';
COMMENT ON COLUMN "public"."im_auth_token"."shard_key" IS '分片键预留';
COMMENT ON COLUMN "public"."im_auth_token"."creator" IS '创建者';
COMMENT ON COLUMN "public"."im_auth_token"."create_time" IS '创建时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_auth_token"."updater" IS '更新者';
COMMENT ON COLUMN "public"."im_auth_token"."update_time" IS '更新时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_auth_token"."deleted" IS '是否删除（软删除）';
COMMENT ON COLUMN "public"."im_auth_token"."deleted_time" IS '删除时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_auth_token"."deleter" IS '删除人';
COMMENT ON COLUMN "public"."im_auth_token"."version" IS '版本号（乐观锁）';
COMMENT ON TABLE "public"."im_auth_token" IS '认证令牌持久化表';

-- ----------------------------
-- Table structure for im_user
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_user";
CREATE TABLE "public"."im_user" (
                                    "user_id" int8 NOT NULL,
                                    "user_name" varchar(64) COLLATE "pg_catalog"."default",
                                    "password" varchar(255) COLLATE "pg_catalog"."default",
                                    "mobile" varchar(32) COLLATE "pg_catalog"."default",
                                    "email" varchar(128) COLLATE "pg_catalog"."default",
                                    "user_status" int2 NOT NULL DEFAULT 1,
                                    "last_login_time" timestamp(3),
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

COMMENT ON COLUMN "public"."im_user"."user_id" IS '用户ID（雪花ID）';
COMMENT ON COLUMN "public"."im_user"."user_name" IS '用户名/账号';
COMMENT ON COLUMN "public"."im_user"."password" IS '密码哈希';
COMMENT ON COLUMN "public"."im_user"."mobile" IS '手机号';
COMMENT ON COLUMN "public"."im_user"."email" IS '邮箱';
COMMENT ON COLUMN "public"."im_user"."user_status" IS '用户状态：0禁用/1正常';
COMMENT ON COLUMN "public"."im_user"."last_login_time" IS '最后登录时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_user"."shard_key" IS '分片键预留';
COMMENT ON COLUMN "public"."im_user"."creator" IS '创建者';
COMMENT ON COLUMN "public"."im_user"."create_time" IS '创建时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_user"."updater" IS '更新者';
COMMENT ON COLUMN "public"."im_user"."update_time" IS '更新时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_user"."deleted" IS '是否删除（软删除）';
COMMENT ON COLUMN "public"."im_user"."deleted_time" IS '删除时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_user"."deleter" IS '删除人';
COMMENT ON COLUMN "public"."im_user"."version" IS '版本号（乐观锁）';
COMMENT ON TABLE "public"."im_user" IS 'IM 用户主表';

-- ----------------------------
-- Table structure for im_user_data
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_user_data";
CREATE TABLE "public"."im_user_data" (
                                         "user_id" int8 NOT NULL,
                                         "nickname" varchar(100) COLLATE "pg_catalog"."default",
                                         "avatar" varchar(1024) COLLATE "pg_catalog"."default",
                                         "gender" int2 NOT NULL DEFAULT 1,
                                         "birthday" date,
                                         "location" varchar(50) COLLATE "pg_catalog"."default",
                                         "self_signature" varchar(255) COLLATE "pg_catalog"."default",
                                         "friend_allow_type" int2 NOT NULL DEFAULT 1,
                                         "is_forbidden" int2 NOT NULL DEFAULT 0,
                                         "disable_add_friend" int2 NOT NULL DEFAULT 0,
                                         "is_silent" int2 NOT NULL DEFAULT 0,
                                         "user_type" int2 NOT NULL DEFAULT 1,
                                         "user_extra" json,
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

COMMENT ON COLUMN "public"."im_user_data"."user_id" IS '用户ID';
COMMENT ON COLUMN "public"."im_user_data"."nickname" IS '昵称';
COMMENT ON COLUMN "public"."im_user_data"."avatar" IS '头像URL';
COMMENT ON COLUMN "public"."im_user_data"."gender" IS '性别：0女/1男';
COMMENT ON COLUMN "public"."im_user_data"."birthday" IS '生日（单位：天）';
COMMENT ON COLUMN "public"."im_user_data"."location" IS '地区/地址';
COMMENT ON COLUMN "public"."im_user_data"."self_signature" IS '个性签名';
COMMENT ON COLUMN "public"."im_user_data"."friend_allow_type" IS '加好友验证类型：1无需验证/2需要验证/3回答问题';
COMMENT ON COLUMN "public"."im_user_data"."is_forbidden" IS '禁用标识：0未禁用/1已禁用';
COMMENT ON COLUMN "public"."im_user_data"."disable_add_friend" IS '管理员禁止被添加好友：0未禁用/1已禁用';
COMMENT ON COLUMN "public"."im_user_data"."is_silent" IS '禁言标识：0未禁言/1已禁言';
COMMENT ON COLUMN "public"."im_user_data"."user_type" IS '用户类型：1普通用户/2客服/3机器人';
COMMENT ON COLUMN "public"."im_user_data"."user_extra" IS '扩展字段（JSON）';
COMMENT ON COLUMN "public"."im_user_data"."shard_key" IS '分片键预留';
COMMENT ON COLUMN "public"."im_user_data"."creator" IS '创建者';
COMMENT ON COLUMN "public"."im_user_data"."create_time" IS '创建时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_user_data"."updater" IS '更新者';
COMMENT ON COLUMN "public"."im_user_data"."update_time" IS '更新时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_user_data"."deleted" IS '是否删除（软删除）';
COMMENT ON COLUMN "public"."im_user_data"."deleted_time" IS '删除时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_user_data"."deleter" IS '删除人';
COMMENT ON COLUMN "public"."im_user_data"."version" IS '版本号（乐观锁）';
COMMENT ON TABLE "public"."im_user_data" IS 'IM 用户资料扩展表';

-- ----------------------------
-- Table structure for im_user_device
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_user_device";
CREATE TABLE "public"."im_user_device" (
                                           "device_id" int8 NOT NULL,
                                           "user_id" int8 NOT NULL,
                                           "device_type" int2 NOT NULL DEFAULT 0,
                                           "device_name" varchar(128) COLLATE "pg_catalog"."default",
                                           "os_name" varchar(64) COLLATE "pg_catalog"."default",
                                           "os_version" varchar(64) COLLATE "pg_catalog"."default",
                                           "app_version" varchar(64) COLLATE "pg_catalog"."default",
                                           "push_token" varchar(255) COLLATE "pg_catalog"."default",
                                           "last_ip" inet,
                                           "last_active_time" timestamp(3),
                                           "status" int2 NOT NULL DEFAULT 1,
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

COMMENT ON COLUMN "public"."im_user_device"."device_id" IS '设备ID（雪花ID）';
COMMENT ON COLUMN "public"."im_user_device"."user_id" IS '用户ID';
COMMENT ON COLUMN "public"."im_user_device"."device_type" IS '设备类型：0未知/1iOS/2Android/3Web/4PC';
COMMENT ON COLUMN "public"."im_user_device"."device_name" IS '设备名称';
COMMENT ON COLUMN "public"."im_user_device"."os_name" IS '操作系统名称';
COMMENT ON COLUMN "public"."im_user_device"."os_version" IS '操作系统版本';
COMMENT ON COLUMN "public"."im_user_device"."app_version" IS 'APP 版本';
COMMENT ON COLUMN "public"."im_user_device"."push_token" IS '推送Token';
COMMENT ON COLUMN "public"."im_user_device"."last_ip" IS '最后活跃IP';
COMMENT ON COLUMN "public"."im_user_device"."last_active_time" IS '最后活跃时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_user_device"."status" IS '设备状态：0禁用/1正常';
COMMENT ON COLUMN "public"."im_user_device"."shard_key" IS '分片键预留';
COMMENT ON COLUMN "public"."im_user_device"."creator" IS '创建者';
COMMENT ON COLUMN "public"."im_user_device"."create_time" IS '创建时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_user_device"."updater" IS '更新者';
COMMENT ON COLUMN "public"."im_user_device"."update_time" IS '更新时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_user_device"."deleted" IS '是否删除（软删除）';
COMMENT ON COLUMN "public"."im_user_device"."deleted_time" IS '删除时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_user_device"."deleter" IS '删除人';
COMMENT ON COLUMN "public"."im_user_device"."version" IS '版本号（乐观锁）';
COMMENT ON TABLE "public"."im_user_device" IS '用户设备表（多端登录/推送/风控）';

-- ----------------------------
-- Indexes structure for table im_auth_token
-- ----------------------------
CREATE INDEX "idx_im_auth_token_access_hash" ON "public"."im_auth_token" USING btree (
    "access_token_hash" COLLATE "pg_catalog"."default" "pg_catalog"."text_ops" ASC NULLS LAST
    );
COMMENT ON INDEX "public"."idx_im_auth_token_access_hash" IS '按访问令牌哈希查询索引';
CREATE INDEX "idx_im_auth_token_family_seq" ON "public"."im_auth_token" USING btree (
    "token_family_id" COLLATE "pg_catalog"."default" "pg_catalog"."text_ops" ASC NULLS LAST,
    "sequence_number" "pg_catalog"."int4_ops" ASC NULLS LAST
    ) WHERE token_family_id IS NOT NULL AND deleted = false;
COMMENT ON INDEX "public"."idx_im_auth_token_family_seq" IS '令牌族与序号索引';
CREATE INDEX "idx_im_auth_token_user_id" ON "public"."im_auth_token" USING btree (
    "user_id" "pg_catalog"."int8_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_auth_token_user_id" IS '按用户查询令牌索引';

-- ----------------------------
-- Triggers structure for table im_auth_token
-- ----------------------------
CREATE TRIGGER "trg_im_auth_token_set_update_time" BEFORE UPDATE ON "public"."im_auth_token"
    FOR EACH ROW
    EXECUTE PROCEDURE "public"."fn_im_set_update_time"();

-- ----------------------------
-- Uniques structure for table im_auth_token
-- ----------------------------
ALTER TABLE "public"."im_auth_token" ADD CONSTRAINT "uk_im_auth_token_refresh_hash" UNIQUE ("refresh_token_hash");
COMMENT ON CONSTRAINT "uk_im_auth_token_refresh_hash" ON "public"."im_auth_token" IS '刷新令牌哈希唯一约束';

-- ----------------------------
-- Primary Key structure for table im_auth_token
-- ----------------------------
ALTER TABLE "public"."im_auth_token" ADD CONSTRAINT "pk_im_auth_token" PRIMARY KEY ("token_id");

-- ----------------------------
-- Indexes structure for table im_user
-- ----------------------------
CREATE INDEX "idx_im_user_mobile" ON "public"."im_user" USING btree (
    "mobile" COLLATE "pg_catalog"."default" "pg_catalog"."text_ops" ASC NULLS LAST
    ) WHERE mobile IS NOT NULL AND deleted = false;
COMMENT ON INDEX "public"."idx_im_user_mobile" IS '手机号查询索引（软删除过滤）';
CREATE UNIQUE INDEX "uq_im_user_user_name" ON "public"."im_user" USING btree (
    "user_name" COLLATE "pg_catalog"."default" "pg_catalog"."text_ops" ASC NULLS LAST
    ) WHERE user_name IS NOT NULL AND deleted = false;
COMMENT ON INDEX "public"."uq_im_user_user_name" IS '用户名唯一索引（软删除可复用）';

-- ----------------------------
-- Triggers structure for table im_user
-- ----------------------------
CREATE TRIGGER "trg_im_user_set_update_time" BEFORE UPDATE ON "public"."im_user"
    FOR EACH ROW
    EXECUTE PROCEDURE "public"."fn_im_set_update_time"();

-- ----------------------------
-- Primary Key structure for table im_user
-- ----------------------------
ALTER TABLE "public"."im_user" ADD CONSTRAINT "pk_im_user" PRIMARY KEY ("user_id");

-- ----------------------------
-- Triggers structure for table im_user_data
-- ----------------------------
CREATE TRIGGER "trg_im_user_data_set_update_time" BEFORE UPDATE ON "public"."im_user_data"
    FOR EACH ROW
    EXECUTE PROCEDURE "public"."fn_im_set_update_time"();

-- ----------------------------
-- Primary Key structure for table im_user_data
-- ----------------------------
ALTER TABLE "public"."im_user_data" ADD CONSTRAINT "pk_im_user_data" PRIMARY KEY ("user_id");

-- ----------------------------
-- Indexes structure for table im_user_device
-- ----------------------------
CREATE INDEX "idx_im_user_device_user_status" ON "public"."im_user_device" USING btree (
    "user_id" "pg_catalog"."int8_ops" ASC NULLS LAST,
    "status" "pg_catalog"."int2_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_user_device_user_status" IS '用户设备按用户与状态查询索引';

-- ----------------------------
-- Triggers structure for table im_user_device
-- ----------------------------
CREATE TRIGGER "trg_im_user_device_set_update_time" BEFORE UPDATE ON "public"."im_user_device"
    FOR EACH ROW
    EXECUTE PROCEDURE "public"."fn_im_set_update_time"();

-- ----------------------------
-- Primary Key structure for table im_user_device
-- ----------------------------
ALTER TABLE "public"."im_user_device" ADD CONSTRAINT "pk_im_user_device" PRIMARY KEY ("device_id");
COMMENT ON CONSTRAINT "fk_im_user_data_user" ON "public"."im_user_data" IS '用户资料归属用户外键';
COMMENT ON CONSTRAINT "fk_im_user_device_user" ON "public"."im_user_device" IS '设备归属用户外键';

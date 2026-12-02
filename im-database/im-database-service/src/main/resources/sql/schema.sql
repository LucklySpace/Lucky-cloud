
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

COMMENT ON COLUMN "public"."im_auth_token"."token_id" IS '业务含义：令牌记录ID（雪花ID）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_auth_token"."user_id" IS '业务含义：用户ID；取值范围：存在于 im_user；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_auth_token"."device_id" IS '业务含义：设备ID；取值范围：存在于 im_user_device 或 NULL；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_auth_token"."client_ip" IS '业务含义：客户端IP；取值范围：IPv4/IPv6；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_auth_token"."user_agent" IS '业务含义：User-Agent；取值范围：长度<=500；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_auth_token"."access_token_hash" IS '业务含义：访问令牌哈希；取值范围：长度=128；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_auth_token"."refresh_token_hash" IS '业务含义：刷新令牌哈希；取值范围：长度=128；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_auth_token"."token_version" IS '业务含义：令牌版本；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_auth_token"."token_family_id" IS '业务含义：令牌族ID；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_auth_token"."sequence_number" IS '业务含义：令牌在族中的序号；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_auth_token"."issued_at" IS '业务含义：签发时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_auth_token"."access_expires_at" IS '业务含义：访问令牌过期时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_auth_token"."absolute_expires_at" IS '业务含义：绝对过期时间；取值范围：合法时间或 NULL；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_auth_token"."is_used" IS '业务含义：刷新令牌是否已使用；取值范围：false未使用/true已使用；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN "public"."im_auth_token"."revoked_at" IS '业务含义：撤销时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_auth_token"."revoke_reason" IS '业务含义：撤销原因；取值范围：长度<=255；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_auth_token"."grant_type" IS '业务含义：授权类型；取值范围：长度<=50；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_auth_token"."scope" IS '业务含义：授权范围；取值范围：长度<=255；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_auth_token"."shard_key" IS '业务含义：分片键预留；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_auth_token"."creator" IS '业务含义：创建者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN "public"."im_auth_token"."create_time" IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_auth_token"."updater" IS '业务含义：更新者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN "public"."im_auth_token"."update_time" IS '业务含义：更新时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_auth_token"."deleted" IS '业务含义：是否删除（软删除）；取值范围：false未删除/true已删除；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN "public"."im_auth_token"."deleted_time" IS '业务含义：删除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_auth_token"."deleter" IS '业务含义：删除人；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_auth_token"."version" IS '业务含义：版本号（乐观锁）；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON TABLE "public"."im_auth_token" IS '业务含义：认证令牌持久化表；取值范围：每个令牌一行；单位：无；必填：是；默认值：无';

-- ----------------------------
-- Records of im_auth_token
-- ----------------------------
BEGIN;
COMMIT;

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

COMMENT ON COLUMN "public"."im_chat"."chat_id" IS '业务含义：会话视图ID（雪花ID）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_chat"."owner_id" IS '业务含义：用户ID；取值范围：存在于 im_user；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_chat"."session_id" IS '业务含义：会话ID；取值范围：存在于 im_session；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_chat"."is_mute" IS '业务含义：是否免打扰；取值范围：0否/1是；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_chat"."is_top" IS '业务含义：是否置顶；取值范围：0否/1是；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_chat"."last_message_id" IS '业务含义：最后消息ID；取值范围：>0 或 NULL；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_chat"."sequence" IS '业务含义：最后消息序列；取值范围：>=0；单位：条；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_chat"."read_seq" IS '业务含义：已读消息序列；取值范围：>=0；单位：条；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_chat"."unread_count" IS '业务含义：未读消息数；取值范围：>=0；单位：条；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_chat"."last_chat_time" IS '业务含义：最近聊天时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_chat"."shard_key" IS '业务含义：分片键预留；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_chat"."creator" IS '业务含义：创建者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN "public"."im_chat"."create_time" IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_chat"."updater" IS '业务含义：更新者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN "public"."im_chat"."update_time" IS '业务含义：更新时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_chat"."deleted" IS '业务含义：是否删除（软删除）；取值范围：false未删除/true已删除；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN "public"."im_chat"."deleted_time" IS '业务含义：删除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_chat"."deleter" IS '业务含义：删除人；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_chat"."version" IS '业务含义：版本号（乐观锁）；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON TABLE "public"."im_chat" IS '业务含义：会话-用户视角表（会话列表/置顶/免打扰/未读数/已读游标）；取值范围：每个用户-会话一行；单位：无；必填：是；默认值：无';

-- ----------------------------
-- Records of im_chat
-- ----------------------------
BEGIN;
COMMIT;

-- ----------------------------
-- Table structure for im_enum_dict
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_enum_dict";
CREATE TABLE "public"."im_enum_dict" (
                                         "dict_id" int8 NOT NULL,
                                         "dict_code" varchar(64) COLLATE "pg_catalog"."default" NOT NULL,
                                         "dict_name" varchar(128) COLLATE "pg_catalog"."default" NOT NULL,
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

COMMENT ON COLUMN "public"."im_enum_dict"."dict_id" IS '业务含义：字典ID（雪花ID）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_enum_dict"."dict_code" IS '业务含义：字典编码（如 friend_relation_status）；取值范围：长度<=64，唯一；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_enum_dict"."dict_name" IS '业务含义：字典名称；取值范围：长度<=128；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_enum_dict"."status" IS '业务含义：字典状态；取值范围：0禁用/1启用；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN "public"."im_enum_dict"."description" IS '业务含义：字典描述；取值范围：长度<=255；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_enum_dict"."shard_key" IS '业务含义：分片键预留（用于分库分表路由）；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_enum_dict"."creator" IS '业务含义：创建者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN "public"."im_enum_dict"."create_time" IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_enum_dict"."updater" IS '业务含义：更新者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN "public"."im_enum_dict"."update_time" IS '业务含义：更新时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_enum_dict"."deleted" IS '业务含义：是否删除（软删除）；取值范围：false未删除/true已删除；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN "public"."im_enum_dict"."deleted_time" IS '业务含义：删除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_enum_dict"."deleter" IS '业务含义：删除人；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_enum_dict"."version" IS '业务含义：版本号（乐观锁）；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON TABLE "public"."im_enum_dict" IS '业务含义：枚举字典表（为 tinyint/smallint 枚举提供统一字典）；取值范围：一类枚举一行；单位：无；必填：是；默认值：无';

-- ----------------------------
-- Records of im_enum_dict
-- ----------------------------
BEGIN;
COMMIT;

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

COMMENT ON COLUMN "public"."im_enum_dict_item"."item_id" IS '业务含义：字典项ID（雪花ID）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_enum_dict_item"."dict_id" IS '业务含义：字典ID；取值范围：存在于 im_enum_dict；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_enum_dict_item"."item_value" IS '业务含义：枚举数值；取值范围：smallint；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_enum_dict_item"."item_code" IS '业务含义：枚举编码；取值范围：长度<=64；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_enum_dict_item"."item_name" IS '业务含义：枚举名称（中文）；取值范围：长度<=128；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_enum_dict_item"."sort" IS '业务含义：排序值；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_enum_dict_item"."status" IS '业务含义：字典项状态；取值范围：0禁用/1启用；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN "public"."im_enum_dict_item"."description" IS '业务含义：字典项描述；取值范围：长度<=255；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_enum_dict_item"."shard_key" IS '业务含义：分片键预留；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_enum_dict_item"."creator" IS '业务含义：创建者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN "public"."im_enum_dict_item"."create_time" IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_enum_dict_item"."updater" IS '业务含义：更新者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN "public"."im_enum_dict_item"."update_time" IS '业务含义：更新时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_enum_dict_item"."deleted" IS '业务含义：是否删除（软删除）；取值范围：false未删除/true已删除；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN "public"."im_enum_dict_item"."deleted_time" IS '业务含义：删除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_enum_dict_item"."deleter" IS '业务含义：删除人；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_enum_dict_item"."version" IS '业务含义：版本号（乐观锁）；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON TABLE "public"."im_enum_dict_item" IS '业务含义：枚举字典项表；取值范围：每个枚举值一行；单位：无；必填：是；默认值：无';

-- ----------------------------
-- Records of im_enum_dict_item
-- ----------------------------
BEGIN;
COMMIT;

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

COMMENT ON COLUMN "public"."im_friend_apply"."id" IS '业务含义：主键ID（雪花ID）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_friend_apply"."apply_id" IS '业务含义：申请单号（全局唯一，雪花ID）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_friend_apply"."user_id" IS '业务含义：申请人ID；取值范围：存在于 im_user；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_friend_apply"."target_id" IS '业务含义：被申请人ID；取值范围：存在于 im_user；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_friend_apply"."apply_reason" IS '业务含义：申请理由；取值范围：长度<=255；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_friend_apply"."apply_source" IS '业务含义：申请来源；取值范围：1搜索添加/2手机号/3群聊/4名片/5二维码；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_friend_apply"."apply_source_id" IS '业务含义：来源ID；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_friend_apply"."verify_type" IS '业务含义：验证类型；取值范围：1需要验证/2无需验证/3回答问题；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN "public"."im_friend_apply"."verify_question" IS '业务含义：验证问题；取值范围：长度<=255；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_friend_apply"."verify_answer" IS '业务含义：验证答案；取值范围：长度<=255；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_friend_apply"."apply_status" IS '业务含义：状态；取值范围：0待处理/1已同意/2已拒绝/3已过期/4已撤销；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_friend_apply"."handle_time" IS '业务含义：处理时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_friend_apply"."handle_id" IS '业务含义：处理人ID；取值范围：存在于 im_user 或 NULL；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_friend_apply"."handle_remark" IS '业务含义：处理备注；取值范围：长度<=255；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_friend_apply"."expire_time" IS '业务含义：过期时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_friend_apply"."shard_key" IS '业务含义：分片键预留；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_friend_apply"."creator" IS '业务含义：创建者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN "public"."im_friend_apply"."create_time" IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_friend_apply"."updater" IS '业务含义：更新者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN "public"."im_friend_apply"."update_time" IS '业务含义：更新时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_friend_apply"."deleted" IS '业务含义：是否删除（软删除）；取值范围：false未删除/true已删除；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN "public"."im_friend_apply"."deleted_time" IS '业务含义：删除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_friend_apply"."deleter" IS '业务含义：删除人；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_friend_apply"."version" IS '业务含义：版本号（乐观锁）；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON TABLE "public"."im_friend_apply" IS '业务含义：好友申请表；取值范围：每次加好友申请一行；单位：无；必填：是；默认值：无';

-- ----------------------------
-- Records of im_friend_apply
-- ----------------------------
BEGIN;
COMMIT;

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

COMMENT ON COLUMN "public"."im_friend_blacklist"."id" IS '业务含义：主键ID（雪花ID）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_friend_blacklist"."user_id" IS '业务含义：拉黑人ID；取值范围：存在于 im_user；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_friend_blacklist"."target_id" IS '业务含义：被拉黑人ID；取值范围：存在于 im_user；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_friend_blacklist"."black_reason" IS '业务含义：拉黑原因；取值范围：长度<=255；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_friend_blacklist"."black_source" IS '业务含义：来源；取值范围：1手动/2系统风控/3投诉触发；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_friend_blacklist"."black_until" IS '业务含义：拉黑截止时间（NULL 表示永久）；取值范围：合法时间或 NULL；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_friend_blacklist"."shard_key" IS '业务含义：分片键预留；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_friend_blacklist"."creator" IS '业务含义：创建者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN "public"."im_friend_blacklist"."create_time" IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_friend_blacklist"."updater" IS '业务含义：更新者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN "public"."im_friend_blacklist"."update_time" IS '业务含义：更新时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_friend_blacklist"."deleted" IS '业务含义：是否删除（软删除）；取值范围：false未删除/true已删除；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN "public"."im_friend_blacklist"."deleted_time" IS '业务含义：删除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_friend_blacklist"."deleter" IS '业务含义：删除人；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_friend_blacklist"."version" IS '业务含义：版本号（乐观锁）；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON TABLE "public"."im_friend_blacklist" IS '业务含义：好友黑名单表；取值范围：一条记录表示 user_id 拉黑 target_id；单位：无；必填：是；默认值：无';

-- ----------------------------
-- Records of im_friend_blacklist
-- ----------------------------
BEGIN;
COMMIT;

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

COMMENT ON COLUMN "public"."im_friend_relation"."id" IS '业务含义：主键ID（雪花ID）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_friend_relation"."user_id" IS '业务含义：当前用户ID；取值范围：存在于 im_user；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_friend_relation"."friend_id" IS '业务含义：好友用户ID；取值范围：存在于 im_user；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_friend_relation"."relation_status" IS '业务含义：关系状态；取值范围：1正常好友/2已删除/3已拉黑/4已屏蔽；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN "public"."im_friend_relation"."source_type" IS '业务含义：来源类型；取值范围：1搜索添加/2手机号/3群聊/4名片/5二维码/6系统推荐；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_friend_relation"."source_id" IS '业务含义：来源ID（如群ID/名片ID/推荐ID等）；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_friend_relation"."friend_since_time" IS '业务含义：成为好友时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_friend_relation"."last_chat_time" IS '业务含义：最近聊天时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_friend_relation"."last_read_sequence" IS '业务含义：该好友会话已读消息序号；取值范围：>=0；单位：条；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_friend_relation"."shard_key" IS '业务含义：分片键预留；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_friend_relation"."creator" IS '业务含义：创建者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN "public"."im_friend_relation"."create_time" IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_friend_relation"."updater" IS '业务含义：更新者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN "public"."im_friend_relation"."update_time" IS '业务含义：更新时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_friend_relation"."deleted" IS '业务含义：是否删除（软删除）；取值范围：false未删除/true已删除；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN "public"."im_friend_relation"."deleted_time" IS '业务含义：删除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_friend_relation"."deleter" IS '业务含义：删除人；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_friend_relation"."version" IS '业务含义：版本号（乐观锁）；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON TABLE "public"."im_friend_relation" IS '业务含义：好友关系主表；取值范围：一条记录表示 user_id 视角下的 friend_id；单位：无；必填：是；默认值：无';

-- ----------------------------
-- Records of im_friend_relation
-- ----------------------------
BEGIN;
COMMIT;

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

COMMENT ON COLUMN "public"."im_friend_relation_ext"."id" IS '业务含义：主键ID（雪花ID）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_friend_relation_ext"."user_id" IS '业务含义：当前用户ID；取值范围：存在于 im_user；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_friend_relation_ext"."friend_id" IS '业务含义：好友用户ID；取值范围：存在于 im_user；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_friend_relation_ext"."remark_name" IS '业务含义：好友备注名；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_friend_relation_ext"."remark_mobile" IS '业务含义：备注手机号；取值范围：长度<=32；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_friend_relation_ext"."remark_description" IS '业务含义：备注说明；取值范围：长度<=255；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_friend_relation_ext"."friend_group_id" IS '业务含义：好友分组ID；取值范围：>0 或 NULL；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_friend_relation_ext"."friend_group_name" IS '业务含义：好友分组名称；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_friend_relation_ext"."is_star" IS '业务含义：特别关心；取值范围：0否/1是；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_friend_relation_ext"."is_disturb" IS '业务含义：消息免打扰；取值范围：0否/1是；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_friend_relation_ext"."is_top" IS '业务含义：置顶；取值范围：0否/1是；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_friend_relation_ext"."is_hidden" IS '业务含义：是否隐藏；取值范围：0否/1是；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_friend_relation_ext"."label_ids" IS '业务含义：标签ID集合；取值范围：长度<=255；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_friend_relation_ext"."extension_json" IS '业务含义：扩展信息JSON；取值范围：json；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_friend_relation_ext"."shard_key" IS '业务含义：分片键预留；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_friend_relation_ext"."creator" IS '业务含义：创建者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN "public"."im_friend_relation_ext"."create_time" IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_friend_relation_ext"."updater" IS '业务含义：更新者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN "public"."im_friend_relation_ext"."update_time" IS '业务含义：更新时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_friend_relation_ext"."deleted" IS '业务含义：是否删除（软删除）；取值范围：false未删除/true已删除；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN "public"."im_friend_relation_ext"."deleted_time" IS '业务含义：删除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_friend_relation_ext"."deleter" IS '业务含义：删除人；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_friend_relation_ext"."version" IS '业务含义：版本号（乐观锁）；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON TABLE "public"."im_friend_relation_ext" IS '业务含义：好友关系扩展表；取值范围：一条记录对应一条好友关系；单位：无；必填：是；默认值：无';

-- ----------------------------
-- Records of im_friend_relation_ext
-- ----------------------------
BEGIN;
COMMIT;

-- ----------------------------
-- Table structure for im_group_apply
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_group_apply";
CREATE TABLE "public"."im_group_apply" (
                                           "id" int8 NOT NULL,
                                           "apply_id" int8 NOT NULL,
                                           "group_id" int8 NOT NULL,
                                           "apply_user_id" int8 NOT NULL,
                                           "apply_reason" varchar(500) COLLATE "pg_catalog"."default",
                                           "invite_status" int2 NOT NULL DEFAULT 0,
                                           "operator_id" int8,
                                           "handle_time" timestamp(3),
                                           "handle_remark" varchar(500) COLLATE "pg_catalog"."default",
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

COMMENT ON COLUMN "public"."im_group_apply"."id" IS '业务含义：主键ID（雪花ID）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_group_apply"."apply_id" IS '业务含义：申请单号（雪花ID）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_group_apply"."group_id" IS '业务含义：群ID；取值范围：存在于 im_group_base；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_group_apply"."apply_user_id" IS '业务含义：申请人ID；取值范围：存在于 im_user；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_group_apply"."apply_reason" IS '业务含义：申请理由；取值范围：长度<=500；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_apply"."invite_status" IS '业务含义：状态；取值范围：0待处理/1已同意/2已拒绝/3已过期/4已撤销；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_group_apply"."operator_id" IS '业务含义：处理人ID；取值范围：存在于 im_user 或 NULL；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_apply"."handle_time" IS '业务含义：处理时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_apply"."handle_remark" IS '业务含义：处理备注；取值范围：长度<=500；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_apply"."expire_time" IS '业务含义：过期时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_apply"."shard_key" IS '业务含义：分片键预留；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_group_apply"."creator" IS '业务含义：创建者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN "public"."im_group_apply"."create_time" IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_group_apply"."updater" IS '业务含义：更新者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN "public"."im_group_apply"."update_time" IS '业务含义：更新时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_group_apply"."deleted" IS '业务含义：是否删除（软删除）；取值范围：false未删除/true已删除；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN "public"."im_group_apply"."deleted_time" IS '业务含义：删除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_apply"."deleter" IS '业务含义：删除人；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_apply"."version" IS '业务含义：版本号（乐观锁）；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON TABLE "public"."im_group_apply" IS '业务含义：群申请记录表；取值范围：每次入群申请一行；单位：无；必填：是；默认值：无';

-- ----------------------------
-- Records of im_group_apply
-- ----------------------------
BEGIN;
COMMIT;

-- ----------------------------
-- Table structure for im_group_base
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_group_base";
CREATE TABLE "public"."im_group_base" (
                                          "group_id" int8 NOT NULL,
                                          "group_type" int2 NOT NULL DEFAULT 1,
                                          "group_status" int2 NOT NULL DEFAULT 1,
                                          "group_name" varchar(64) COLLATE "pg_catalog"."default" NOT NULL,
                                          "group_avatar" varchar(255) COLLATE "pg_catalog"."default",
                                          "owner_id" int8 NOT NULL,
                                          "max_member_count" int4 NOT NULL DEFAULT 500,
                                          "member_count" int4 NOT NULL DEFAULT 0,
                                          "last_message_time" timestamp(3),
                                          "last_message_id" int8,
                                          "notice_version" int8 NOT NULL DEFAULT 0,
                                          "group_remark" varchar(500) COLLATE "pg_catalog"."default",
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

COMMENT ON COLUMN "public"."im_group_base"."group_id" IS '业务含义：群ID（雪花ID）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_group_base"."group_type" IS '业务含义：群类型；取值范围：1群聊/2聊天室/3频道；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN "public"."im_group_base"."group_status" IS '业务含义：群状态；取值范围：-1已删除/0已封禁/1正常/2已合并；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN "public"."im_group_base"."group_name" IS '业务含义：群名称；取值范围：长度<=64；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_group_base"."group_avatar" IS '业务含义：群头像URL；取值范围：长度<=255；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_base"."owner_id" IS '业务含义：群主用户ID；取值范围：存在于 im_user；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_group_base"."max_member_count" IS '业务含义：最大成员数；取值范围：>=1；单位：人；必填：是；默认值：500';
COMMENT ON COLUMN "public"."im_group_base"."member_count" IS '业务含义：当前成员数；取值范围：>=0；单位：人；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_group_base"."last_message_time" IS '业务含义：最后消息时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_base"."last_message_id" IS '业务含义：最后消息ID；取值范围：>0 或 NULL；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_base"."notice_version" IS '业务含义：公告版本号；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_group_base"."group_remark" IS '业务含义：群备注；取值范围：长度<=500；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_base"."shard_key" IS '业务含义：分片键预留；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_group_base"."creator" IS '业务含义：创建者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN "public"."im_group_base"."create_time" IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_group_base"."updater" IS '业务含义：更新者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN "public"."im_group_base"."update_time" IS '业务含义：更新时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_group_base"."deleted" IS '业务含义：是否删除（软删除）；取值范围：false未删除/true已删除；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN "public"."im_group_base"."deleted_time" IS '业务含义：删除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_base"."deleter" IS '业务含义：删除人；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_base"."version" IS '业务含义：版本号（乐观锁）；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON TABLE "public"."im_group_base" IS '业务含义：群组基础表；取值范围：每个群一行；单位：无；必填：是；默认值：无';

-- ----------------------------
-- Records of im_group_base
-- ----------------------------
BEGIN;
COMMIT;

-- ----------------------------
-- Table structure for im_group_ext
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_group_ext";
CREATE TABLE "public"."im_group_ext" (
                                         "group_id" int8 NOT NULL,
                                         "allow_mute" int2 NOT NULL DEFAULT 1,
                                         "allow_image" int2 NOT NULL DEFAULT 1,
                                         "allow_voice" int2 NOT NULL DEFAULT 1,
                                         "join_type" int2 NOT NULL DEFAULT 1,
                                         "invite_type" int2 NOT NULL DEFAULT 1,
                                         "search_type" int2 NOT NULL DEFAULT 1,
                                         "allow_at_all" int2 NOT NULL DEFAULT 0,
                                         "allow_recall" int2 NOT NULL DEFAULT 1,
                                         "recall_timeout_sec" int4 NOT NULL DEFAULT 120,
                                         "is_mute_all" int2 NOT NULL DEFAULT 0,
                                         "mute_all_until" timestamp(3),
                                         "max_statement" int4 NOT NULL DEFAULT 0,
                                         "allow_image_level" varchar(255) COLLATE "pg_catalog"."default",
                                         "allow_voice_level" varchar(255) COLLATE "pg_catalog"."default",
                                         "allow_mute_level" varchar(255) COLLATE "pg_catalog"."default",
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

COMMENT ON COLUMN "public"."im_group_ext"."group_id" IS '业务含义：群ID；取值范围：存在于 im_group_base；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_group_ext"."allow_mute" IS '业务含义：是否允许发言；取值范围：0否/1是；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN "public"."im_group_ext"."allow_image" IS '业务含义：是否允许发图片；取值范围：0否/1是；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN "public"."im_group_ext"."allow_voice" IS '业务含义：是否允许发语音；取值范围：0否/1是；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN "public"."im_group_ext"."join_type" IS '业务含义：入群方式；取值范围：1自由加入/2审核加入/3邀请加入；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN "public"."im_group_ext"."invite_type" IS '业务含义：邀请方式；取值范围：1群主/管理员可邀请/2所有成员可邀请；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN "public"."im_group_ext"."search_type" IS '业务含义：搜索权限；取值范围：0不可搜索/1可搜索；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN "public"."im_group_ext"."allow_at_all" IS '业务含义：是否允许@全体成员；取值范围：0否/1是；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_group_ext"."allow_recall" IS '业务含义：是否允许撤回消息；取值范围：0否/1是；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN "public"."im_group_ext"."recall_timeout_sec" IS '业务含义：撤回时间窗口；取值范围：>=0；单位：秒；必填：是；默认值：120';
COMMENT ON COLUMN "public"."im_group_ext"."is_mute_all" IS '业务含义：是否全员禁言；取值范围：0否/1是；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_group_ext"."mute_all_until" IS '业务含义：全员禁言截止时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_ext"."max_statement" IS '业务含义：最大发言限制；取值范围：>=0；单位：条；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_group_ext"."allow_image_level" IS '业务含义：允许发图等级；取值范围：长度<=255；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_ext"."allow_voice_level" IS '业务含义：允许发语音等级；取值范围：长度<=255；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_ext"."allow_mute_level" IS '业务含义：允许发言等级；取值范围：长度<=255；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_ext"."shard_key" IS '业务含义：分片键预留；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_group_ext"."creator" IS '业务含义：创建者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN "public"."im_group_ext"."create_time" IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_group_ext"."updater" IS '业务含义：更新者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN "public"."im_group_ext"."update_time" IS '业务含义：更新时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_group_ext"."deleted" IS '业务含义：是否删除（软删除）；取值范围：false未删除/true已删除；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN "public"."im_group_ext"."deleted_time" IS '业务含义：删除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_ext"."deleter" IS '业务含义：删除人；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_ext"."version" IS '业务含义：版本号（乐观锁）；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON TABLE "public"."im_group_ext" IS '业务含义：群组扩展配置表；取值范围：与群一对一；单位：无；必填：是；默认值：无';

-- ----------------------------
-- Records of im_group_ext
-- ----------------------------
BEGIN;
COMMIT;

-- ----------------------------
-- Table structure for im_group_forbid
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_group_forbid";
CREATE TABLE "public"."im_group_forbid" (
                                            "id" int8 NOT NULL,
                                            "group_id" int8 NOT NULL,
                                            "forbid_status" int2 NOT NULL DEFAULT 1,
                                            "forbid_id" int8,
                                            "forbid_time" timestamp(3),
                                            "forbid_cause" varchar(500) COLLATE "pg_catalog"."default",
                                            "lift_id" int8,
                                            "lift_time" timestamp(3),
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

COMMENT ON COLUMN "public"."im_group_forbid"."id" IS '业务含义：主键ID（雪花ID）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_group_forbid"."group_id" IS '业务含义：群ID；取值范围：存在于 im_group_base；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_group_forbid"."forbid_status" IS '业务含义：封禁状态；取值范围：1封禁中/0已解除；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN "public"."im_group_forbid"."forbid_id" IS '业务含义：操作人ID；取值范围：存在于 im_user 或 NULL；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_forbid"."forbid_time" IS '业务含义：封禁时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_forbid"."forbid_cause" IS '业务含义：封禁原因；取值范围：长度<=500；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_forbid"."lift_id" IS '业务含义：解封人ID；取值范围：存在于 im_user 或 NULL；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_forbid"."lift_time" IS '业务含义：解封时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_forbid"."shard_key" IS '业务含义：分片键预留；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_group_forbid"."creator" IS '业务含义：创建者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN "public"."im_group_forbid"."create_time" IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_group_forbid"."updater" IS '业务含义：更新者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN "public"."im_group_forbid"."update_time" IS '业务含义：更新时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_group_forbid"."deleted" IS '业务含义：是否删除（软删除）；取值范围：false未删除/true已删除；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN "public"."im_group_forbid"."deleted_time" IS '业务含义：删除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_forbid"."deleter" IS '业务含义：删除人；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_forbid"."version" IS '业务含义：版本号（乐观锁）；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON TABLE "public"."im_group_forbid" IS '业务含义：群封禁表；取值范围：每次封禁/解禁记录一行；单位：无；必填：是；默认值：无';

-- ----------------------------
-- Records of im_group_forbid
-- ----------------------------
BEGIN;
COMMIT;

-- ----------------------------
-- Table structure for im_group_member
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_group_member";
CREATE TABLE "public"."im_group_member" (
                                            "id" int8 NOT NULL,
                                            "group_id" int8 NOT NULL,
                                            "user_id" int8 NOT NULL,
                                            "member_status" int2 NOT NULL DEFAULT 1,
                                            "group_role" int2 NOT NULL DEFAULT 0,
                                            "is_virtual" int2 NOT NULL DEFAULT 1,
                                            "nickname_ingroup" varchar(64) COLLATE "pg_catalog"."default",
                                            "member_profile" varchar(255) COLLATE "pg_catalog"."default",
                                            "logo_icon" varchar(255) COLLATE "pg_catalog"."default",
                                            "logo_color" varchar(32) COLLATE "pg_catalog"."default",
                                                   "remark" varchar(255) COLLATE "pg_catalog"."default",
                                            "join_time" timestamp(3),
                                            "exit_time" timestamp(3),
                                            "inviter_user_id" int8,
                                            "became_owner_time" timestamp(3),
                                            "last_speak_time" timestamp(3),
                                            "msg_time_start" timestamp(3),
                                            "join_source" varchar(255) COLLATE "pg_catalog"."default",
                                            "member_sort" int8 NOT NULL DEFAULT 0,
                                            "group_notice_top" int2 NOT NULL DEFAULT 0,
                                            "is_allow_mute" int2 NOT NULL DEFAULT 1,
                                            "is_allow_image" int2 NOT NULL DEFAULT 1,
                                            "is_allow_voice" int2 NOT NULL DEFAULT 1,
                                            "max_statement" int4 NOT NULL DEFAULT 2000,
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

COMMENT ON COLUMN "public"."im_group_member"."id" IS '业务含义：主键ID（雪花ID）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_group_member"."group_id" IS '业务含义：群ID；取值范围：存在于 im_group_base；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_group_member"."user_id" IS '业务含义：成员用户ID；取值范围：存在于 im_user；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_group_member"."member_status" IS '业务含义：成员状态；取值范围：1正常/2已退出/3已踢出/4后台移除/5已封禁；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN "public"."im_group_member"."group_role" IS '业务含义：群角色；取值范围：0普通成员/1群主/2群管理员；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_group_member"."is_virtual" IS '业务含义：是否虚拟成员；取值范围：1真实/0虚拟；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN "public"."im_group_member"."nickname_ingroup" IS '业务含义：群内昵称；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_member"."member_profile" IS '业务含义：群成员头像URL；取值范围：长度<=255；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_member"."logo_icon" IS '业务含义：群成员标识图标；取值范围：长度<=255；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_member"."logo_color" IS '业务含义：群成员标识颜色；取值范围：长度<=32；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_member"."remark" IS '业务含义：群内备注；取值范围：长度<=255；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_member"."join_time" IS '业务含义：入群时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_member"."exit_time" IS '业务含义：退群/移除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_member"."inviter_user_id" IS '业务含义：邀请人ID；取值范围：存在于 im_user 或 NULL；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_member"."became_owner_time" IS '业务含义：成为群主时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_member"."last_speak_time" IS '业务含义：最后发言时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_member"."msg_time_start" IS '业务含义：消息接收起始时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_member"."join_source" IS '业务含义：进群来源；取值范围：长度<=255；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_member"."member_sort" IS '业务含义：成员排序值；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_group_member"."group_notice_top" IS '业务含义：是否群公告置顶；取值范围：0否/1是；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_group_member"."is_allow_mute" IS '业务含义：是否允许发言；取值范围：0否/1是；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN "public"."im_group_member"."is_allow_image" IS '业务含义：是否允许发图；取值范围：0否/1是；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN "public"."im_group_member"."is_allow_voice" IS '业务含义：是否允许发语音；取值范围：0否/1是；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN "public"."im_group_member"."max_statement" IS '业务含义：最大发言限制；取值范围：>=0；单位：条；必填：是；默认值：2000';
COMMENT ON COLUMN "public"."im_group_member"."shard_key" IS '业务含义：分片键预留；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_group_member"."creator" IS '业务含义：创建者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN "public"."im_group_member"."create_time" IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_group_member"."updater" IS '业务含义：更新者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN "public"."im_group_member"."update_time" IS '业务含义：更新时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_group_member"."deleted" IS '业务含义：是否删除（软删除）；取值范围：false未删除/true已删除；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN "public"."im_group_member"."deleted_time" IS '业务含义：删除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_member"."deleter" IS '业务含义：删除人；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_member"."version" IS '业务含义：版本号（乐观锁）；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON TABLE "public"."im_group_member" IS '业务含义：群成员表；取值范围：每个成员一行；单位：无；必填：是；默认值：无';

-- ----------------------------
-- Records of im_group_member
-- ----------------------------
BEGIN;
COMMIT;

-- ----------------------------
-- Table structure for im_group_member_log
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_group_member_log";
CREATE TABLE "public"."im_group_member_log" (
                                                "id" int8 NOT NULL,
                                                "group_id" int8 NOT NULL,
                                                "user_id" int8 NOT NULL,
                                                "change_type" int2 NOT NULL,
                                                "change_reason" varchar(500) COLLATE "pg_catalog"."default",
                                                "operator_id" int8,
                                                "create_snapshot" json,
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

COMMENT ON COLUMN "public"."im_group_member_log"."id" IS '业务含义：主键ID（雪花ID）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_group_member_log"."group_id" IS '业务含义：群ID；取值范围：存在于 im_group_base；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_group_member_log"."user_id" IS '业务含义：成员用户ID；取值范围：存在于 im_user；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_group_member_log"."change_type" IS '业务含义：变动类型；取值范围：1加入/2主动退出/3管理员踢出/4后台移除/5转让群主/6禁言/7解禁/8修改资料；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_group_member_log"."change_reason" IS '业务含义：变动原因/备注；取值范围：长度<=500；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_member_log"."operator_id" IS '业务含义：操作人ID；取值范围：存在于 im_user 或 NULL；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_member_log"."create_snapshot" IS '业务含义：变更快照（JSON，记录关键字段以便审计回溯）；取值范围：json；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_member_log"."shard_key" IS '业务含义：分片键预留；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_group_member_log"."creator" IS '业务含义：创建者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN "public"."im_group_member_log"."create_time" IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_group_member_log"."updater" IS '业务含义：更新者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN "public"."im_group_member_log"."update_time" IS '业务含义：更新时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_group_member_log"."deleted" IS '业务含义：是否删除（软删除）；取值范围：false未删除/true已删除；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN "public"."im_group_member_log"."deleted_time" IS '业务含义：删除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_member_log"."deleter" IS '业务含义：删除人；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_member_log"."version" IS '业务含义：版本号（乐观锁）；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON TABLE "public"."im_group_member_log" IS '业务含义：群成员变更日志表；取值范围：记录成员加入/退出/踢出/禁言等变更；单位：无；必填：是；默认值：无';

-- ----------------------------
-- Records of im_group_member_log
-- ----------------------------
BEGIN;
COMMIT;

-- ----------------------------
-- Table structure for im_group_member_policy
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_group_member_policy";
CREATE TABLE "public"."im_group_member_policy" (
                                                   "id" int8 NOT NULL,
                                                   "group_id" int8 NOT NULL,
                                                   "user_id" int8 NOT NULL,
                                                   "allow_mute" int2,
                                                   "allow_image" int2,
                                                   "allow_voice" int2,
                                                   "mute_until" timestamp(3),
                                                   "speak_level" int4,
                                                   "allow_at_all" int2,
                                                   "allow_invite" int2,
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

COMMENT ON COLUMN "public"."im_group_member_policy"."id" IS '业务含义：主键ID（雪花ID）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_group_member_policy"."group_id" IS '业务含义：群ID；取值范围：存在于 im_group_base；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_group_member_policy"."user_id" IS '业务含义：用户ID；取值范围：存在于 im_user；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_group_member_policy"."allow_mute" IS '业务含义：是否允许发言（NULL 继承群）；取值范围：0否/1是/NULL；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_member_policy"."allow_image" IS '业务含义：是否允许发图（NULL 继承群）；取值范围：0否/1是/NULL；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_member_policy"."allow_voice" IS '业务含义：是否允许发语音（NULL 继承群）；取值范围：0否/1是/NULL；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_member_policy"."mute_until" IS '业务含义：禁言截止时间；取值范围：合法时间或 NULL；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_member_policy"."speak_level" IS '业务含义：发言等级；取值范围：>=0 或 NULL；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_member_policy"."allow_at_all" IS '业务含义：是否允许@全体（NULL 继承群）；取值范围：0否/1是/NULL；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_member_policy"."allow_invite" IS '业务含义：是否允许邀请他人（NULL 继承群）；取值范围：0否/1是/NULL；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_member_policy"."shard_key" IS '业务含义：分片键预留；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_group_member_policy"."creator" IS '业务含义：创建者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN "public"."im_group_member_policy"."create_time" IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_group_member_policy"."updater" IS '业务含义：更新者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN "public"."im_group_member_policy"."update_time" IS '业务含义：更新时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_group_member_policy"."deleted" IS '业务含义：是否删除（软删除）；取值范围：false未删除/true已删除；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN "public"."im_group_member_policy"."deleted_time" IS '业务含义：删除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_member_policy"."deleter" IS '业务含义：删除人；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_member_policy"."version" IS '业务含义：版本号（乐观锁）；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON TABLE "public"."im_group_member_policy" IS '业务含义：群成员权限表；取值范围：对群内成员的覆盖权限（NULL 继承群）；单位：无；必填：是；默认值：无';

-- ----------------------------
-- Records of im_group_member_policy
-- ----------------------------
BEGIN;
COMMIT;

-- ----------------------------
-- Table structure for im_group_notice
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_group_notice";
CREATE TABLE "public"."im_group_notice" (
                                            "id" int8 NOT NULL,
                                            "group_id" int8 NOT NULL,
                                            "notice_content" text COLLATE "pg_catalog"."default",
                                            "is_top" int2 NOT NULL DEFAULT 0,
                                            "publisher_id" int8,
                                            "notice_version" int8 NOT NULL DEFAULT 0,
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

COMMENT ON COLUMN "public"."im_group_notice"."id" IS '业务含义：主键ID（雪花ID）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_group_notice"."group_id" IS '业务含义：群ID；取值范围：存在于 im_group_base；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_group_notice"."notice_content" IS '业务含义：群公告内容；取值范围：文本；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_notice"."is_top" IS '业务含义：是否置顶；取值范围：0否/1是；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_group_notice"."publisher_id" IS '业务含义：发布人ID；取值范围：存在于 im_user 或 NULL；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_notice"."notice_version" IS '业务含义：公告版本号；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_group_notice"."shard_key" IS '业务含义：分片键预留；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_group_notice"."creator" IS '业务含义：创建者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN "public"."im_group_notice"."create_time" IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_group_notice"."updater" IS '业务含义：更新者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN "public"."im_group_notice"."update_time" IS '业务含义：更新时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_group_notice"."deleted" IS '业务含义：是否删除（软删除）；取值范围：false未删除/true已删除；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN "public"."im_group_notice"."deleted_time" IS '业务含义：删除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_notice"."deleter" IS '业务含义：删除人；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_group_notice"."version" IS '业务含义：版本号（乐观锁）；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON TABLE "public"."im_group_notice" IS '业务含义：群公告表；取值范围：每条公告一行；单位：无；必填：是；默认值：无';

-- ----------------------------
-- Records of im_group_notice
-- ----------------------------
BEGIN;
COMMIT;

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

COMMENT ON COLUMN "public"."im_message_delivery"."id" IS '业务含义：主键ID（雪花ID）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_message_delivery"."message_id" IS '业务含义：消息ID（雪花ID，对应私聊/群聊/系统消息分表）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_message_delivery"."user_id" IS '业务含义：接收用户ID；取值范围：存在于 im_user；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_message_delivery"."broker_id" IS '业务含义：投递到的 im-connect 实例ID；取值范围：长度<=128；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_message_delivery"."status" IS '业务含义：投递状态；取值范围：0待投递/1已发送/2已送达/3失败；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_message_delivery"."attempts" IS '业务含义：投递尝试次数；取值范围：>=0；单位：次；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_message_delivery"."last_attempt_time" IS '业务含义：最后一次尝试时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_message_delivery"."delivered_time" IS '业务含义：客户端确认接收时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_message_delivery"."shard_key" IS '业务含义：分片键预留；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_message_delivery"."creator" IS '业务含义：创建者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN "public"."im_message_delivery"."create_time" IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_message_delivery"."updater" IS '业务含义：更新者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN "public"."im_message_delivery"."update_time" IS '业务含义：更新时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_message_delivery"."deleted" IS '业务含义：是否删除（软删除）；取值范围：false未删除/true已删除；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN "public"."im_message_delivery"."deleted_time" IS '业务含义：删除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_message_delivery"."deleter" IS '业务含义：删除人；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_message_delivery"."version" IS '业务含义：版本号（乐观锁）；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON TABLE "public"."im_message_delivery" IS '业务含义：消息投递状态表（按用户记录投递流程与状态）；取值范围：每条消息-用户一行；单位：无；必填：是；默认值：无';

-- ----------------------------
-- Records of im_message_delivery
-- ----------------------------
BEGIN;
COMMIT;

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

COMMENT ON COLUMN "public"."im_offline_message"."id" IS '业务含义：主键ID（雪花ID）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_offline_message"."user_id" IS '业务含义：离线用户ID；取值范围：存在于 im_user；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_offline_message"."message_id" IS '业务含义：消息ID（雪花ID，对应私聊/群聊/系统消息分表）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_offline_message"."payload" IS '业务含义：离线消息负载（JSON，可裁剪为路由+message_id）；取值范围：json；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_offline_message"."delivery_status" IS '业务含义：离线消息投递状态；取值范围：0待投递/1投递中；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_offline_message"."lock_token" IS '业务含义：离线消息 claim 锁令牌；取值范围：长度<=128；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_offline_message"."locked_until" IS '业务含义：claim 锁过期时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_offline_message"."attempts" IS '业务含义：补发尝试次数；取值范围：>=0；单位：次；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_offline_message"."last_error" IS '业务含义：最近一次补发错误；取值范围：文本或 NULL；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_offline_message"."created_time" IS '业务含义：入库时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_offline_message"."expire_time" IS '业务含义：过期时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_offline_message"."shard_key" IS '业务含义：分片键预留；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_offline_message"."creator" IS '业务含义：创建者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN "public"."im_offline_message"."create_time" IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_offline_message"."updater" IS '业务含义：更新者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN "public"."im_offline_message"."update_time" IS '业务含义：更新时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_offline_message"."deleted" IS '业务含义：是否删除（软删除）；取值范围：false未删除/true已删除；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN "public"."im_offline_message"."deleted_time" IS '业务含义：删除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_offline_message"."deleter" IS '业务含义：删除人；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_offline_message"."version" IS '业务含义：版本号（乐观锁）；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON TABLE "public"."im_offline_message" IS '业务含义：离线消息持久化表；取值范围：用户离线期间需恢复的消息队列；单位：无；必填：是；默认值：无';

-- ----------------------------
-- Records of im_offline_message
-- ----------------------------
BEGIN;
COMMIT;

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

COMMENT ON COLUMN "public"."im_outbox"."id" IS '业务含义：主键ID（雪花ID）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_outbox"."message_id" IS '业务含义：消息ID（雪花ID，对应私聊/群聊/系统消息分表）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_outbox"."payload" IS '业务含义：投递负载（JSON）；取值范围：json；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_outbox"."exchange" IS '业务含义：目标交换机名称；取值范围：长度<=128；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_outbox"."routing_key" IS '业务含义：目标路由键/队列名；取值范围：长度<=128；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_outbox"."attempts" IS '业务含义：累积投递次数；取值范围：>=0；单位：次；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_outbox"."outbox_status" IS '业务含义：投递状态；取值范围：0待投递/1已确认/2失败/3死信；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_outbox"."last_error" IS '业务含义：错误信息；取值范围：文本或 NULL；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_outbox"."next_try_time" IS '业务含义：下一次重试时间；取值范围：合法时间或 NULL；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_outbox"."shard_key" IS '业务含义：分片键预留；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_outbox"."creator" IS '业务含义：创建者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN "public"."im_outbox"."create_time" IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_outbox"."updater" IS '业务含义：更新者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN "public"."im_outbox"."update_time" IS '业务含义：更新时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_outbox"."deleted" IS '业务含义：是否删除（软删除）；取值范围：false未删除/true已删除；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN "public"."im_outbox"."deleted_time" IS '业务含义：删除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_outbox"."deleter" IS '业务含义：删除人；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_outbox"."version" IS '业务含义：版本号（乐观锁）；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON TABLE "public"."im_outbox" IS '业务含义：Outbox 表（持久化要投递到 MQ 的消息，支持重试/幂等/确认回写）；取值范围：每次投递任务一行；单位：无；必填：是；默认值：无';

-- ----------------------------
-- Records of im_outbox
-- ----------------------------
BEGIN;
COMMIT;

-- ----------------------------
-- Table structure for im_schema_version
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_schema_version";
CREATE TABLE "public"."im_schema_version" (
                                              "version_tag" varchar(64) COLLATE "pg_catalog"."default" NOT NULL,
                                              "applied_at" timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
                                              "description" varchar(255) COLLATE "pg_catalog"."default" NOT NULL DEFAULT ''::character varying
)
;

COMMENT ON COLUMN "public"."im_schema_version"."version_tag" IS '业务含义：版本标识（建议使用固定前缀+日期，如 im_pgsql_v2_20260512）；取值范围：长度<=64；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_schema_version"."applied_at" IS '业务含义：版本写入时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_schema_version"."description" IS '业务含义：版本说明；取值范围：长度<=255；单位：无；必填：是；默认值：空字符串';
COMMENT ON TABLE "public"."im_schema_version" IS '业务含义：IM 数据库结构版本表；取值范围：每个版本一行；单位：无；必填：是；默认值：无';

-- ----------------------------
-- Records of im_schema_version
-- ----------------------------
BEGIN;
INSERT INTO "public"."im_schema_version" ("version_tag", "applied_at", "description") VALUES ('im_pgsql_v2_20260512', '2026-05-12 14:17:52.889', 'IM 核心数据模型（PGSQL）：好友/群组/敏感词/会话/消息/离线/投递/系统通知');
COMMIT;

-- ----------------------------
-- Table structure for id_meta_info
-- ----------------------------
DROP TABLE IF EXISTS "public"."id_meta_info";
CREATE TABLE "public"."id_meta_info" (
                                          "id" varchar(128) COLLATE "pg_catalog"."default" NOT NULL,
                                          "max_id" int8 NOT NULL DEFAULT 0,
                                          "step" int4 NOT NULL DEFAULT 1000,
                                          "update_time" timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
                                          "version" int4 NOT NULL DEFAULT 0,
                                          CONSTRAINT "pk_id_meta_info" PRIMARY KEY ("id")
)
;

COMMENT ON TABLE "public"."id_meta_info" IS '业务含义：Leaf 号段元数据表；取值范围：每个业务标识一行；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."id_meta_info"."id" IS '业务含义：业务标识；取值范围：长度<=128，如 message/user/group；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."id_meta_info"."max_id" IS '业务含义：当前已分配到的最大 ID；取值范围：>=0；单位：个；必填：是；默认值：0';
COMMENT ON COLUMN "public"."id_meta_info"."step" IS '业务含义：号段步长；取值范围：>0；单位：个；必填：是；默认值：1000';
COMMENT ON COLUMN "public"."id_meta_info"."update_time" IS '业务含义：更新时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."id_meta_info"."version" IS '业务含义：版本号（乐观锁）；取值范围：>=0；单位：无；必填：是；默认值：0';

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
                                              "version" int4 NOT NULL DEFAULT 0
)
;

COMMENT ON COLUMN "public"."im_sensitive_word"."id" IS '业务含义：主键ID（雪花ID）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_sensitive_word"."word" IS '业务含义：敏感词内容；取值范围：长度<=128；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_sensitive_word"."type_id" IS '业务含义：类型ID；取值范围：存在于 im_sensitive_word_type；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_sensitive_word"."match_type" IS '业务含义：匹配方式；取值范围：1精确/2模糊反规避；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN "public"."im_sensitive_word"."replace_word" IS '业务含义：替换词（如 ***）；取值范围：长度<=128；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_sensitive_word"."status" IS '业务含义：状态；取值范围：0禁用/1启用；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN "public"."im_sensitive_word"."hit_count" IS '业务含义：命中次数（统计用）；取值范围：>=0；单位：次；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_sensitive_word"."shard_key" IS '业务含义：分片键预留；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_sensitive_word"."creator" IS '业务含义：创建者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN "public"."im_sensitive_word"."create_time" IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_sensitive_word"."updater" IS '业务含义：更新者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN "public"."im_sensitive_word"."update_time" IS '业务含义：更新时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_sensitive_word"."deleted" IS '业务含义：是否删除（软删除）；取值范围：false未删除/true已删除；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN "public"."im_sensitive_word"."deleted_time" IS '业务含义：删除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_sensitive_word"."deleter" IS '业务含义：删除人；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_sensitive_word"."version" IS '业务含义：版本号（乐观锁）；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON TABLE "public"."im_sensitive_word" IS '业务含义：敏感词主表；取值范围：每个敏感词一行；单位：无；必填：是；默认值：无';

-- ----------------------------
-- Records of im_sensitive_word
-- ----------------------------
BEGIN;
COMMIT;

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
                                                   "version" int4 NOT NULL DEFAULT 0
)
;

COMMENT ON COLUMN "public"."im_sensitive_word_type"."id" IS '业务含义：主键ID（雪花ID）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_sensitive_word_type"."type_code" IS '业务含义：类型编码（如 AD/PORN/POLITICS）；取值范围：长度<=32，唯一；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_sensitive_word_type"."type_name" IS '业务含义：类型名称；取值范围：长度<=64；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_sensitive_word_type"."action_type" IS '业务含义：处理策略；取值范围：1拦截/2替换/3审核；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_sensitive_word_type"."level" IS '业务含义：风险等级；取值范围：1低/2中/3高；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN "public"."im_sensitive_word_type"."description" IS '业务含义：描述；取值范围：长度<=255；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_sensitive_word_type"."status" IS '业务含义：状态；取值范围：0禁用/1启用；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN "public"."im_sensitive_word_type"."shard_key" IS '业务含义：分片键预留；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_sensitive_word_type"."creator" IS '业务含义：创建者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN "public"."im_sensitive_word_type"."create_time" IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_sensitive_word_type"."updater" IS '业务含义：更新者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN "public"."im_sensitive_word_type"."update_time" IS '业务含义：更新时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_sensitive_word_type"."deleted" IS '业务含义：是否删除（软删除）；取值范围：false未删除/true已删除；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN "public"."im_sensitive_word_type"."deleted_time" IS '业务含义：删除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_sensitive_word_type"."deleter" IS '业务含义：删除人；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_sensitive_word_type"."version" IS '业务含义：版本号（乐观锁）；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON TABLE "public"."im_sensitive_word_type" IS '业务含义：敏感词类型表；取值范围：每种类型一行；单位：无；必填：是；默认值：无';

-- ----------------------------
-- Records of im_sensitive_word_type
-- ----------------------------
BEGIN;
COMMIT;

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

COMMENT ON COLUMN "public"."im_session"."session_id" IS '业务含义：会话ID（雪花ID）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_session"."chat_type" IS '业务含义：会话类型；取值范围：1单聊/2群聊；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_session"."user_a_id" IS '业务含义：单聊用户A；取值范围：存在于 im_user 或 NULL；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_session"."user_b_id" IS '业务含义：单聊用户B；取值范围：存在于 im_user 或 NULL；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_session"."group_id" IS '业务含义：群聊群ID；取值范围：存在于 im_group_base 或 NULL；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_session"."session_status" IS '业务含义：会话状态；取值范围：0禁用/1正常；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN "public"."im_session"."shard_key" IS '业务含义：分片键预留；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_session"."creator" IS '业务含义：创建者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN "public"."im_session"."create_time" IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_session"."updater" IS '业务含义：更新者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN "public"."im_session"."update_time" IS '业务含义：更新时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_session"."deleted" IS '业务含义：是否删除（软删除）；取值范围：false未删除/true已删除；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN "public"."im_session"."deleted_time" IS '业务含义：删除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_session"."deleter" IS '业务含义：删除人；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_session"."version" IS '业务含义：版本号（乐观锁）；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON TABLE "public"."im_session" IS '业务含义：会话主表（统一承载单聊/群聊的消息序列与路由）；取值范围：每个会话一行；单位：无；必填：是；默认值：无';

-- ----------------------------
-- Records of im_session
-- ----------------------------
BEGIN;
COMMIT;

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

COMMENT ON COLUMN "public"."im_session_read_cursor"."id" IS '业务含义：主键ID（雪花ID）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_session_read_cursor"."owner_id" IS '业务含义：用户ID；取值范围：存在于 im_user；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_session_read_cursor"."session_id" IS '业务含义：会话ID；取值范围：存在于 im_session；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_session_read_cursor"."read_seq" IS '业务含义：已读消息序列；取值范围：>=0；单位：条；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_session_read_cursor"."last_read_time" IS '业务含义：最后已读时间；取值范围：合法时间或 NULL；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_session_read_cursor"."shard_key" IS '业务含义：分片键预留；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_session_read_cursor"."creator" IS '业务含义：创建者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN "public"."im_session_read_cursor"."create_time" IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_session_read_cursor"."updater" IS '业务含义：更新者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN "public"."im_session_read_cursor"."update_time" IS '业务含义：更新时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_session_read_cursor"."deleted" IS '业务含义：是否删除（软删除）；取值范围：false未删除/true已删除；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN "public"."im_session_read_cursor"."deleted_time" IS '业务含义：删除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_session_read_cursor"."deleter" IS '业务含义：删除人；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_session_read_cursor"."version" IS '业务含义：版本号（乐观锁）；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON TABLE "public"."im_session_read_cursor" IS '业务含义：已读游标表（用于快速记录用户在会话内的已读位置）；取值范围：每个用户-会话一行；单位：无；必填：是；默认值：无';

-- ----------------------------
-- Records of im_session_read_cursor
-- ----------------------------
BEGIN;
COMMIT;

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

COMMENT ON COLUMN "public"."im_system_notice"."notice_id" IS '业务含义：通知ID（雪花ID）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_system_notice"."notice_type" IS '业务含义：通知类型；取值范围：smallint，具体值见字典；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_system_notice"."title" IS '业务含义：通知标题；取值范围：长度<=256；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_system_notice"."content" IS '业务含义：通知内容；取值范围：文本；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_system_notice"."payload" IS '业务含义：附加负载（JSON）；取值范围：json；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_system_notice"."priority" IS '业务含义：优先级；取值范围：0普通/1重要/2紧急；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_system_notice"."notice_status" IS '业务含义：状态；取值范围：0下线/1上线；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN "public"."im_system_notice"."publish_time" IS '业务含义：发布时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_system_notice"."expire_time" IS '业务含义：过期时间；取值范围：合法时间或 NULL；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_system_notice"."shard_key" IS '业务含义：分片键预留；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_system_notice"."creator" IS '业务含义：创建者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN "public"."im_system_notice"."create_time" IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_system_notice"."updater" IS '业务含义：更新者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN "public"."im_system_notice"."update_time" IS '业务含义：更新时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_system_notice"."deleted" IS '业务含义：是否删除（软删除）；取值范围：false未删除/true已删除；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN "public"."im_system_notice"."deleted_time" IS '业务含义：删除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_system_notice"."deleter" IS '业务含义：删除人；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_system_notice"."version" IS '业务含义：版本号（乐观锁）；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON TABLE "public"."im_system_notice" IS '业务含义：系统通知表（全站公告/运营通知/安全提醒等）；取值范围：每条通知一行；单位：无；必填：是；默认值：无';

-- ----------------------------
-- Records of im_system_notice
-- ----------------------------
BEGIN;
COMMIT;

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

COMMENT ON COLUMN "public"."im_system_notice_user"."id" IS '业务含义：主键ID（雪花ID）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_system_notice_user"."notice_id" IS '业务含义：通知ID；取值范围：存在于 im_system_notice；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_system_notice_user"."user_id" IS '业务含义：用户ID；取值范围：存在于 im_user；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_system_notice_user"."read_status" IS '业务含义：已读状态；取值范围：0未读/1已读；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_system_notice_user"."read_time" IS '业务含义：已读时间；取值范围：合法时间或 NULL；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_system_notice_user"."shard_key" IS '业务含义：分片键预留；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_system_notice_user"."creator" IS '业务含义：创建者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN "public"."im_system_notice_user"."create_time" IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_system_notice_user"."updater" IS '业务含义：更新者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN "public"."im_system_notice_user"."update_time" IS '业务含义：更新时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_system_notice_user"."deleted" IS '业务含义：是否删除（软删除）；取值范围：false未删除/true已删除；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN "public"."im_system_notice_user"."deleted_time" IS '业务含义：删除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_system_notice_user"."deleter" IS '业务含义：删除人；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_system_notice_user"."version" IS '业务含义：版本号（乐观锁）；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON TABLE "public"."im_system_notice_user" IS '业务含义：系统通知-用户表（已读状态/已读时间）；取值范围：每条通知-用户一行；单位：无；必填：是；默认值：无';

-- ----------------------------
-- Records of im_system_notice_user
-- ----------------------------
BEGIN;
COMMIT;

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
COMMENT ON COLUMN "public"."im_private_message"."message_content_type" IS '消息内容类型';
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
-- Records of im_private_message
-- ----------------------------
BEGIN;
COMMIT;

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
COMMENT ON COLUMN "public"."im_group_message"."message_content_type" IS '消息内容类型';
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
-- Records of im_group_message
-- ----------------------------
BEGIN;
COMMIT;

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
    CONSTRAINT "im_user_sticker_pkey" PRIMARY KEY ("id")
)
;
CREATE INDEX IF NOT EXISTS "idx_user_sticker_user" ON "public"."im_user_sticker" ("user_id", "sort");
COMMENT ON COLUMN "public"."im_user_sticker"."id" IS '收藏ID';
COMMENT ON COLUMN "public"."im_user_sticker"."user_id" IS '归属用户ID';
COMMENT ON COLUMN "public"."im_user_sticker"."name" IS '表情名称';
COMMENT ON COLUMN "public"."im_user_sticker"."url" IS '访问URL';
COMMENT ON COLUMN "public"."im_user_sticker"."sort" IS '排序';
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
    CONSTRAINT "im_user_sticker_pack_pkey" PRIMARY KEY ("id"),
    CONSTRAINT "uk_user_sticker_pack" UNIQUE ("user_id", "pack_id")
)
;
CREATE INDEX IF NOT EXISTS "idx_user_sticker_pack_user" ON "public"."im_user_sticker_pack" ("user_id", "sort");
COMMENT ON TABLE "public"."im_user_sticker_pack" IS '用户收藏的表情包表';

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
COMMENT ON COLUMN "public"."im_system_message"."message_content_type" IS '消息内容类型';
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
-- Records of im_system_message
-- ----------------------------
BEGIN;
COMMIT;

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

COMMENT ON COLUMN "public"."im_user"."user_id" IS '业务含义：用户ID（雪花ID）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_user"."user_name" IS '业务含义：用户名/账号；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_user"."password" IS '业务含义：密码哈希；取值范围：长度<=255；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_user"."mobile" IS '业务含义：手机号；取值范围：长度<=32；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_user"."email" IS '业务含义：邮箱；取值范围：长度<=128；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_user"."user_status" IS '业务含义：用户状态；取值范围：0禁用/1正常；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN "public"."im_user"."last_login_time" IS '业务含义：最后登录时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_user"."shard_key" IS '业务含义：分片键预留；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_user"."creator" IS '业务含义：创建者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN "public"."im_user"."create_time" IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_user"."updater" IS '业务含义：更新者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN "public"."im_user"."update_time" IS '业务含义：更新时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_user"."deleted" IS '业务含义：是否删除（软删除）；取值范围：false未删除/true已删除；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN "public"."im_user"."deleted_time" IS '业务含义：删除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_user"."deleter" IS '业务含义：删除人；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_user"."version" IS '业务含义：版本号（乐观锁）；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON TABLE "public"."im_user" IS '业务含义：IM 用户主表；取值范围：每个用户一行；单位：无；必填：是；默认值：无';

-- ----------------------------
-- Records of im_user
-- ----------------------------
BEGIN;
COMMIT;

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

COMMENT ON COLUMN "public"."im_user_data"."user_id" IS '业务含义：用户ID；取值范围：存在于 im_user；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_user_data"."nickname" IS '业务含义：昵称；取值范围：长度<=100；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_user_data"."avatar" IS '业务含义：头像URL；取值范围：长度<=1024；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_user_data"."gender" IS '业务含义：性别；取值范围：0女/1男；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN "public"."im_user_data"."birthday" IS '业务含义：生日；取值范围：合法日期；单位：天；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_user_data"."location" IS '业务含义：地区/地址；取值范围：长度<=50；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_user_data"."self_signature" IS '业务含义：个性签名；取值范围：长度<=255；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_user_data"."friend_allow_type" IS '业务含义：加好友验证类型；取值范围：1无需验证/2需要验证/3回答问题；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN "public"."im_user_data"."is_forbidden" IS '业务含义：禁用标识；取值范围：0未禁用/1已禁用；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_user_data"."disable_add_friend" IS '业务含义：管理员禁止被添加好友；取值范围：0未禁用/1已禁用；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_user_data"."is_silent" IS '业务含义：禁言标识；取值范围：0未禁言/1已禁言；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_user_data"."user_type" IS '业务含义：用户类型；取值范围：1普通用户/2客服/3机器人；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN "public"."im_user_data"."user_extra" IS '扩展字段（JSON）';
COMMENT ON COLUMN "public"."im_user_data"."shard_key" IS '业务含义：分片键预留；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_user_data"."creator" IS '业务含义：创建者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN "public"."im_user_data"."create_time" IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_user_data"."updater" IS '业务含义：更新者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN "public"."im_user_data"."update_time" IS '业务含义：更新时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_user_data"."deleted" IS '业务含义：是否删除（软删除）；取值范围：false未删除/true已删除；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN "public"."im_user_data"."deleted_time" IS '业务含义：删除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_user_data"."deleter" IS '业务含义：删除人；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_user_data"."version" IS '业务含义：版本号（乐观锁）；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON TABLE "public"."im_user_data" IS '业务含义：IM 用户资料扩展表；取值范围：与用户一对一；单位：无；必填：是；默认值：无';

-- ----------------------------
-- Records of im_user_data
-- ----------------------------
BEGIN;
COMMIT;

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

COMMENT ON COLUMN "public"."im_user_device"."device_id" IS '业务含义：设备ID（雪花ID）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_user_device"."user_id" IS '业务含义：用户ID；取值范围：存在于 im_user；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_user_device"."device_type" IS '业务含义：设备类型；取值范围：0未知/1iOS/2Android/3Web/4PC；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_user_device"."device_name" IS '业务含义：设备名称；取值范围：长度<=128；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_user_device"."os_name" IS '业务含义：操作系统名称；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_user_device"."os_version" IS '业务含义：操作系统版本；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_user_device"."app_version" IS '业务含义：APP 版本；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_user_device"."push_token" IS '业务含义：推送Token；取值范围：长度<=255；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_user_device"."last_ip" IS '业务含义：最后活跃IP；取值范围：IPv4/IPv6；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_user_device"."last_active_time" IS '业务含义：最后活跃时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_user_device"."status" IS '业务含义：设备状态；取值范围：0禁用/1正常；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN "public"."im_user_device"."shard_key" IS '业务含义：分片键预留；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN "public"."im_user_device"."creator" IS '业务含义：创建者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN "public"."im_user_device"."create_time" IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_user_device"."updater" IS '业务含义：更新者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN "public"."im_user_device"."update_time" IS '业务含义：更新时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN "public"."im_user_device"."deleted" IS '业务含义：是否删除（软删除）；取值范围：false未删除/true已删除；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN "public"."im_user_device"."deleted_time" IS '业务含义：删除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_user_device"."deleter" IS '业务含义：删除人；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_user_device"."version" IS '业务含义：版本号（乐观锁）；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON TABLE "public"."im_user_device" IS '业务含义：用户设备表（多端登录/推送/风控）；取值范围：每个设备一行；单位：无；必填：是；默认值：无';

-- ----------------------------
-- Records of im_user_device
-- ----------------------------
BEGIN;
COMMIT;

-- ----------------------------
-- Function structure for fn_im_set_update_time
-- ----------------------------
DROP FUNCTION IF EXISTS "public"."fn_im_set_update_time"();
CREATE FUNCTION "public"."fn_im_set_update_time"()
    RETURNS "pg_catalog"."trigger" AS $BODY$
BEGIN
    NEW.update_time := CURRENT_TIMESTAMP(3);
RETURN NEW;
END;
$BODY$
LANGUAGE plpgsql VOLATILE
  COST 100;

COMMENT ON FUNCTION "public"."fn_im_set_update_time"() IS '业务含义：统一维护 update_time（更新时间）触发器函数；取值范围：适用于含 update_time 字段的表；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';

-- ----------------------------
-- Indexes structure for table im_auth_token
-- ----------------------------
CREATE INDEX "idx_im_auth_token_access_hash" ON "public"."im_auth_token" USING btree (
    "access_token_hash" COLLATE "pg_catalog"."default" "pg_catalog"."text_ops" ASC NULLS LAST
    );
COMMENT ON INDEX "public"."idx_im_auth_token_access_hash" IS '业务含义：按访问令牌哈希查询索引；取值范围：access_token_hash；单位：无；必填：是；默认值：无';
CREATE INDEX "idx_im_auth_token_family_seq" ON "public"."im_auth_token" USING btree (
    "token_family_id" COLLATE "pg_catalog"."default" "pg_catalog"."text_ops" ASC NULLS LAST,
    "sequence_number" "pg_catalog"."int4_ops" ASC NULLS LAST
    ) WHERE token_family_id IS NOT NULL AND deleted = false;
COMMENT ON INDEX "public"."idx_im_auth_token_family_seq" IS '业务含义：令牌族与序号索引；取值范围：token_family_id+sequence_number；单位：无；必填：否；默认值：无';
CREATE INDEX "idx_im_auth_token_user_id" ON "public"."im_auth_token" USING btree (
    "user_id" "pg_catalog"."int8_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_auth_token_user_id" IS '业务含义：按用户查询令牌索引；取值范围：user_id；单位：无；必填：是；默认值：无';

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
COMMENT ON CONSTRAINT "uk_im_auth_token_refresh_hash" ON "public"."im_auth_token" IS '业务含义：刷新令牌哈希唯一约束；取值范围：refresh_token_hash 唯一；单位：无；必填：是；默认值：无';

-- ----------------------------
-- Primary Key structure for table im_auth_token
-- ----------------------------
ALTER TABLE "public"."im_auth_token" ADD CONSTRAINT "pk_im_auth_token" PRIMARY KEY ("token_id");

-- ----------------------------
-- Indexes structure for table im_chat
-- ----------------------------
CREATE INDEX "idx_im_chat_user_last_chat_time" ON "public"."im_chat" USING btree (
    "owner_id" "pg_catalog"."int8_ops" ASC NULLS LAST,
    "last_chat_time" "pg_catalog"."timestamp_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_chat_user_last_chat_time" IS '业务含义：会话列表按用户最近时间索引；取值范围：user_id+last_chat_time；单位：无；必填：是；默认值：无';
CREATE UNIQUE INDEX "uk_im_chat_user_session" ON "public"."im_chat" USING btree (
    "owner_id" "pg_catalog"."int8_ops" ASC NULLS LAST,
    "session_id" "pg_catalog"."int8_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."uk_im_chat_user_session" IS '业务含义：用户-会话唯一索引（软删除可复用）；取值范围：user_id+session_id；单位：无；必填：是；默认值：无';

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
COMMENT ON INDEX "public"."idx_im_enum_dict_item_dict_status" IS '业务含义：字典项按字典与状态查询索引；取值范围：dict_id+status；单位：无；必填：是；默认值：无';

-- ----------------------------
-- Uniques structure for table im_enum_dict_item
-- ----------------------------
ALTER TABLE "public"."im_enum_dict_item" ADD CONSTRAINT "uk_im_enum_dict_item_value" UNIQUE ("dict_id", "item_value");
ALTER TABLE "public"."im_enum_dict_item" ADD CONSTRAINT "uk_im_enum_dict_item_code" UNIQUE ("dict_id", "item_code");

-- ----------------------------
-- Primary Key structure for table im_enum_dict_item
-- ----------------------------
ALTER TABLE "public"."im_enum_dict_item" ADD CONSTRAINT "pk_im_enum_dict_item" PRIMARY KEY ("item_id");

-- ----------------------------
-- Indexes structure for table im_friend_apply
-- ----------------------------
CREATE INDEX "idx_im_friend_apply_target_status" ON "public"."im_friend_apply" USING btree (
    "target_id" "pg_catalog"."int8_ops" ASC NULLS LAST,
    "apply_status" "pg_catalog"."int2_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_friend_apply_target_status" IS '业务含义：被申请人+状态索引；取值范围：target_id+status；单位：无；必填：是；默认值：无';
CREATE INDEX "idx_im_friend_apply_target_time" ON "public"."im_friend_apply" USING btree (
    "target_id" "pg_catalog"."int8_ops" ASC NULLS LAST,
    "create_time" "pg_catalog"."timestamp_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_friend_apply_target_time" IS '业务含义：被申请人+时间索引；取值范围：target_id+create_time；单位：无；必填：是；默认值：无';
CREATE INDEX "idx_im_friend_apply_user_time" ON "public"."im_friend_apply" USING btree (
    "user_id" "pg_catalog"."int8_ops" ASC NULLS LAST,
    "create_time" "pg_catalog"."timestamp_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_friend_apply_user_time" IS '业务含义：申请人+时间索引；取值范围：user_id+create_time；单位：无；必填：是；默认值：无';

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
COMMENT ON CONSTRAINT "uk_im_friend_apply_apply_id" ON "public"."im_friend_apply" IS '业务含义：申请单号唯一约束；取值范围：apply_id 唯一；单位：无；必填：是；默认值：无';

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
COMMENT ON INDEX "public"."idx_im_friend_blacklist_target_id" IS '业务含义：按被拉黑人查询索引；取值范围：target_id；单位：无；必填：是；默认值：无';
CREATE INDEX "idx_im_friend_blacklist_user_time" ON "public"."im_friend_blacklist" USING btree (
    "user_id" "pg_catalog"."int8_ops" ASC NULLS LAST,
    "create_time" "pg_catalog"."timestamp_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_friend_blacklist_user_time" IS '业务含义：按用户与创建时间查询索引；取值范围：user_id+create_time；单位：无；必填：是；默认值：无';
CREATE UNIQUE INDEX "uk_im_friend_blacklist_user_target" ON "public"."im_friend_blacklist" USING btree (
    "user_id" "pg_catalog"."int8_ops" ASC NULLS LAST,
    "target_id" "pg_catalog"."int8_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."uk_im_friend_blacklist_user_target" IS '业务含义：用户-黑名单目标唯一索引（软删除可复用）；取值范围：user_id+target_id；单位：无；必填：是；默认值：无';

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
COMMENT ON INDEX "public"."idx_im_friend_relation_user_last_chat_time" IS '业务含义：按用户最近聊天时间排序索引；取值范围：user_id+last_chat_time；单位：无；必填：是；默认值：无';
CREATE INDEX "idx_im_friend_relation_user_status" ON "public"."im_friend_relation" USING btree (
    "user_id" "pg_catalog"."int8_ops" ASC NULLS LAST,
    "relation_status" "pg_catalog"."int2_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_friend_relation_user_status" IS '业务含义：按用户与关系状态查询索引；取值范围：user_id+relation_status；单位：无；必填：是；默认值：无';
CREATE UNIQUE INDEX "uk_im_friend_relation_user_friend" ON "public"."im_friend_relation" USING btree (
    "user_id" "pg_catalog"."int8_ops" ASC NULLS LAST,
    "friend_id" "pg_catalog"."int8_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."uk_im_friend_relation_user_friend" IS '业务含义：用户-好友唯一索引（软删除可复用）；取值范围：user_id+friend_id；单位：无；必填：是；默认值：无';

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
COMMENT ON INDEX "public"."idx_im_friend_relation_ext_group" IS '业务含义：好友分组查询索引；取值范围：friend_group_id；单位：无；必填：否；默认值：无';
CREATE INDEX "idx_im_friend_relation_ext_user" ON "public"."im_friend_relation_ext" USING btree (
    "user_id" "pg_catalog"."int8_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_friend_relation_ext_user" IS '业务含义：按用户查询好友扩展索引；取值范围：user_id；单位：无；必填：是；默认值：无';
CREATE UNIQUE INDEX "uk_im_friend_relation_ext_user_friend" ON "public"."im_friend_relation_ext" USING btree (
    "user_id" "pg_catalog"."int8_ops" ASC NULLS LAST,
    "friend_id" "pg_catalog"."int8_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."uk_im_friend_relation_ext_user_friend" IS '业务含义：用户-好友扩展唯一索引（软删除可复用）；取值范围：user_id+friend_id；单位：无；必填：是；默认值：无';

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

-- ----------------------------
-- Indexes structure for table im_group_apply
-- ----------------------------
CREATE INDEX "idx_im_group_apply_apply_user" ON "public"."im_group_apply" USING btree (
    "apply_user_id" "pg_catalog"."int8_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_group_apply_apply_user" IS '业务含义：按申请人查询索引；取值范围：apply_user_id；单位：无；必填：是；默认值：无';
CREATE INDEX "idx_im_group_apply_create_time" ON "public"."im_group_apply" USING btree (
    "create_time" "pg_catalog"."timestamp_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_group_apply_create_time" IS '业务含义：申请按创建时间索引；取值范围：create_time；单位：无；必填：是；默认值：无';
CREATE INDEX "idx_im_group_apply_group_status" ON "public"."im_group_apply" USING btree (
    "group_id" "pg_catalog"."int8_ops" ASC NULLS LAST,
    "invite_status" "pg_catalog"."int2_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_group_apply_group_status" IS '业务含义：按群+状态查询申请索引；取值范围：group_id+status；单位：无；必填：是；默认值：无';

-- ----------------------------
-- Triggers structure for table im_group_apply
-- ----------------------------
CREATE TRIGGER "trg_im_group_apply_set_update_time" BEFORE UPDATE ON "public"."im_group_apply"
    FOR EACH ROW
    EXECUTE PROCEDURE "public"."fn_im_set_update_time"();

-- ----------------------------
-- Uniques structure for table im_group_apply
-- ----------------------------
ALTER TABLE "public"."im_group_apply" ADD CONSTRAINT "uk_im_group_apply_apply_id" UNIQUE ("apply_id");

-- ----------------------------
-- Primary Key structure for table im_group_apply
-- ----------------------------
ALTER TABLE "public"."im_group_apply" ADD CONSTRAINT "pk_im_group_apply" PRIMARY KEY ("id");

-- ----------------------------
-- Indexes structure for table im_group_base
-- ----------------------------
CREATE INDEX "idx_im_group_base_owner" ON "public"."im_group_base" USING btree (
    "owner_id" "pg_catalog"."int8_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_group_base_owner" IS '业务含义：按群主查询索引；取值范围：owner_id；单位：无；必填：是；默认值：无';
CREATE INDEX "idx_im_group_base_status" ON "public"."im_group_base" USING btree (
    "group_status" "pg_catalog"."int2_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_group_base_status" IS '业务含义：按群状态查询索引；取值范围：group_status；单位：无；必填：是；默认值：无';
CREATE INDEX "idx_im_group_base_update_time" ON "public"."im_group_base" USING btree (
    "update_time" "pg_catalog"."timestamp_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_group_base_update_time" IS '业务含义：按更新时间查询索引；取值范围：update_time；单位：无；必填：是；默认值：无';

-- ----------------------------
-- Triggers structure for table im_group_base
-- ----------------------------
CREATE TRIGGER "trg_im_group_base_set_update_time" BEFORE UPDATE ON "public"."im_group_base"
    FOR EACH ROW
    EXECUTE PROCEDURE "public"."fn_im_set_update_time"();

-- ----------------------------
-- Primary Key structure for table im_group_base
-- ----------------------------
ALTER TABLE "public"."im_group_base" ADD CONSTRAINT "pk_im_group_base" PRIMARY KEY ("group_id");

-- ----------------------------
-- Triggers structure for table im_group_ext
-- ----------------------------
CREATE TRIGGER "trg_im_group_ext_set_update_time" BEFORE UPDATE ON "public"."im_group_ext"
    FOR EACH ROW
    EXECUTE PROCEDURE "public"."fn_im_set_update_time"();

-- ----------------------------
-- Primary Key structure for table im_group_ext
-- ----------------------------
ALTER TABLE "public"."im_group_ext" ADD CONSTRAINT "pk_im_group_ext" PRIMARY KEY ("group_id");

-- ----------------------------
-- Indexes structure for table im_group_forbid
-- ----------------------------
CREATE INDEX "idx_im_group_forbid_forbid_time" ON "public"."im_group_forbid" USING btree (
    "forbid_time" "pg_catalog"."timestamp_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_group_forbid_forbid_time" IS '业务含义：按封禁时间索引；取值范围：forbid_time；单位：无；必填：否；默认值：无';
CREATE INDEX "idx_im_group_forbid_group_id" ON "public"."im_group_forbid" USING btree (
    "group_id" "pg_catalog"."int8_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_group_forbid_group_id" IS '业务含义：按群查询封禁索引；取值范围：group_id；单位：无；必填：是；默认值：无';

-- ----------------------------
-- Triggers structure for table im_group_forbid
-- ----------------------------
CREATE TRIGGER "trg_im_group_forbid_set_update_time" BEFORE UPDATE ON "public"."im_group_forbid"
    FOR EACH ROW
    EXECUTE PROCEDURE "public"."fn_im_set_update_time"();

-- ----------------------------
-- Primary Key structure for table im_group_forbid
-- ----------------------------
ALTER TABLE "public"."im_group_forbid" ADD CONSTRAINT "pk_im_group_forbid" PRIMARY KEY ("id");

-- ----------------------------
-- Indexes structure for table im_group_member
-- ----------------------------
CREATE INDEX "idx_im_group_member_group_last_speak" ON "public"."im_group_member" USING btree (
    "group_id" "pg_catalog"."int8_ops" ASC NULLS LAST,
    "last_speak_time" "pg_catalog"."timestamp_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_group_member_group_last_speak" IS '业务含义：按群最近发言时间索引；取值范围：group_id+last_speak_time；单位：无；必填：是；默认值：无';
CREATE INDEX "idx_im_group_member_group_role" ON "public"."im_group_member" USING btree (
    "group_id" "pg_catalog"."int8_ops" ASC NULLS LAST,
    "group_role" "pg_catalog"."int2_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_group_member_group_role" IS '业务含义：按群+角色查询索引；取值范围：group_id+group_role；单位：无；必填：是；默认值：无';
CREATE INDEX "idx_im_group_member_user" ON "public"."im_group_member" USING btree (
    "user_id" "pg_catalog"."int8_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_group_member_user" IS '业务含义：按用户查询群成员索引；取值范围：user_id；单位：无；必填：是；默认值：无';
CREATE UNIQUE INDEX "uk_im_group_member_group_user" ON "public"."im_group_member" USING btree (
    "group_id" "pg_catalog"."int8_ops" ASC NULLS LAST,
    "user_id" "pg_catalog"."int8_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."uk_im_group_member_group_user" IS '业务含义：群-成员唯一索引（软删除可复用）；取值范围：group_id+user_id；单位：无；必填：是；默认值：无';

-- ----------------------------
-- Triggers structure for table im_group_member
-- ----------------------------
CREATE TRIGGER "trg_im_group_member_set_update_time" BEFORE UPDATE ON "public"."im_group_member"
    FOR EACH ROW
    EXECUTE PROCEDURE "public"."fn_im_set_update_time"();

-- ----------------------------
-- Primary Key structure for table im_group_member
-- ----------------------------
ALTER TABLE "public"."im_group_member" ADD CONSTRAINT "pk_im_group_member" PRIMARY KEY ("id");

-- ----------------------------
-- Indexes structure for table im_group_member_log
-- ----------------------------
CREATE INDEX "idx_im_group_member_log_group_time" ON "public"."im_group_member_log" USING btree (
    "group_id" "pg_catalog"."int8_ops" ASC NULLS LAST,
    "create_time" "pg_catalog"."timestamp_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_group_member_log_group_time" IS '业务含义：群成员变更日志按群与时间索引；取值范围：group_id+create_time；单位：无；必填：是；默认值：无';
CREATE INDEX "idx_im_group_member_log_user_time" ON "public"."im_group_member_log" USING btree (
    "user_id" "pg_catalog"."int8_ops" ASC NULLS LAST,
    "create_time" "pg_catalog"."timestamp_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_group_member_log_user_time" IS '业务含义：群成员变更日志按用户与时间索引；取值范围：user_id+create_time；单位：无；必填：是；默认值：无';

-- ----------------------------
-- Triggers structure for table im_group_member_log
-- ----------------------------
CREATE TRIGGER "trg_im_group_member_log_set_update_time" BEFORE UPDATE ON "public"."im_group_member_log"
    FOR EACH ROW
    EXECUTE PROCEDURE "public"."fn_im_set_update_time"();

-- ----------------------------
-- Primary Key structure for table im_group_member_log
-- ----------------------------
ALTER TABLE "public"."im_group_member_log" ADD CONSTRAINT "pk_im_group_member_log" PRIMARY KEY ("id");

-- ----------------------------
-- Indexes structure for table im_group_member_policy
-- ----------------------------
CREATE INDEX "idx_im_group_member_policy_group_id" ON "public"."im_group_member_policy" USING btree (
    "group_id" "pg_catalog"."int8_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_group_member_policy_group_id" IS '业务含义：按群查询成员权限索引；取值范围：group_id；单位：无；必填：是；默认值：无';
CREATE UNIQUE INDEX "uk_im_group_member_policy_group_user" ON "public"."im_group_member_policy" USING btree (
    "group_id" "pg_catalog"."int8_ops" ASC NULLS LAST,
    "user_id" "pg_catalog"."int8_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."uk_im_group_member_policy_group_user" IS '业务含义：群-用户权限唯一索引（软删除可复用）；取值范围：group_id+user_id；单位：无；必填：是；默认值：无';

-- ----------------------------
-- Triggers structure for table im_group_member_policy
-- ----------------------------
CREATE TRIGGER "trg_im_group_member_policy_set_update_time" BEFORE UPDATE ON "public"."im_group_member_policy"
    FOR EACH ROW
    EXECUTE PROCEDURE "public"."fn_im_set_update_time"();

-- ----------------------------
-- Primary Key structure for table im_group_member_policy
-- ----------------------------
ALTER TABLE "public"."im_group_member_policy" ADD CONSTRAINT "pk_im_group_member_policy" PRIMARY KEY ("id");

-- ----------------------------
-- Indexes structure for table im_group_notice
-- ----------------------------
CREATE INDEX "idx_im_group_notice_group_id" ON "public"."im_group_notice" USING btree (
    "group_id" "pg_catalog"."int8_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_group_notice_group_id" IS '业务含义：按群查询公告索引；取值范围：group_id；单位：无；必填：是；默认值：无';
CREATE INDEX "idx_im_group_notice_update_time" ON "public"."im_group_notice" USING btree (
    "update_time" "pg_catalog"."timestamp_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_group_notice_update_time" IS '业务含义：公告按更新时间索引；取值范围：update_time；单位：无；必填：是；默认值：无';

-- ----------------------------
-- Triggers structure for table im_group_notice
-- ----------------------------
CREATE TRIGGER "trg_im_group_notice_set_update_time" BEFORE UPDATE ON "public"."im_group_notice"
    FOR EACH ROW
    EXECUTE PROCEDURE "public"."fn_im_set_update_time"();

-- ----------------------------
-- Primary Key structure for table im_group_notice
-- ----------------------------
ALTER TABLE "public"."im_group_notice" ADD CONSTRAINT "pk_im_group_notice" PRIMARY KEY ("id");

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
-- Primary Key structure for table im_sticker_pack
-- ----------------------------
ALTER TABLE "public"."im_sticker_pack" ADD CONSTRAINT "pk_im_sticker_pack" PRIMARY KEY ("id");

-- ----------------------------
-- Primary Key structure for table im_sticker
-- ----------------------------
ALTER TABLE "public"."im_sticker" ADD CONSTRAINT "pk_im_sticker" PRIMARY KEY ("id");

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
COMMENT ON INDEX "public"."idx_im_message_delivery_message_id" IS '业务含义：按消息查询投递索引；取值范围：message_id；单位：无；必填：是；默认值：无';
CREATE INDEX "idx_im_message_delivery_status" ON "public"."im_message_delivery" USING btree (
    "status" "pg_catalog"."int2_ops" ASC NULLS LAST,
    "update_time" "pg_catalog"."timestamp_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_message_delivery_status" IS '业务含义：按状态与更新时间查询索引（重试/巡检）；取值范围：status+update_time；单位：无；必填：是；默认值：无';
CREATE INDEX "idx_im_message_delivery_user_id" ON "public"."im_message_delivery" USING btree (
    "user_id" "pg_catalog"."int8_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_message_delivery_user_id" IS '业务含义：按用户查询投递索引；取值范围：user_id；单位：无；必填：是；默认值：无';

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
COMMENT ON INDEX "public"."idx_im_offline_message_expire_time" IS '业务含义：离线消息过期清理索引；取值范围：expire_time；单位：无；必填：是；默认值：无';
CREATE INDEX "idx_im_offline_message_user_created_time" ON "public"."im_offline_message" USING btree (
    "user_id" "pg_catalog"."int8_ops" ASC NULLS LAST,
    "created_time" "pg_catalog"."timestamp_ops" DESC NULLS FIRST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_offline_message_user_created_time" IS '业务含义：按用户拉取离线消息索引；取值范围：user_id+created_time；单位：无；必填：是；默认值：无';
CREATE INDEX "idx_im_offline_message_claim" ON "public"."im_offline_message" USING btree (
    "user_id" "pg_catalog"."int8_ops" ASC NULLS LAST,
    "delivery_status" "pg_catalog"."int2_ops" ASC NULLS LAST,
    "locked_until" "pg_catalog"."timestamp_ops" ASC NULLS LAST,
    "created_time" "pg_catalog"."timestamp_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_offline_message_claim" IS '业务含义：按用户 claim 可补发离线消息索引；取值范围：user_id+delivery_status+locked_until+created_time；单位：无；必填：是；默认值：无';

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
COMMENT ON INDEX "public"."idx_im_outbox_message_id" IS '业务含义：按消息查询 outbox 索引；取值范围：message_id；单位：无；必填：是；默认值：无';
CREATE INDEX "idx_im_outbox_status_next_try" ON "public"."im_outbox" USING btree (
    "outbox_status" "pg_catalog"."int2_ops" ASC NULLS LAST,
    "next_try_time" "pg_catalog"."timestamp_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_outbox_status_next_try" IS '业务含义：按状态与重试时间索引（调度重试）；取值范围：status+next_try_time；单位：无；必填：是；默认值：无';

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

-- ----------------------------
-- Primary Key structure for table im_schema_version
-- ----------------------------
ALTER TABLE "public"."im_schema_version" ADD CONSTRAINT "im_schema_version_pkey" PRIMARY KEY ("version_tag");

-- ----------------------------
-- Indexes structure for table id_meta_info
-- ----------------------------
CREATE INDEX "idx_id_meta_info_update_time" ON "public"."id_meta_info" USING btree ("update_time");
COMMENT ON INDEX "public"."idx_id_meta_info_update_time" IS '业务含义：按更新时间巡检 Leaf 号段元数据索引；取值范围：update_time；单位：无；必填：是；默认值：无';

-- ----------------------------
-- Indexes structure for table im_sensitive_word
-- ----------------------------
CREATE INDEX "idx_im_sensitive_word_status" ON "public"."im_sensitive_word" USING btree (
    "status" "pg_catalog"."int2_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_sensitive_word_status" IS '业务含义：按状态查询敏感词索引；取值范围：status；单位：无；必填：是；默认值：无';
CREATE INDEX "idx_im_sensitive_word_type_id" ON "public"."im_sensitive_word" USING btree (
    "type_id" "pg_catalog"."int8_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_sensitive_word_type_id" IS '业务含义：按类型查询敏感词索引；取值范围：type_id；单位：无；必填：是；默认值：无';
CREATE UNIQUE INDEX "uk_im_sensitive_word_word" ON "public"."im_sensitive_word" USING btree (
    "word" COLLATE "pg_catalog"."default" "pg_catalog"."text_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."uk_im_sensitive_word_word" IS '业务含义：敏感词唯一索引（软删除可复用）；取值范围：word；单位：无；必填：是；默认值：无';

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
ALTER TABLE "public"."im_sensitive_word" ADD CONSTRAINT "ck_im_sensitive_word_match_type" CHECK ("match_type" BETWEEN 1 AND 2);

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
ALTER TABLE "public"."im_sensitive_word_type" ADD CONSTRAINT "ck_im_sensitive_word_type_action_type" CHECK ("action_type" BETWEEN 1 AND 3);

-- ----------------------------
-- Indexes structure for table im_session
-- ----------------------------
CREATE UNIQUE INDEX "uk_im_session_group_id" ON "public"."im_session" USING btree (
    "group_id" "pg_catalog"."int8_ops" ASC NULLS LAST
    ) WHERE chat_type = 2 AND group_id IS NOT NULL AND deleted = false;
COMMENT ON INDEX "public"."uk_im_session_group_id" IS '业务含义：群聊会话按群唯一索引（软删除可复用）；取值范围：group_id；单位：无；必填：是；默认值：无';
CREATE UNIQUE INDEX "uk_im_session_single_pair" ON "public"."im_session" USING btree (
    LEAST(user_a_id, user_b_id) "pg_catalog"."int8_ops" ASC NULLS LAST,
    GREATEST(user_a_id, user_b_id) "pg_catalog"."int8_ops" ASC NULLS LAST
    ) WHERE chat_type = 1 AND deleted = false;
COMMENT ON INDEX "public"."uk_im_session_single_pair" IS '业务含义：单聊会话按用户对唯一索引（软删除可复用）；取值范围：user_a_id+user_b_id；单位：无；必填：是；默认值：无';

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
COMMENT ON CONSTRAINT "ck_im_session_type_target" ON "public"."im_session" IS '业务含义：会话类型与目标一致性约束；取值范围：单聊必须有 user_a_id/user_b_id，群聊必须有 group_id；单位：无；必填：是；默认值：无';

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
COMMENT ON INDEX "public"."idx_im_session_read_cursor_user" IS '业务含义：按用户查询已读游标索引；取值范围：user_id；单位：无；必填：是；默认值：无';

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

-- ----------------------------
-- Indexes structure for table im_system_notice
-- ----------------------------
CREATE INDEX "idx_im_system_notice_status_time" ON "public"."im_system_notice" USING btree (
    "notice_status" "pg_catalog"."int2_ops" ASC NULLS LAST,
    "publish_time" "pg_catalog"."timestamp_ops" DESC NULLS FIRST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_system_notice_status_time" IS '业务含义：通知按状态与发布时间索引；取值范围：status+publish_time；单位：无；必填：是；默认值：无';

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
COMMENT ON INDEX "public"."idx_im_system_notice_user_user_status" IS '业务含义：用户通知按已读状态索引；取值范围：user_id+read_status；单位：无；必填：是；默认值：无';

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

-- ----------------------------
-- Indexes structure for table im_user
-- ----------------------------
CREATE INDEX "idx_im_user_mobile" ON "public"."im_user" USING btree (
    "mobile" COLLATE "pg_catalog"."default" "pg_catalog"."text_ops" ASC NULLS LAST
    ) WHERE mobile IS NOT NULL AND deleted = false;
COMMENT ON INDEX "public"."idx_im_user_mobile" IS '业务含义：手机号查询索引（软删除过滤）；取值范围：mobile；单位：无；必填：否；默认值：无';
CREATE UNIQUE INDEX "uq_im_user_user_name" ON "public"."im_user" USING btree (
    "user_name" COLLATE "pg_catalog"."default" "pg_catalog"."text_ops" ASC NULLS LAST
    ) WHERE user_name IS NOT NULL AND deleted = false;
COMMENT ON INDEX "public"."uq_im_user_user_name" IS '业务含义：用户名唯一索引（软删除可复用）；取值范围：user_name；单位：无；必填：否；默认值：无';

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
COMMENT ON INDEX "public"."idx_im_user_device_user_status" IS '业务含义：用户设备按用户与状态查询索引；取值范围：user_id+status；单位：无；必填：是；默认值：无';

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

-- ----------------------------
-- Table structure for im_oss_file
-- ----------------------------
CREATE TABLE "public"."im_oss_file" (
                                       "id" varchar(36) COLLATE "pg_catalog"."default" NOT NULL,
                                       "owner_id" varchar(64) COLLATE "pg_catalog"."default",
                                       "upload_id" varchar(128) COLLATE "pg_catalog"."default",
                                       "bucket_name" varchar(128) COLLATE "pg_catalog"."default",
                                       "identifier" varchar(64) COLLATE "pg_catalog"."default" NOT NULL,
                                       "file_name" varchar(512) COLLATE "pg_catalog"."default",
                                       "file_type" varchar(128) COLLATE "pg_catalog"."default",
                                       "object_key" varchar(512) COLLATE "pg_catalog"."default",
                                       "content_type" varchar(128) COLLATE "pg_catalog"."default",
                                       "suffix" varchar(10) COLLATE "pg_catalog"."default",
                                       "file_size" int8,
                                       "part_size" int8,
                                       "part_num" int4 NOT NULL,
                                       "is_finish" int4 DEFAULT 0,
                                       "scan_status" varchar(16) COLLATE "pg_catalog"."default",
                                       "create_time" timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
);

ALTER TABLE "public"."im_oss_file" ADD CONSTRAINT "pk_im_oss_file" PRIMARY KEY ("id");
-- 对象级授权 + 租户维度去重：唯一键为 (owner_id, identifier)，每属主各自一份物理副本
CREATE UNIQUE INDEX "uk_im_oss_file_owner_identifier" ON "public"."im_oss_file" USING btree ("owner_id", "identifier");
CREATE INDEX "idx_im_oss_file_identifier" ON "public"."im_oss_file" USING btree ("identifier");
CREATE INDEX "idx_im_oss_file_finish_time" ON "public"."im_oss_file" USING btree ("is_finish", "create_time");
-- 物理对象键全局唯一，扫描链路据此精确定位文件行
CREATE UNIQUE INDEX "uk_im_oss_file_bucket_object" ON "public"."im_oss_file" USING btree ("bucket_name", "object_key");
CREATE INDEX "idx_im_oss_file_scan_status" ON "public"."im_oss_file" USING btree ("is_finish", "scan_status");

COMMENT ON TABLE "public"."im_oss_file" IS '业务含义：OSS 文件元数据表；取值范围：每个属主每份文件一行；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_oss_file"."owner_id" IS '业务含义：属主用户id（文件所有者）；取值范围：对象级授权与租户去重维度，系统/历史数据可空；单位：无；必填：否；默认值：无';
COMMENT ON COLUMN "public"."im_oss_file"."identifier" IS '业务含义：文件唯一标识（MD5），与 owner_id 组成唯一键；取值范围：长度<=64；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_oss_file"."is_finish" IS '业务含义：是否已完成上传；取值范围：0否/1是；单位：无；必填：否；默认值：0';
COMMENT ON COLUMN "public"."im_oss_file"."scan_status" IS '业务含义：病毒扫描状态；取值范围：PENDING/SCANNING/PASSED/INFECTED/FAILED；单位：无；必填：否；默认值：NULL（未开启扫描/历史数据）';

-- ----------------------------
-- Table structure for im_oss_scan_task
-- ----------------------------
CREATE TABLE "public"."im_oss_scan_task" (
                                       "id" varchar(36) COLLATE "pg_catalog"."default" NOT NULL,
                                       "event_id" varchar(64) COLLATE "pg_catalog"."default" NOT NULL,
                                       "identifier" varchar(64) COLLATE "pg_catalog"."default" NOT NULL,
                                       "bucket_name" varchar(128) COLLATE "pg_catalog"."default",
                                       "object_key" varchar(512) COLLATE "pg_catalog"."default",
                                       "scan_status" varchar(16) COLLATE "pg_catalog"."default" NOT NULL,
                                       "signature" varchar(255) COLLATE "pg_catalog"."default",
                                       "retry_count" int4 NOT NULL DEFAULT 0,
                                       "scanner_node" varchar(128) COLLATE "pg_catalog"."default",
                                       "failure_reason" varchar(512) COLLATE "pg_catalog"."default",
                                       "create_time" timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
                                       "update_time" timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
);

ALTER TABLE "public"."im_oss_scan_task" ADD CONSTRAINT "pk_im_oss_scan_task" PRIMARY KEY ("id");
CREATE UNIQUE INDEX "uk_im_oss_scan_task_event_id" ON "public"."im_oss_scan_task" USING btree ("event_id");
CREATE INDEX "idx_im_oss_scan_task_identifier" ON "public"."im_oss_scan_task" USING btree ("identifier");
CREATE INDEX "idx_im_oss_scan_task_status_time" ON "public"."im_oss_scan_task" USING btree ("scan_status", "update_time");

COMMENT ON TABLE "public"."im_oss_scan_task" IS '业务含义：OSS 病毒扫描任务台账；取值范围：一次扫描触发一行；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_oss_scan_task"."event_id" IS '业务含义：幂等事件id；取值范围：唯一；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_oss_scan_task"."identifier" IS '业务含义：文件唯一标识（MD5），关联 im_oss_file.identifier；取值范围：长度<=64；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_oss_scan_task"."scan_status" IS '业务含义：任务状态；取值范围：PENDING/SCANNING/PASSED/INFECTED/FAILED；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_oss_scan_task"."scanner_node" IS '业务含义：领取并执行扫描的节点标识；取值范围：主机:实例短id；单位：无；必填：否；默认值：无';

-- ----------------------------
-- Table structure for im_oss_file_image
-- ----------------------------
CREATE TABLE "public"."im_oss_file_image" (
                                             "id" varchar(36) COLLATE "pg_catalog"."default" NOT NULL,
                                             "upload_id" varchar(128) COLLATE "pg_catalog"."default",
                                             "bucket_name" varchar(128) COLLATE "pg_catalog"."default",
                                             "identifier" varchar(64) COLLATE "pg_catalog"."default" NOT NULL,
                                             "file_name" varchar(512) COLLATE "pg_catalog"."default",
                                             "file_type" varchar(128) COLLATE "pg_catalog"."default",
                                             "object_key" varchar(512) COLLATE "pg_catalog"."default",
                                             "content_type" varchar(128) COLLATE "pg_catalog"."default",
                                             "suffix" varchar(10) COLLATE "pg_catalog"."default",
                                             "file_size" int8,
                                             "has_thumbnail" bool,
                                             "review_status" varchar(32) COLLATE "pg_catalog"."default",
                                             "review_provider" varchar(64) COLLATE "pg_catalog"."default",
                                             "review_label" varchar(64) COLLATE "pg_catalog"."default",
                                             "review_score" double precision,
                                             "review_detail" text COLLATE "pg_catalog"."default",
                                             "review_time" timestamp(3),
                                             "create_time" timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
);

ALTER TABLE "public"."im_oss_file_image" ADD CONSTRAINT "pk_im_oss_file_image" PRIMARY KEY ("id");
CREATE UNIQUE INDEX "uk_im_oss_file_image_identifier" ON "public"."im_oss_file_image" USING btree ("identifier");
CREATE INDEX "idx_im_oss_file_image_review_status" ON "public"."im_oss_file_image" USING btree ("review_status", "review_time");

COMMENT ON TABLE "public"."im_oss_file_image" IS '业务含义：OSS 图片/媒体文件元数据表；取值范围：每个图片/媒体文件一行；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_oss_file_image"."identifier" IS '业务含义：文件唯一标识（MD5）；取值范围：长度<=64；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN "public"."im_oss_file_image"."has_thumbnail" IS '业务含义：是否生成缩略图；取值范围：false否/true是；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_oss_file_image"."review_status" IS '业务含义：图片审核状态；取值范围：SKIPPED/PASS/REVIEW/BLOCK/ERROR；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_oss_file_image"."review_provider" IS '业务含义：图片审核服务提供方；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_oss_file_image"."review_label" IS '业务含义：图片审核最高风险标签；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_oss_file_image"."review_score" IS '业务含义：图片审核最高风险分数；取值范围：0.000000-1.000000；单位：概率；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_oss_file_image"."review_detail" IS '业务含义：图片审核原始明细；取值范围：文本；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN "public"."im_oss_file_image"."review_time" IS '业务含义：图片审核时间；取值范围：时间戳；单位：无；必填：否；默认值：NULL';

-- ----------------------------
-- Table structure for im_call_record（通话记录 CDR，每通一条）
-- 权威定义见 deploy/sql/18-core-call.sql；此处随分片引导脚本同步。
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_call_record";
CREATE TABLE "public"."im_call_record" (
    "id"                bigserial    NOT NULL,
    "room_id"           varchar(128) COLLATE "pg_catalog"."default" NOT NULL,
    "provider"          varchar(16)  COLLATE "pg_catalog"."default" NOT NULL,
    "chat_type"         int2         NOT NULL DEFAULT 1,
    "initiator_id"      int8,
    "participant_ids"   json         NOT NULL,
    "participant_count" int4         NOT NULL DEFAULT 0,
    "start_time"        timestamp(3) NOT NULL,
    "end_time"          timestamp(3),
    "duration_sec"      int4         NOT NULL DEFAULT 0,
    "status"            int2         NOT NULL DEFAULT 0,
    "shard_key"         int8         NOT NULL DEFAULT 0,
    "creator"           varchar(64)  COLLATE "pg_catalog"."default" NOT NULL DEFAULT ''::character varying,
    "create_time"       timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "updater"           varchar(64)  COLLATE "pg_catalog"."default" NOT NULL DEFAULT ''::character varying,
    "update_time"       timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "deleted"           bool         NOT NULL DEFAULT false,
    "deleted_time"      timestamp(3),
    "deleter"           varchar(64)  COLLATE "pg_catalog"."default",
    "version"           int4         NOT NULL DEFAULT 0,
    CONSTRAINT "pk_im_call_record" PRIMARY KEY ("id")
);
CREATE INDEX "idx_im_call_record_room" ON "public"."im_call_record" ("room_id");
CREATE INDEX "idx_im_call_record_initiator" ON "public"."im_call_record" ("initiator_id");
CREATE INDEX "idx_im_call_record_start" ON "public"."im_call_record" ("start_time");
COMMENT ON COLUMN "public"."im_call_record"."id" IS '主键ID（自增）';
COMMENT ON COLUMN "public"."im_call_record"."room_id" IS '房间号（1:1 为 p2p-<两 id 字典序>，群为 groupId）';
COMMENT ON COLUMN "public"."im_call_record"."provider" IS '媒体后端';
COMMENT ON COLUMN "public"."im_call_record"."chat_type" IS '通话类型：1单聊/2群聊';
COMMENT ON COLUMN "public"."im_call_record"."initiator_id" IS '发起人（首个加入者）用户ID';
COMMENT ON COLUMN "public"."im_call_record"."participant_ids" IS '参与者userId列表（JSON，冗余便于展示）';
COMMENT ON COLUMN "public"."im_call_record"."participant_count" IS '峰值参与人数';
COMMENT ON COLUMN "public"."im_call_record"."start_time" IS '通话开始（首个加入，服务端时钟）';
COMMENT ON COLUMN "public"."im_call_record"."end_time" IS '通话结束（房间清空）';
COMMENT ON COLUMN "public"."im_call_record"."duration_sec" IS '通话时长（秒，服务端计算）';
COMMENT ON COLUMN "public"."im_call_record"."status" IS '状态：0已完成/1未接通/2异常结束';
COMMENT ON TABLE "public"."im_call_record" IS '音视频通话记录（CDR，每通一条）';

-- ----------------------------
-- Table structure for im_call_participant（参与者进出明细，每人一条）
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_call_participant";
CREATE TABLE "public"."im_call_participant" (
    "id"             bigserial    NOT NULL,
    "call_record_id" int8         NOT NULL,
    "room_id"        varchar(128) COLLATE "pg_catalog"."default" NOT NULL,
    "user_id"        int8         NOT NULL,
    "join_time"      timestamp(3) NOT NULL,
    "leave_time"     timestamp(3),
    "duration_sec"   int4         NOT NULL DEFAULT 0,
    "leave_reason"   varchar(32)  COLLATE "pg_catalog"."default",
    "shard_key"      int8         NOT NULL DEFAULT 0,
    "creator"        varchar(64)  COLLATE "pg_catalog"."default" NOT NULL DEFAULT ''::character varying,
    "create_time"    timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "updater"        varchar(64)  COLLATE "pg_catalog"."default" NOT NULL DEFAULT ''::character varying,
    "update_time"    timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "deleted"        bool         NOT NULL DEFAULT false,
    "deleted_time"   timestamp(3),
    "deleter"        varchar(64)  COLLATE "pg_catalog"."default",
    "version"        int4         NOT NULL DEFAULT 0,
    CONSTRAINT "pk_im_call_participant" PRIMARY KEY ("id")
);
CREATE INDEX "idx_im_call_participant_record" ON "public"."im_call_participant" ("call_record_id");
CREATE INDEX "idx_im_call_participant_user" ON "public"."im_call_participant" ("user_id");
COMMENT ON COLUMN "public"."im_call_participant"."call_record_id" IS '关联的通话记录ID（im_call_record.id）';
COMMENT ON COLUMN "public"."im_call_participant"."leave_reason" IS '离开原因';
COMMENT ON TABLE "public"."im_call_participant" IS '通话参与者进出明细（每人一条）';

-- ----------------------------
-- Foreign Keys structure for table im_auth_token
-- ----------------------------
ALTER TABLE "public"."im_auth_token" ADD CONSTRAINT "fk_im_auth_token_device" FOREIGN KEY ("device_id") REFERENCES "public"."im_user_device" ("device_id") ON DELETE NO ACTION ON UPDATE NO ACTION;
ALTER TABLE "public"."im_auth_token" ADD CONSTRAINT "fk_im_auth_token_user" FOREIGN KEY ("user_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;

-- ----------------------------
-- Foreign Keys structure for table im_chat
-- ----------------------------
ALTER TABLE "public"."im_chat" ADD CONSTRAINT "fk_im_chat_session" FOREIGN KEY ("session_id") REFERENCES "public"."im_session" ("session_id") ON DELETE NO ACTION ON UPDATE NO ACTION;
ALTER TABLE "public"."im_chat" ADD CONSTRAINT "fk_im_chat_user" FOREIGN KEY ("owner_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;

-- ----------------------------
-- Foreign Keys structure for table im_enum_dict_item
-- ----------------------------
ALTER TABLE "public"."im_enum_dict_item" ADD CONSTRAINT "fk_im_enum_dict_item_dict" FOREIGN KEY ("dict_id") REFERENCES "public"."im_enum_dict" ("dict_id") ON DELETE NO ACTION ON UPDATE NO ACTION;
COMMENT ON CONSTRAINT "fk_im_enum_dict_item_dict" ON "public"."im_enum_dict_item" IS '业务含义：字典项归属字典外键；取值范围：dict_id 必须存在；单位：无；必填：是；默认值：无';

-- ----------------------------
-- Foreign Keys structure for table im_friend_apply
-- ----------------------------
ALTER TABLE "public"."im_friend_apply" ADD CONSTRAINT "fk_im_friend_apply_handle" FOREIGN KEY ("handle_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;
ALTER TABLE "public"."im_friend_apply" ADD CONSTRAINT "fk_im_friend_apply_target" FOREIGN KEY ("target_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;
ALTER TABLE "public"."im_friend_apply" ADD CONSTRAINT "fk_im_friend_apply_user" FOREIGN KEY ("user_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;

-- ----------------------------
-- Foreign Keys structure for table im_friend_blacklist
-- ----------------------------
ALTER TABLE "public"."im_friend_blacklist" ADD CONSTRAINT "fk_im_friend_blacklist_target" FOREIGN KEY ("target_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;
ALTER TABLE "public"."im_friend_blacklist" ADD CONSTRAINT "fk_im_friend_blacklist_user" FOREIGN KEY ("user_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;

-- ----------------------------
-- Foreign Keys structure for table im_friend_relation
-- ----------------------------
ALTER TABLE "public"."im_friend_relation" ADD CONSTRAINT "fk_im_friend_relation_friend" FOREIGN KEY ("friend_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;
ALTER TABLE "public"."im_friend_relation" ADD CONSTRAINT "fk_im_friend_relation_user" FOREIGN KEY ("user_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;
COMMENT ON CONSTRAINT "fk_im_friend_relation_friend" ON "public"."im_friend_relation" IS '业务含义：好友关系指向好友用户外键；取值范围：friend_id 必须存在；单位：无；必填：是；默认值：无';
COMMENT ON CONSTRAINT "fk_im_friend_relation_user" ON "public"."im_friend_relation" IS '业务含义：好友关系归属用户外键；取值范围：user_id 必须存在；单位：无；必填：是；默认值：无';

-- ----------------------------
-- Foreign Keys structure for table im_friend_relation_ext
-- ----------------------------
ALTER TABLE "public"."im_friend_relation_ext" ADD CONSTRAINT "fk_im_friend_relation_ext_friend" FOREIGN KEY ("friend_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;
ALTER TABLE "public"."im_friend_relation_ext" ADD CONSTRAINT "fk_im_friend_relation_ext_user" FOREIGN KEY ("user_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;

-- ----------------------------
-- Foreign Keys structure for table im_group_apply
-- ----------------------------
ALTER TABLE "public"."im_group_apply" ADD CONSTRAINT "fk_im_group_apply_group" FOREIGN KEY ("group_id") REFERENCES "public"."im_group_base" ("group_id") ON DELETE NO ACTION ON UPDATE NO ACTION;
ALTER TABLE "public"."im_group_apply" ADD CONSTRAINT "fk_im_group_apply_operator" FOREIGN KEY ("operator_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;
ALTER TABLE "public"."im_group_apply" ADD CONSTRAINT "fk_im_group_apply_user" FOREIGN KEY ("apply_user_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;

-- ----------------------------
-- Foreign Keys structure for table im_group_base
-- ----------------------------
ALTER TABLE "public"."im_group_base" ADD CONSTRAINT "fk_im_group_base_owner" FOREIGN KEY ("owner_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;
COMMENT ON CONSTRAINT "fk_im_group_base_owner" ON "public"."im_group_base" IS '业务含义：群主引用用户外键；取值范围：owner_id 必须存在；单位：无；必填：是；默认值：无';

-- ----------------------------
-- Foreign Keys structure for table im_group_ext
-- ----------------------------
ALTER TABLE "public"."im_group_ext" ADD CONSTRAINT "fk_im_group_ext_group" FOREIGN KEY ("group_id") REFERENCES "public"."im_group_base" ("group_id") ON DELETE NO ACTION ON UPDATE NO ACTION;

-- ----------------------------
-- Foreign Keys structure for table im_group_forbid
-- ----------------------------
ALTER TABLE "public"."im_group_forbid" ADD CONSTRAINT "fk_im_group_forbid_group" FOREIGN KEY ("group_id") REFERENCES "public"."im_group_base" ("group_id") ON DELETE NO ACTION ON UPDATE NO ACTION;
ALTER TABLE "public"."im_group_forbid" ADD CONSTRAINT "fk_im_group_forbid_lifter" FOREIGN KEY ("lift_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;
ALTER TABLE "public"."im_group_forbid" ADD CONSTRAINT "fk_im_group_forbid_operator" FOREIGN KEY ("forbid_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;

-- ----------------------------
-- Foreign Keys structure for table im_group_member
-- ----------------------------
ALTER TABLE "public"."im_group_member" ADD CONSTRAINT "fk_im_group_member_group" FOREIGN KEY ("group_id") REFERENCES "public"."im_group_base" ("group_id") ON DELETE NO ACTION ON UPDATE NO ACTION;
ALTER TABLE "public"."im_group_member" ADD CONSTRAINT "fk_im_group_member_inviter" FOREIGN KEY ("inviter_user_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;
ALTER TABLE "public"."im_group_member" ADD CONSTRAINT "fk_im_group_member_user" FOREIGN KEY ("user_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;

-- ----------------------------
-- Foreign Keys structure for table im_group_member_log
-- ----------------------------
ALTER TABLE "public"."im_group_member_log" ADD CONSTRAINT "fk_im_group_member_log_group" FOREIGN KEY ("group_id") REFERENCES "public"."im_group_base" ("group_id") ON DELETE NO ACTION ON UPDATE NO ACTION;
ALTER TABLE "public"."im_group_member_log" ADD CONSTRAINT "fk_im_group_member_log_operator" FOREIGN KEY ("operator_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;
ALTER TABLE "public"."im_group_member_log" ADD CONSTRAINT "fk_im_group_member_log_user" FOREIGN KEY ("user_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;

-- ----------------------------
-- Foreign Keys structure for table im_group_member_policy
-- ----------------------------
ALTER TABLE "public"."im_group_member_policy" ADD CONSTRAINT "fk_im_group_member_policy_group" FOREIGN KEY ("group_id") REFERENCES "public"."im_group_base" ("group_id") ON DELETE NO ACTION ON UPDATE NO ACTION;
ALTER TABLE "public"."im_group_member_policy" ADD CONSTRAINT "fk_im_group_member_policy_user" FOREIGN KEY ("user_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;

-- ----------------------------
-- Foreign Keys structure for table im_group_notice
-- ----------------------------
ALTER TABLE "public"."im_group_notice" ADD CONSTRAINT "fk_im_group_notice_group" FOREIGN KEY ("group_id") REFERENCES "public"."im_group_base" ("group_id") ON DELETE NO ACTION ON UPDATE NO ACTION;
ALTER TABLE "public"."im_group_notice" ADD CONSTRAINT "fk_im_group_notice_publisher" FOREIGN KEY ("publisher_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;

-- ----------------------------
-- Foreign Keys structure for table im_message_delivery
-- ----------------------------
ALTER TABLE "public"."im_message_delivery" ADD CONSTRAINT "fk_im_message_delivery_user" FOREIGN KEY ("user_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;

-- ----------------------------
-- Foreign Keys structure for table im_offline_message
-- ----------------------------
ALTER TABLE "public"."im_offline_message" ADD CONSTRAINT "fk_im_offline_message_user" FOREIGN KEY ("user_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;

-- ----------------------------
-- Foreign Keys structure for table im_private_message
-- ----------------------------
ALTER TABLE "public"."im_private_message" ADD CONSTRAINT "fk_im_private_message_from_user" FOREIGN KEY ("from_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;
ALTER TABLE "public"."im_private_message" ADD CONSTRAINT "fk_im_private_message_to_user" FOREIGN KEY ("to_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;
ALTER TABLE "public"."im_private_message" ADD CONSTRAINT "fk_im_private_message_session" FOREIGN KEY ("session_id") REFERENCES "public"."im_session" ("session_id") ON DELETE NO ACTION ON UPDATE NO ACTION;

-- ----------------------------
-- Foreign Keys structure for table im_group_message
-- ----------------------------
ALTER TABLE "public"."im_group_message" ADD CONSTRAINT "fk_im_group_message_from_user" FOREIGN KEY ("from_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;
ALTER TABLE "public"."im_group_message" ADD CONSTRAINT "fk_im_group_message_group" FOREIGN KEY ("group_id") REFERENCES "public"."im_group_base" ("group_id") ON DELETE NO ACTION ON UPDATE NO ACTION;
ALTER TABLE "public"."im_group_message" ADD CONSTRAINT "fk_im_group_message_session" FOREIGN KEY ("session_id") REFERENCES "public"."im_session" ("session_id") ON DELETE NO ACTION ON UPDATE NO ACTION;

-- ----------------------------
-- Foreign Keys structure for table im_sensitive_word
-- ----------------------------
ALTER TABLE "public"."im_sensitive_word" ADD CONSTRAINT "fk_im_sensitive_word_type" FOREIGN KEY ("type_id") REFERENCES "public"."im_sensitive_word_type" ("id") ON DELETE NO ACTION ON UPDATE NO ACTION;
COMMENT ON CONSTRAINT "fk_im_sensitive_word_type" ON "public"."im_sensitive_word" IS '业务含义：敏感词类型外键；取值范围：type_id 必须存在；单位：无；必填：是；默认值：无';

-- ----------------------------
-- Foreign Keys structure for table im_session
-- ----------------------------
ALTER TABLE "public"."im_session" ADD CONSTRAINT "fk_im_session_group" FOREIGN KEY ("group_id") REFERENCES "public"."im_group_base" ("group_id") ON DELETE NO ACTION ON UPDATE NO ACTION;
ALTER TABLE "public"."im_session" ADD CONSTRAINT "fk_im_session_user_a" FOREIGN KEY ("user_a_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;
ALTER TABLE "public"."im_session" ADD CONSTRAINT "fk_im_session_user_b" FOREIGN KEY ("user_b_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;

-- ----------------------------
-- Foreign Keys structure for table im_session_read_cursor
-- ----------------------------
ALTER TABLE "public"."im_session_read_cursor" ADD CONSTRAINT "fk_im_session_read_cursor_session" FOREIGN KEY ("session_id") REFERENCES "public"."im_session" ("session_id") ON DELETE NO ACTION ON UPDATE NO ACTION;
ALTER TABLE "public"."im_session_read_cursor" ADD CONSTRAINT "fk_im_session_read_cursor_user" FOREIGN KEY ("owner_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;

-- ----------------------------
-- Foreign Keys structure for table im_sticker
-- ----------------------------
ALTER TABLE "public"."im_sticker" ADD CONSTRAINT "fk_im_sticker_pack" FOREIGN KEY ("pack_id") REFERENCES "public"."im_sticker_pack" ("id") ON DELETE CASCADE ON UPDATE NO ACTION;

-- ----------------------------
-- Foreign Keys structure for table im_system_notice_user
-- ----------------------------
ALTER TABLE "public"."im_system_notice_user" ADD CONSTRAINT "fk_im_system_notice_user_notice" FOREIGN KEY ("notice_id") REFERENCES "public"."im_system_notice" ("notice_id") ON DELETE NO ACTION ON UPDATE NO ACTION;
ALTER TABLE "public"."im_system_notice_user" ADD CONSTRAINT "fk_im_system_notice_user_user" FOREIGN KEY ("user_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;

-- ----------------------------
-- Foreign Keys structure for table im_user_data
-- ----------------------------
ALTER TABLE "public"."im_user_data" ADD CONSTRAINT "fk_im_user_data_user" FOREIGN KEY ("user_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;
COMMENT ON CONSTRAINT "fk_im_user_data_user" ON "public"."im_user_data" IS '业务含义：用户资料归属用户外键；取值范围：user_id 必须存在；单位：无；必填：是；默认值：无';

-- ----------------------------
-- Foreign Keys structure for table im_user_device
-- ----------------------------
ALTER TABLE "public"."im_user_device" ADD CONSTRAINT "fk_im_user_device_user" FOREIGN KEY ("user_id") REFERENCES "public"."im_user" ("user_id") ON DELETE NO ACTION ON UPDATE NO ACTION;
COMMENT ON CONSTRAINT "fk_im_user_device_user" ON "public"."im_user_device" IS '业务含义：设备归属用户外键；取值范围：user_id 必须存在；单位：无；必填：是；默认值：无';

-- ----------------------------
-- Table structure for im_sms_send_log（短信发送记录；权威 DDL 见 deploy/sql/22-core-sms-log.sql）
-- 审计表刻意不设外键(fail-open,落库不因 user 缺失受阻);随分片引导脚本同步。
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_sms_send_log";
CREATE TABLE "public"."im_sms_send_log" (
    "id"           bigserial    NOT NULL,
    "task_id"      varchar(64)  COLLATE "pg_catalog"."default" NOT NULL,
    "phone_hash"   varchar(64)  COLLATE "pg_catalog"."default" NOT NULL,
    "phone_masked" varchar(20)  COLLATE "pg_catalog"."default" NOT NULL,
    "country_code" varchar(8)   COLLATE "pg_catalog"."default",
    "scene"        varchar(32)  COLLATE "pg_catalog"."default" NOT NULL DEFAULT 'LOGIN',
    "lane"         varchar(16)  COLLATE "pg_catalog"."default",
    "channel"      varchar(32)  COLLATE "pg_catalog"."default",
    "status"       varchar(16)  COLLATE "pg_catalog"."default" NOT NULL DEFAULT 'ACCEPTED',
    "attempts"     int4         NOT NULL DEFAULT 0,
    "error_code"   varchar(64)  COLLATE "pg_catalog"."default",
    "error_msg"    varchar(256) COLLATE "pg_catalog"."default",
    "client_ip"    varchar(64)  COLLATE "pg_catalog"."default",
    "device_id"    varchar(128) COLLATE "pg_catalog"."default",
    "accepted_at"  timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "sent_at"      timestamp(3),
    "shard_key"    int8         NOT NULL DEFAULT 0,
    "creator"      varchar(64)  COLLATE "pg_catalog"."default" NOT NULL DEFAULT ''::character varying,
    "create_time"  timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "updater"      varchar(64)  COLLATE "pg_catalog"."default" NOT NULL DEFAULT ''::character varying,
    "update_time"  timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "deleted"      bool         NOT NULL DEFAULT false,
    CONSTRAINT "pk_im_sms_send_log" PRIMARY KEY ("id")
);
CREATE UNIQUE INDEX "uk_im_sms_send_log_task" ON "public"."im_sms_send_log" ("task_id");
CREATE INDEX "idx_im_sms_send_log_phone" ON "public"."im_sms_send_log" ("phone_hash", "create_time" DESC);
CREATE INDEX "idx_im_sms_send_log_status" ON "public"."im_sms_send_log" ("status", "create_time" DESC);
CREATE INDEX "idx_im_sms_send_log_channel" ON "public"."im_sms_send_log" ("channel", "create_time" DESC);
CREATE INDEX "idx_im_sms_send_log_time" ON "public"."im_sms_send_log" ("create_time" DESC);

-- ----------------------------
-- Table structure for im_email_send_log（邮件发送记录；权威 DDL 见 deploy/sql/24-core-email-log.sql）
-- 审计表不设外键(fail-open)；随分片引导脚本同步。
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_email_send_log";
CREATE TABLE "public"."im_email_send_log" (
    "id"            bigserial    NOT NULL,
    "task_id"       varchar(64)  COLLATE "pg_catalog"."default" NOT NULL,
    "email_hash"    varchar(64)  COLLATE "pg_catalog"."default" NOT NULL,
    "email_masked"  varchar(128) COLLATE "pg_catalog"."default" NOT NULL,
    "template_code" varchar(64)  COLLATE "pg_catalog"."default",
    "scene"         varchar(32)  COLLATE "pg_catalog"."default" NOT NULL DEFAULT 'NOTIFY',
    "subject"       varchar(255) COLLATE "pg_catalog"."default",
    "status"        varchar(16)  COLLATE "pg_catalog"."default" NOT NULL DEFAULT 'SENT',
    "error_msg"     varchar(256) COLLATE "pg_catalog"."default",
    "sent_at"       timestamp(3),
    "shard_key"     int8         NOT NULL DEFAULT 0,
    "creator"       varchar(64)  COLLATE "pg_catalog"."default" NOT NULL DEFAULT ''::character varying,
    "create_time"   timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "updater"       varchar(64)  COLLATE "pg_catalog"."default" NOT NULL DEFAULT ''::character varying,
    "update_time"   timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "deleted"       bool         NOT NULL DEFAULT false,
    CONSTRAINT "pk_im_email_send_log" PRIMARY KEY ("id")
);
CREATE UNIQUE INDEX "uk_im_email_send_log_task" ON "public"."im_email_send_log" ("task_id");
CREATE INDEX "idx_im_email_send_log_email" ON "public"."im_email_send_log" ("email_hash", "create_time" DESC);
CREATE INDEX "idx_im_email_send_log_status" ON "public"."im_email_send_log" ("status", "create_time" DESC);
CREATE INDEX "idx_im_email_send_log_time" ON "public"."im_email_send_log" ("create_time" DESC);

-- ----------------------------
-- Table structure for im_login_audit（登录审计；权威 DDL 见 deploy/sql/23-core-login-audit.sql）
-- 审计表无外键(fail-open)；随分片引导脚本同步。
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_login_audit";
CREATE TABLE "public"."im_login_audit" (
    "id"             bigserial    NOT NULL,
    "user_id"        int8,
    "principal_hash" varchar(64)  COLLATE "pg_catalog"."default",
    "auth_type"      varchar(16)  COLLATE "pg_catalog"."default",
    "result"         varchar(16)  COLLATE "pg_catalog"."default" NOT NULL,
    "fail_code"      varchar(32)  COLLATE "pg_catalog"."default",
    "client_ip"      varchar(64)  COLLATE "pg_catalog"."default",
    "region_id"      int4,
    "device_key"     varchar(128) COLLATE "pg_catalog"."default",
    "device_name"    varchar(128) COLLATE "pg_catalog"."default",
    "device_type"    varchar(16)  COLLATE "pg_catalog"."default",
    "risk_level"     varchar(16)  COLLATE "pg_catalog"."default" NOT NULL DEFAULT 'LOW',
    "anomalies"      varchar(256) COLLATE "pg_catalog"."default",
    "login_time"     timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "shard_key"      int8         NOT NULL DEFAULT 0,
    "creator"        varchar(64)  COLLATE "pg_catalog"."default" NOT NULL DEFAULT ''::character varying,
    "create_time"    timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "updater"        varchar(64)  COLLATE "pg_catalog"."default" NOT NULL DEFAULT ''::character varying,
    "update_time"    timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "deleted"        bool         NOT NULL DEFAULT false,
    CONSTRAINT "pk_im_login_audit" PRIMARY KEY ("id")
);
CREATE INDEX "idx_im_login_audit_user" ON "public"."im_login_audit" ("user_id", "create_time" DESC);
CREATE INDEX "idx_im_login_audit_ip" ON "public"."im_login_audit" ("client_ip", "create_time" DESC);
CREATE INDEX "idx_im_login_audit_risk" ON "public"."im_login_audit" ("risk_level", "create_time" DESC);
CREATE INDEX "idx_im_login_audit_result" ON "public"."im_login_audit" ("result", "create_time" DESC);
CREATE INDEX "idx_im_login_audit_time" ON "public"."im_login_audit" ("create_time" DESC);

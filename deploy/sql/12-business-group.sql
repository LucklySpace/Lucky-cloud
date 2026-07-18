-- ============================================================
-- Lucky Cloud · 业务 · 群组域（群 / 扩展 / 成员 / 申请 / 公告 / 封禁 / 成员策略 / 成员日志）
-- 列注释：业务含义[：码值][（单位…）]；默认值/必填见 DDL。
-- ============================================================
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

COMMENT ON COLUMN "public"."im_group_apply"."id" IS '主键ID（雪花ID）';
COMMENT ON COLUMN "public"."im_group_apply"."apply_id" IS '申请单号（雪花ID）';
COMMENT ON COLUMN "public"."im_group_apply"."group_id" IS '群ID';
COMMENT ON COLUMN "public"."im_group_apply"."apply_user_id" IS '申请人ID';
COMMENT ON COLUMN "public"."im_group_apply"."apply_reason" IS '申请理由';
COMMENT ON COLUMN "public"."im_group_apply"."invite_status" IS '状态：0待处理/1已同意/2已拒绝/3已过期/4已撤销';
COMMENT ON COLUMN "public"."im_group_apply"."operator_id" IS '处理人ID';
COMMENT ON COLUMN "public"."im_group_apply"."handle_time" IS '处理时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_group_apply"."handle_remark" IS '处理备注';
COMMENT ON COLUMN "public"."im_group_apply"."expire_time" IS '过期时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_group_apply"."shard_key" IS '分片键预留';
COMMENT ON COLUMN "public"."im_group_apply"."creator" IS '创建者';
COMMENT ON COLUMN "public"."im_group_apply"."create_time" IS '创建时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_group_apply"."updater" IS '更新者';
COMMENT ON COLUMN "public"."im_group_apply"."update_time" IS '更新时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_group_apply"."deleted" IS '是否删除（软删除）';
COMMENT ON COLUMN "public"."im_group_apply"."deleted_time" IS '删除时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_group_apply"."deleter" IS '删除人';
COMMENT ON COLUMN "public"."im_group_apply"."version" IS '版本号（乐观锁）';
COMMENT ON TABLE "public"."im_group_apply" IS '群申请记录表';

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

COMMENT ON COLUMN "public"."im_group_base"."group_id" IS '群ID（雪花ID）';
COMMENT ON COLUMN "public"."im_group_base"."group_type" IS '群类型：1群聊/2聊天室/3频道';
COMMENT ON COLUMN "public"."im_group_base"."group_status" IS '群状态：-1已删除/0已封禁/1正常/2已合并';
COMMENT ON COLUMN "public"."im_group_base"."group_name" IS '群名称';
COMMENT ON COLUMN "public"."im_group_base"."group_avatar" IS '群头像URL';
COMMENT ON COLUMN "public"."im_group_base"."owner_id" IS '群主用户ID';
COMMENT ON COLUMN "public"."im_group_base"."max_member_count" IS '最大成员数（单位：人）';
COMMENT ON COLUMN "public"."im_group_base"."member_count" IS '当前成员数（单位：人）';
COMMENT ON COLUMN "public"."im_group_base"."last_message_time" IS '最后消息时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_group_base"."last_message_id" IS '最后消息ID';
COMMENT ON COLUMN "public"."im_group_base"."notice_version" IS '公告版本号';
COMMENT ON COLUMN "public"."im_group_base"."group_remark" IS '群备注';
COMMENT ON COLUMN "public"."im_group_base"."shard_key" IS '分片键预留';
COMMENT ON COLUMN "public"."im_group_base"."creator" IS '创建者';
COMMENT ON COLUMN "public"."im_group_base"."create_time" IS '创建时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_group_base"."updater" IS '更新者';
COMMENT ON COLUMN "public"."im_group_base"."update_time" IS '更新时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_group_base"."deleted" IS '是否删除（软删除）';
COMMENT ON COLUMN "public"."im_group_base"."deleted_time" IS '删除时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_group_base"."deleter" IS '删除人';
COMMENT ON COLUMN "public"."im_group_base"."version" IS '版本号（乐观锁）';
COMMENT ON TABLE "public"."im_group_base" IS '群组基础表';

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

COMMENT ON COLUMN "public"."im_group_ext"."group_id" IS '群ID';
COMMENT ON COLUMN "public"."im_group_ext"."allow_mute" IS '是否允许发言：0否/1是';
COMMENT ON COLUMN "public"."im_group_ext"."allow_image" IS '是否允许发图片：0否/1是';
COMMENT ON COLUMN "public"."im_group_ext"."allow_voice" IS '是否允许发语音：0否/1是';
COMMENT ON COLUMN "public"."im_group_ext"."join_type" IS '入群方式：1自由加入/2审核加入/3邀请加入';
COMMENT ON COLUMN "public"."im_group_ext"."invite_type" IS '邀请方式：1群主/管理员可邀请/2所有成员可邀请';
COMMENT ON COLUMN "public"."im_group_ext"."search_type" IS '搜索权限：0不可搜索/1可搜索';
COMMENT ON COLUMN "public"."im_group_ext"."allow_at_all" IS '是否允许@全体成员：0否/1是';
COMMENT ON COLUMN "public"."im_group_ext"."allow_recall" IS '是否允许撤回消息：0否/1是';
COMMENT ON COLUMN "public"."im_group_ext"."recall_timeout_sec" IS '撤回时间窗口（单位：秒）';
COMMENT ON COLUMN "public"."im_group_ext"."is_mute_all" IS '是否全员禁言：0否/1是';
COMMENT ON COLUMN "public"."im_group_ext"."mute_all_until" IS '全员禁言截止时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_group_ext"."max_statement" IS '最大发言限制（单位：条）';
COMMENT ON COLUMN "public"."im_group_ext"."allow_image_level" IS '允许发图等级';
COMMENT ON COLUMN "public"."im_group_ext"."allow_voice_level" IS '允许发语音等级';
COMMENT ON COLUMN "public"."im_group_ext"."allow_mute_level" IS '允许发言等级';
COMMENT ON COLUMN "public"."im_group_ext"."shard_key" IS '分片键预留';
COMMENT ON COLUMN "public"."im_group_ext"."creator" IS '创建者';
COMMENT ON COLUMN "public"."im_group_ext"."create_time" IS '创建时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_group_ext"."updater" IS '更新者';
COMMENT ON COLUMN "public"."im_group_ext"."update_time" IS '更新时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_group_ext"."deleted" IS '是否删除（软删除）';
COMMENT ON COLUMN "public"."im_group_ext"."deleted_time" IS '删除时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_group_ext"."deleter" IS '删除人';
COMMENT ON COLUMN "public"."im_group_ext"."version" IS '版本号（乐观锁）';
COMMENT ON TABLE "public"."im_group_ext" IS '群组扩展配置表';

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

COMMENT ON COLUMN "public"."im_group_forbid"."id" IS '主键ID（雪花ID）';
COMMENT ON COLUMN "public"."im_group_forbid"."group_id" IS '群ID';
COMMENT ON COLUMN "public"."im_group_forbid"."forbid_status" IS '封禁状态：1封禁中/0已解除';
COMMENT ON COLUMN "public"."im_group_forbid"."forbid_id" IS '操作人ID';
COMMENT ON COLUMN "public"."im_group_forbid"."forbid_time" IS '封禁时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_group_forbid"."forbid_cause" IS '封禁原因';
COMMENT ON COLUMN "public"."im_group_forbid"."lift_id" IS '解封人ID';
COMMENT ON COLUMN "public"."im_group_forbid"."lift_time" IS '解封时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_group_forbid"."shard_key" IS '分片键预留';
COMMENT ON COLUMN "public"."im_group_forbid"."creator" IS '创建者';
COMMENT ON COLUMN "public"."im_group_forbid"."create_time" IS '创建时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_group_forbid"."updater" IS '更新者';
COMMENT ON COLUMN "public"."im_group_forbid"."update_time" IS '更新时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_group_forbid"."deleted" IS '是否删除（软删除）';
COMMENT ON COLUMN "public"."im_group_forbid"."deleted_time" IS '删除时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_group_forbid"."deleter" IS '删除人';
COMMENT ON COLUMN "public"."im_group_forbid"."version" IS '版本号（乐观锁）';
COMMENT ON TABLE "public"."im_group_forbid" IS '群封禁表';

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

COMMENT ON COLUMN "public"."im_group_member"."id" IS '主键ID（雪花ID）';
COMMENT ON COLUMN "public"."im_group_member"."group_id" IS '群ID';
COMMENT ON COLUMN "public"."im_group_member"."user_id" IS '成员用户ID';
COMMENT ON COLUMN "public"."im_group_member"."member_status" IS '成员状态：1正常/2已退出/3已踢出/4后台移除/5已封禁';
COMMENT ON COLUMN "public"."im_group_member"."group_role" IS '群角色：0普通成员/1群主/2群管理员';
COMMENT ON COLUMN "public"."im_group_member"."is_virtual" IS '是否虚拟成员：1真实/0虚拟';
COMMENT ON COLUMN "public"."im_group_member"."nickname_ingroup" IS '群内昵称';
COMMENT ON COLUMN "public"."im_group_member"."member_profile" IS '群成员头像URL';
COMMENT ON COLUMN "public"."im_group_member"."logo_icon" IS '群成员标识图标';
COMMENT ON COLUMN "public"."im_group_member"."logo_color" IS '群成员标识颜色';
COMMENT ON COLUMN "public"."im_group_member"."remark" IS '群内备注';
COMMENT ON COLUMN "public"."im_group_member"."join_time" IS '入群时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_group_member"."exit_time" IS '退群/移除时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_group_member"."inviter_user_id" IS '邀请人ID';
COMMENT ON COLUMN "public"."im_group_member"."became_owner_time" IS '成为群主时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_group_member"."last_speak_time" IS '最后发言时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_group_member"."msg_time_start" IS '消息接收起始时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_group_member"."join_source" IS '进群来源';
COMMENT ON COLUMN "public"."im_group_member"."member_sort" IS '成员排序值';
COMMENT ON COLUMN "public"."im_group_member"."group_notice_top" IS '是否群公告置顶：0否/1是';
COMMENT ON COLUMN "public"."im_group_member"."is_allow_mute" IS '是否允许发言：0否/1是';
COMMENT ON COLUMN "public"."im_group_member"."is_allow_image" IS '是否允许发图：0否/1是';
COMMENT ON COLUMN "public"."im_group_member"."is_allow_voice" IS '是否允许发语音：0否/1是';
COMMENT ON COLUMN "public"."im_group_member"."max_statement" IS '最大发言限制（单位：条）';
COMMENT ON COLUMN "public"."im_group_member"."shard_key" IS '分片键预留';
COMMENT ON COLUMN "public"."im_group_member"."creator" IS '创建者';
COMMENT ON COLUMN "public"."im_group_member"."create_time" IS '创建时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_group_member"."updater" IS '更新者';
COMMENT ON COLUMN "public"."im_group_member"."update_time" IS '更新时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_group_member"."deleted" IS '是否删除（软删除）';
COMMENT ON COLUMN "public"."im_group_member"."deleted_time" IS '删除时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_group_member"."deleter" IS '删除人';
COMMENT ON COLUMN "public"."im_group_member"."version" IS '版本号（乐观锁）';
COMMENT ON TABLE "public"."im_group_member" IS '群成员表';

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

COMMENT ON COLUMN "public"."im_group_member_log"."id" IS '主键ID（雪花ID）';
COMMENT ON COLUMN "public"."im_group_member_log"."group_id" IS '群ID';
COMMENT ON COLUMN "public"."im_group_member_log"."user_id" IS '成员用户ID';
COMMENT ON COLUMN "public"."im_group_member_log"."change_type" IS '变动类型：1加入/2主动退出/3管理员踢出/4后台移除/5转让群主/6禁言/7解禁/8修改资料';
COMMENT ON COLUMN "public"."im_group_member_log"."change_reason" IS '变动原因/备注';
COMMENT ON COLUMN "public"."im_group_member_log"."operator_id" IS '操作人ID';
COMMENT ON COLUMN "public"."im_group_member_log"."create_snapshot" IS '变更快照（JSON，记录关键字段以便审计回溯）';
COMMENT ON COLUMN "public"."im_group_member_log"."shard_key" IS '分片键预留';
COMMENT ON COLUMN "public"."im_group_member_log"."creator" IS '创建者';
COMMENT ON COLUMN "public"."im_group_member_log"."create_time" IS '创建时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_group_member_log"."updater" IS '更新者';
COMMENT ON COLUMN "public"."im_group_member_log"."update_time" IS '更新时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_group_member_log"."deleted" IS '是否删除（软删除）';
COMMENT ON COLUMN "public"."im_group_member_log"."deleted_time" IS '删除时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_group_member_log"."deleter" IS '删除人';
COMMENT ON COLUMN "public"."im_group_member_log"."version" IS '版本号（乐观锁）';
COMMENT ON TABLE "public"."im_group_member_log" IS '群成员变更日志表';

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

COMMENT ON COLUMN "public"."im_group_member_policy"."id" IS '主键ID（雪花ID）';
COMMENT ON COLUMN "public"."im_group_member_policy"."group_id" IS '群ID';
COMMENT ON COLUMN "public"."im_group_member_policy"."user_id" IS '用户ID';
COMMENT ON COLUMN "public"."im_group_member_policy"."allow_mute" IS '是否允许发言（NULL 继承群）：0否/1是/NULL';
COMMENT ON COLUMN "public"."im_group_member_policy"."allow_image" IS '是否允许发图（NULL 继承群）：0否/1是/NULL';
COMMENT ON COLUMN "public"."im_group_member_policy"."allow_voice" IS '是否允许发语音（NULL 继承群）：0否/1是/NULL';
COMMENT ON COLUMN "public"."im_group_member_policy"."mute_until" IS '禁言截止时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_group_member_policy"."speak_level" IS '发言等级';
COMMENT ON COLUMN "public"."im_group_member_policy"."allow_at_all" IS '是否允许@全体（NULL 继承群）：0否/1是/NULL';
COMMENT ON COLUMN "public"."im_group_member_policy"."allow_invite" IS '是否允许邀请他人（NULL 继承群）：0否/1是/NULL';
COMMENT ON COLUMN "public"."im_group_member_policy"."shard_key" IS '分片键预留';
COMMENT ON COLUMN "public"."im_group_member_policy"."creator" IS '创建者';
COMMENT ON COLUMN "public"."im_group_member_policy"."create_time" IS '创建时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_group_member_policy"."updater" IS '更新者';
COMMENT ON COLUMN "public"."im_group_member_policy"."update_time" IS '更新时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_group_member_policy"."deleted" IS '是否删除（软删除）';
COMMENT ON COLUMN "public"."im_group_member_policy"."deleted_time" IS '删除时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_group_member_policy"."deleter" IS '删除人';
COMMENT ON COLUMN "public"."im_group_member_policy"."version" IS '版本号（乐观锁）';
COMMENT ON TABLE "public"."im_group_member_policy" IS '群成员权限表';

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

COMMENT ON COLUMN "public"."im_group_notice"."id" IS '主键ID（雪花ID）';
COMMENT ON COLUMN "public"."im_group_notice"."group_id" IS '群ID';
COMMENT ON COLUMN "public"."im_group_notice"."notice_content" IS '群公告内容';
COMMENT ON COLUMN "public"."im_group_notice"."is_top" IS '是否置顶：0否/1是';
COMMENT ON COLUMN "public"."im_group_notice"."publisher_id" IS '发布人ID';
COMMENT ON COLUMN "public"."im_group_notice"."notice_version" IS '公告版本号';
COMMENT ON COLUMN "public"."im_group_notice"."shard_key" IS '分片键预留';
COMMENT ON COLUMN "public"."im_group_notice"."creator" IS '创建者';
COMMENT ON COLUMN "public"."im_group_notice"."create_time" IS '创建时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_group_notice"."updater" IS '更新者';
COMMENT ON COLUMN "public"."im_group_notice"."update_time" IS '更新时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_group_notice"."deleted" IS '是否删除（软删除）';
COMMENT ON COLUMN "public"."im_group_notice"."deleted_time" IS '删除时间（单位：毫秒）';
COMMENT ON COLUMN "public"."im_group_notice"."deleter" IS '删除人';
COMMENT ON COLUMN "public"."im_group_notice"."version" IS '版本号（乐观锁）';
COMMENT ON TABLE "public"."im_group_notice" IS '群公告表';

-- ----------------------------
-- Indexes structure for table im_group_apply
-- ----------------------------
CREATE INDEX "idx_im_group_apply_apply_user" ON "public"."im_group_apply" USING btree (
    "apply_user_id" "pg_catalog"."int8_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_group_apply_apply_user" IS '按申请人查询索引';
CREATE INDEX "idx_im_group_apply_create_time" ON "public"."im_group_apply" USING btree (
    "create_time" "pg_catalog"."timestamp_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_group_apply_create_time" IS '申请按创建时间索引';
CREATE INDEX "idx_im_group_apply_group_status" ON "public"."im_group_apply" USING btree (
    "group_id" "pg_catalog"."int8_ops" ASC NULLS LAST,
    "invite_status" "pg_catalog"."int2_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_group_apply_group_status" IS '按群+状态查询申请索引';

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
COMMENT ON INDEX "public"."idx_im_group_base_owner" IS '按群主查询索引';
CREATE INDEX "idx_im_group_base_status" ON "public"."im_group_base" USING btree (
    "group_status" "pg_catalog"."int2_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_group_base_status" IS '按群状态查询索引';
CREATE INDEX "idx_im_group_base_update_time" ON "public"."im_group_base" USING btree (
    "update_time" "pg_catalog"."timestamp_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_group_base_update_time" IS '按更新时间查询索引';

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
COMMENT ON INDEX "public"."idx_im_group_forbid_forbid_time" IS '按封禁时间索引';
CREATE INDEX "idx_im_group_forbid_group_id" ON "public"."im_group_forbid" USING btree (
    "group_id" "pg_catalog"."int8_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_group_forbid_group_id" IS '按群查询封禁索引';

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
COMMENT ON INDEX "public"."idx_im_group_member_group_last_speak" IS '按群最近发言时间索引';
CREATE INDEX "idx_im_group_member_group_role" ON "public"."im_group_member" USING btree (
    "group_id" "pg_catalog"."int8_ops" ASC NULLS LAST,
    "group_role" "pg_catalog"."int2_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_group_member_group_role" IS '按群+角色查询索引';
CREATE INDEX "idx_im_group_member_user" ON "public"."im_group_member" USING btree (
    "user_id" "pg_catalog"."int8_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_group_member_user" IS '按用户查询群成员索引';
CREATE UNIQUE INDEX "uk_im_group_member_group_user" ON "public"."im_group_member" USING btree (
    "group_id" "pg_catalog"."int8_ops" ASC NULLS LAST,
    "user_id" "pg_catalog"."int8_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."uk_im_group_member_group_user" IS '群-成员唯一索引（软删除可复用）';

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
COMMENT ON INDEX "public"."idx_im_group_member_log_group_time" IS '群成员变更日志按群与时间索引';
CREATE INDEX "idx_im_group_member_log_user_time" ON "public"."im_group_member_log" USING btree (
    "user_id" "pg_catalog"."int8_ops" ASC NULLS LAST,
    "create_time" "pg_catalog"."timestamp_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_group_member_log_user_time" IS '群成员变更日志按用户与时间索引';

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
COMMENT ON INDEX "public"."idx_im_group_member_policy_group_id" IS '按群查询成员权限索引';
CREATE UNIQUE INDEX "uk_im_group_member_policy_group_user" ON "public"."im_group_member_policy" USING btree (
    "group_id" "pg_catalog"."int8_ops" ASC NULLS LAST,
    "user_id" "pg_catalog"."int8_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."uk_im_group_member_policy_group_user" IS '群-用户权限唯一索引（软删除可复用）';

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
COMMENT ON INDEX "public"."idx_im_group_notice_group_id" IS '按群查询公告索引';
CREATE INDEX "idx_im_group_notice_update_time" ON "public"."im_group_notice" USING btree (
    "update_time" "pg_catalog"."timestamp_ops" ASC NULLS LAST
    ) WHERE deleted = false;
COMMENT ON INDEX "public"."idx_im_group_notice_update_time" IS '公告按更新时间索引';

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
COMMENT ON CONSTRAINT "fk_im_group_base_owner" ON "public"."im_group_base" IS '群主引用用户外键';

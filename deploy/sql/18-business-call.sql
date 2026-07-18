-- ============================================================
-- Lucky Cloud · 业务 · 音视频域（通话记录 / 参与者）
-- 列注释：业务含义[：码值][（单位…）]；默认值/必填见 DDL。
-- ============================================================
-- ============================================================
-- im-live 音视频通话记录（CDR + 参与者进出明细）
-- ============================================================

-- ----------------------------
-- Table structure for im_call_record（通话记录 CDR，每通一条）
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
-- Table structure for im_livekit_room（LiveKit 房间：音视频通话/直播的房间生命周期）
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_livekit_room";
CREATE TABLE "public"."im_livekit_room" (
    "id"                bigserial    NOT NULL,
    "room_name"         varchar(128) COLLATE "pg_catalog"."default" NOT NULL,
    "room_sid"          varchar(128) COLLATE "pg_catalog"."default",
    "room_type"         int2         NOT NULL DEFAULT 1,
    "room_status"       int2         NOT NULL DEFAULT 0,
    "participant_count" int4         NOT NULL DEFAULT 0,
    "max_participants"  int4         NOT NULL DEFAULT 0,
    "recording_status"  int2         NOT NULL DEFAULT 0,
    "started_at"        timestamp(3),
    "ended_at"          timestamp(3),
    "metadata"          text         COLLATE "pg_catalog"."default",
    "shard_key"         int8         NOT NULL DEFAULT 0,
    "creator"           varchar(64)  COLLATE "pg_catalog"."default" NOT NULL DEFAULT ''::character varying,
    "create_time"       timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "updater"           varchar(64)  COLLATE "pg_catalog"."default" NOT NULL DEFAULT ''::character varying,
    "update_time"       timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "deleted"           bool         NOT NULL DEFAULT false,
    CONSTRAINT "pk_im_livekit_room" PRIMARY KEY ("id")
);
COMMENT ON TABLE "public"."im_livekit_room" IS 'LiveKit 房间';
COMMENT ON COLUMN "public"."im_livekit_room"."id" IS '主键ID（自增）';
COMMENT ON COLUMN "public"."im_livekit_room"."room_name" IS '房间名（业务侧唯一标识）';
COMMENT ON COLUMN "public"."im_livekit_room"."room_sid" IS 'LiveKit 服务端返回的房间 SID';
COMMENT ON COLUMN "public"."im_livekit_room"."room_type" IS '房间类型：1会议/2直播/3屏幕共享';
COMMENT ON COLUMN "public"."im_livekit_room"."room_status" IS '房间状态：0未开始/1进行中/2已结束/3异常';
COMMENT ON COLUMN "public"."im_livekit_room"."participant_count" IS '当前参与人数（单位：人）';
COMMENT ON COLUMN "public"."im_livekit_room"."max_participants" IS '人数上限；0 表示不限（单位：人）';
COMMENT ON COLUMN "public"."im_livekit_room"."recording_status" IS '录制状态：0未录制/1录制中/2已完成/3失败';
COMMENT ON COLUMN "public"."im_livekit_room"."started_at" IS '开始时间';
COMMENT ON COLUMN "public"."im_livekit_room"."ended_at" IS '结束时间';
COMMENT ON COLUMN "public"."im_livekit_room"."metadata" IS '房间元数据（JSON 透传给 LiveKit）';
COMMENT ON COLUMN "public"."im_livekit_room"."shard_key" IS '分片键预留';
COMMENT ON COLUMN "public"."im_livekit_room"."creator" IS '创建者';
COMMENT ON COLUMN "public"."im_livekit_room"."create_time" IS '创建时间';
COMMENT ON COLUMN "public"."im_livekit_room"."updater" IS '更新者';
COMMENT ON COLUMN "public"."im_livekit_room"."update_time" IS '更新时间';
COMMENT ON COLUMN "public"."im_livekit_room"."deleted" IS '是否删除（软删除）';
CREATE INDEX "idx_im_livekit_room_status" ON "public"."im_livekit_room" ("room_status", "update_time" DESC) WHERE "deleted" = false;
COMMENT ON INDEX "public"."idx_im_livekit_room_status" IS '按房间状态查活跃房间索引';
CREATE INDEX "idx_im_livekit_room_name" ON "public"."im_livekit_room" ("room_name") WHERE "deleted" = false;
COMMENT ON INDEX "public"."idx_im_livekit_room_name" IS '按房间名查询索引';

-- ============================================================
-- Lucky Cloud · 管理 · 内容审核（AI 初审 + 人工复审的审核任务）
-- 目标库：im-core（docker initdb 默认库 POSTGRES_DB，无需切库）
-- 列注释：业务含义[：码值][（单位…）]；默认值/必填见 DDL。
-- 码值口径与管理后台 im-system-ui 一致。
-- ============================================================


-- ----------------------------
-- Table structure for im_content_review_task（内容审核任务）
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_content_review_task";
CREATE TABLE "public"."im_content_review_task" (
    "id"              bigserial     NOT NULL,
    "review_type"     int2          NOT NULL DEFAULT 1,
    "content_type"    int2          NOT NULL DEFAULT 1,
    "biz_type"        varchar(64)   COLLATE "pg_catalog"."default" NOT NULL,
    "target_id"       int8,
    "user_id"         int8,
    "content_summary" varchar(1000) COLLATE "pg_catalog"."default",
    "media_url"       varchar(1000) COLLATE "pg_catalog"."default",
    "risk_level"      int2          NOT NULL DEFAULT 1,
    "review_status"   int2          NOT NULL DEFAULT 0,
    "action_type"     int2          NOT NULL DEFAULT 1,
    "ai_result"       text          COLLATE "pg_catalog"."default",
    "reviewer_id"     int8,
    "reviewed_at"     timestamp(3),
    "remark"          varchar(500)  COLLATE "pg_catalog"."default",
    "create_time"     timestamp(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "update_time"     timestamp(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "deleted"         bool          NOT NULL DEFAULT false,
    CONSTRAINT "pk_im_content_review_task" PRIMARY KEY ("id"),
    CONSTRAINT "ck_im_content_review_type" CHECK ("review_type" IN (1, 2, 3, 4)),
    CONSTRAINT "ck_im_content_review_content_type" CHECK ("content_type" IN (1, 2, 3, 4, 5)),
    CONSTRAINT "ck_im_content_review_risk" CHECK ("risk_level" IN (0, 1, 2, 3, 4)),
    CONSTRAINT "ck_im_content_review_status" CHECK ("review_status" IN (0, 1, 2, 3)),
    CONSTRAINT "ck_im_content_review_action" CHECK ("action_type" IN (0, 1, 2, 3, 4, 5))
);
COMMENT ON TABLE "public"."im_content_review_task" IS '内容审核任务';
COMMENT ON CONSTRAINT "ck_im_content_review_type" ON "public"."im_content_review_task" IS '审核类型枚举约束：1敏感词/2AI/3图片/4视频';
COMMENT ON CONSTRAINT "ck_im_content_review_content_type" ON "public"."im_content_review_task" IS '内容类型枚举约束：1文本/2图片/3视频/4语音/5文件';
COMMENT ON CONSTRAINT "ck_im_content_review_risk" ON "public"."im_content_review_task" IS '风险等级枚举约束：0无风险/1低/2中/3高/4严重';
COMMENT ON CONSTRAINT "ck_im_content_review_status" ON "public"."im_content_review_task" IS '审核状态枚举约束';
COMMENT ON CONSTRAINT "ck_im_content_review_action" ON "public"."im_content_review_task" IS '处置动作枚举约束';
COMMENT ON COLUMN "public"."im_content_review_task"."id" IS '主键ID（自增）';
COMMENT ON COLUMN "public"."im_content_review_task"."review_type" IS '审核类型：1敏感词/2AI审核/3图片审核/4视频审核';
COMMENT ON COLUMN "public"."im_content_review_task"."content_type" IS '内容类型：1文本/2图片/3视频/4语音/5文件';
COMMENT ON COLUMN "public"."im_content_review_task"."biz_type" IS '业务来源标识（如消息、群公告、资料）';
COMMENT ON COLUMN "public"."im_content_review_task"."target_id" IS '被审核对象ID（如消息ID、群ID）';
COMMENT ON COLUMN "public"."im_content_review_task"."user_id" IS '内容发布者用户ID';
COMMENT ON COLUMN "public"."im_content_review_task"."content_summary" IS '内容摘要（文本内容截断留存）';
COMMENT ON COLUMN "public"."im_content_review_task"."media_url" IS '媒体内容地址（图片/视频/音频）';
COMMENT ON COLUMN "public"."im_content_review_task"."risk_level" IS '风险等级：0无风险/1低/2中/3高/4严重';
COMMENT ON COLUMN "public"."im_content_review_task"."review_status" IS '审核状态：0待审核/1通过/2拒绝/3已忽略';
COMMENT ON COLUMN "public"."im_content_review_task"."action_type" IS '处置动作：0无动作/1仅记录/2拦截/3替换/4封禁/5人工复核';
COMMENT ON COLUMN "public"."im_content_review_task"."ai_result" IS 'AI 初审原始结果（JSON）';
COMMENT ON COLUMN "public"."im_content_review_task"."reviewer_id" IS '人工复审人（管理员ID）';
COMMENT ON COLUMN "public"."im_content_review_task"."reviewed_at" IS '复审完成时间';
COMMENT ON COLUMN "public"."im_content_review_task"."remark" IS '审核备注';
COMMENT ON COLUMN "public"."im_content_review_task"."create_time" IS '创建时间';
COMMENT ON COLUMN "public"."im_content_review_task"."update_time" IS '更新时间';
COMMENT ON COLUMN "public"."im_content_review_task"."deleted" IS '是否删除（软删除）';
CREATE INDEX "idx_im_content_review_type_status" ON "public"."im_content_review_task" ("review_type", "content_type", "review_status", "create_time" DESC) WHERE "deleted" = false;
COMMENT ON INDEX "public"."idx_im_content_review_type_status" IS '审核工作台按类型+状态分页索引';
CREATE INDEX "idx_im_content_review_user" ON "public"."im_content_review_task" ("user_id", "create_time" DESC) WHERE "deleted" = false;
COMMENT ON INDEX "public"."idx_im_content_review_user" IS '按发布者查历史审核索引';

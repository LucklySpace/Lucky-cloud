-- ============================================================
-- Lucky Cloud · 业务 · 文件域（OSS 文件 / 图片元数据）
-- 目标库：im-core（docker initdb 默认库 POSTGRES_DB，无需切库）
-- 列注释：业务含义[：码值][（单位…）]；默认值/必填见 DDL。
-- ============================================================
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

COMMENT ON TABLE "public"."im_oss_file" IS 'OSS 文件元数据表';
COMMENT ON COLUMN "public"."im_oss_file"."owner_id" IS '属主用户id（文件所有者）：对象级授权与租户维度去重维度；系统/历史数据可为空';
COMMENT ON COLUMN "public"."im_oss_file"."identifier" IS '文件唯一标识（MD5），与 owner_id 组成唯一键';
COMMENT ON COLUMN "public"."im_oss_file"."is_finish" IS '是否已完成上传：0否/1是';
COMMENT ON COLUMN "public"."im_oss_file"."scan_status" IS '病毒扫描状态：PENDING/SCANNING/PASSED/INFECTED/FAILED；NULL=未开启扫描/历史数据';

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

COMMENT ON TABLE "public"."im_oss_scan_task" IS 'OSS 病毒扫描任务台账';
COMMENT ON COLUMN "public"."im_oss_scan_task"."event_id" IS '幂等事件id（唯一），保证扫描结果回写幂等';
COMMENT ON COLUMN "public"."im_oss_scan_task"."identifier" IS '文件唯一标识（MD5），关联 im_oss_file.identifier';
COMMENT ON COLUMN "public"."im_oss_scan_task"."scan_status" IS '任务状态：PENDING/SCANNING/PASSED/INFECTED/FAILED';
COMMENT ON COLUMN "public"."im_oss_scan_task"."scanner_node" IS '领取并执行扫描的节点标识';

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

COMMENT ON TABLE "public"."im_oss_file_image" IS 'OSS 图片/媒体文件元数据表';
COMMENT ON COLUMN "public"."im_oss_file_image"."identifier" IS '文件唯一标识（MD5）';
COMMENT ON COLUMN "public"."im_oss_file_image"."has_thumbnail" IS '是否生成缩略图';
COMMENT ON COLUMN "public"."im_oss_file_image"."review_status" IS '图片审核状态：SKIPPED跳过/PASS通过/REVIEW待复核/BLOCK阻断/ERROR异常';
COMMENT ON COLUMN "public"."im_oss_file_image"."review_provider" IS '图片审核服务提供方';
COMMENT ON COLUMN "public"."im_oss_file_image"."review_label" IS '图片审核最高风险标签';
COMMENT ON COLUMN "public"."im_oss_file_image"."review_score" IS '图片审核最高风险分数';
COMMENT ON COLUMN "public"."im_oss_file_image"."review_detail" IS '图片审核原始明细';
COMMENT ON COLUMN "public"."im_oss_file_image"."review_time" IS '图片审核时间';

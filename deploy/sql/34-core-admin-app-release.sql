-- ============================================================
-- Lucky Cloud · 管理 · 应用发布（客户端应用 / 版本 / 安装包资产 / 下载埋点）
-- 目标库：im-core（docker initdb 默认库 POSTGRES_DB，无需切库）
-- 关系：im_app 1—N im_app_release 1—N im_app_release_asset；下载记录挂在 asset 上。
-- 列注释：业务含义[：码值][（单位…）]；默认值/必填见 DDL。
-- 码值口径与管理后台 im-system-ui 一致。
-- ============================================================


-- ----------------------------
-- Table structure for im_app（应用：一个可发布的客户端）
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_app";
CREATE TABLE "public"."im_app" (
    "id"          bigserial     NOT NULL,
    "app_code"    varchar(64)   COLLATE "pg_catalog"."default" NOT NULL,
    "app_name"    varchar(128)  COLLATE "pg_catalog"."default" NOT NULL,
    "app_type"    varchar(32)   COLLATE "pg_catalog"."default" NOT NULL DEFAULT 'desktop'::character varying,
    "bundle_id"   varchar(128)  COLLATE "pg_catalog"."default",
    "description" varchar(500)  COLLATE "pg_catalog"."default",
    "status"      int2          NOT NULL DEFAULT 1,
    "icon_url"    varchar(1000) COLLATE "pg_catalog"."default",
    "owner_name"  varchar(64)   COLLATE "pg_catalog"."default",
    "creator"     varchar(64)   COLLATE "pg_catalog"."default" NOT NULL DEFAULT ''::character varying,
    "create_time" timestamp(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "updater"     varchar(64)   COLLATE "pg_catalog"."default" NOT NULL DEFAULT ''::character varying,
    "update_time" timestamp(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "deleted"     bool          NOT NULL DEFAULT false,
    CONSTRAINT "pk_im_app" PRIMARY KEY ("id"),
    CONSTRAINT "ck_im_app_type" CHECK ("app_type" IN ('desktop', 'mobile', 'web', 'server', 'cli')),
    CONSTRAINT "ck_im_app_status" CHECK ("status" IN (0, 1))
);
COMMENT ON TABLE "public"."im_app" IS '应用（可发布的客户端）';
COMMENT ON CONSTRAINT "ck_im_app_type" ON "public"."im_app" IS '应用形态枚举约束';
COMMENT ON CONSTRAINT "ck_im_app_status" ON "public"."im_app" IS '应用状态枚举约束';
COMMENT ON COLUMN "public"."im_app"."id" IS '主键ID（自增）';
COMMENT ON COLUMN "public"."im_app"."app_code" IS '应用编码（未删除内唯一）';
COMMENT ON COLUMN "public"."im_app"."app_name" IS '应用名称';
COMMENT ON COLUMN "public"."im_app"."app_type" IS '应用形态（如 desktop/mobile/web）';
COMMENT ON COLUMN "public"."im_app"."bundle_id" IS '包标识（如 com.xy.im）';
COMMENT ON COLUMN "public"."im_app"."description" IS '应用描述';
COMMENT ON COLUMN "public"."im_app"."status" IS '应用状态：0停用/1启用';
COMMENT ON COLUMN "public"."im_app"."icon_url" IS '应用图标地址';
COMMENT ON COLUMN "public"."im_app"."owner_name" IS '负责人';
COMMENT ON COLUMN "public"."im_app"."creator" IS '创建者';
COMMENT ON COLUMN "public"."im_app"."create_time" IS '创建时间';
COMMENT ON COLUMN "public"."im_app"."updater" IS '更新者';
COMMENT ON COLUMN "public"."im_app"."update_time" IS '更新时间';
COMMENT ON COLUMN "public"."im_app"."deleted" IS '是否删除（软删除）';
CREATE UNIQUE INDEX "uk_im_app_code" ON "public"."im_app" ("app_code") WHERE "deleted" = false;
COMMENT ON INDEX "public"."uk_im_app_code" IS '应用编码唯一（未删除内）';
CREATE INDEX "idx_im_app_status" ON "public"."im_app" ("status", "update_time" DESC) WHERE "deleted" = false;
COMMENT ON INDEX "public"."idx_im_app_status" IS '按状态查应用列表索引';

-- ----------------------------
-- Table structure for im_app_release（版本发布：一个应用在某渠道的一个版本）
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_app_release";
CREATE TABLE "public"."im_app_release" (
    "id"               bigserial     NOT NULL,
    "app_id"           int8          NOT NULL,
    "version"          varchar(64)   COLLATE "pg_catalog"."default" NOT NULL,
    "tag_name"         varchar(128)  COLLATE "pg_catalog"."default",
    "release_name"     varchar(255)  COLLATE "pg_catalog"."default",
    "target_commitish" varchar(128)  COLLATE "pg_catalog"."default",
    "build_number"     int4,
    "channel"          varchar(32)   COLLATE "pg_catalog"."default" NOT NULL DEFAULT 'stable'::character varying,
    "release_status"   int2          NOT NULL DEFAULT 0,
    "draft"            bool          NOT NULL DEFAULT false,
    "prerelease"       bool          NOT NULL DEFAULT false,
    "force_update"     bool          NOT NULL DEFAULT false,
    "allow_downgrade"  bool          NOT NULL DEFAULT false,
    "rollout_percent"  int4          NOT NULL DEFAULT 100,
    "min_os_version"   varchar(64)   COLLATE "pg_catalog"."default",
    "min_app_version"  varchar(64)   COLLATE "pg_catalog"."default",
    "release_notes"    text          COLLATE "pg_catalog"."default",
    "publish_time"     timestamp(3),
    "expire_time"      timestamp(3),
    "gray_strategy"    text          COLLATE "pg_catalog"."default",
    "source_code_url"  varchar(1000) COLLATE "pg_catalog"."default",
    "creator"          varchar(64)   COLLATE "pg_catalog"."default" NOT NULL DEFAULT ''::character varying,
    "create_time"      timestamp(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "updater"          varchar(64)   COLLATE "pg_catalog"."default" NOT NULL DEFAULT ''::character varying,
    "update_time"      timestamp(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "deleted"          bool          NOT NULL DEFAULT false,
    CONSTRAINT "pk_im_app_release" PRIMARY KEY ("id"),
    CONSTRAINT "ck_im_app_release_channel" CHECK ("channel" IN ('stable', 'beta', 'alpha', 'canary', 'nightly', 'internal', 'store')),
    CONSTRAINT "ck_im_app_release_status" CHECK ("release_status" IN (0, 1, 2, 3)),
    CONSTRAINT "ck_im_app_release_rollout" CHECK ("rollout_percent" BETWEEN 0 AND 100)
);
COMMENT ON TABLE "public"."im_app_release" IS '应用版本发布';
COMMENT ON CONSTRAINT "ck_im_app_release_channel" ON "public"."im_app_release" IS '发布渠道枚举约束';
COMMENT ON CONSTRAINT "ck_im_app_release_status" ON "public"."im_app_release" IS '发布状态枚举约束';
COMMENT ON CONSTRAINT "ck_im_app_release_rollout" ON "public"."im_app_release" IS '灰度比例范围约束';
COMMENT ON COLUMN "public"."im_app_release"."id" IS '主键ID（自增）';
COMMENT ON COLUMN "public"."im_app_release"."app_id" IS '所属应用ID';
COMMENT ON COLUMN "public"."im_app_release"."version" IS '版本号（同应用+渠道内唯一，如 1.2.0）';
COMMENT ON COLUMN "public"."im_app_release"."tag_name" IS 'Git 标签名';
COMMENT ON COLUMN "public"."im_app_release"."release_name" IS '发布标题';
COMMENT ON COLUMN "public"."im_app_release"."target_commitish" IS '构建来源（分支名或 commit sha）';
COMMENT ON COLUMN "public"."im_app_release"."build_number" IS '构建号（单调递增，用于同版本多次构建）';
COMMENT ON COLUMN "public"."im_app_release"."channel" IS '发布渠道（如 stable/beta/alpha）';
COMMENT ON COLUMN "public"."im_app_release"."release_status" IS '发布状态：0草稿/1已发布/2已暂停/3已下线';
COMMENT ON COLUMN "public"."im_app_release"."draft" IS '是否草稿（未对外可见）';
COMMENT ON COLUMN "public"."im_app_release"."prerelease" IS '是否预发布版本（不作为正式更新推送）';
COMMENT ON COLUMN "public"."im_app_release"."force_update" IS '是否强制更新（客户端不可跳过）';
COMMENT ON COLUMN "public"."im_app_release"."allow_downgrade" IS '是否允许降级安装';
COMMENT ON COLUMN "public"."im_app_release"."rollout_percent" IS '灰度放量比例：0~100，100 表示全量（单位：%）';
COMMENT ON COLUMN "public"."im_app_release"."min_os_version" IS '最低操作系统版本要求';
COMMENT ON COLUMN "public"."im_app_release"."min_app_version" IS '最低可升级的客户端版本（低于此版本需全量包）';
COMMENT ON COLUMN "public"."im_app_release"."release_notes" IS '更新说明（Markdown）';
COMMENT ON COLUMN "public"."im_app_release"."publish_time" IS '发布时间';
COMMENT ON COLUMN "public"."im_app_release"."expire_time" IS '失效时间；NULL 表示不失效';
COMMENT ON COLUMN "public"."im_app_release"."gray_strategy" IS '灰度策略（JSON，如按用户/地域定向）';
COMMENT ON COLUMN "public"."im_app_release"."source_code_url" IS '源码地址';
COMMENT ON COLUMN "public"."im_app_release"."creator" IS '创建者';
COMMENT ON COLUMN "public"."im_app_release"."create_time" IS '创建时间';
COMMENT ON COLUMN "public"."im_app_release"."updater" IS '更新者';
COMMENT ON COLUMN "public"."im_app_release"."update_time" IS '更新时间';
COMMENT ON COLUMN "public"."im_app_release"."deleted" IS '是否删除（软删除）';
CREATE UNIQUE INDEX "uk_im_app_release_version" ON "public"."im_app_release" ("app_id", "channel", "version") WHERE "deleted" = false;
COMMENT ON INDEX "public"."uk_im_app_release_version" IS '同应用同渠道版本号唯一（未删除内）';
CREATE INDEX "idx_im_app_release_tag" ON "public"."im_app_release" ("app_id", "channel", "tag_name") WHERE "deleted" = false;
COMMENT ON INDEX "public"."idx_im_app_release_tag" IS '按标签查版本索引';
CREATE INDEX "idx_im_app_release_latest" ON "public"."im_app_release" ("app_id", "channel", "release_status", "publish_time" DESC) WHERE "deleted" = false;
COMMENT ON INDEX "public"."idx_im_app_release_latest" IS '查渠道最新已发布版本索引（客户端检查更新热路径）';

-- ----------------------------
-- Table structure for im_app_release_asset（安装包资产：同一版本按平台/架构/包类型多个产物）
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_app_release_asset";
CREATE TABLE "public"."im_app_release_asset" (
    "id"                bigserial     NOT NULL,
    "app_id"            int8          NOT NULL,
    "release_id"        int8          NOT NULL,
    "platform"          varchar(32)   COLLATE "pg_catalog"."default" NOT NULL,
    "arch"              varchar(32)   COLLATE "pg_catalog"."default" NOT NULL,
    "target"            varchar(64)   COLLATE "pg_catalog"."default" NOT NULL,
    "asset_kind"        varchar(32)   COLLATE "pg_catalog"."default" NOT NULL DEFAULT 'installer'::character varying,
    "distribution_type" varchar(32)   COLLATE "pg_catalog"."default" NOT NULL DEFAULT 'generic'::character varying,
    "variant"           varchar(64)   COLLATE "pg_catalog"."default",
    "package_type"      varchar(32)   COLLATE "pg_catalog"."default",
    "file_name"         varchar(255)  COLLATE "pg_catalog"."default",
    "bucket_name"       varchar(128)  COLLATE "pg_catalog"."default",
    "object_key"        varchar(1000) COLLATE "pg_catalog"."default",
    "download_url"      varchar(1000) COLLATE "pg_catalog"."default",
    "content_type"      varchar(128)  COLLATE "pg_catalog"."default",
    "file_size"         int8,
    "checksum_type"     varchar(32)   COLLATE "pg_catalog"."default" NOT NULL DEFAULT 'sha256'::character varying,
    "checksum"          varchar(128)  COLLATE "pg_catalog"."default",
    "signature"         text          COLLATE "pg_catalog"."default",
    "metadata"          text          COLLATE "pg_catalog"."default",
    "download_count"    int4          NOT NULL DEFAULT 0,
    "status"            int2          NOT NULL DEFAULT 1,
    "creator"           varchar(64)   COLLATE "pg_catalog"."default" NOT NULL DEFAULT ''::character varying,
    "create_time"       timestamp(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "updater"           varchar(64)   COLLATE "pg_catalog"."default" NOT NULL DEFAULT ''::character varying,
    "update_time"       timestamp(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "deleted"           bool          NOT NULL DEFAULT false,
    CONSTRAINT "pk_im_app_release_asset" PRIMARY KEY ("id"),
    CONSTRAINT "ck_im_app_release_asset_platform" CHECK ("platform" IN ('generic', 'windows', 'macos', 'darwin', 'linux', 'android', 'ios', 'web')),
    CONSTRAINT "ck_im_app_release_asset_arch" CHECK ("arch" IN ('noarch', 'universal', 'x86', 'x64', 'x86_64', 'amd64', 'arm', 'armv7', 'armeabi-v7a', 'arm64', 'aarch64', 'arm64-v8a')),
    CONSTRAINT "ck_im_app_release_asset_kind" CHECK ("asset_kind" IN ('installer', 'mobile_package', 'manifest', 'updater', 'symbol', 'source', 'signature', 'other')),
    CONSTRAINT "ck_im_app_release_asset_distribution" CHECK ("distribution_type" IN ('generic', 'tauri', 'flutter', 'android', 'ios', 'desktop', 'store', 'enterprise', 'internal')),
    CONSTRAINT "ck_im_app_release_asset_package" CHECK ("package_type" IS NULL OR "package_type" IN ('apk', 'aab', 'ipa', 'xcarchive', 'plist', 'exe', 'msi', 'dmg', 'pkg', 'appimage', 'deb', 'rpm', 'zip', 'tar.gz', 'tgz', 'json', 'yml', 'yaml', 'sig', 'sha256', 'txt')),
    CONSTRAINT "ck_im_app_release_asset_checksum" CHECK ("checksum_type" IN ('sha256', 'md5')),
    CONSTRAINT "ck_im_app_release_asset_size" CHECK ("file_size" IS NULL OR "file_size" >= 0),
    CONSTRAINT "ck_im_app_release_asset_download" CHECK ("download_count" >= 0),
    CONSTRAINT "ck_im_app_release_asset_status" CHECK ("status" IN (0, 1))
);
COMMENT ON TABLE "public"."im_app_release_asset" IS '版本安装包资产';
COMMENT ON CONSTRAINT "ck_im_app_release_asset_platform" ON "public"."im_app_release_asset" IS '发布资产平台枚举约束';
COMMENT ON CONSTRAINT "ck_im_app_release_asset_arch" ON "public"."im_app_release_asset" IS '发布资产 CPU 架构枚举约束';
COMMENT ON CONSTRAINT "ck_im_app_release_asset_kind" ON "public"."im_app_release_asset" IS '发布资产类型枚举约束';
COMMENT ON CONSTRAINT "ck_im_app_release_asset_distribution" ON "public"."im_app_release_asset" IS '发布资产分发类型枚举约束';
COMMENT ON CONSTRAINT "ck_im_app_release_asset_package" ON "public"."im_app_release_asset" IS '发布资产包格式枚举约束';
COMMENT ON CONSTRAINT "ck_im_app_release_asset_checksum" ON "public"."im_app_release_asset" IS '发布资产校验算法枚举约束';
COMMENT ON CONSTRAINT "ck_im_app_release_asset_size" ON "public"."im_app_release_asset" IS '发布资产文件大小非负约束';
COMMENT ON CONSTRAINT "ck_im_app_release_asset_download" ON "public"."im_app_release_asset" IS '发布资产下载次数非负约束';
COMMENT ON CONSTRAINT "ck_im_app_release_asset_status" ON "public"."im_app_release_asset" IS '发布资产状态枚举约束';
COMMENT ON COLUMN "public"."im_app_release_asset"."id" IS '主键ID（自增）';
COMMENT ON COLUMN "public"."im_app_release_asset"."app_id" IS '所属应用ID';
COMMENT ON COLUMN "public"."im_app_release_asset"."release_id" IS '所属版本ID';
COMMENT ON COLUMN "public"."im_app_release_asset"."platform" IS '平台（如 windows/macos/linux/android/ios）';
COMMENT ON COLUMN "public"."im_app_release_asset"."arch" IS 'CPU 架构（如 x86_64/aarch64）';
COMMENT ON COLUMN "public"."im_app_release_asset"."target" IS '构建目标标识（platform+arch 的组合，同版本内唯一维度之一）';
COMMENT ON COLUMN "public"."im_app_release_asset"."asset_kind" IS '资产种类（如 installer 安装包 / updater 增量包 / portable 免安装）';
COMMENT ON COLUMN "public"."im_app_release_asset"."distribution_type" IS '分发类型（如 generic 通用 / store 应用商店）';
COMMENT ON COLUMN "public"."im_app_release_asset"."variant" IS '变体标识（同 target 下的差异化产物，如 signed/unsigned）';
COMMENT ON COLUMN "public"."im_app_release_asset"."package_type" IS '包格式（如 dmg/exe/msi/deb/apk）';
COMMENT ON COLUMN "public"."im_app_release_asset"."file_name" IS '文件名';
COMMENT ON COLUMN "public"."im_app_release_asset"."bucket_name" IS '对象存储桶名';
COMMENT ON COLUMN "public"."im_app_release_asset"."object_key" IS '对象存储 key';
COMMENT ON COLUMN "public"."im_app_release_asset"."download_url" IS '下载地址';
COMMENT ON COLUMN "public"."im_app_release_asset"."content_type" IS 'MIME 类型';
COMMENT ON COLUMN "public"."im_app_release_asset"."file_size" IS '文件大小（单位：字节）';
COMMENT ON COLUMN "public"."im_app_release_asset"."checksum_type" IS '校验算法（默认 sha256）';
COMMENT ON COLUMN "public"."im_app_release_asset"."checksum" IS '文件校验值（客户端下载后校验完整性）';
COMMENT ON COLUMN "public"."im_app_release_asset"."signature" IS '更新包签名（客户端验签，防篡改）';
COMMENT ON COLUMN "public"."im_app_release_asset"."metadata" IS '附加元数据（JSON）';
COMMENT ON COLUMN "public"."im_app_release_asset"."download_count" IS '累计下载次数（单位：次）';
COMMENT ON COLUMN "public"."im_app_release_asset"."status" IS '资产状态：0停用/1启用';
COMMENT ON COLUMN "public"."im_app_release_asset"."creator" IS '创建者';
COMMENT ON COLUMN "public"."im_app_release_asset"."create_time" IS '创建时间';
COMMENT ON COLUMN "public"."im_app_release_asset"."updater" IS '更新者';
COMMENT ON COLUMN "public"."im_app_release_asset"."update_time" IS '更新时间';
COMMENT ON COLUMN "public"."im_app_release_asset"."deleted" IS '是否删除（软删除）';
CREATE UNIQUE INDEX "uk_im_app_release_asset_target" ON "public"."im_app_release_asset" ("release_id", "target", "package_type", COALESCE("variant", ''::character varying)) WHERE "deleted" = false;
COMMENT ON INDEX "public"."uk_im_app_release_asset_target" IS '同版本同目标同包格式同变体唯一（未删除内）';
CREATE INDEX "idx_im_app_release_asset_app" ON "public"."im_app_release_asset" ("app_id", "release_id", "status") WHERE "deleted" = false;
COMMENT ON INDEX "public"."idx_im_app_release_asset_app" IS '按应用+版本查可用资产索引';
CREATE INDEX "idx_im_app_release_asset_checksum" ON "public"."im_app_release_asset" ("checksum_type", "checksum") WHERE "deleted" = false AND "checksum" IS NOT NULL;
COMMENT ON INDEX "public"."idx_im_app_release_asset_checksum" IS '按文件校验值查重与追踪索引';

-- ----------------------------
-- Table structure for im_app_release_download（下载埋点：仅追加，用于统计，不软删）
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_app_release_download";
CREATE TABLE "public"."im_app_release_download" (
    "id"             bigserial    NOT NULL,
    "app_id"         int8         NOT NULL,
    "release_id"     int8         NOT NULL,
    "asset_id"       int8         NOT NULL,
    "client_version" varchar(64)  COLLATE "pg_catalog"."default",
    "platform"       varchar(32)  COLLATE "pg_catalog"."default",
    "arch"           varchar(32)  COLLATE "pg_catalog"."default",
    "channel"        varchar(32)  COLLATE "pg_catalog"."default",
    "client_ip"      varchar(64)  COLLATE "pg_catalog"."default",
    "user_agent"     varchar(500) COLLATE "pg_catalog"."default",
    "create_time"    timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    CONSTRAINT "pk_im_app_release_download" PRIMARY KEY ("id")
);
COMMENT ON TABLE "public"."im_app_release_download" IS '版本下载埋点（仅追加）';
COMMENT ON COLUMN "public"."im_app_release_download"."id" IS '主键ID（自增）';
COMMENT ON COLUMN "public"."im_app_release_download"."app_id" IS '应用ID';
COMMENT ON COLUMN "public"."im_app_release_download"."release_id" IS '版本ID';
COMMENT ON COLUMN "public"."im_app_release_download"."asset_id" IS '被下载的资产ID';
COMMENT ON COLUMN "public"."im_app_release_download"."client_version" IS '下载方当前的客户端版本（用于分析升级来源）';
COMMENT ON COLUMN "public"."im_app_release_download"."platform" IS '下载方平台';
COMMENT ON COLUMN "public"."im_app_release_download"."arch" IS '下载方 CPU 架构';
COMMENT ON COLUMN "public"."im_app_release_download"."channel" IS '下载渠道';
COMMENT ON COLUMN "public"."im_app_release_download"."client_ip" IS '客户端 IP';
COMMENT ON COLUMN "public"."im_app_release_download"."user_agent" IS 'User-Agent 原文';
COMMENT ON COLUMN "public"."im_app_release_download"."create_time" IS '下载时间';
CREATE INDEX "idx_im_app_release_download_release" ON "public"."im_app_release_download" ("release_id", "create_time" DESC);
COMMENT ON INDEX "public"."idx_im_app_release_download_release" IS '按版本统计下载索引';
CREATE INDEX "idx_im_app_release_download_app" ON "public"."im_app_release_download" ("app_id", "channel", "create_time" DESC);
COMMENT ON INDEX "public"."idx_im_app_release_download_app" IS '按应用+渠道统计下载索引';
CREATE INDEX "idx_im_app_release_download_asset" ON "public"."im_app_release_download" ("asset_id", "create_time" DESC);
COMMENT ON INDEX "public"."idx_im_app_release_download_asset" IS '按资产统计下载索引';

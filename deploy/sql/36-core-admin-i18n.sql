-- ============================================================
-- Lucky Cloud · 管理 · 国际化（语言 / 命名空间 / 文案条目 / 发布包）
-- 目标库：im-core（docker initdb 默认库 POSTGRES_DB，无需切库）
--
-- 模型：im_i18n_namespace（按应用+模块分组）× im_i18n_language（可用语言）
--       → im_i18n_message（逐条 key-locale 文案，含翻译/审核状态）
--       → im_i18n_bundle（把某命名空间某语言的全部文案打成一个版本化 JSON 包供客户端拉取）
--
-- 列注释：业务含义[：码值][（单位…）]；默认值/必填见 DDL。
-- 码值口径与管理后台 im-system-ui 一致。
-- ============================================================


-- ----------------------------
-- Table structure for im_i18n_language（可用语言：locale 及其展示/回退配置）
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_i18n_language";
CREATE TABLE "public"."im_i18n_language" (
    "id"              bigserial    NOT NULL,
    "locale_code"     varchar(32)  COLLATE "pg_catalog"."default" NOT NULL,
    "language_name"   varchar(64)  COLLATE "pg_catalog"."default" NOT NULL,
    "native_name"     varchar(64)  COLLATE "pg_catalog"."default",
    "region_code"     varchar(32)  COLLATE "pg_catalog"."default",
    "direction"       varchar(8)   COLLATE "pg_catalog"."default" NOT NULL DEFAULT 'ltr'::character varying,
    "fallback_locale" varchar(32)  COLLATE "pg_catalog"."default",
    "default_locale"  bool         NOT NULL DEFAULT false,
    "sort_order"      int4         NOT NULL DEFAULT 100,
    "status"          int2         NOT NULL DEFAULT 1,
    "remark"          varchar(500) COLLATE "pg_catalog"."default",
    "creator"         varchar(64)  COLLATE "pg_catalog"."default" NOT NULL DEFAULT ''::character varying,
    "create_time"     timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "updater"         varchar(64)  COLLATE "pg_catalog"."default" NOT NULL DEFAULT ''::character varying,
    "update_time"     timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "deleted"         bool         NOT NULL DEFAULT false,
    CONSTRAINT "pk_im_i18n_language" PRIMARY KEY ("id")
);
COMMENT ON TABLE "public"."im_i18n_language" IS '国际化语言';
COMMENT ON COLUMN "public"."im_i18n_language"."id" IS '主键ID（自增）';
COMMENT ON COLUMN "public"."im_i18n_language"."locale_code" IS '语言标识（BCP 47，如 zh-CN/en-US；未删除内唯一）';
COMMENT ON COLUMN "public"."im_i18n_language"."language_name" IS '语言名称（管理端展示，如 简体中文）';
COMMENT ON COLUMN "public"."im_i18n_language"."native_name" IS '本地语言名（该语言自称，如 中文/English）';
COMMENT ON COLUMN "public"."im_i18n_language"."region_code" IS '地区码（如 CN/US）';
COMMENT ON COLUMN "public"."im_i18n_language"."direction" IS '文字方向：ltr 从左到右/rtl 从右到左';
COMMENT ON COLUMN "public"."im_i18n_language"."fallback_locale" IS '回退语言：本语言缺失文案时取该 locale_code 的文案';
COMMENT ON COLUMN "public"."im_i18n_language"."default_locale" IS '是否默认语言（客户端无匹配 locale 时使用）';
COMMENT ON COLUMN "public"."im_i18n_language"."sort_order" IS '展示排序（升序）';
COMMENT ON COLUMN "public"."im_i18n_language"."status" IS '启用状态：0停用/1启用（停用后不下发给客户端）';
COMMENT ON COLUMN "public"."im_i18n_language"."remark" IS '备注';
COMMENT ON COLUMN "public"."im_i18n_language"."creator" IS '创建者';
COMMENT ON COLUMN "public"."im_i18n_language"."create_time" IS '创建时间';
COMMENT ON COLUMN "public"."im_i18n_language"."updater" IS '更新者';
COMMENT ON COLUMN "public"."im_i18n_language"."update_time" IS '更新时间';
COMMENT ON COLUMN "public"."im_i18n_language"."deleted" IS '是否删除（软删除）';
CREATE UNIQUE INDEX "uk_im_i18n_language_locale" ON "public"."im_i18n_language" ("locale_code") WHERE "deleted" = false;
COMMENT ON INDEX "public"."uk_im_i18n_language_locale" IS 'locale 唯一（未删除内）';
CREATE INDEX "idx_im_i18n_language_status" ON "public"."im_i18n_language" ("status", "sort_order") WHERE "deleted" = false;
COMMENT ON INDEX "public"."idx_im_i18n_language_status" IS '查启用语言列表索引';

-- ----------------------------
-- Table structure for im_i18n_namespace（命名空间：按应用+模块给文案分组，也是发布包的粒度）
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_i18n_namespace";
CREATE TABLE "public"."im_i18n_namespace" (
    "id"             bigserial    NOT NULL,
    "namespace_code" varchar(96)  COLLATE "pg_catalog"."default" NOT NULL,
    "namespace_name" varchar(128) COLLATE "pg_catalog"."default" NOT NULL,
    "app_code"       varchar(64)  COLLATE "pg_catalog"."default",
    "description"    varchar(500) COLLATE "pg_catalog"."default",
    "sort_order"     int4         NOT NULL DEFAULT 100,
    "status"         int2         NOT NULL DEFAULT 1,
    "creator"        varchar(64)  COLLATE "pg_catalog"."default" NOT NULL DEFAULT ''::character varying,
    "create_time"    timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "updater"        varchar(64)  COLLATE "pg_catalog"."default" NOT NULL DEFAULT ''::character varying,
    "update_time"    timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "deleted"        bool         NOT NULL DEFAULT false,
    CONSTRAINT "pk_im_i18n_namespace" PRIMARY KEY ("id")
);
COMMENT ON TABLE "public"."im_i18n_namespace" IS '国际化命名空间';
COMMENT ON COLUMN "public"."im_i18n_namespace"."id" IS '主键ID（自增）';
COMMENT ON COLUMN "public"."im_i18n_namespace"."namespace_code" IS '命名空间编码（未删除内唯一，如 client.message）';
COMMENT ON COLUMN "public"."im_i18n_namespace"."namespace_name" IS '命名空间名称';
COMMENT ON COLUMN "public"."im_i18n_namespace"."app_code" IS '所属应用编码（对应 im_app.app_code）';
COMMENT ON COLUMN "public"."im_i18n_namespace"."description" IS '说明';
COMMENT ON COLUMN "public"."im_i18n_namespace"."sort_order" IS '展示排序（升序）';
COMMENT ON COLUMN "public"."im_i18n_namespace"."status" IS '启用状态：0停用/1启用';
COMMENT ON COLUMN "public"."im_i18n_namespace"."creator" IS '创建者';
COMMENT ON COLUMN "public"."im_i18n_namespace"."create_time" IS '创建时间';
COMMENT ON COLUMN "public"."im_i18n_namespace"."updater" IS '更新者';
COMMENT ON COLUMN "public"."im_i18n_namespace"."update_time" IS '更新时间';
COMMENT ON COLUMN "public"."im_i18n_namespace"."deleted" IS '是否删除（软删除）';
CREATE UNIQUE INDEX "uk_im_i18n_namespace_code" ON "public"."im_i18n_namespace" ("namespace_code") WHERE "deleted" = false;
COMMENT ON INDEX "public"."uk_im_i18n_namespace_code" IS '命名空间编码唯一（未删除内）';
CREATE INDEX "idx_im_i18n_namespace_app" ON "public"."im_i18n_namespace" ("app_code", "status", "sort_order") WHERE "deleted" = false;
COMMENT ON INDEX "public"."idx_im_i18n_namespace_app" IS '按应用查启用命名空间索引';

-- ----------------------------
-- Table structure for im_i18n_message（文案条目：一条 key 在一种语言下的译文 + 翻译/审核状态）
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_i18n_message";
CREATE TABLE "public"."im_i18n_message" (
    "id"               bigserial    NOT NULL,
    "namespace_id"     int8         NOT NULL,
    "message_key"      varchar(255) COLLATE "pg_catalog"."default" NOT NULL,
    "locale_code"      varchar(32)  COLLATE "pg_catalog"."default" NOT NULL,
    "message_value"    text         COLLATE "pg_catalog"."default" NOT NULL,
    "source_value"     text         COLLATE "pg_catalog"."default",
    "value_type"       varchar(32)  COLLATE "pg_catalog"."default" NOT NULL DEFAULT 'text'::character varying,
    "translate_status" int2         NOT NULL DEFAULT 0,
    "review_status"    int2         NOT NULL DEFAULT 0,
    "version_hash"     varchar(64)  COLLATE "pg_catalog"."default",
    "translated_by"    varchar(64)  COLLATE "pg_catalog"."default",
    "reviewed_by"      varchar(64)  COLLATE "pg_catalog"."default",
    "reviewed_at"      timestamp(3),
    "published_at"     timestamp(3),
    "remark"           varchar(500) COLLATE "pg_catalog"."default",
    "creator"          varchar(64)  COLLATE "pg_catalog"."default" NOT NULL DEFAULT ''::character varying,
    "create_time"      timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "updater"          varchar(64)  COLLATE "pg_catalog"."default" NOT NULL DEFAULT ''::character varying,
    "update_time"      timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "deleted"          bool         NOT NULL DEFAULT false,
    CONSTRAINT "pk_im_i18n_message" PRIMARY KEY ("id")
);
COMMENT ON TABLE "public"."im_i18n_message" IS '国际化文案条目';
COMMENT ON COLUMN "public"."im_i18n_message"."id" IS '主键ID（自增）';
COMMENT ON COLUMN "public"."im_i18n_message"."namespace_id" IS '所属命名空间ID';
COMMENT ON COLUMN "public"."im_i18n_message"."message_key" IS '文案 key（同命名空间+语言内唯一，如 pages.settings.title）';
COMMENT ON COLUMN "public"."im_i18n_message"."locale_code" IS '语言标识（对应 im_i18n_language.locale_code）';
COMMENT ON COLUMN "public"."im_i18n_message"."message_value" IS '译文内容';
COMMENT ON COLUMN "public"."im_i18n_message"."source_value" IS '源语言原文（翻译参照；源文变更时据此判定需重译）';
COMMENT ON COLUMN "public"."im_i18n_message"."value_type" IS '内容形态：text 纯文本/rich 富文本/json 结构化/plural 复数形式';
COMMENT ON COLUMN "public"."im_i18n_message"."translate_status" IS '翻译状态：0未翻译/1已翻译/2需更新（源文已变）';
COMMENT ON COLUMN "public"."im_i18n_message"."review_status" IS '审核状态：0待审核/1已通过/2已拒绝';
COMMENT ON COLUMN "public"."im_i18n_message"."version_hash" IS '内容指纹（源文+译文哈希，用于判定是否变更）';
COMMENT ON COLUMN "public"."im_i18n_message"."translated_by" IS '翻译人';
COMMENT ON COLUMN "public"."im_i18n_message"."reviewed_by" IS '审核人';
COMMENT ON COLUMN "public"."im_i18n_message"."reviewed_at" IS '审核时间';
COMMENT ON COLUMN "public"."im_i18n_message"."published_at" IS '最近一次被打入发布包的时间';
COMMENT ON COLUMN "public"."im_i18n_message"."remark" IS '备注（给译者的上下文说明）';
COMMENT ON COLUMN "public"."im_i18n_message"."creator" IS '创建者';
COMMENT ON COLUMN "public"."im_i18n_message"."create_time" IS '创建时间';
COMMENT ON COLUMN "public"."im_i18n_message"."updater" IS '更新者';
COMMENT ON COLUMN "public"."im_i18n_message"."update_time" IS '更新时间';
COMMENT ON COLUMN "public"."im_i18n_message"."deleted" IS '是否删除（软删除）';
CREATE UNIQUE INDEX "uk_im_i18n_message_key_locale" ON "public"."im_i18n_message" ("namespace_id", "message_key", "locale_code") WHERE "deleted" = false;
COMMENT ON INDEX "public"."uk_im_i18n_message_key_locale" IS '同命名空间同 key 同语言唯一（未删除内）';
CREATE INDEX "idx_im_i18n_message_locale_status" ON "public"."im_i18n_message" ("namespace_id", "locale_code", "review_status", "translate_status") WHERE "deleted" = false;
COMMENT ON INDEX "public"."idx_im_i18n_message_locale_status" IS '翻译工作台按语言+状态筛选索引';

-- ----------------------------
-- Table structure for im_i18n_bundle（发布包：某命名空间某语言的全量文案快照，版本化下发客户端）
-- ----------------------------
DROP TABLE IF EXISTS "public"."im_i18n_bundle";
CREATE TABLE "public"."im_i18n_bundle" (
    "id"             bigserial    NOT NULL,
    "namespace_id"   int8         NOT NULL,
    "locale_code"    varchar(32)  COLLATE "pg_catalog"."default" NOT NULL,
    "version_no"     int4         NOT NULL,
    "release_status" int2         NOT NULL DEFAULT 1,
    "entry_count"    int4         NOT NULL DEFAULT 0,
    "bundle_hash"    varchar(64)  COLLATE "pg_catalog"."default",
    "bundle_json"    text         COLLATE "pg_catalog"."default" NOT NULL,
    "publish_time"   timestamp(3),
    "creator"        varchar(64)  COLLATE "pg_catalog"."default" NOT NULL DEFAULT ''::character varying,
    "create_time"    timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "updater"        varchar(64)  COLLATE "pg_catalog"."default" NOT NULL DEFAULT ''::character varying,
    "update_time"    timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    "deleted"        bool         NOT NULL DEFAULT false,
    CONSTRAINT "pk_im_i18n_bundle" PRIMARY KEY ("id")
);
COMMENT ON TABLE "public"."im_i18n_bundle" IS '国际化发布包';
COMMENT ON COLUMN "public"."im_i18n_bundle"."id" IS '主键ID（自增）';
COMMENT ON COLUMN "public"."im_i18n_bundle"."namespace_id" IS '所属命名空间ID';
COMMENT ON COLUMN "public"."im_i18n_bundle"."locale_code" IS '语言标识';
COMMENT ON COLUMN "public"."im_i18n_bundle"."version_no" IS '包版本号（同命名空间+语言内唯一，递增；客户端据此判断是否需更新）';
COMMENT ON COLUMN "public"."im_i18n_bundle"."release_status" IS '发布状态：1已发布（包由「发布」动作生成；后端未定义其它取值）';
COMMENT ON COLUMN "public"."im_i18n_bundle"."entry_count" IS '包内文案条数（单位：条）';
COMMENT ON COLUMN "public"."im_i18n_bundle"."bundle_hash" IS '包内容哈希（客户端比对，未变则跳过下载）';
COMMENT ON COLUMN "public"."im_i18n_bundle"."bundle_json" IS '包内容（JSON：key → 译文的全量映射）';
COMMENT ON COLUMN "public"."im_i18n_bundle"."publish_time" IS '发布时间';
COMMENT ON COLUMN "public"."im_i18n_bundle"."creator" IS '创建者';
COMMENT ON COLUMN "public"."im_i18n_bundle"."create_time" IS '创建时间';
COMMENT ON COLUMN "public"."im_i18n_bundle"."updater" IS '更新者';
COMMENT ON COLUMN "public"."im_i18n_bundle"."update_time" IS '更新时间';
COMMENT ON COLUMN "public"."im_i18n_bundle"."deleted" IS '是否删除（软删除）';
CREATE UNIQUE INDEX "uk_im_i18n_bundle_version" ON "public"."im_i18n_bundle" ("namespace_id", "locale_code", "version_no") WHERE "deleted" = false;
COMMENT ON INDEX "public"."uk_im_i18n_bundle_version" IS '同命名空间同语言版本号唯一（未删除内）';
CREATE INDEX "idx_im_i18n_bundle_latest" ON "public"."im_i18n_bundle" ("namespace_id", "locale_code", "release_status", "version_no" DESC) WHERE "deleted" = false;
COMMENT ON INDEX "public"."idx_im_i18n_bundle_latest" IS '查最新已发布包索引（客户端拉取文案热路径）';

-- ============================================================
-- Lucky Cloud · 管理 · 后台 RBAC（管理员账号 / 角色 / 菜单 / 登录设备）
-- 目标库：im-system（管理库，文件内 \connect 切库）
--
-- ⚠ 本文件建的是**独立数据库 `im-system`**（对应 im-system 服务的 spring.datasource.system），
--   与 IM 业务库 `im-core` 分离。docker 的 POSTGRES_DB 只建 im-core，故此处显式创建并切库。
--   `\c` 只在本文件的 psql 会话内生效，后续脚本仍回到 im-core。
--
-- 列注释：业务含义[：码值][（单位…）]；默认值/必填见 DDL。
-- 注：本库沿用 created_at/updated_at/deleted(int) 审计列风格，与 im-core 的 create_time/deleted(bool) 不同。
-- ============================================================

SELECT 'CREATE DATABASE "im-system"'
WHERE NOT EXISTS (
    SELECT 1 FROM pg_database WHERE datname = 'im-system'
)\gexec

\connect "im-system"

CREATE OR REPLACE FUNCTION "public"."fn_im_set_update_time"()
    RETURNS "pg_catalog"."trigger" AS $BODY$
BEGIN
    NEW.update_time := CURRENT_TIMESTAMP(3);
RETURN NEW;
END;
$BODY$
LANGUAGE plpgsql VOLATILE
  COST 100;

COMMENT ON FUNCTION "public"."fn_im_set_update_time"() IS '统一维护 update_time（更新时间）触发器函数（单位：毫秒）';

-- ----------------------------
-- Table structure for sys_department（组织部门）
-- ----------------------------
CREATE TABLE IF NOT EXISTS sys_department (
    id             BIGSERIAL PRIMARY KEY,
    parent_id      BIGINT,
    code           VARCHAR(64)  NOT NULL,
    name           VARCHAR(128) NOT NULL,
    leader_user_id BIGINT,
    phone          VARCHAR(32),
    email          VARCHAR(128),
    sort_order     INT          NOT NULL DEFAULT 0,
    status         INT          NOT NULL DEFAULT 1,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    deleted        INT          NOT NULL DEFAULT 0
);

CREATE UNIQUE INDEX IF NOT EXISTS uk_sys_department_code ON sys_department (code) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_sys_department_parent ON sys_department (parent_id, sort_order) WHERE deleted = 0;

-- ----------------------------
-- Table structure for sys_user（后台管理员账号）
-- ----------------------------
CREATE TABLE IF NOT EXISTS sys_user (
    id            BIGSERIAL PRIMARY KEY,
    username      VARCHAR(64)  NOT NULL,
    email         VARCHAR(128) NOT NULL,
    password_hash VARCHAR(255),
    nickname      VARCHAR(64),
    department_id BIGINT REFERENCES sys_department(id),
    status        INT          NOT NULL DEFAULT 1,
    token_version INT          NOT NULL DEFAULT 0,
    last_login_at TIMESTAMPTZ,
    last_login_ip VARCHAR(64),
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    deleted       INT          NOT NULL DEFAULT 0
);
ALTER TABLE sys_user ADD COLUMN IF NOT EXISTS department_id BIGINT;
COMMENT ON TABLE sys_user IS '后台管理员账号';
COMMENT ON COLUMN sys_user.id IS '主键ID（自增）';
COMMENT ON COLUMN sys_user.username IS '登录用户名（未删除内唯一）';
COMMENT ON COLUMN sys_user.email IS '邮箱（未删除内唯一）';
COMMENT ON COLUMN sys_user.password_hash IS '密码哈希（bcrypt）';
COMMENT ON COLUMN sys_user.nickname IS '昵称';
COMMENT ON COLUMN sys_user.status IS '账号状态：0禁用/1正常';
COMMENT ON COLUMN sys_user.token_version IS '令牌版本：自增即让该账号已签发的令牌全部失效（强制下线）';
COMMENT ON COLUMN sys_user.last_login_at IS '最后登录时间';
COMMENT ON COLUMN sys_user.last_login_ip IS '最后登录 IP';
COMMENT ON COLUMN sys_user.created_at IS '创建时间';
COMMENT ON COLUMN sys_user.updated_at IS '更新时间';
COMMENT ON COLUMN sys_user.deleted IS '是否删除（软删除）：0否/1是';

CREATE UNIQUE INDEX IF NOT EXISTS uk_sys_user_username ON sys_user (username) WHERE deleted = 0;
CREATE UNIQUE INDEX IF NOT EXISTS uk_sys_user_email ON sys_user (email) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_sys_user_department ON sys_user (department_id) WHERE deleted = 0;

-- ----------------------------
-- Table structure for sys_post / sys_user_post（岗位及用户岗位）
-- ----------------------------
CREATE TABLE IF NOT EXISTS sys_post (
    id            BIGSERIAL PRIMARY KEY,
    department_id BIGINT REFERENCES sys_department(id),
    code          VARCHAR(64)  NOT NULL,
    name          VARCHAR(128) NOT NULL,
    description   VARCHAR(500),
    sort_order    INT          NOT NULL DEFAULT 0,
    status        INT          NOT NULL DEFAULT 1,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    deleted       INT          NOT NULL DEFAULT 0
);

CREATE UNIQUE INDEX IF NOT EXISTS uk_sys_post_code ON sys_post (code) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_sys_post_department ON sys_post (department_id, sort_order) WHERE deleted = 0;

CREATE TABLE IF NOT EXISTS sys_user_post (
    id         BIGSERIAL PRIMARY KEY,
    user_id    BIGINT      NOT NULL REFERENCES sys_user(id) ON DELETE CASCADE,
    post_id    BIGINT      NOT NULL REFERENCES sys_post(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_by BIGINT,
    UNIQUE (user_id, post_id)
);

CREATE INDEX IF NOT EXISTS idx_sys_user_post_user ON sys_user_post (user_id);
CREATE INDEX IF NOT EXISTS idx_sys_user_post_post ON sys_user_post (post_id);

-- ----------------------------
-- Table structure for sys_login_device（管理员登录设备：指纹去重 + 登录足迹）
-- ----------------------------
CREATE TABLE IF NOT EXISTS sys_login_device (
    id                 BIGSERIAL PRIMARY KEY,
    user_id            BIGINT       NOT NULL REFERENCES sys_user(id) ON DELETE CASCADE,
    device_key         VARCHAR(128) NOT NULL DEFAULT '',
    device_fingerprint VARCHAR(128) NOT NULL,
    device_type        VARCHAR(32)  NOT NULL DEFAULT 'unknown',
    os_name            VARCHAR(64)  NOT NULL DEFAULT 'Unknown',
    browser_name       VARCHAR(64)  NOT NULL DEFAULT 'Unknown',
    client_ip          VARCHAR(64),
    user_agent         VARCHAR(500),
    first_login_at     TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    last_login_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    login_count        BIGINT       NOT NULL DEFAULT 1,
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at         TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    deleted            INT          NOT NULL DEFAULT 0
);
COMMENT ON TABLE sys_login_device IS '管理员登录设备';
COMMENT ON COLUMN sys_login_device.id IS '主键ID（自增）';
COMMENT ON COLUMN sys_login_device.user_id IS '所属管理员ID（账号删除级联删除）';
COMMENT ON COLUMN sys_login_device.device_key IS '设备业务标识';
COMMENT ON COLUMN sys_login_device.device_fingerprint IS '设备指纹（与 user_id 共同唯一，用于同设备去重）';
COMMENT ON COLUMN sys_login_device.device_type IS '设备类型（如 pc/mobile；未知为 unknown）';
COMMENT ON COLUMN sys_login_device.os_name IS '操作系统';
COMMENT ON COLUMN sys_login_device.browser_name IS '浏览器';
COMMENT ON COLUMN sys_login_device.client_ip IS '客户端 IP';
COMMENT ON COLUMN sys_login_device.user_agent IS 'User-Agent 原文';
COMMENT ON COLUMN sys_login_device.first_login_at IS '首次登录时间';
COMMENT ON COLUMN sys_login_device.last_login_at IS '最后登录时间';
COMMENT ON COLUMN sys_login_device.login_count IS '累计登录次数（单位：次）';
COMMENT ON COLUMN sys_login_device.created_at IS '创建时间';
COMMENT ON COLUMN sys_login_device.updated_at IS '更新时间';
COMMENT ON COLUMN sys_login_device.deleted IS '是否删除（软删除）：0否/1是';

CREATE UNIQUE INDEX IF NOT EXISTS uk_sys_login_device_user_fp ON sys_login_device (user_id, device_fingerprint);
CREATE INDEX IF NOT EXISTS idx_sys_login_device_user_time ON sys_login_device (user_id, last_login_at DESC) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_sys_login_device_time ON sys_login_device (last_login_at DESC) WHERE deleted = 0;

-- ----------------------------
-- Table structure for sys_role（角色：权限点以 JSON 数组承载）
-- ----------------------------
CREATE TABLE IF NOT EXISTS sys_role (
    id          BIGSERIAL PRIMARY KEY,
    code        VARCHAR(64) NOT NULL,
    name        VARCHAR(64) NOT NULL,
    permissions JSON        NOT NULL DEFAULT '[]',
    built_in    INT         NOT NULL DEFAULT 0,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    deleted     INT         NOT NULL DEFAULT 0
);
COMMENT ON TABLE sys_role IS '后台角色';
COMMENT ON COLUMN sys_role.id IS '主键ID（自增）';
COMMENT ON COLUMN sys_role.code IS '角色编码（未删除内唯一，如 admin）';
COMMENT ON COLUMN sys_role.name IS '角色名称';
COMMENT ON COLUMN sys_role.permissions IS '权限点列表（JSON 数组，元素对应 sys_menu.permission）';
COMMENT ON COLUMN sys_role.built_in IS '是否内置角色（内置不可删改）：0否/1是';
COMMENT ON COLUMN sys_role.created_at IS '创建时间';
COMMENT ON COLUMN sys_role.updated_at IS '更新时间';
COMMENT ON COLUMN sys_role.deleted IS '是否删除（软删除）：0否/1是';

CREATE UNIQUE INDEX IF NOT EXISTS uk_sys_role_code ON sys_role (code) WHERE deleted = 0;

-- ----------------------------
-- Table structure for sys_user_role（管理员-角色关联）
-- ----------------------------
CREATE TABLE IF NOT EXISTS sys_user_role (
    id         BIGSERIAL PRIMARY KEY,
    user_id    BIGINT      NOT NULL REFERENCES sys_user(id) ON DELETE CASCADE,
    role_id    BIGINT      NOT NULL REFERENCES sys_role(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_by BIGINT,
    UNIQUE (user_id, role_id)
);
COMMENT ON TABLE sys_user_role IS '管理员-角色关联';
COMMENT ON COLUMN sys_user_role.id IS '主键ID（自增）';
COMMENT ON COLUMN sys_user_role.user_id IS '管理员ID（账号删除级联删除）';
COMMENT ON COLUMN sys_user_role.role_id IS '角色ID（角色删除级联删除）';
COMMENT ON COLUMN sys_user_role.created_at IS '授予时间';
COMMENT ON COLUMN sys_user_role.created_by IS '授予人（管理员ID）';

CREATE INDEX IF NOT EXISTS idx_sys_user_role_user ON sys_user_role (user_id);
CREATE INDEX IF NOT EXISTS idx_sys_user_role_role ON sys_user_role (role_id);

-- ----------------------------
-- Table structure for sys_menu（后台菜单/权限点：树形结构）
-- ----------------------------
CREATE TABLE IF NOT EXISTS sys_menu (
    id         BIGSERIAL PRIMARY KEY,
    parent_id  BIGINT,
    code       VARCHAR(128) NOT NULL,
    name       VARCHAR(128) NOT NULL,
    menu_type  VARCHAR(16)  NOT NULL,
    permission VARCHAR(64),
    route_path VARCHAR(256),
    icon       VARCHAR(64),
    group_code VARCHAR(64),
    scope      VARCHAR(16)  NOT NULL DEFAULT 'system',
    sort_order INT          NOT NULL DEFAULT 0,
    status     INT          NOT NULL DEFAULT 1,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    deleted    INT          NOT NULL DEFAULT 0,
    CONSTRAINT uk_sys_menu_code UNIQUE (code)
);
COMMENT ON TABLE sys_menu IS '后台菜单 / 权限点';
COMMENT ON COLUMN sys_menu.id IS '主键ID（自增）';
COMMENT ON COLUMN sys_menu.parent_id IS '父菜单ID；NULL 表示顶级';
COMMENT ON COLUMN sys_menu.code IS '菜单编码（全局唯一）';
COMMENT ON COLUMN sys_menu.name IS '菜单名称';
COMMENT ON COLUMN sys_menu.menu_type IS '菜单类型（如 menu 目录/页面、button 按钮级权限点）';
COMMENT ON COLUMN sys_menu.permission IS '权限标识（被 sys_role.permissions 引用）';
COMMENT ON COLUMN sys_menu.route_path IS '前端路由路径';
COMMENT ON COLUMN sys_menu.icon IS '图标';
COMMENT ON COLUMN sys_menu.group_code IS '分组编码（同组内按 sort_order 排序）';
COMMENT ON COLUMN sys_menu.scope IS '适用范围（默认 system）';
COMMENT ON COLUMN sys_menu.sort_order IS '同级排序（升序）';
COMMENT ON COLUMN sys_menu.status IS '菜单状态：0禁用/1启用';
COMMENT ON COLUMN sys_menu.created_at IS '创建时间';
COMMENT ON COLUMN sys_menu.updated_at IS '更新时间';
COMMENT ON COLUMN sys_menu.deleted IS '是否删除（软删除）：0否/1是';

CREATE INDEX IF NOT EXISTS idx_sys_menu_parent ON sys_menu (parent_id);
CREATE INDEX IF NOT EXISTS idx_sys_menu_group ON sys_menu (group_code, sort_order);
CREATE INDEX IF NOT EXISTS idx_sys_menu_permission ON sys_menu (permission);

-- ----------------------------
-- Table structure for sys_config（系统动态参数：审计/消息/上传/推送/风控/发布等）
-- ----------------------------
CREATE TABLE IF NOT EXISTS sys_config (
    id            BIGSERIAL PRIMARY KEY,
    config_key    VARCHAR(128) NOT NULL,
    config_name   VARCHAR(128) NOT NULL,
    category      VARCHAR(64)  NOT NULL,
    scope         VARCHAR(32)  NOT NULL DEFAULT 'server',
    client_visible INT         NOT NULL DEFAULT 0,
    value_type    VARCHAR(32)  NOT NULL DEFAULT 'string',
    config_value  TEXT,
    default_value TEXT,
    options       TEXT,
    status        INT          NOT NULL DEFAULT 1,
    built_in      INT          NOT NULL DEFAULT 0,
    description   VARCHAR(500),
    created_by    BIGINT,
    updated_by    BIGINT,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    deleted       INT          NOT NULL DEFAULT 0
);
ALTER TABLE sys_config ADD COLUMN IF NOT EXISTS scope VARCHAR(32) NOT NULL DEFAULT 'server';
ALTER TABLE sys_config ADD COLUMN IF NOT EXISTS client_visible INT NOT NULL DEFAULT 0;
COMMENT ON TABLE sys_config IS '系统动态参数';
COMMENT ON COLUMN sys_config.id IS '主键ID（自增）';
COMMENT ON COLUMN sys_config.config_key IS '参数键（未删除内唯一，如 push.offline.enabled）';
COMMENT ON COLUMN sys_config.config_name IS '参数名称';
COMMENT ON COLUMN sys_config.category IS '参数分类（audit/message/upload/push/risk/release 等）';
COMMENT ON COLUMN sys_config.scope IS '参数作用域：admin后台/server服务端/client客户端/shared客户端和服务端共享';
COMMENT ON COLUMN sys_config.client_visible IS '是否允许客户端登录后拉取：0否/1是';
COMMENT ON COLUMN sys_config.value_type IS '值类型：string/number/boolean/json';
COMMENT ON COLUMN sys_config.config_value IS '当前参数值';
COMMENT ON COLUMN sys_config.default_value IS '默认参数值';
COMMENT ON COLUMN sys_config.options IS '可选项 JSON；用于枚举、范围、UI 提示等扩展';
COMMENT ON COLUMN sys_config.status IS '参数状态：0禁用/1启用';
COMMENT ON COLUMN sys_config.built_in IS '是否内置参数：0否/1是';
COMMENT ON COLUMN sys_config.description IS '参数说明';
COMMENT ON COLUMN sys_config.created_by IS '创建人（管理员ID）';
COMMENT ON COLUMN sys_config.updated_by IS '更新人（管理员ID）';
COMMENT ON COLUMN sys_config.created_at IS '创建时间';
COMMENT ON COLUMN sys_config.updated_at IS '更新时间';
COMMENT ON COLUMN sys_config.deleted IS '是否删除（软删除）：0否/1是';

CREATE UNIQUE INDEX IF NOT EXISTS uk_sys_config_key ON sys_config (config_key) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_sys_config_category ON sys_config (category, status) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_sys_config_scope ON sys_config (scope, client_visible, status) WHERE deleted = 0;

-- ----------------------------
-- Table structure for sys_dict_type / sys_dict_item（后台数据字典）
-- ----------------------------
CREATE TABLE IF NOT EXISTS sys_dict_type (
    id          BIGSERIAL PRIMARY KEY,
    code        VARCHAR(64)  NOT NULL,
    name        VARCHAR(128) NOT NULL,
    description VARCHAR(500),
    status      INT          NOT NULL DEFAULT 1,
    built_in    INT          NOT NULL DEFAULT 0,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    deleted     INT          NOT NULL DEFAULT 0
);

CREATE UNIQUE INDEX IF NOT EXISTS uk_sys_dict_type_code ON sys_dict_type (code) WHERE deleted = 0;

CREATE TABLE IF NOT EXISTS sys_dict_item (
    id           BIGSERIAL PRIMARY KEY,
    type_id      BIGINT       NOT NULL REFERENCES sys_dict_type(id) ON DELETE CASCADE,
    label        VARCHAR(128) NOT NULL,
    value        VARCHAR(128) NOT NULL,
    description  VARCHAR(500),
    tag_type     VARCHAR(32),
    sort_order   INT          NOT NULL DEFAULT 0,
    default_item INT          NOT NULL DEFAULT 0,
    status       INT          NOT NULL DEFAULT 1,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    deleted      INT          NOT NULL DEFAULT 0
);

CREATE UNIQUE INDEX IF NOT EXISTS uk_sys_dict_item_value ON sys_dict_item (type_id, value) WHERE deleted = 0;
CREATE UNIQUE INDEX IF NOT EXISTS uk_sys_dict_item_default ON sys_dict_item (type_id)
    WHERE deleted = 0 AND default_item = 1;
CREATE INDEX IF NOT EXISTS idx_sys_dict_item_type ON sys_dict_item (type_id, sort_order) WHERE deleted = 0;

-- ----------------------------
-- Table structure for sys_audit_log（后台操作审计：异步写入，避免影响主链路）
-- ----------------------------
CREATE TABLE IF NOT EXISTS sys_audit_log (
    id             BIGSERIAL PRIMARY KEY,
    admin_user_id  BIGINT,
    admin_username VARCHAR(64),
    action_module  VARCHAR(64),
    action_type    VARCHAR(64),
    permission     VARCHAR(64),
    request_method VARCHAR(16),
    request_uri    VARCHAR(512),
    client_ip      VARCHAR(64),
    user_agent     VARCHAR(500),
    status         INT         NOT NULL DEFAULT 1,
    http_status    INT,
    cost_ms        BIGINT      NOT NULL DEFAULT 0,
    error_message  VARCHAR(500),
    trace_id       VARCHAR(128),
    created_at     TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    deleted        INT         NOT NULL DEFAULT 0
);
COMMENT ON TABLE sys_audit_log IS '后台操作审计日志';
COMMENT ON COLUMN sys_audit_log.id IS '主键ID（自增）';
COMMENT ON COLUMN sys_audit_log.admin_user_id IS '操作管理员ID';
COMMENT ON COLUMN sys_audit_log.admin_username IS '操作管理员账号快照';
COMMENT ON COLUMN sys_audit_log.action_module IS '操作模块';
COMMENT ON COLUMN sys_audit_log.action_type IS '操作类型/接口摘要';
COMMENT ON COLUMN sys_audit_log.permission IS '命中的权限点';
COMMENT ON COLUMN sys_audit_log.request_method IS 'HTTP 方法';
COMMENT ON COLUMN sys_audit_log.request_uri IS '请求路径';
COMMENT ON COLUMN sys_audit_log.client_ip IS '客户端 IP';
COMMENT ON COLUMN sys_audit_log.user_agent IS 'User-Agent';
COMMENT ON COLUMN sys_audit_log.status IS '操作状态：0失败/1成功';
COMMENT ON COLUMN sys_audit_log.http_status IS 'HTTP 状态码';
COMMENT ON COLUMN sys_audit_log.cost_ms IS '接口耗时（毫秒）';
COMMENT ON COLUMN sys_audit_log.error_message IS '异常信息摘要';
COMMENT ON COLUMN sys_audit_log.trace_id IS '链路追踪ID';
COMMENT ON COLUMN sys_audit_log.created_at IS '创建时间';
COMMENT ON COLUMN sys_audit_log.deleted IS '是否删除（软删除）：0否/1是';

CREATE INDEX IF NOT EXISTS idx_sys_audit_log_time ON sys_audit_log (created_at DESC) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_sys_audit_log_admin ON sys_audit_log (admin_user_id, created_at DESC) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_sys_audit_log_module ON sys_audit_log (action_module, action_type, created_at DESC) WHERE deleted = 0;

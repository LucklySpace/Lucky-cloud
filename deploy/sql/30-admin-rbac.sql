-- ============================================================
-- Lucky Cloud · 管理 · 后台 RBAC（管理员账号 / 角色 / 菜单 / 登录设备）
--
-- ⚠ 本文件建的是**独立数据库 `im-system`**（对应 im-system 服务的 spring.datasource.system），
--   与 IM 业务库 `im-core` 分离。docker 的 POSTGRES_DB 只建 im-core，故此处显式创建并切库。
--   `\c` 只在本文件的 psql 会话内生效，后续脚本仍回到 im-core。
--
-- 列注释：业务含义[：码值][（单位…）]；默认值/必填见 DDL。
-- 注：本库沿用 created_at/updated_at/deleted(int) 审计列风格，与 im-core 的 create_time/deleted(bool) 不同。
-- ============================================================

CREATE DATABASE "im-system";

\c "im-system"

-- ----------------------------
-- Table structure for sys_user（后台管理员账号）
-- ----------------------------
CREATE TABLE IF NOT EXISTS sys_user (
    id            BIGSERIAL PRIMARY KEY,
    username      VARCHAR(64)  NOT NULL,
    email         VARCHAR(128) NOT NULL,
    password_hash VARCHAR(255),
    nickname      VARCHAR(64),
    status        INT          NOT NULL DEFAULT 1,
    token_version INT          NOT NULL DEFAULT 0,
    last_login_at TIMESTAMPTZ,
    last_login_ip VARCHAR(64),
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    deleted       INT          NOT NULL DEFAULT 0
);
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

-- IM System system database schema.
-- Database: spring.datasource.system

CREATE TABLE IF NOT EXISTS sys_user (
    id BIGSERIAL PRIMARY KEY,
    username VARCHAR(64) NOT NULL,
    email VARCHAR(128) NOT NULL,
    password_hash VARCHAR(255),
    nickname VARCHAR(64),
    status INT NOT NULL DEFAULT 1,
    token_version INT NOT NULL DEFAULT 0,
    last_login_at TIMESTAMPTZ,
    last_login_ip VARCHAR(64),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    deleted INT NOT NULL DEFAULT 0
);

CREATE UNIQUE INDEX IF NOT EXISTS uk_sys_user_username ON sys_user (username) WHERE deleted = 0;
CREATE UNIQUE INDEX IF NOT EXISTS uk_sys_user_email ON sys_user (email) WHERE deleted = 0;

CREATE TABLE IF NOT EXISTS sys_login_device (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES sys_user(id) ON DELETE CASCADE,
    device_key VARCHAR(128) NOT NULL DEFAULT '',
    device_fingerprint VARCHAR(128) NOT NULL,
    device_type VARCHAR(32) NOT NULL DEFAULT 'unknown',
    os_name VARCHAR(64) NOT NULL DEFAULT 'Unknown',
    browser_name VARCHAR(64) NOT NULL DEFAULT 'Unknown',
    client_ip VARCHAR(64),
    user_agent VARCHAR(500),
    first_login_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    last_login_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    login_count BIGINT NOT NULL DEFAULT 1,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    deleted INT NOT NULL DEFAULT 0
);

CREATE UNIQUE INDEX IF NOT EXISTS uk_sys_login_device_user_fp ON sys_login_device (user_id, device_fingerprint);
CREATE INDEX IF NOT EXISTS idx_sys_login_device_user_time ON sys_login_device (user_id, last_login_at DESC) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_sys_login_device_time ON sys_login_device (last_login_at DESC) WHERE deleted = 0;

CREATE TABLE IF NOT EXISTS sys_role (
    id BIGSERIAL PRIMARY KEY,
    code VARCHAR(64) NOT NULL,
    name VARCHAR(64) NOT NULL,
    permissions JSON NOT NULL DEFAULT '[]',
    built_in INT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    deleted INT NOT NULL DEFAULT 0
);

CREATE UNIQUE INDEX IF NOT EXISTS uk_sys_role_code ON sys_role (code) WHERE deleted = 0;

CREATE TABLE IF NOT EXISTS sys_user_role (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES sys_user(id) ON DELETE CASCADE,
    role_id BIGINT NOT NULL REFERENCES sys_role(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_by BIGINT,
    UNIQUE (user_id, role_id)
);

CREATE INDEX IF NOT EXISTS idx_sys_user_role_user ON sys_user_role (user_id);
CREATE INDEX IF NOT EXISTS idx_sys_user_role_role ON sys_user_role (role_id);

CREATE TABLE IF NOT EXISTS sys_menu (
    id BIGSERIAL PRIMARY KEY,
    parent_id BIGINT,
    code VARCHAR(128) NOT NULL,
    name VARCHAR(128) NOT NULL,
    menu_type VARCHAR(16) NOT NULL,
    permission VARCHAR(64),
    route_path VARCHAR(256),
    icon VARCHAR(64),
    group_code VARCHAR(64),
    scope VARCHAR(16) NOT NULL DEFAULT 'system',
    sort_order INT NOT NULL DEFAULT 0,
    status INT NOT NULL DEFAULT 1,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    deleted INT NOT NULL DEFAULT 0,
    CONSTRAINT uk_sys_menu_code UNIQUE (code)
);

CREATE INDEX IF NOT EXISTS idx_sys_menu_parent ON sys_menu (parent_id);
CREATE INDEX IF NOT EXISTS idx_sys_menu_group ON sys_menu (group_code, sort_order);
CREATE INDEX IF NOT EXISTS idx_sys_menu_permission ON sys_menu (permission);

-- ----------------------------
-- Seed menu: Push management
-- ----------------------------
INSERT INTO sys_menu (parent_id, code, name, menu_type, permission, route_path, icon, group_code, scope, sort_order, status, deleted)
VALUES (NULL, 'grp.message', '消息中心', 'GROUP', NULL, NULL, 'ChatDotRound', 'message', 'im', 4000, 1, 0)
ON CONFLICT (code) DO UPDATE SET
    name = EXCLUDED.name,
    menu_type = EXCLUDED.menu_type,
    icon = EXCLUDED.icon,
    group_code = EXCLUDED.group_code,
    scope = EXCLUDED.scope,
    sort_order = EXCLUDED.sort_order,
    status = EXCLUDED.status,
    deleted = 0,
    updated_at = NOW();

INSERT INTO sys_menu (parent_id, code, name, menu_type, permission, route_path, icon, group_code, scope, sort_order, status, deleted)
SELECT id, 'menu.im.push', '推送管理', 'MENU', 'im:push', 'im/push/manage', 'Bell', 'message', 'im', 1450, 1, 0
FROM sys_menu
WHERE code = 'grp.message'
ON CONFLICT (code) DO UPDATE SET
    parent_id = EXCLUDED.parent_id,
    name = EXCLUDED.name,
    menu_type = EXCLUDED.menu_type,
    permission = EXCLUDED.permission,
    route_path = EXCLUDED.route_path,
    icon = EXCLUDED.icon,
    group_code = EXCLUDED.group_code,
    scope = EXCLUDED.scope,
    sort_order = EXCLUDED.sort_order,
    status = EXCLUDED.status,
    deleted = 0,
    updated_at = NOW();

UPDATE sys_role
SET permissions = (
        SELECT COALESCE(jsonb_agg(DISTINCT p.value), '[]'::jsonb)::json
        FROM jsonb_array_elements_text(sys_role.permissions::jsonb || '["im:push","im:release","im:i18n"]'::jsonb) AS p(value)
    ),
    updated_at = NOW()
WHERE code IN ('admin', 'ADMIN')
  AND deleted = 0;

-- 管理库无损增量：组织架构、岗位与后台数据字典。
-- 用法：psql -v ON_ERROR_STOP=1 -d im-system -f 本文件


BEGIN;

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

ALTER TABLE sys_user ADD COLUMN IF NOT EXISTS department_id BIGINT;

DO $migration$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM pg_constraint
        WHERE conname = 'fk_sys_user_department'
          AND conrelid = 'sys_user'::regclass
    ) THEN
        ALTER TABLE sys_user
            ADD CONSTRAINT fk_sys_user_department
            FOREIGN KEY (department_id) REFERENCES sys_department(id);
    END IF;
END
$migration$;

CREATE INDEX IF NOT EXISTS idx_sys_user_department ON sys_user (department_id) WHERE deleted = 0;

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

WITH menu_items(code, name, permission, route_path, icon, sort_order) AS (
    VALUES
        ('menu.system.organization.manage', '组织架构', 'system:organization', 'system/organization/manage', 'OfficeBuilding', 2250),
        ('menu.system.dictionary.manage', '数据字典', 'system:dictionary', 'system/dictionary/manage', 'Collection', 2260)
)
INSERT INTO sys_menu (
    parent_id, code, name, menu_type, permission, route_path, icon, group_code, scope, sort_order, status, deleted
)
SELECT parent.id, item.code, item.name, 'MENU', item.permission, item.route_path,
       item.icon, 'system', 'im', item.sort_order, 1, 0
FROM menu_items item
JOIN sys_menu parent ON parent.code = 'grp.system' AND parent.deleted = 0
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
        SELECT COALESCE(jsonb_agg(permission ORDER BY permission), '[]'::jsonb)::json
        FROM (
            SELECT DISTINCT value AS permission
            FROM jsonb_array_elements_text(
                permissions::jsonb || '["system:organization","system:dictionary"]'::jsonb
            )
        ) merged
    ),
    updated_at = NOW()
WHERE code IN ('admin', 'ADMIN')
  AND deleted = 0;

COMMIT;

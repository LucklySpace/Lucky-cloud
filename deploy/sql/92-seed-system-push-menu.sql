-- ============================================================
-- Lucky Cloud · 管理 · 推送管理菜单 seed
-- Database: im-system
-- ============================================================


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

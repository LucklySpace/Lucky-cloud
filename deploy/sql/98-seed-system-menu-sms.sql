-- ============================================================
-- Lucky Cloud · 短信管理 · 菜单与权限 seed
-- 目标库：im-system（管理库，文件内 \connect 切库）
-- Database: im-system（管理库；发送记录表 im_sms_send_log 本体在业务库 im-core，见 22-core-sms-log.sql）
\connect "im-system"
-- ============================================================


-- 菜单：运维中心 → 短信管理（权限码 im:sms，对应 SmsAdminController @RequirePermission）
WITH menu_items(parent_code, code, name, permission, route_path, icon, group_code, sort_order) AS (
    VALUES
        ('grp.ops', 'menu.im.sms.records', '短信管理', 'im:sms', 'im/sms/records', 'Message', 'ops', 2060)
)
INSERT INTO sys_menu (parent_id, code, name, menu_type, permission, route_path, icon, group_code, scope, sort_order, status, deleted)
SELECT parent.id, item.code, item.name, 'MENU', item.permission, item.route_path, item.icon, item.group_code, 'im', item.sort_order, 1, 0
FROM menu_items item
JOIN sys_menu parent ON parent.code = item.parent_code AND parent.deleted = 0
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

-- admin 角色追加 im:sms 权限（幂等：去重聚合）
UPDATE sys_role
SET permissions = (
        SELECT COALESCE(jsonb_agg(permission_value ORDER BY permission_value), '[]'::jsonb)::json
        FROM (
            SELECT DISTINCT p.value AS permission_value
            FROM jsonb_array_elements_text(
                sys_role.permissions::jsonb || '["im:sms"]'::jsonb
            ) AS p(value)
        ) permissions
    ),
    updated_at = NOW()
WHERE code IN ('admin', 'ADMIN')
  AND deleted = 0;

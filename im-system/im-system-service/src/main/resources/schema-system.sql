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

CREATE TABLE IF NOT EXISTS sys_config (
    id BIGSERIAL PRIMARY KEY,
    config_key VARCHAR(128) NOT NULL,
    config_name VARCHAR(128) NOT NULL,
    category VARCHAR(64) NOT NULL,
    scope VARCHAR(32) NOT NULL DEFAULT 'server',
    client_visible INT NOT NULL DEFAULT 0,
    value_type VARCHAR(32) NOT NULL DEFAULT 'string',
    config_value TEXT,
    default_value TEXT,
    options TEXT,
    status INT NOT NULL DEFAULT 1,
    built_in INT NOT NULL DEFAULT 0,
    description VARCHAR(500),
    created_by BIGINT,
    updated_by BIGINT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    deleted INT NOT NULL DEFAULT 0
);

ALTER TABLE sys_config ADD COLUMN IF NOT EXISTS scope VARCHAR(32) NOT NULL DEFAULT 'server';
ALTER TABLE sys_config ADD COLUMN IF NOT EXISTS client_visible INT NOT NULL DEFAULT 0;

CREATE UNIQUE INDEX IF NOT EXISTS uk_sys_config_key ON sys_config (config_key) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_sys_config_category ON sys_config (category, status) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_sys_config_scope ON sys_config (scope, client_visible, status) WHERE deleted = 0;

CREATE TABLE IF NOT EXISTS sys_audit_log (
    id BIGSERIAL PRIMARY KEY,
    admin_user_id BIGINT,
    admin_username VARCHAR(64),
    action_module VARCHAR(64),
    action_type VARCHAR(64),
    permission VARCHAR(64),
    request_method VARCHAR(16),
    request_uri VARCHAR(512),
    client_ip VARCHAR(64),
    user_agent VARCHAR(500),
    status INT NOT NULL DEFAULT 1,
    http_status INT,
    cost_ms BIGINT NOT NULL DEFAULT 0,
    error_message VARCHAR(500),
    trace_id VARCHAR(128),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    deleted INT NOT NULL DEFAULT 0
);

CREATE INDEX IF NOT EXISTS idx_sys_audit_log_time ON sys_audit_log (created_at DESC) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_sys_audit_log_admin ON sys_audit_log (admin_user_id, created_at DESC) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_sys_audit_log_module ON sys_audit_log (action_module, action_type, created_at DESC) WHERE deleted = 0;

-- ----------------------------
-- Seed bootstrap admin role/account
-- Default account: admin / admin@luckly.local / admin123456
-- Change the password after first login.
-- ----------------------------
INSERT INTO sys_role (code, name, permissions, built_in, deleted)
SELECT 'admin', '系统管理员', '[]', 1, 0
WHERE NOT EXISTS (
    SELECT 1 FROM sys_role WHERE code = 'admin' AND deleted = 0
);

UPDATE sys_role
SET name = '系统管理员',
    built_in = 1,
    deleted = 0,
    updated_at = NOW()
WHERE code = 'admin'
  AND deleted = 0;

INSERT INTO sys_user (username, email, password_hash, nickname, status, token_version, deleted)
SELECT
    'admin',
    'admin@luckly.local',
    'ac0e7d037817094e9e0b4441f9bae3209d67b02fa484917065f71b16109a1a78',
    '系统管理员',
    1,
    0,
    0
WHERE NOT EXISTS (
    SELECT 1
    FROM sys_user
    WHERE deleted = 0
      AND (username = 'admin' OR email = 'admin@luckly.local')
);

INSERT INTO sys_user_role (user_id, role_id)
SELECT u.id, r.id
FROM sys_user u
JOIN sys_role r ON r.code = 'admin' AND r.deleted = 0
WHERE u.username = 'admin'
  AND u.deleted = 0
ON CONFLICT (user_id, role_id) DO NOTHING;

-- ----------------------------
-- Seed menu: IM enterprise admin catalog
-- ----------------------------
WITH menu_groups(code, name, icon, group_code, sort_order) AS (
    VALUES
        ('grp.user', '用户中心', 'UserFilled', 'user', 1000),
        ('grp.social', '社交关系', 'Connection', 'social', 1100),
        ('grp.group', '群管理', 'User', 'group', 1200),
        ('grp.message', '消息中心', 'ChatDotRound', 'message', 1300),
        ('grp.notice', '通知中心', 'Bell', 'notice', 1400),
        ('grp.content', '内容管理', 'Files', 'content', 1500),
        ('grp.review', '内容审核', 'WarnTriangleFilled', 'review', 1600),
        ('grp.av', '音视频', 'Phone', 'av', 1700),
        ('grp.file', '文件中心', 'FolderOpened', 'file', 1800),
        ('grp.risk', '风控中心', 'Key', 'risk', 1900),
        ('grp.ops', '运维中心', 'Monitor', 'ops', 2000),
        ('grp.analytics', '数据分析', 'TrendCharts', 'analytics', 2100),
        ('grp.system', '系统配置', 'Setting', 'system', 2200)
)
INSERT INTO sys_menu (parent_id, code, name, menu_type, permission, route_path, icon, group_code, scope, sort_order, status, deleted)
SELECT NULL, code, name, 'GROUP', NULL, NULL, icon, group_code, 'im', sort_order, 1, 0
FROM menu_groups
ON CONFLICT (code) DO UPDATE SET
    parent_id = NULL,
    name = EXCLUDED.name,
    menu_type = EXCLUDED.menu_type,
    permission = NULL,
    route_path = NULL,
    icon = EXCLUDED.icon,
    group_code = EXCLUDED.group_code,
    scope = EXCLUDED.scope,
    sort_order = EXCLUDED.sort_order,
    status = EXCLUDED.status,
    deleted = 0,
    updated_at = NOW();

WITH menu_items(parent_code, code, name, permission, route_path, icon, group_code, sort_order) AS (
    VALUES
        ('grp.user', 'menu.im.user.list', '用户', 'im:user', 'im/user/list', 'User', 'user', 1010),
        ('grp.user', 'menu.system.login-devices', '登录记录', 'system:user', 'system/login-devices', 'Monitor', 'user', 1020),
        ('grp.user', 'menu.im.user.tokens', '登录令牌', 'im:user', 'im/user/tokens', 'Tickets', 'user', 1030),
        ('grp.user', 'menu.im.user.stickers', '用户表情', 'im:user-sticker', 'im/user/stickers', 'Picture', 'user', 1040),

        ('grp.social', 'menu.im.relationship.friends', '好友', 'im:relationship', 'im/relationship/friends', 'Connection', 'social', 1110),
        ('grp.social', 'menu.im.relationship.requests', '好友申请', 'im:relationship', 'im/relationship/requests', 'Message', 'social', 1120),

        ('grp.group', 'menu.im.group.list', '群列表', 'im:group', 'im/group/list', 'User', 'group', 1210),

        ('grp.message', 'menu.im.message.private', '私聊消息', 'im:message', 'im/message/private', 'ChatLineRound', 'message', 1310),
        ('grp.message', 'menu.im.message.group', '群聊消息', 'im:message', 'im/message/group', 'ChatDotRound', 'message', 1320),
        ('grp.message', 'menu.im.message.sessions', '会话', 'im:message', 'im/message/sessions', 'Collection', 'message', 1330),
        ('grp.message', 'menu.im.message.offline', '离线消息', 'im:message', 'im/message/offline', 'Box', 'message', 1340),
        ('grp.message', 'menu.im.message.outbox', '投递出箱', 'im:message', 'im/message/outbox', 'Position', 'message', 1350),
        ('grp.message', 'menu.im.notice.system', '系统消息', 'im:notice', 'im/notice/system', 'MessageBox', 'message', 1360),
        ('grp.message', 'menu.im.push', '推送管理', 'im:push', 'im/push/manage', 'Bell', 'message', 1370),

        ('grp.notice', 'menu.im.notice.list', '系统公告', 'im:notice', 'im/notice/list', 'Bell', 'notice', 1410),
        ('grp.notice', 'menu.im.notice.receipts', '公告回执', 'im:notice', 'im/notice/receipts', 'Finished', 'notice', 1420),

        ('grp.content', 'menu.im.sensitive.manage', '敏感词', 'im:sensitive', 'im/sensitive/manage', 'Warning', 'content', 1510),
        ('grp.content', 'menu.im.sensitive.types', '敏感词分类', 'im:sensitive', 'im/sensitive/types', 'Files', 'content', 1520),
        ('grp.content', 'menu.im.sticker.manage', '表情管理', 'im:sticker', 'im/sticker/manage', 'PictureFilled', 'content', 1530),

        ('grp.review', 'menu.im.review.ai', 'AI 审核', 'im:review', 'im/review/ai', 'Cpu', 'review', 1610),
        ('grp.review', 'menu.im.review.images', '图片审核', 'im:review', 'im/review/images', 'Picture', 'review', 1620),
        ('grp.review', 'menu.im.review.videos', '视频审核', 'im:review', 'im/review/videos', 'VideoCamera', 'review', 1630),

        ('grp.av', 'menu.im.call.records', '通话记录', 'im:call', 'im/call/records', 'Phone', 'av', 1710),
        ('grp.av', 'menu.im.call.participants', '通话参与人', 'im:call', 'im/call/participants', 'User', 'av', 1720),
        ('grp.av', 'menu.im.livekit.rooms', 'LiveKit 房间', 'im:livekit', 'im/livekit/rooms', 'VideoCamera', 'av', 1730),

        ('grp.file', 'menu.im.oss.files', '文件', 'im:oss', 'im/oss/files', 'FolderOpened', 'file', 1810),
        ('grp.file', 'menu.im.oss.uploads', '未完成上传', 'im:oss', 'im/oss/uploads', 'UploadFilled', 'file', 1820),
        ('grp.file', 'menu.im.oss.images', '图片', 'im:oss', 'im/oss/images', 'Picture', 'file', 1830),
        ('grp.file', 'menu.im.oss.buckets', 'Bucket 统计', 'im:oss', 'im/oss/buckets', 'DataAnalysis', 'file', 1840),

        ('grp.risk', 'menu.im.risk.login', '登录风控', 'im:risk', 'im/risk/login', 'Key', 'risk', 1910),
        ('grp.risk', 'menu.im.risk.rate-limit', '反刷规则', 'im:risk', 'im/risk/rate-limit', 'Stopwatch', 'risk', 1920),
        ('grp.risk', 'menu.im.security.devices', '设备管理', 'im:security', 'im/security/devices', 'Monitor', 'risk', 1930),
        ('grp.risk', 'menu.im.risk.ip', 'IP 规则', 'im:risk', 'im/risk/ip', 'Location', 'risk', 1940),
        ('grp.risk', 'menu.im.risk.bans', '用户封禁', 'im:risk', 'im/risk/bans', 'Lock', 'risk', 1950),
        ('grp.risk', 'menu.im.security.blacklist', '黑名单', 'im:security', 'im/security/blacklist', 'CircleClose', 'risk', 1960),

        ('grp.ops', 'menu.im.monitor.services', '服务监控', 'im:monitor', 'im/monitor/services', 'Monitor', 'ops', 2010),
        ('grp.ops', 'menu.im.leaf.segments', 'Leaf 号段', 'im:leaf', 'im/leaf/segments', 'Cpu', 'ops', 2020),
        ('grp.ops', 'menu.im.leaf.bizkeys', 'Leaf 业务标识', 'im:leaf', 'im/leaf/bizkeys', 'Key', 'ops', 2030),
        ('grp.ops', 'menu.im.release.manage', '应用发布', 'im:release', 'im/release/manage', 'Upload', 'ops', 2040),
        ('grp.ops', 'menu.im.logging.logs', '日志检索', 'im:logging', 'im/logging/logs', 'Tickets', 'ops', 2080),
        ('grp.ops', 'menu.im.logging.analysis', '日志分析', 'im:logging', 'im/logging/analysis', 'DataAnalysis', 'ops', 2081),
        ('grp.ops', 'menu.im.logging.cleanup', '日志清理', 'im:logging', 'im/logging/cleanup', 'Delete', 'ops', 2082),

        ('grp.analytics', 'menu.im.analytics.overview', '数据概览', 'im:analytics', 'im/analytics/overview', 'DataAnalysis', 'analytics', 2110),
        ('grp.analytics', 'menu.im.analytics.daily', '运营日报', 'im:analytics', 'im/analytics/daily', 'TrendCharts', 'analytics', 2120),

        ('grp.system', 'menu.im.i18n.manage', '国际化配置', 'im:i18n', 'im/i18n/manage', 'Collection', 'system', 2210),
        ('grp.system', 'menu.system.user.manage', '后台账号', 'system:user', 'system/user/manage', 'UserFilled', 'system', 2220),
        ('grp.system', 'menu.system.role.manage', '角色权限', 'system:role', 'system/role/manage', 'Lock', 'system', 2230),
        ('grp.system', 'menu.system.menu.manage', '菜单配置', 'system:menu', 'system/menu/manage', 'Menu', 'system', 2240),
        ('grp.system', 'menu.system.config.manage', '系统参数', 'system:config', 'system/config/manage', 'Setting', 'system', 2250),
        ('grp.system', 'menu.system.audit.logs', '审计日志', 'system:audit', 'system/audit/logs', 'DocumentChecked', 'system', 2260)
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

-- Page-internal tab aliases should remain routable in the frontend registry, but should not clutter the sidebar.
UPDATE sys_menu
SET deleted = 1,
    status = 0,
    updated_at = NOW()
WHERE code IN (
    'menu.im.pushProviders',
    'menu.im.pushDevices',
    'menu.im.pushTasks',
    'menu.im.pushAttempts',
    'menu.im.pushTemplates',
    'menu.im.pushPreferences',
    'menu.im.releaseVersions',
    'menu.im.releaseAssets',
    'menu.im.i18n.languages',
    'menu.im.i18n.namespaces',
    'menu.im.i18n.messages',
    'menu.im.i18n.bundles',
    'menu.im.group.members',
    'menu.im.group.requests',
    'menu.im.group.notices',
    'menu.im.group.forbids',
    'menu.im.group.logs',
    'menu.im.group.policies'
);

-- Legacy leaf menu codes from earlier seeds duplicated the current menu.* catalog.
-- Keep the route registry and permissions; hide only stale sidebar rows.
UPDATE sys_menu
SET deleted = 1,
    status = 0,
    updated_at = NOW()
WHERE menu_type = 'MENU'
  AND deleted = 0
  AND (code LIKE 'im.%' OR code LIKE 'sys.%');

UPDATE sys_role
SET permissions = (
        SELECT COALESCE(jsonb_agg(permission_value ORDER BY permission_value), '[]'::jsonb)::json
        FROM (
            SELECT DISTINCT p.value AS permission_value
            FROM jsonb_array_elements_text(
                sys_role.permissions::jsonb ||
                '[
                    "im:user","im:user-sticker","im:relationship","im:group","im:message","im:notice",
                    "im:sensitive","im:sticker","im:review","im:call","im:livekit","im:oss",
                    "im:risk","im:security","im:monitor","im:leaf","im:release","im:logging","im:analytics",
                    "im:i18n","im:push","system:user","system:role","system:menu","system:config","system:audit"
                ]'::jsonb
            ) AS p(value)
        ) permissions
    ),
    updated_at = NOW()
WHERE code IN ('admin', 'ADMIN')
  AND deleted = 0;

INSERT INTO sys_config (
    config_key, config_name, category, scope, client_visible, value_type, config_value, default_value, options, status, built_in, description, deleted
)
VALUES
    ('system.audit.retention-days', '审计日志保留天数', 'audit', 'admin', 0, 'number', '180', '180', '{"min":30,"max":3650,"unit":"day"}', 1, 1, '后台操作审计日志默认保留时间。', 0),
    ('message.recall.timeout-sec', '消息撤回时限', 'message', 'shared', 1, 'number', '120', '120', '{"min":0,"max":86400,"unit":"second"}', 1, 1, '普通消息允许撤回的时间窗口，单位秒。', 0),
    ('upload.max-file-size-mb', '最大上传文件大小', 'upload', 'shared', 1, 'number', '100', '100', '{"min":1,"max":2048,"unit":"MB"}', 1, 1, '后台与客户端通用上传限制，单位 MB。', 0),
    ('push.offline.enabled', '离线推送开关', 'push', 'shared', 1, 'boolean', 'true', 'true', NULL, 1, 1, '控制 APNs/FCM/厂商通道离线推送总开关。', 0),
    ('risk.login.enabled', '登录风控开关', 'risk', 'server', 0, 'boolean', 'true', 'true', NULL, 1, 1, '控制后台和 IM 侧登录风控能力总开关。', 0),
    ('release.force-update.enabled', '应用强更开关', 'release', 'server', 0, 'boolean', 'true', 'true', NULL, 1, 1, '控制应用发布平台是否允许配置强制更新。', 0),
    ('im.group.max-members', '最大群组人数', 'message', 'shared', 1, 'number', '500', '500', '{"min":2,"max":10000,"unit":"person"}', 1, 1, '群聊可容纳的最大成员数，服务端强校验，客户端用于创建/邀请提示。', 0),
    ('im.message.history-retention-days', '历史消息保存天数', 'message', 'server', 0, 'number', '7', '7', '{"min":1,"max":3650,"unit":"day"}', 1, 1, '消息存储与归档清理的默认保留天数。', 0),
    ('im.message.max-length', '单条消息最大长度', 'message', 'shared', 1, 'number', '500', '500', '{"min":1,"max":10000,"unit":"char"}', 1, 1, '文本消息最大字符数，发送链路和客户端输入框共同使用。', 0),
    ('im.message.image.max-size-mb', '图片消息最大大小', 'message', 'shared', 1, 'number', '1', '1', '{"min":1,"max":100,"unit":"MB"}', 1, 1, '图片消息上传大小限制。', 0),
    ('im.message.send-rate-limit-per-minute', '消息发送频率限制', 'message', 'server', 0, 'number', '1', '1', '{"min":1,"max":600,"unit":"count/min"}', 1, 1, '单用户每分钟允许发送的消息数量，防刷链路读取。', 0),
    ('im.message.recall.enabled', '消息撤回开关', 'message', 'shared', 1, 'boolean', 'true', 'true', NULL, 1, 1, '控制普通消息是否允许撤回。', 0),
    ('im.message.read-receipt.enabled', '消息已读回执', 'message', 'shared', 1, 'boolean', 'true', 'true', NULL, 1, 1, '控制会话已读回执能力。', 0),
    ('im.message.image.enabled', '图片消息开关', 'message', 'shared', 1, 'boolean', 'true', 'true', NULL, 1, 1, '控制图片消息发送能力。', 0),
    ('im.message.voice.enabled', '语音消息开关', 'message', 'shared', 1, 'boolean', 'true', 'true', NULL, 1, 1, '控制语音消息发送能力。', 0),
    ('im.message.sensitive-filter.enabled', '消息敏感词过滤', 'message', 'server', 0, 'boolean', 'true', 'true', NULL, 1, 1, '控制消息发送链路是否执行敏感词过滤。', 0),
    ('im.client.footprint.enabled', '脚印回显', 'client', 'client', 1, 'boolean', 'false', 'false', NULL, 1, 1, '控制客户端是否展示消息/会话足迹回显。', 0),
    ('im.group.join-source.visible', '显示进群来源', 'client', 'client', 1, 'boolean', 'true', 'true', NULL, 1, 1, '控制客户端群成员资料是否展示进群来源。', 0),
    ('im.relationship.promotion-auto-friend.enabled', '推广自动成为好友', 'relationship', 'server', 0, 'boolean', 'false', 'false', NULL, 1, 1, '控制推广关系是否自动建立好友关系。', 0),
    ('im.client.resource-compression.enabled', '资源压缩', 'client', 'client', 1, 'boolean', 'true', 'true', NULL, 1, 1, '控制客户端上传/展示资源压缩策略。', 0),
    ('im.client.image-lazy-load.enabled', '图片懒加载', 'client', 'client', 1, 'boolean', 'true', 'true', NULL, 1, 1, '控制客户端图片懒加载能力。', 0),
    ('im.client.preload-pages', '预加载页数', 'client', 'client', 1, 'number', '2', '2', '{"min":0,"max":10,"unit":"page"}', 1, 1, '客户端列表分页预加载页数。', 0),
    ('im.client.image.max-size-mb', '客户端最大图片大小', 'client', 'client', 1, 'number', '2', '2', '{"min":1,"max":100,"unit":"MB"}', 1, 1, '客户端图片选择与上传前校验大小。', 0),
    ('im.call.voice.enabled', '语音通话开关', 'call', 'shared', 1, 'boolean', 'true', 'true', NULL, 1, 1, '控制语音通话入口与服务端通话能力。', 0),
    ('im.call.video.enabled', '视频通话开关', 'call', 'shared', 1, 'boolean', 'true', 'true', NULL, 1, 1, '控制视频通话入口与服务端通话能力。', 0),
    ('im.customer-service.enabled', '客服开关', 'customer-service', 'shared', 1, 'boolean', 'false', 'false', NULL, 1, 1, '控制客户端客服入口与后台客服能力。', 0),
    ('im.customer-service.max-session-per-agent', '客服最大接待会话数', 'customer-service', 'server', 0, 'number', '20', '20', '{"min":1,"max":500,"unit":"session"}', 1, 1, '单客服账号最大并发接待会话数。', 0),
    ('im.customer-service.welcome-message', '客服欢迎语', 'customer-service', 'client', 1, 'string', '您好，请问有什么可以帮您？', '您好，请问有什么可以帮您？', NULL, 1, 1, '客户端进入客服会话时展示的默认欢迎语。', 0)
ON CONFLICT (config_key) WHERE deleted = 0 DO UPDATE SET
    config_name = EXCLUDED.config_name,
    category = EXCLUDED.category,
    scope = EXCLUDED.scope,
    client_visible = EXCLUDED.client_visible,
    value_type = EXCLUDED.value_type,
    default_value = EXCLUDED.default_value,
    options = EXCLUDED.options,
    built_in = EXCLUDED.built_in,
    description = EXCLUDED.description,
    deleted = 0,
    updated_at = NOW();

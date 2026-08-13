-- ============================================================
-- Lucky Cloud · 种子 · 离线推送默认文案模板（参考数据，非演示）
-- 目标库：im-core（docker initdb 默认库 POSTGRES_DB，无需切库）
-- 幂等：ON CONFLICT DO NOTHING；依赖 20-core-push.sql 的 im_push_template。
-- ============================================================

INSERT INTO im_push_template (
    template_code,
    category,
    locale,
    title_template,
    body_template,
    preview_sensitive,
    status
) VALUES
('message.default', 'MESSAGE', 'zh-CN', '新消息', '你收到一条新消息', FALSE, 1),
('message.default', 'MESSAGE', 'en-US', 'New message', 'You have a new message', FALSE, 1),
('call.default', 'CALL', 'zh-CN', '音视频通话', '你有一个新的通话请求', FALSE, 1),
('call.default', 'CALL', 'en-US', 'Call', 'You have a new call request', FALSE, 1),
('system.default', 'SYSTEM', 'zh-CN', '系统通知', '你收到一条系统通知', FALSE, 1),
('system.default', 'SYSTEM', 'en-US', 'System notice', 'You have a system notice', FALSE, 1)
ON CONFLICT DO NOTHING;

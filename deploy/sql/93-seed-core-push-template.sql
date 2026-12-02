-- ============================================================
-- Lucky Cloud · 种子 · 通知文案模板（多渠道，参考数据）
-- 目标库：im-core（docker initdb 默认库 POSTGRES_DB，无需切库）
-- 幂等：ON CONFLICT DO NOTHING；依赖 20-core-push.sql 的 im_push_template。
-- 模板键 = (template_code, channel, locale)；占位符支持 {key}/${key}/{{key}}。
-- ============================================================

INSERT INTO im_push_template (
    template_code, channel, category, locale,
    title_template, body_template, content_type, variables, preview_sensitive, status
) VALUES
-- 离线推送（存量）
('message.default', 'PUSH', 'MESSAGE', 'zh-CN', '新消息', '你收到一条新消息', 'TEXT', NULL, FALSE, 1),
('message.default', 'PUSH', 'MESSAGE', 'en-US', 'New message', 'You have a new message', 'TEXT', NULL, FALSE, 1),
('call.default', 'PUSH', 'CALL', 'zh-CN', '音视频通话', '你有一个新的通话请求', 'TEXT', NULL, FALSE, 1),
('call.default', 'PUSH', 'CALL', 'en-US', 'Call', 'You have a new call request', 'TEXT', NULL, FALSE, 1),
('system.default', 'PUSH', 'SYSTEM', 'zh-CN', '系统通知', '你收到一条系统通知', 'TEXT', NULL, FALSE, 1),
('system.default', 'PUSH', 'SYSTEM', 'en-US', 'System notice', 'You have a system notice', 'TEXT', NULL, FALSE, 1),
-- 验证码（多渠道示范：同 code 配 SMS/EMAIL 两渠道）
('verify.code', 'SMS', 'SECURITY', 'zh-CN', '', '您的验证码是 {code}，{minutes} 分钟内有效，请勿泄露。', 'TEXT', '["code","minutes"]', TRUE, 1),
('verify.code', 'SMS', 'SECURITY', 'en-US', '', 'Your verification code is {code}, valid for {minutes} minutes.', 'TEXT', '["code","minutes"]', TRUE, 1),
('verify.code', 'EMAIL', 'SECURITY', 'zh-CN', '【Lucky】验证码', '您好，您的验证码是 <b>{code}</b>，{minutes} 分钟内有效。', 'HTML', '["code","minutes"]', TRUE, 1),
('verify.code', 'EMAIL', 'SECURITY', 'en-US', '[Lucky] Verification code', 'Hi, your verification code is <b>{code}</b>, valid for {minutes} minutes.', 'HTML', '["code","minutes"]', TRUE, 1),
-- 调度中心(im-quartz)任务失败/超时告警邮件(收件人 = 任务 alarmEmail;变量见 NotificationCenterAlarmNotifier)
('job.alarm', 'EMAIL', 'SYSTEM', 'zh-CN', '【Lucky 调度】任务{type}告警：{jobGroup}/{jobName}', '任务 <b>{jobGroup}/{jobName}</b> 执行{type}（重试轮次 {retryRound}）。<br/>执行器：{appName} · 处理器：{handler}<br/>时间：{time} · 调度节点：{node}<br/>原因：<pre>{error}</pre>', 'HTML', '["type","jobName","jobGroup","appName","handler","retryRound","error","time","node"]', FALSE, 1),
('job.alarm', 'EMAIL', 'SYSTEM', 'en-US', '[Lucky Scheduler] Job {type}: {jobGroup}/{jobName}', 'Job <b>{jobGroup}/{jobName}</b> {type} (retry round {retryRound}).<br/>Executor: {appName} · Handler: {handler}<br/>Time: {time} · Node: {node}<br/>Cause: <pre>{error}</pre>', 'HTML', '["type","jobName","jobGroup","appName","handler","retryRound","error","time","node"]', FALSE, 1),
-- 站内信示范
('system.announce', 'INBOX', 'SYSTEM', 'zh-CN', '{title}', '{content}', 'TEXT', '["title","content"]', FALSE, 1),
('system.announce', 'INBOX', 'SYSTEM', 'en-US', '{title}', '{content}', 'TEXT', '["title","content"]', FALSE, 1)
ON CONFLICT DO NOTHING;

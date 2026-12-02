-- 客户端举报/申诉功能开关(im_config, scope=BOTH, 随登录 clientConfig 下发);目标库 im-core;幂等可重复执行。
-- 关闭后:客户端隐藏入口 + 服务端(im-business)拒绝提交。改动后由 im-system 发布 Redis 快照即时生效。
BEGIN;

INSERT INTO "public"."im_config" (config_key, config_name, config_value, value_type, scope, enabled, description)
SELECT v.config_key, v.config_name, v.config_value, v.value_type, v.scope, true, v.description
FROM (VALUES
    ('im.risk.report.enabled', '用户举报功能开关', 'true', 'boolean', 'BOTH',
        '用户举报能力：关闭后客户端隐藏举报入口、服务端拒绝举报提交。'),
    ('im.risk.appeal.enabled', '处罚申诉功能开关', 'true', 'boolean', 'BOTH',
        '处罚申诉能力：关闭后客户端隐藏申诉入口、服务端拒绝申诉提交。')
) AS v(config_key, config_name, config_value, value_type, scope, description)
WHERE NOT EXISTS (
    SELECT 1 FROM "public"."im_config" c WHERE c.config_key = v.config_key AND c.deleted = false
);

COMMIT;

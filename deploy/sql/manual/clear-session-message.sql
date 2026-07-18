-- 一键清除会话与消息链路数据。
--
-- 范围：
--   1. 会话视图：im_chat、im_session、im_session_read_cursor
--   2. 消息正文：im_private_message、im_group_message、im_system_message
--   3. 投递链路：im_message_delivery、im_offline_message、im_outbox
--
-- 不清理：
--   1. 用户、好友、群组、群成员等基础关系数据
--   2. 系统通知 im_system_notice / im_system_notice_user
--   3. 字典、敏感词、表情包、认证设备等配置或基础数据
--
-- 使用：
--   psql -U lucky -d im-core -v ON_ERROR_STOP=1 -f deploy/sql/manual/clear-session-message.sql

BEGIN;

-- 防止多个清理任务并发执行。
SELECT pg_advisory_xact_lock(hashtext('lucky-cloud:clear-session-message'));

DO $$
DECLARE
    table_names text;
BEGIN
    SELECT string_agg(format('%I.%I', table_schema, table_name), ', ' ORDER BY clear_order)
    INTO table_names
    FROM (
        SELECT c.table_schema, c.table_name, v.clear_order
        FROM (
            VALUES
                (10, 'im_message_delivery'),
                (20, 'im_offline_message'),
                (30, 'im_outbox'),
                (40, 'im_private_message'),
                (50, 'im_group_message'),
                (60, 'im_system_message'),
                (70, 'im_chat'),
                (80, 'im_session_read_cursor'),
                (90, 'im_session')
        ) AS v(clear_order, table_name)
        JOIN information_schema.tables c
          ON c.table_schema = 'public'
         AND c.table_name = v.table_name
         AND c.table_type = 'BASE TABLE'
    ) matched_tables;

    IF table_names IS NULL THEN
        RAISE NOTICE 'No session/message tables found, skip cleanup.';
        RETURN;
    END IF;

    RAISE NOTICE 'Truncating session/message tables: %', table_names;
    EXECUTE 'TRUNCATE TABLE ' || table_names || ' RESTART IDENTITY';
END $$;

COMMIT;

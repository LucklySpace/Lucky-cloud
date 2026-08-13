-- ============================================================
-- Lucky Cloud · 业务演示数据（用户/资料/好友/会话/会话视图）
-- 目标库：im-core（docker initdb 默认库 POSTGRES_DB，无需切库）
-- 幂等：先清理本脚本管理的固定 demo 数据，再插入当前版本。
-- ============================================================

BEGIN;
-- ----------------------------
-- 清理旧 demo 数据
-- ----------------------------
DELETE FROM "public"."im_outbox"
WHERE "message_id" IN (
    SELECT "message_id" FROM "public"."im_private_message" WHERE "session_id" = 20001
)
   OR "message_id" IN (
    SELECT "message_id" FROM "public"."im_group_message" WHERE "session_id" = 20001
)
   OR "message_id" IN (
    SELECT "message_id" FROM "public"."im_system_message" WHERE "to_id" IN (10001, 10002, 10003, 10004)
);
DELETE FROM "public"."im_message_delivery"
WHERE "user_id" IN (10001, 10002, 10003, 10004);
DELETE FROM "public"."im_offline_message"
WHERE "user_id" IN (10001, 10002, 10003, 10004);
DELETE FROM "public"."im_private_message"
WHERE "session_id" = 20001
   OR "from_id" IN (10001, 10002, 10003, 10004)
   OR "to_id" IN (10001, 10002, 10003, 10004);
DELETE FROM "public"."im_system_message"
WHERE "to_id" IN (10001, 10002, 10003, 10004);
DELETE FROM "public"."im_session_read_cursor"
WHERE "session_id" = 20001
   OR "owner_id" IN (10001, 10002, 10003, 10004);
DELETE FROM "public"."im_chat"
WHERE "chat_id" IN (30001, 30002)
   OR "session_id" = 20001
   OR "owner_id" IN (10001, 10002, 10003, 10004);
DELETE FROM "public"."im_session"
WHERE "session_id" = 20001;
DELETE FROM "public"."im_friend_apply"
WHERE "user_id" IN (10001, 10002, 10003, 10004)
   OR "target_id" IN (10001, 10002, 10003, 10004)
   OR "handle_id" IN (10001, 10002, 10003, 10004);
DELETE FROM "public"."im_friend_blacklist"
WHERE "user_id" IN (10001, 10002, 10003, 10004)
   OR "target_id" IN (10001, 10002, 10003, 10004);
DELETE FROM "public"."im_friend_relation_ext"
WHERE "user_id" IN (10001, 10002, 10003, 10004)
   OR "friend_id" IN (10001, 10002, 10003, 10004);
DELETE FROM "public"."im_friend_relation"
WHERE "id" IN (100001, 100002, 100003, 100004)
   OR "user_id" IN (10001, 10002, 10003, 10004)
   OR "friend_id" IN (10001, 10002, 10003, 10004);
DELETE FROM "public"."im_auth_token"
WHERE "user_id" IN (10001, 10002, 10003, 10004);
DELETE FROM "public"."im_user_device"
WHERE "user_id" IN (10001, 10002, 10003, 10004);
DELETE FROM "public"."im_user_data"
WHERE "user_id" IN (10001, 10002, 10003, 10004);
DELETE FROM "public"."im_user"
WHERE "user_id" IN (10001, 10002, 10003, 10004);

-- ----------------------------
-- 预置用户
-- id 使用固定值（开发环境），生产环境请使用分布式 ID 生成器
-- 密码：均为 "123456"
-- DelegatingPasswordEncoder 格式：{bcrypt}...
-- ----------------------------
INSERT INTO "public"."im_user" ("user_id", "user_name", "password", "mobile", "email", "user_status", "shard_key", "creator", "updater")
VALUES
(10001, 'admin',
 '{bcrypt}$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy',
 '13800000001', 'admin@lucky.com', 1, 0, 'system', 'system'),
(10002, 'testuser',
 '{bcrypt}$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy',
 '13800000002', 'test@lucky.com', 1, 0, 'system', 'system'),
(10003, 'alice',
 '{bcrypt}$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy',
 '13800000003', 'alice@lucky.com', 1, 0, 'system', 'system'),
(10004, 'bob',
 '{bcrypt}$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy',
 '13800000004', 'bob@lucky.com', 1, 0, 'system', 'system');

-- ----------------------------
-- 用户资料
-- ----------------------------
INSERT INTO "public"."im_user_data" ("user_id", "nickname", "avatar", "gender", "location", "self_signature", "shard_key", "creator", "updater")
VALUES
(10001, '管理员', '', 1, '北京', '系统管理员', 0, 'system', 'system'),
(10002, '测试用户', '', 0, '上海', 'Hello Lucky Cloud!', 0, 'system', 'system'),
(10003, '爱丽丝', '', 0, '深圳', '世界那么大，我想去看看', 0, 'system', 'system'),
(10004, '鲍勃', '', 1, '杭州', '代码改变世界', 0, 'system', 'system');

-- ----------------------------
-- 好友关系：admin ↔ testuser, admin ↔ alice
-- ----------------------------
INSERT INTO "public"."im_friend_relation" ("id", "user_id", "friend_id", "relation_status", "source_type", "friend_since_time", "shard_key", "creator", "updater")
VALUES
(100001, 10001, 10002, 1, 1, CURRENT_TIMESTAMP(3), 0, 'system', 'system'),
(100002, 10002, 10001, 1, 1, CURRENT_TIMESTAMP(3), 0, 'system', 'system'),
(100003, 10001, 10003, 1, 1, CURRENT_TIMESTAMP(3), 0, 'system', 'system'),
(100004, 10003, 10001, 1, 1, CURRENT_TIMESTAMP(3), 0, 'system', 'system');

-- ----------------------------
-- 单聊会话：admin ↔ testuser
-- chat_type: 1=单聊, 2=群聊
-- ----------------------------
INSERT INTO "public"."im_session" ("session_id", "chat_type", "user_a_id", "user_b_id", "session_status", "shard_key", "creator", "updater")
VALUES (20001, 1, 10001, 10002, 1, 0, 'system', 'system');

-- ----------------------------
-- 会话视图：admin 和 testuser 各有一个会话记录
-- ----------------------------
INSERT INTO "public"."im_chat" ("chat_id", "owner_id", "session_id", "is_mute", "is_top", "sequence", "read_seq", "unread_count", "shard_key", "creator", "updater")
VALUES
(30001, 10001, 20001, 0, 0, 0, 0, 0, 0, 'system', 'system'),
(30002, 10002, 20001, 0, 0, 0, 0, 0, 0, 'system', 'system');

COMMIT;

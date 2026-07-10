-- ============================================================
-- Lucky Cloud - Seed / Demo Data
-- ============================================================
-- 用于开发和演示环境的样本数据。
-- 可直接在 init.sql 之后执行，或单独导入。
-- 每次执行都会先清理本脚本管理的固定 demo 数据，再插入当前版本数据。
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
    SELECT "message_id" FROM "public"."im_system_message" WHERE "to_user_id" IN (10001, 10002, 10003, 10004)
);
DELETE FROM "public"."im_message_delivery"
WHERE "user_id" IN (10001, 10002, 10003, 10004);
DELETE FROM "public"."im_offline_message"
WHERE "user_id" IN (10001, 10002, 10003, 10004);
DELETE FROM "public"."im_private_message"
WHERE "session_id" = 20001
   OR "from_user_id" IN (10001, 10002, 10003, 10004)
   OR "to_user_id" IN (10001, 10002, 10003, 10004);
DELETE FROM "public"."im_system_message"
WHERE "to_user_id" IN (10001, 10002, 10003, 10004);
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
DELETE FROM "public"."im_sensitive_word"
WHERE "type_id" IN (1, 2, 3, 4);
DELETE FROM "public"."im_sensitive_word_type"
WHERE "id" IN (1, 2, 3, 4);
DELETE FROM "public"."im_enum_dict_item"
WHERE "dict_id" IN (1, 2, 3, 4, 5);
DELETE FROM "public"."im_enum_dict"
WHERE "dict_id" IN (1, 2, 3, 4, 5);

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
-- 枚举字典
-- ----------------------------
INSERT INTO "public"."im_enum_dict" ("dict_id", "dict_code", "dict_name", "status", "description", "shard_key", "creator", "updater")
VALUES
(1, 'friend_relation_status', '好友关系状态', 1, 'im_friend_relation 表的 relation_status 字段枚举', 0, 'system', 'system'),
(2, 'group_role', '群成员角色', 1, 'im_group_member 的 group_role 字段枚举', 0, 'system', 'system'),
(3, 'message_content_type', '消息内容类型', 1, '私聊/群聊/系统消息表的 message_content_type 字段枚举', 0, 'system', 'system'),
(4, 'apply_status', '申请状态', 1, '好友申请/群申请的状态枚举', 0, 'system', 'system'),
(5, 'user_status', '用户状态', 1, 'im_user 的 user_status 字段枚举', 0, 'system', 'system');

-- ----------------------------
-- 枚举字典项
-- ----------------------------
INSERT INTO "public"."im_enum_dict_item" ("item_id", "dict_id", "item_value", "item_code", "item_name", "sort", "status", "shard_key", "creator", "updater")
VALUES
-- 好友关系状态 (dict_id=1)，对齐 im_friend_relation.relation_status：1正常/2已删除/3已拉黑/4已屏蔽
(101, 1, 1, 'NORMAL', '正常好友', 1, 1, 0, 'system', 'system'),
(102, 1, 2, 'DELETED', '已删除', 2, 1, 0, 'system', 'system'),
(103, 1, 3, 'BLACKLISTED', '已拉黑', 3, 1, 0, 'system', 'system'),
(104, 1, 4, 'BLOCKED', '已屏蔽', 4, 1, 0, 'system', 'system'),
-- 群成员角色 (dict_id=2)，对齐 im_group_member.group_role：0普通成员/1群主/2群管理员
(201, 2, 0, 'MEMBER', '普通成员', 1, 1, 0, 'system', 'system'),
(202, 2, 1, 'OWNER', '群主', 2, 1, 0, 'system', 'system'),
(203, 2, 2, 'ADMIN', '管理员', 3, 1, 0, 'system', 'system'),
-- 消息内容类型 (dict_id=3)
(301, 3, 0, 'TIP', '系统提示', 1, 1, 0, 'system', 'system'),
(302, 3, 1, 'TEXT', '文本消息', 2, 1, 0, 'system', 'system'),
(311, 3, 2, 'MARKDOWN', 'Markdown 文本', 3, 1, 0, 'system', 'system'),
(312, 3, 3, 'RICH_TEXT', '富文本', 4, 1, 0, 'system', 'system'),
(303, 3, 100, 'IMAGE', '图片消息', 3, 1, 0, 'system', 'system'),
(313, 3, 101, 'GIF', '动画图片', 4, 1, 0, 'system', 'system'),
(304, 3, 110, 'VIDEO', '视频消息', 4, 1, 0, 'system', 'system'),
(305, 3, 120, 'AUDIO', '语音消息', 5, 1, 0, 'system', 'system'),
(314, 3, 130, 'STICKER', '贴纸表情', 6, 1, 0, 'system', 'system'),
(306, 3, 200, 'FILE', '文件消息', 6, 1, 0, 'system', 'system'),
(315, 3, 201, 'ARCHIVE', '压缩包', 7, 1, 0, 'system', 'system'),
(316, 3, 202, 'DOCUMENT', '文档', 8, 1, 0, 'system', 'system'),
(307, 3, 300, 'LOCATION', '位置消息', 7, 1, 0, 'system', 'system'),
(317, 3, 310, 'CONTACT_CARD', '联系人名片', 9, 1, 0, 'system', 'system'),
(318, 3, 320, 'URL_PREVIEW', '链接预览', 10, 1, 0, 'system', 'system'),
(308, 3, 421, 'GROUP_OPERATION', '群操作消息', 11, 1, 0, 'system', 'system'),
(310, 3, 451, 'EDIT', '编辑消息', 12, 1, 0, 'system', 'system'),
(319, 3, 452, 'DELETE', '删除消息', 13, 1, 0, 'system', 'system'),
(309, 3, 453, 'RECALL', '撤回消息', 14, 1, 0, 'system', 'system'),
-- 申请状态 (dict_id=4)
(401, 4, 0, 'PENDING', '待处理', 1, 1, 0, 'system', 'system'),
(402, 4, 1, 'APPROVED', '已同意', 2, 1, 0, 'system', 'system'),
(403, 4, 2, 'REJECTED', '已拒绝', 3, 1, 0, 'system', 'system'),
(404, 4, 3, 'EXPIRED', '已过期', 4, 1, 0, 'system', 'system'),
(405, 4, 4, 'CANCELLED', '已撤销', 5, 1, 0, 'system', 'system'),
-- 用户状态 (dict_id=5)
(501, 5, 0, 'DISABLED', '已禁用', 1, 1, 0, 'system', 'system'),
(502, 5, 1, 'ACTIVE', '正常', 2, 1, 0, 'system', 'system');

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

-- ----------------------------
-- 敏感词类型（默认数据）
-- ----------------------------
INSERT INTO "public"."im_sensitive_word_type" ("id", "type_code", "type_name", "action_type", "level", "status", "shard_key", "creator", "updater")
VALUES
(1, 'POLITICAL', '政治敏感', 0, 1, 1, 0, 'system', 'system'),
(2, 'AD', '广告推广', 0, 2, 1, 0, 'system', 'system'),
(3, 'PORN', '色情低俗', 0, 3, 1, 0, 'system', 'system'),
(4, 'VIOLENCE', '暴力违法', 0, 4, 1, 0, 'system', 'system');

COMMIT;

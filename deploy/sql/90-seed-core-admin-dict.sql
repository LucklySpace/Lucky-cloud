-- ============================================================
-- Lucky Cloud · 管理/配置初始数据（枚举字典、敏感词类型）
-- 目标库：im-core（docker initdb 默认库 POSTGRES_DB，无需切库）
-- 枚举字典是各业务码值的权威出处（schema 列注释中的码值与此对齐）。
-- ============================================================


BEGIN;
DELETE FROM "public"."im_sensitive_word"
WHERE "type_id" IN (1, 2, 3, 4);
DELETE FROM "public"."im_sensitive_word_type"
WHERE "id" IN (1, 2, 3, 4);
DELETE FROM "public"."im_enum_dict_item"
WHERE "dict_id" IN (1, 2, 3, 4, 5);
DELETE FROM "public"."im_enum_dict"
WHERE "dict_id" IN (1, 2, 3, 4, 5);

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
-- 敏感词类型（默认数据）
-- ----------------------------
INSERT INTO "public"."im_sensitive_word_type" ("id", "type_code", "type_name", "action_type", "level", "status", "shard_key", "creator", "updater")
VALUES
(1, 'POLITICAL', '政治敏感', 1, 1, 1, 0, 'system', 'system'),
(2, 'AD', '广告推广', 2, 2, 1, 0, 'system', 'system'),
(3, 'PORN', '色情低俗', 1, 3, 1, 0, 'system', 'system'),
(4, 'VIOLENCE', '暴力违法', 1, 4, 1, 0, 'system', 'system');

COMMIT;

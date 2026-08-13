-- 好友备注落库：im_friend_relation 新增 remark 列。
--
-- 背景：好友备注原先只存 Redis（im:friend:alias:*），既丢数据又多一次回源；现改为落在关系行上，
-- 顺带白拿增量同步——好友列表增量走 selectFriendList 的 `update_time > cursor`，
-- 备注在关系行上就自动随游标同步到本人其它端。
--
-- 已建库的实例需要手工执行本文件（schema.sql/init.sql 不会自动跑，没有 spring.sql.init 配置）；
-- 新建库直接跑 deploy/sql/ 即可，不需要本文件。
-- 不执行的话，selectFriendList 会直接报 `column "remark" does not exist`——
-- 它按 PO 字段列表 select，好友列表整个拉不出来。
--
--   psql -U lucky -d im-core -v ON_ERROR_STOP=1 -f deploy/sql/migration/20260717_friend_relation_remark.sql
--
-- 幂等：IF NOT EXISTS，重复执行安全。

ALTER TABLE "public"."im_friend_relation"
    ADD COLUMN IF NOT EXISTS "remark" varchar(64) COLLATE "pg_catalog"."default";

COMMENT ON COLUMN "public"."im_friend_relation"."remark" IS '好友备注（私有：仅 user_id 本人可见，NULL 表示未设置）';

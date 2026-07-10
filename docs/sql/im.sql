BEGIN;

SET TIME ZONE 'UTC';

CREATE TABLE IF NOT EXISTS public.im_schema_version (
    version_tag varchar(64) PRIMARY KEY,
    applied_at timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    description varchar(255) NOT NULL DEFAULT ''
);

COMMENT ON TABLE public.im_schema_version IS '业务含义：IM 数据库结构版本表；取值范围：每个版本一行；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_schema_version.version_tag IS '业务含义：版本标识（建议使用固定前缀+日期，如 im_pgsql_v2_20260512）；取值范围：长度<=64；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_schema_version.applied_at IS '业务含义：版本写入时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_schema_version.description IS '业务含义：版本说明；取值范围：长度<=255；单位：无；必填：是；默认值：空字符串';

CREATE OR REPLACE FUNCTION public.fn_im_set_update_time()
RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
    NEW.update_time := CURRENT_TIMESTAMP(3);
    RETURN NEW;
END;
$$;

COMMENT ON FUNCTION public.fn_im_set_update_time() IS '业务含义：统一维护 update_time（更新时间）触发器函数；取值范围：适用于含 update_time 字段的表；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';

DROP TABLE IF EXISTS public.im_sensitive_word CASCADE;
DROP TABLE IF EXISTS public.im_sensitive_word_type CASCADE;

DROP TABLE IF EXISTS public.im_group_member_policy CASCADE;
DROP TABLE IF EXISTS public.im_group_member_log CASCADE;
DROP TABLE IF EXISTS public.im_group_forbid CASCADE;
DROP TABLE IF EXISTS public.im_group_member CASCADE;
DROP TABLE IF EXISTS public.im_group_apply CASCADE;
DROP TABLE IF EXISTS public.im_group_notice CASCADE;
DROP TABLE IF EXISTS public.im_group_ext CASCADE;
DROP TABLE IF EXISTS public.im_group_base CASCADE;

DROP TABLE IF EXISTS public.im_friend_relation_ext CASCADE;
DROP TABLE IF EXISTS public.im_friend_relation CASCADE;
DROP TABLE IF EXISTS public.im_friend_blacklist CASCADE;
DROP TABLE IF EXISTS public.im_friend_apply CASCADE;

DROP TABLE IF EXISTS public.im_system_notice_user CASCADE;
DROP TABLE IF EXISTS public.im_system_notice CASCADE;

DROP TABLE IF EXISTS public.im_message_delivery CASCADE;
DROP TABLE IF EXISTS public.im_offline_message CASCADE;
DROP TABLE IF EXISTS public.im_outbox CASCADE;
DROP TABLE IF EXISTS public.im_sticker CASCADE;
DROP TABLE IF EXISTS public.im_sticker_pack CASCADE;
DROP TABLE IF EXISTS public.im_system_message CASCADE;
DROP TABLE IF EXISTS public.im_group_message CASCADE;
DROP TABLE IF EXISTS public.im_private_message CASCADE;
DROP TABLE IF EXISTS public.im_session_read_cursor CASCADE;
DROP TABLE IF EXISTS public.im_chat CASCADE;
DROP TABLE IF EXISTS public.im_session CASCADE;

DROP TABLE IF EXISTS public.im_auth_token CASCADE;
DROP TABLE IF EXISTS public.im_user_device CASCADE;
DROP TABLE IF EXISTS public.im_user_data CASCADE;
DROP TABLE IF EXISTS public.im_user CASCADE;

CREATE TABLE IF NOT EXISTS public.im_enum_dict (
    dict_id bigint NOT NULL,
    dict_code varchar(64) NOT NULL,
    dict_name varchar(128) NOT NULL,
    status smallint NOT NULL DEFAULT 1,
    description varchar(255) NULL,
    shard_key bigint NOT NULL DEFAULT 0,
    creator varchar(64) NOT NULL DEFAULT '',
    create_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updater varchar(64) NOT NULL DEFAULT '',
    update_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    deleted boolean NOT NULL DEFAULT false,
    deleted_time timestamp(3) NULL,
    deleter varchar(64) NULL,
    version int NOT NULL DEFAULT 0,
    CONSTRAINT pk_im_enum_dict PRIMARY KEY (dict_id),
    CONSTRAINT uk_im_enum_dict_code UNIQUE (dict_code)
);

COMMENT ON TABLE public.im_enum_dict IS '业务含义：枚举字典表（为 tinyint/smallint 枚举提供统一字典）；取值范围：一类枚举一行；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_enum_dict.dict_id IS '业务含义：字典ID（雪花ID）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_enum_dict.dict_code IS '业务含义：字典编码（如 friend_relation_status）；取值范围：长度<=64，唯一；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_enum_dict.dict_name IS '业务含义：字典名称；取值范围：长度<=128；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_enum_dict.status IS '业务含义：字典状态；取值范围：0禁用/1启用；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN public.im_enum_dict.description IS '业务含义：字典描述；取值范围：长度<=255；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_enum_dict.shard_key IS '业务含义：分片键预留（用于分库分表路由）；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN public.im_enum_dict.creator IS '业务含义：创建者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN public.im_enum_dict.create_time IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_enum_dict.updater IS '业务含义：更新者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN public.im_enum_dict.update_time IS '业务含义：更新时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_enum_dict.deleted IS '业务含义：是否删除（软删除）；取值范围：false未删除/true已删除；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN public.im_enum_dict.deleted_time IS '业务含义：删除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_enum_dict.deleter IS '业务含义：删除人；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_enum_dict.version IS '业务含义：版本号（乐观锁）；取值范围：>=0；单位：无；必填：是；默认值：0';

CREATE TABLE IF NOT EXISTS public.im_enum_dict_item (
    item_id bigint NOT NULL,
    dict_id bigint NOT NULL,
    item_value smallint NOT NULL,
    item_code varchar(64) NOT NULL,
    item_name varchar(128) NOT NULL,
    sort int NOT NULL DEFAULT 0,
    status smallint NOT NULL DEFAULT 1,
    description varchar(255) NULL,
    shard_key bigint NOT NULL DEFAULT 0,
    creator varchar(64) NOT NULL DEFAULT '',
    create_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updater varchar(64) NOT NULL DEFAULT '',
    update_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    deleted boolean NOT NULL DEFAULT false,
    deleted_time timestamp(3) NULL,
    deleter varchar(64) NULL,
    version int NOT NULL DEFAULT 0,
    CONSTRAINT pk_im_enum_dict_item PRIMARY KEY (item_id),
    CONSTRAINT fk_im_enum_dict_item_dict FOREIGN KEY (dict_id) REFERENCES public.im_enum_dict(dict_id),
    CONSTRAINT uk_im_enum_dict_item_value UNIQUE (dict_id, item_value),
    CONSTRAINT uk_im_enum_dict_item_code UNIQUE (dict_id, item_code)
);

COMMENT ON TABLE public.im_enum_dict_item IS '业务含义：枚举字典项表；取值范围：每个枚举值一行；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_enum_dict_item.item_id IS '业务含义：字典项ID（雪花ID）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_enum_dict_item.dict_id IS '业务含义：字典ID；取值范围：存在于 im_enum_dict；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_enum_dict_item.item_value IS '业务含义：枚举数值；取值范围：smallint；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_enum_dict_item.item_code IS '业务含义：枚举编码；取值范围：长度<=64；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_enum_dict_item.item_name IS '业务含义：枚举名称（中文）；取值范围：长度<=128；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_enum_dict_item.sort IS '业务含义：排序值；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN public.im_enum_dict_item.status IS '业务含义：字典项状态；取值范围：0禁用/1启用；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN public.im_enum_dict_item.description IS '业务含义：字典项描述；取值范围：长度<=255；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_enum_dict_item.shard_key IS '业务含义：分片键预留；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN public.im_enum_dict_item.creator IS '业务含义：创建者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN public.im_enum_dict_item.create_time IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_enum_dict_item.updater IS '业务含义：更新者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN public.im_enum_dict_item.update_time IS '业务含义：更新时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_enum_dict_item.deleted IS '业务含义：是否删除（软删除）；取值范围：false未删除/true已删除；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN public.im_enum_dict_item.deleted_time IS '业务含义：删除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_enum_dict_item.deleter IS '业务含义：删除人；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_enum_dict_item.version IS '业务含义：版本号（乐观锁）；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON CONSTRAINT fk_im_enum_dict_item_dict ON public.im_enum_dict_item IS '业务含义：字典项归属字典外键；取值范围：dict_id 必须存在；单位：无；必填：是；默认值：无';

CREATE INDEX IF NOT EXISTS idx_im_enum_dict_item_dict_status ON public.im_enum_dict_item USING btree (dict_id, status);
COMMENT ON INDEX public.idx_im_enum_dict_item_dict_status IS '业务含义：字典项按字典与状态查询索引；取值范围：dict_id+status；单位：无；必填：是；默认值：无';

CREATE TABLE public.im_user (
    user_id bigint NOT NULL,
    user_name varchar(64) NULL,
    password varchar(255) NULL,
    mobile varchar(32) NULL,
    email varchar(128) NULL,
    user_status smallint NOT NULL DEFAULT 1,
    last_login_time timestamp(3) NULL,
    shard_key bigint NOT NULL DEFAULT 0,
    creator varchar(64) NOT NULL DEFAULT '',
    create_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updater varchar(64) NOT NULL DEFAULT '',
    update_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    deleted boolean NOT NULL DEFAULT false,
    deleted_time timestamp(3) NULL,
    deleter varchar(64) NULL,
    version int NOT NULL DEFAULT 0,
    CONSTRAINT pk_im_user PRIMARY KEY (user_id)
);

COMMENT ON TABLE public.im_user IS '业务含义：IM 用户主表；取值范围：每个用户一行；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_user.user_id IS '业务含义：用户ID（雪花ID）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_user.user_name IS '业务含义：用户名/账号；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_user.password_hash IS '业务含义：密码哈希；取值范围：长度<=255；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_user.mobile IS '业务含义：手机号；取值范围：长度<=32；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_user.email IS '业务含义：邮箱；取值范围：长度<=128；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_user.user_status IS '业务含义：用户状态；取值范围：0禁用/1正常；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN public.im_user.last_login_time IS '业务含义：最后登录时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_user.shard_key IS '业务含义：分片键预留；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN public.im_user.creator IS '业务含义：创建者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN public.im_user.create_time IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_user.updater IS '业务含义：更新者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN public.im_user.update_time IS '业务含义：更新时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_user.deleted IS '业务含义：是否删除（软删除）；取值范围：false未删除/true已删除；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN public.im_user.deleted_time IS '业务含义：删除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_user.deleter IS '业务含义：删除人；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_user.version IS '业务含义：版本号（乐观锁）；取值范围：>=0；单位：无；必填：是；默认值：0';

CREATE UNIQUE INDEX uq_im_user_user_name ON public.im_user USING btree (user_name) WHERE (user_name IS NOT NULL AND deleted = false);
COMMENT ON INDEX public.uq_im_user_user_name IS '业务含义：用户名唯一索引（软删除可复用）；取值范围：user_name；单位：无；必填：否；默认值：无';
CREATE INDEX idx_im_user_mobile ON public.im_user USING btree (mobile) WHERE (mobile IS NOT NULL AND deleted = false);
COMMENT ON INDEX public.idx_im_user_mobile IS '业务含义：手机号查询索引（软删除过滤）；取值范围：mobile；单位：无；必填：否；默认值：无';

DROP TRIGGER IF EXISTS trg_im_user_set_update_time ON public.im_user;
CREATE TRIGGER trg_im_user_set_update_time
BEFORE UPDATE ON public.im_user
FOR EACH ROW
EXECUTE FUNCTION public.fn_im_set_update_time();

CREATE TABLE public.im_friend_relation (
    id bigint NOT NULL,
    user_id bigint NOT NULL,
    friend_id bigint NOT NULL,
    relation_status smallint NOT NULL DEFAULT 1,
    source_type smallint NULL,
    source_id varchar(64) NULL,
    friend_since_time timestamp(3) NULL,
    last_chat_time timestamp(3) NULL,
    last_read_sequence bigint NOT NULL DEFAULT 0,
    shard_key bigint NOT NULL DEFAULT 0,
    creator varchar(64) NOT NULL DEFAULT '',
    create_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updater varchar(64) NOT NULL DEFAULT '',
    update_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    deleted boolean NOT NULL DEFAULT false,
    deleted_time timestamp(3) NULL,
    deleter varchar(64) NULL,
    version int NOT NULL DEFAULT 0,
    CONSTRAINT pk_im_friend_relation PRIMARY KEY (id),
    CONSTRAINT fk_im_friend_relation_user FOREIGN KEY (user_id) REFERENCES public.im_user(user_id),
    CONSTRAINT fk_im_friend_relation_friend FOREIGN KEY (friend_id) REFERENCES public.im_user(user_id)
);

COMMENT ON TABLE public.im_friend_relation IS '业务含义：好友关系主表；取值范围：一条记录表示 user_id 视角下的 friend_id；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_friend_relation.id IS '业务含义：主键ID（雪花ID）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_friend_relation.user_id IS '业务含义：当前用户ID；取值范围：存在于 im_user；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_friend_relation.friend_id IS '业务含义：好友用户ID；取值范围：存在于 im_user；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_friend_relation.relation_status IS '业务含义：关系状态；取值范围：1正常好友/2已删除/3已拉黑/4已屏蔽；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN public.im_friend_relation.source_type IS '业务含义：来源类型；取值范围：1搜索添加/2手机号/3群聊/4名片/5二维码/6系统推荐；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_friend_relation.source_id IS '业务含义：来源ID（如群ID/名片ID/推荐ID等）；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_friend_relation.friend_since_time IS '业务含义：成为好友时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_friend_relation.last_chat_time IS '业务含义：最近聊天时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_friend_relation.last_read_sequence IS '业务含义：该好友会话已读消息序号；取值范围：>=0；单位：条；必填：是；默认值：0';
COMMENT ON COLUMN public.im_friend_relation.shard_key IS '业务含义：分片键预留；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN public.im_friend_relation.creator IS '业务含义：创建者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN public.im_friend_relation.create_time IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_friend_relation.updater IS '业务含义：更新者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN public.im_friend_relation.update_time IS '业务含义：更新时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_friend_relation.deleted IS '业务含义：是否删除（软删除）；取值范围：false未删除/true已删除；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN public.im_friend_relation.deleted_time IS '业务含义：删除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_friend_relation.deleter IS '业务含义：删除人；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_friend_relation.version IS '业务含义：版本号（乐观锁）；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON CONSTRAINT fk_im_friend_relation_user ON public.im_friend_relation IS '业务含义：好友关系归属用户外键；取值范围：user_id 必须存在；单位：无；必填：是；默认值：无';
COMMENT ON CONSTRAINT fk_im_friend_relation_friend ON public.im_friend_relation IS '业务含义：好友关系指向好友用户外键；取值范围：friend_id 必须存在；单位：无；必填：是；默认值：无';

CREATE UNIQUE INDEX uk_im_friend_relation_user_friend ON public.im_friend_relation USING btree (user_id, friend_id) WHERE (deleted = false);
COMMENT ON INDEX public.uk_im_friend_relation_user_friend IS '业务含义：用户-好友唯一索引（软删除可复用）；取值范围：user_id+friend_id；单位：无；必填：是；默认值：无';
CREATE INDEX idx_im_friend_relation_user_status ON public.im_friend_relation USING btree (user_id, relation_status) WHERE (deleted = false);
COMMENT ON INDEX public.idx_im_friend_relation_user_status IS '业务含义：按用户与关系状态查询索引；取值范围：user_id+relation_status；单位：无；必填：是；默认值：无';
CREATE INDEX idx_im_friend_relation_user_last_chat_time ON public.im_friend_relation USING btree (user_id, last_chat_time) WHERE (deleted = false);
COMMENT ON INDEX public.idx_im_friend_relation_user_last_chat_time IS '业务含义：按用户最近聊天时间排序索引；取值范围：user_id+last_chat_time；单位：无；必填：是；默认值：无';

DROP TRIGGER IF EXISTS trg_im_friend_relation_set_update_time ON public.im_friend_relation;
CREATE TRIGGER trg_im_friend_relation_set_update_time
BEFORE UPDATE ON public.im_friend_relation
FOR EACH ROW
EXECUTE FUNCTION public.fn_im_set_update_time();

CREATE TABLE public.im_friend_relation_ext (
    id bigint NOT NULL,
    user_id bigint NOT NULL,
    friend_id bigint NOT NULL,
    remark_name varchar(64) NULL,
    remark_mobile varchar(32) NULL,
    remark_description varchar(255) NULL,
    friend_group_id bigint NULL,
    friend_group_name varchar(64) NULL,
    is_star smallint NOT NULL DEFAULT 0,
    is_disturb smallint NOT NULL DEFAULT 0,
    is_top smallint NOT NULL DEFAULT 0,
    is_hidden smallint NOT NULL DEFAULT 0,
    label_ids varchar(255) NULL,
    extension_json json NULL,
    shard_key bigint NOT NULL DEFAULT 0,
    creator varchar(64) NOT NULL DEFAULT '',
    create_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updater varchar(64) NOT NULL DEFAULT '',
    update_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    deleted boolean NOT NULL DEFAULT false,
    deleted_time timestamp(3) NULL,
    deleter varchar(64) NULL,
    version int NOT NULL DEFAULT 0,
    CONSTRAINT pk_im_friend_relation_ext PRIMARY KEY (id),
    CONSTRAINT fk_im_friend_relation_ext_user FOREIGN KEY (user_id) REFERENCES public.im_user(user_id),
    CONSTRAINT fk_im_friend_relation_ext_friend FOREIGN KEY (friend_id) REFERENCES public.im_user(user_id)
);

COMMENT ON TABLE public.im_friend_relation_ext IS '业务含义：好友关系扩展表；取值范围：一条记录对应一条好友关系；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_friend_relation_ext.id IS '业务含义：主键ID（雪花ID）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_friend_relation_ext.user_id IS '业务含义：当前用户ID；取值范围：存在于 im_user；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_friend_relation_ext.friend_id IS '业务含义：好友用户ID；取值范围：存在于 im_user；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_friend_relation_ext.remark_name IS '业务含义：好友备注名；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_friend_relation_ext.remark_mobile IS '业务含义：备注手机号；取值范围：长度<=32；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_friend_relation_ext.remark_description IS '业务含义：备注说明；取值范围：长度<=255；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_friend_relation_ext.friend_group_id IS '业务含义：好友分组ID；取值范围：>0 或 NULL；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_friend_relation_ext.friend_group_name IS '业务含义：好友分组名称；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_friend_relation_ext.is_star IS '业务含义：特别关心；取值范围：0否/1是；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN public.im_friend_relation_ext.is_disturb IS '业务含义：消息免打扰；取值范围：0否/1是；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN public.im_friend_relation_ext.is_top IS '业务含义：置顶；取值范围：0否/1是；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN public.im_friend_relation_ext.is_hidden IS '业务含义：是否隐藏；取值范围：0否/1是；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN public.im_friend_relation_ext.label_ids IS '业务含义：标签ID集合；取值范围：长度<=255；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_friend_relation_ext.extension_json IS '业务含义：扩展信息JSON；取值范围：json；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_friend_relation_ext.shard_key IS '业务含义：分片键预留；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN public.im_friend_relation_ext.creator IS '业务含义：创建者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN public.im_friend_relation_ext.create_time IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_friend_relation_ext.updater IS '业务含义：更新者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN public.im_friend_relation_ext.update_time IS '业务含义：更新时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_friend_relation_ext.deleted IS '业务含义：是否删除（软删除）；取值范围：false未删除/true已删除；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN public.im_friend_relation_ext.deleted_time IS '业务含义：删除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_friend_relation_ext.deleter IS '业务含义：删除人；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_friend_relation_ext.version IS '业务含义：版本号（乐观锁）；取值范围：>=0；单位：无；必填：是；默认值：0';

CREATE UNIQUE INDEX uk_im_friend_relation_ext_user_friend ON public.im_friend_relation_ext USING btree (user_id, friend_id) WHERE (deleted = false);
COMMENT ON INDEX public.uk_im_friend_relation_ext_user_friend IS '业务含义：用户-好友扩展唯一索引（软删除可复用）；取值范围：user_id+friend_id；单位：无；必填：是；默认值：无';
CREATE INDEX idx_im_friend_relation_ext_user ON public.im_friend_relation_ext USING btree (user_id) WHERE (deleted = false);
COMMENT ON INDEX public.idx_im_friend_relation_ext_user IS '业务含义：按用户查询好友扩展索引；取值范围：user_id；单位：无；必填：是；默认值：无';
CREATE INDEX idx_im_friend_relation_ext_group ON public.im_friend_relation_ext USING btree (friend_group_id) WHERE (friend_group_id IS NOT NULL AND deleted = false);
COMMENT ON INDEX public.idx_im_friend_relation_ext_group IS '业务含义：好友分组查询索引；取值范围：friend_group_id；单位：无；必填：否；默认值：无';

DROP TRIGGER IF EXISTS trg_im_friend_relation_ext_set_update_time ON public.im_friend_relation_ext;
CREATE TRIGGER trg_im_friend_relation_ext_set_update_time
BEFORE UPDATE ON public.im_friend_relation_ext
FOR EACH ROW
EXECUTE FUNCTION public.fn_im_set_update_time();

CREATE TABLE public.im_friend_blacklist (
    id bigint NOT NULL,
    user_id bigint NOT NULL,
    target_id bigint NOT NULL,
    black_reason varchar(255) NULL,
    black_source smallint NULL,
    black_until timestamp(3) NULL,
    shard_key bigint NOT NULL DEFAULT 0,
    creator varchar(64) NOT NULL DEFAULT '',
    create_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updater varchar(64) NOT NULL DEFAULT '',
    update_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    deleted boolean NOT NULL DEFAULT false,
    deleted_time timestamp(3) NULL,
    deleter varchar(64) NULL,
    version int NOT NULL DEFAULT 0,
    CONSTRAINT pk_im_friend_blacklist PRIMARY KEY (id),
    CONSTRAINT fk_im_friend_blacklist_user FOREIGN KEY (user_id) REFERENCES public.im_user(user_id),
    CONSTRAINT fk_im_friend_blacklist_target FOREIGN KEY (target_id) REFERENCES public.im_user(user_id)
);

COMMENT ON TABLE public.im_friend_blacklist IS '业务含义：好友黑名单表；取值范围：一条记录表示 user_id 拉黑 target_id；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_friend_blacklist.id IS '业务含义：主键ID（雪花ID）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_friend_blacklist.user_id IS '业务含义：拉黑人ID；取值范围：存在于 im_user；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_friend_blacklist.target_id IS '业务含义：被拉黑人ID；取值范围：存在于 im_user；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_friend_blacklist.black_reason IS '业务含义：拉黑原因；取值范围：长度<=255；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_friend_blacklist.black_source IS '业务含义：来源；取值范围：1手动/2系统风控/3投诉触发；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_friend_blacklist.black_until IS '业务含义：拉黑截止时间（NULL 表示永久）；取值范围：合法时间或 NULL；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_friend_blacklist.shard_key IS '业务含义：分片键预留；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN public.im_friend_blacklist.creator IS '业务含义：创建者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN public.im_friend_blacklist.create_time IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_friend_blacklist.updater IS '业务含义：更新者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN public.im_friend_blacklist.update_time IS '业务含义：更新时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_friend_blacklist.deleted IS '业务含义：是否删除（软删除）；取值范围：false未删除/true已删除；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN public.im_friend_blacklist.deleted_time IS '业务含义：删除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_friend_blacklist.deleter IS '业务含义：删除人；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_friend_blacklist.version IS '业务含义：版本号（乐观锁）；取值范围：>=0；单位：无；必填：是；默认值：0';

CREATE UNIQUE INDEX uk_im_friend_blacklist_user_target ON public.im_friend_blacklist USING btree (user_id, target_id) WHERE (deleted = false);
COMMENT ON INDEX public.uk_im_friend_blacklist_user_target IS '业务含义：用户-黑名单目标唯一索引（软删除可复用）；取值范围：user_id+target_id；单位：无；必填：是；默认值：无';
CREATE INDEX idx_im_friend_blacklist_target_id ON public.im_friend_blacklist USING btree (target_id) WHERE (deleted = false);
COMMENT ON INDEX public.idx_im_friend_blacklist_target_id IS '业务含义：按被拉黑人查询索引；取值范围：target_id；单位：无；必填：是；默认值：无';
CREATE INDEX idx_im_friend_blacklist_user_time ON public.im_friend_blacklist USING btree (user_id, create_time) WHERE (deleted = false);
COMMENT ON INDEX public.idx_im_friend_blacklist_user_time IS '业务含义：按用户与创建时间查询索引；取值范围：user_id+create_time；单位：无；必填：是；默认值：无';

DROP TRIGGER IF EXISTS trg_im_friend_blacklist_set_update_time ON public.im_friend_blacklist;
CREATE TRIGGER trg_im_friend_blacklist_set_update_time
BEFORE UPDATE ON public.im_friend_blacklist
FOR EACH ROW
EXECUTE FUNCTION public.fn_im_set_update_time();

CREATE TABLE public.im_friend_apply (
    id bigint NOT NULL,
    apply_id bigint NOT NULL,
    user_id bigint NOT NULL,
    target_id bigint NOT NULL,
    apply_reason varchar(255) NULL,
    apply_source smallint NULL,
    apply_source_id varchar(64) NULL,
    verify_type smallint NOT NULL DEFAULT 1,
    verify_question varchar(255) NULL,
    verify_answer varchar(255) NULL,
    status smallint NOT NULL DEFAULT 0,
    handle_time timestamp(3) NULL,
    handle_id bigint NULL,
    handle_remark varchar(255) NULL,
    expire_time timestamp(3) NULL,
    shard_key bigint NOT NULL DEFAULT 0,
    creator varchar(64) NOT NULL DEFAULT '',
    create_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updater varchar(64) NOT NULL DEFAULT '',
    update_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    deleted boolean NOT NULL DEFAULT false,
    deleted_time timestamp(3) NULL,
    deleter varchar(64) NULL,
    version int NOT NULL DEFAULT 0,
    CONSTRAINT pk_im_friend_apply PRIMARY KEY (id),
    CONSTRAINT uk_im_friend_apply_apply_id UNIQUE (apply_id),
    CONSTRAINT fk_im_friend_apply_user FOREIGN KEY (user_id) REFERENCES public.im_user(user_id),
    CONSTRAINT fk_im_friend_apply_target FOREIGN KEY (target_id) REFERENCES public.im_user(user_id),
    CONSTRAINT fk_im_friend_apply_handle FOREIGN KEY (handle_id) REFERENCES public.im_user(user_id)
);

COMMENT ON TABLE public.im_friend_apply IS '业务含义：好友申请表；取值范围：每次加好友申请一行；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_friend_apply.id IS '业务含义：主键ID（雪花ID）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_friend_apply.apply_id IS '业务含义：申请单号（全局唯一，雪花ID）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_friend_apply.user_id IS '业务含义：申请人ID；取值范围：存在于 im_user；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_friend_apply.target_id IS '业务含义：被申请人ID；取值范围：存在于 im_user；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_friend_apply.apply_reason IS '业务含义：申请理由；取值范围：长度<=255；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_friend_apply.apply_source IS '业务含义：申请来源；取值范围：1搜索添加/2手机号/3群聊/4名片/5二维码；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_friend_apply.apply_source_id IS '业务含义：来源ID；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_friend_apply.verify_type IS '业务含义：验证类型；取值范围：1需要验证/2无需验证/3回答问题；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN public.im_friend_apply.verify_question IS '业务含义：验证问题；取值范围：长度<=255；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_friend_apply.verify_answer IS '业务含义：验证答案；取值范围：长度<=255；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_friend_apply.status IS '业务含义：状态；取值范围：0待处理/1已同意/2已拒绝/3已过期/4已撤销；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN public.im_friend_apply.handle_time IS '业务含义：处理时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_friend_apply.handle_id IS '业务含义：处理人ID；取值范围：存在于 im_user 或 NULL；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_friend_apply.handle_remark IS '业务含义：处理备注；取值范围：长度<=255；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_friend_apply.expire_time IS '业务含义：过期时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_friend_apply.shard_key IS '业务含义：分片键预留；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN public.im_friend_apply.creator IS '业务含义：创建者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN public.im_friend_apply.create_time IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_friend_apply.updater IS '业务含义：更新者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN public.im_friend_apply.update_time IS '业务含义：更新时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_friend_apply.deleted IS '业务含义：是否删除（软删除）；取值范围：false未删除/true已删除；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN public.im_friend_apply.deleted_time IS '业务含义：删除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_friend_apply.deleter IS '业务含义：删除人；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_friend_apply.version IS '业务含义：版本号（乐观锁）；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON CONSTRAINT uk_im_friend_apply_apply_id ON public.im_friend_apply IS '业务含义：申请单号唯一约束；取值范围：apply_id 唯一；单位：无；必填：是；默认值：无';

CREATE INDEX idx_im_friend_apply_target_status ON public.im_friend_apply USING btree (target_id, status) WHERE (deleted = false);
COMMENT ON INDEX public.idx_im_friend_apply_target_status IS '业务含义：被申请人+状态索引；取值范围：target_id+status；单位：无；必填：是；默认值：无';
CREATE INDEX idx_im_friend_apply_user_time ON public.im_friend_apply USING btree (user_id, create_time) WHERE (deleted = false);
COMMENT ON INDEX public.idx_im_friend_apply_user_time IS '业务含义：申请人+时间索引；取值范围：user_id+create_time；单位：无；必填：是；默认值：无';
CREATE INDEX idx_im_friend_apply_target_time ON public.im_friend_apply USING btree (target_id, create_time) WHERE (deleted = false);
COMMENT ON INDEX public.idx_im_friend_apply_target_time IS '业务含义：被申请人+时间索引；取值范围：target_id+create_time；单位：无；必填：是；默认值：无';

DROP TRIGGER IF EXISTS trg_im_friend_apply_set_update_time ON public.im_friend_apply;
CREATE TRIGGER trg_im_friend_apply_set_update_time
BEFORE UPDATE ON public.im_friend_apply
FOR EACH ROW
EXECUTE FUNCTION public.fn_im_set_update_time();

CREATE TABLE public.im_user_data (
    user_id bigint NOT NULL,
    nickname varchar(100) NULL,
    avatar varchar(1024) NULL,
    gender smallint NOT NULL DEFAULT 1,
    birthday date NULL,
    location varchar(50) NULL,
    self_signature varchar(255) NULL,
    friend_allow_type smallint NOT NULL DEFAULT 1,
    forbidden_flag smallint NOT NULL DEFAULT 0,
    disable_add_friend smallint NOT NULL DEFAULT 0,
    silent_flag smallint NOT NULL DEFAULT 0,
    user_type smallint NOT NULL DEFAULT 1,
    extra json NULL,
    shard_key bigint NOT NULL DEFAULT 0,
    creator varchar(64) NOT NULL DEFAULT '',
    create_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updater varchar(64) NOT NULL DEFAULT '',
    update_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    deleted boolean NOT NULL DEFAULT false,
    deleted_time timestamp(3) NULL,
    deleter varchar(64) NULL,
    version int NOT NULL DEFAULT 0,
    CONSTRAINT pk_im_user_data PRIMARY KEY (user_id),
    CONSTRAINT fk_im_user_data_user FOREIGN KEY (user_id) REFERENCES public.im_user(user_id)
);

COMMENT ON TABLE public.im_user_data IS '业务含义：IM 用户资料扩展表；取值范围：与用户一对一；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_user_data.user_id IS '业务含义：用户ID；取值范围：存在于 im_user；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_user_data.nickname IS '业务含义：昵称；取值范围：长度<=100；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_user_data.avatar IS '业务含义：头像URL；取值范围：长度<=1024；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_user_data.gender IS '业务含义：性别；取值范围：0女/1男；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN public.im_user_data.birthday IS '业务含义：生日；取值范围：合法日期；单位：天；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_user_data.location IS '业务含义：地区/地址；取值范围：长度<=50；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_user_data.self_signature IS '业务含义：个性签名；取值范围：长度<=255；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_user_data.friend_allow_type IS '业务含义：加好友验证类型；取值范围：1无需验证/2需要验证/3回答问题；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN public.im_user_data.forbidden_flag IS '业务含义：禁用标识；取值范围：0未禁用/1已禁用；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN public.im_user_data.disable_add_friend IS '业务含义：管理员禁止被添加好友；取值范围：0未禁用/1已禁用；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN public.im_user_data.silent_flag IS '业务含义：禁言标识；取值范围：0未禁言/1已禁言；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN public.im_user_data.user_type IS '业务含义：用户类型；取值范围：1普通用户/2客服/3机器人；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN public.im_user_data.extra IS '业务含义：扩展字段（JSON）；取值范围：json；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_user_data.shard_key IS '业务含义：分片键预留；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN public.im_user_data.creator IS '业务含义：创建者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN public.im_user_data.create_time IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_user_data.updater IS '业务含义：更新者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN public.im_user_data.update_time IS '业务含义：更新时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_user_data.deleted IS '业务含义：是否删除（软删除）；取值范围：false未删除/true已删除；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN public.im_user_data.deleted_time IS '业务含义：删除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_user_data.deleter IS '业务含义：删除人；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_user_data.version IS '业务含义：版本号（乐观锁）；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON CONSTRAINT fk_im_user_data_user ON public.im_user_data IS '业务含义：用户资料归属用户外键；取值范围：user_id 必须存在；单位：无；必填：是；默认值：无';

DROP TRIGGER IF EXISTS trg_im_user_data_set_update_time ON public.im_user_data;
CREATE TRIGGER trg_im_user_data_set_update_time
BEFORE UPDATE ON public.im_user_data
FOR EACH ROW
EXECUTE FUNCTION public.fn_im_set_update_time();

CREATE TABLE public.im_user_device (
    device_id bigint NOT NULL,
    user_id bigint NOT NULL,
    device_type smallint NOT NULL DEFAULT 0,
    device_name varchar(128) NULL,
    os_name varchar(64) NULL,
    os_version varchar(64) NULL,
    app_version varchar(64) NULL,
    push_token varchar(255) NULL,
    last_ip inet NULL,
    last_active_time timestamp(3) NULL,
    status smallint NOT NULL DEFAULT 1,
    shard_key bigint NOT NULL DEFAULT 0,
    creator varchar(64) NOT NULL DEFAULT '',
    create_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updater varchar(64) NOT NULL DEFAULT '',
    update_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    deleted boolean NOT NULL DEFAULT false,
    deleted_time timestamp(3) NULL,
    deleter varchar(64) NULL,
    version int NOT NULL DEFAULT 0,
    CONSTRAINT pk_im_user_device PRIMARY KEY (device_id),
    CONSTRAINT fk_im_user_device_user FOREIGN KEY (user_id) REFERENCES public.im_user(user_id)
);

COMMENT ON TABLE public.im_user_device IS '业务含义：用户设备表（多端登录/推送/风控）；取值范围：每个设备一行；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_user_device.device_id IS '业务含义：设备ID（雪花ID）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_user_device.user_id IS '业务含义：用户ID；取值范围：存在于 im_user；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_user_device.device_type IS '业务含义：设备类型；取值范围：0未知/1iOS/2Android/3Web/4PC；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN public.im_user_device.device_name IS '业务含义：设备名称；取值范围：长度<=128；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_user_device.os_name IS '业务含义：操作系统名称；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_user_device.os_version IS '业务含义：操作系统版本；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_user_device.app_version IS '业务含义：APP 版本；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_user_device.push_token IS '业务含义：推送Token；取值范围：长度<=255；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_user_device.last_ip IS '业务含义：最后活跃IP；取值范围：IPv4/IPv6；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_user_device.last_active_time IS '业务含义：最后活跃时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_user_device.status IS '业务含义：设备状态；取值范围：0禁用/1正常；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN public.im_user_device.shard_key IS '业务含义：分片键预留；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN public.im_user_device.creator IS '业务含义：创建者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN public.im_user_device.create_time IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_user_device.updater IS '业务含义：更新者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN public.im_user_device.update_time IS '业务含义：更新时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_user_device.deleted IS '业务含义：是否删除（软删除）；取值范围：false未删除/true已删除；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN public.im_user_device.deleted_time IS '业务含义：删除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_user_device.deleter IS '业务含义：删除人；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_user_device.version IS '业务含义：版本号（乐观锁）；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON CONSTRAINT fk_im_user_device_user ON public.im_user_device IS '业务含义：设备归属用户外键；取值范围：user_id 必须存在；单位：无；必填：是；默认值：无';

CREATE INDEX idx_im_user_device_user_status ON public.im_user_device USING btree (user_id, status) WHERE (deleted = false);
COMMENT ON INDEX public.idx_im_user_device_user_status IS '业务含义：用户设备按用户与状态查询索引；取值范围：user_id+status；单位：无；必填：是；默认值：无';

DROP TRIGGER IF EXISTS trg_im_user_device_set_update_time ON public.im_user_device;
CREATE TRIGGER trg_im_user_device_set_update_time
BEFORE UPDATE ON public.im_user_device
FOR EACH ROW
EXECUTE FUNCTION public.fn_im_set_update_time();

CREATE TABLE public.im_auth_token (
    token_id varchar(128) NOT NULL,
    user_id bigint NOT NULL,
    device_id bigint NULL,
    client_ip inet NULL,
    user_agent varchar(500) NULL,
    access_token_hash varchar(128) NOT NULL,
    refresh_token_hash varchar(128) NOT NULL,
    token_version bigint NOT NULL DEFAULT 0,
    token_family_id varchar(64) NULL,
    sequence_number int NOT NULL DEFAULT 0,
    issued_at timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    access_expires_at timestamp(3) NOT NULL,
    absolute_expires_at timestamp(3) NULL,
    used boolean NOT NULL DEFAULT false,
    revoked_at timestamp(3) NULL,
    revoke_reason varchar(255) NULL,
    grant_type varchar(50) NULL,
    scope varchar(255) NULL,
    shard_key bigint NOT NULL DEFAULT 0,
    creator varchar(64) NOT NULL DEFAULT '',
    create_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updater varchar(64) NOT NULL DEFAULT '',
    update_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    deleted boolean NOT NULL DEFAULT false,
    deleted_time timestamp(3) NULL,
    deleter varchar(64) NULL,
    version int NOT NULL DEFAULT 0,
    CONSTRAINT pk_im_auth_token PRIMARY KEY (token_id),
    CONSTRAINT fk_im_auth_token_user FOREIGN KEY (user_id) REFERENCES public.im_user(user_id),
    CONSTRAINT fk_im_auth_token_device FOREIGN KEY (device_id) REFERENCES public.im_user_device(device_id),
    CONSTRAINT uk_im_auth_token_refresh_hash UNIQUE (refresh_token_hash)
);

COMMENT ON TABLE public.im_auth_token IS '业务含义：认证令牌持久化表；取值范围：每个令牌一行；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_auth_token.token_id IS '业务含义：令牌记录ID（雪花ID）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_auth_token.user_id IS '业务含义：用户ID；取值范围：存在于 im_user；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_auth_token.device_id IS '业务含义：设备ID；取值范围：存在于 im_user_device 或 NULL；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_auth_token.client_ip IS '业务含义：客户端IP；取值范围：IPv4/IPv6；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_auth_token.user_agent IS '业务含义：User-Agent；取值范围：长度<=500；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_auth_token.access_token_hash IS '业务含义：访问令牌哈希；取值范围：长度=128；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_auth_token.refresh_token_hash IS '业务含义：刷新令牌哈希；取值范围：长度=128；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_auth_token.token_version IS '业务含义：令牌版本；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN public.im_auth_token.token_family_id IS '业务含义：令牌族ID；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_auth_token.sequence_number IS '业务含义：令牌在族中的序号；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN public.im_auth_token.issued_at IS '业务含义：签发时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_auth_token.access_expires_at IS '业务含义：访问令牌过期时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：无';
COMMENT ON COLUMN public.im_auth_token.absolute_expires_at IS '业务含义：绝对过期时间；取值范围：合法时间或 NULL；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_auth_token.used IS '业务含义：刷新令牌是否已使用；取值范围：false未使用/true已使用；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN public.im_auth_token.revoked_at IS '业务含义：撤销时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_auth_token.revoke_reason IS '业务含义：撤销原因；取值范围：长度<=255；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_auth_token.grant_type IS '业务含义：授权类型；取值范围：长度<=50；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_auth_token.scope IS '业务含义：授权范围；取值范围：长度<=255；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_auth_token.shard_key IS '业务含义：分片键预留；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN public.im_auth_token.creator IS '业务含义：创建者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN public.im_auth_token.create_time IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_auth_token.updater IS '业务含义：更新者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN public.im_auth_token.update_time IS '业务含义：更新时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_auth_token.deleted IS '业务含义：是否删除（软删除）；取值范围：false未删除/true已删除；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN public.im_auth_token.deleted_time IS '业务含义：删除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_auth_token.deleter IS '业务含义：删除人；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_auth_token.version IS '业务含义：版本号（乐观锁）；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON CONSTRAINT uk_im_auth_token_refresh_hash ON public.im_auth_token IS '业务含义：刷新令牌哈希唯一约束；取值范围：refresh_token_hash 唯一；单位：无；必填：是；默认值：无';

CREATE INDEX idx_im_auth_token_access_hash ON public.im_auth_token USING btree (access_token_hash);
COMMENT ON INDEX public.idx_im_auth_token_access_hash IS '业务含义：按访问令牌哈希查询索引；取值范围：access_token_hash；单位：无；必填：是；默认值：无';
CREATE INDEX idx_im_auth_token_user_id ON public.im_auth_token USING btree (user_id) WHERE (deleted = false);
COMMENT ON INDEX public.idx_im_auth_token_user_id IS '业务含义：按用户查询令牌索引；取值范围：user_id；单位：无；必填：是；默认值：无';
CREATE INDEX idx_im_auth_token_family_seq ON public.im_auth_token USING btree (token_family_id, sequence_number) WHERE (token_family_id IS NOT NULL AND deleted = false);
COMMENT ON INDEX public.idx_im_auth_token_family_seq IS '业务含义：令牌族与序号索引；取值范围：token_family_id+sequence_number；单位：无；必填：否；默认值：无';

DROP TRIGGER IF EXISTS trg_im_auth_token_set_update_time ON public.im_auth_token;
CREATE TRIGGER trg_im_auth_token_set_update_time
BEFORE UPDATE ON public.im_auth_token
FOR EACH ROW
EXECUTE FUNCTION public.fn_im_set_update_time();

CREATE TABLE public.im_sensitive_word_type (
    id bigint NOT NULL,
    type_code varchar(32) NOT NULL,
    type_name varchar(64) NOT NULL,
    action_type smallint NOT NULL,
    level int NOT NULL DEFAULT 1,
    description varchar(255) NULL,
    status smallint NOT NULL DEFAULT 1,
    shard_key bigint NOT NULL DEFAULT 0,
    creator varchar(64) NOT NULL DEFAULT '',
    create_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updater varchar(64) NOT NULL DEFAULT '',
    update_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    deleted boolean NOT NULL DEFAULT false,
    deleted_time timestamp(3) NULL,
    deleter varchar(64) NULL,
    version int NOT NULL DEFAULT 0,
    CONSTRAINT pk_im_sensitive_word_type PRIMARY KEY (id),
    CONSTRAINT uk_im_sensitive_word_type_code UNIQUE (type_code)
);

COMMENT ON TABLE public.im_sensitive_word_type IS '业务含义：敏感词类型表；取值范围：每种类型一行；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_sensitive_word_type.id IS '业务含义：主键ID（雪花ID）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_sensitive_word_type.type_code IS '业务含义：类型编码（如 AD/PORN/POLITICS）；取值范围：长度<=32，唯一；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_sensitive_word_type.type_name IS '业务含义：类型名称；取值范围：长度<=64；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_sensitive_word_type.action_type IS '业务含义：处理策略；取值范围：1替换/2拦截/3审核；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_sensitive_word_type.level IS '业务含义：风险等级；取值范围：1低/2中/3高；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN public.im_sensitive_word_type.description IS '业务含义：描述；取值范围：长度<=255；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_sensitive_word_type.status IS '业务含义：状态；取值范围：0禁用/1启用；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN public.im_sensitive_word_type.shard_key IS '业务含义：分片键预留；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN public.im_sensitive_word_type.creator IS '业务含义：创建者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN public.im_sensitive_word_type.create_time IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_sensitive_word_type.updater IS '业务含义：更新者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN public.im_sensitive_word_type.update_time IS '业务含义：更新时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_sensitive_word_type.deleted IS '业务含义：是否删除（软删除）；取值范围：false未删除/true已删除；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN public.im_sensitive_word_type.deleted_time IS '业务含义：删除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_sensitive_word_type.deleter IS '业务含义：删除人；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_sensitive_word_type.version IS '业务含义：版本号（乐观锁）；取值范围：>=0；单位：无；必填：是；默认值：0';

DROP TRIGGER IF EXISTS trg_im_sensitive_word_type_set_update_time ON public.im_sensitive_word_type;
CREATE TRIGGER trg_im_sensitive_word_type_set_update_time
BEFORE UPDATE ON public.im_sensitive_word_type
FOR EACH ROW
EXECUTE FUNCTION public.fn_im_set_update_time();

CREATE TABLE public.im_sensitive_word (
    id bigint NOT NULL,
    word varchar(128) NOT NULL,
    type_id bigint NOT NULL,
    match_type smallint NOT NULL DEFAULT 1,
    replace_word varchar(128) NULL,
    status smallint NOT NULL DEFAULT 1,
    hit_count bigint NOT NULL DEFAULT 0,
    shard_key bigint NOT NULL DEFAULT 0,
    creator varchar(64) NOT NULL DEFAULT '',
    create_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updater varchar(64) NOT NULL DEFAULT '',
    update_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    deleted boolean NOT NULL DEFAULT false,
    deleted_time timestamp(3) NULL,
    deleter varchar(64) NULL,
    version int NOT NULL DEFAULT 0,
    CONSTRAINT pk_im_sensitive_word PRIMARY KEY (id),
    CONSTRAINT fk_im_sensitive_word_type FOREIGN KEY (type_id) REFERENCES public.im_sensitive_word_type(id)
);

COMMENT ON TABLE public.im_sensitive_word IS '业务含义：敏感词主表；取值范围：每个敏感词一行；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_sensitive_word.id IS '业务含义：主键ID（雪花ID）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_sensitive_word.word IS '业务含义：敏感词内容；取值范围：长度<=128；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_sensitive_word.type_id IS '业务含义：类型ID；取值范围：存在于 im_sensitive_word_type；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_sensitive_word.match_type IS '业务含义：匹配方式；取值范围：1精确/2包含/3正则；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN public.im_sensitive_word.replace_word IS '业务含义：替换词（如 ***）；取值范围：长度<=128；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_sensitive_word.status IS '业务含义：状态；取值范围：0禁用/1启用；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN public.im_sensitive_word.hit_count IS '业务含义：命中次数（统计用）；取值范围：>=0；单位：次；必填：是；默认值：0';
COMMENT ON COLUMN public.im_sensitive_word.shard_key IS '业务含义：分片键预留；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN public.im_sensitive_word.creator IS '业务含义：创建者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN public.im_sensitive_word.create_time IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_sensitive_word.updater IS '业务含义：更新者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN public.im_sensitive_word.update_time IS '业务含义：更新时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_sensitive_word.deleted IS '业务含义：是否删除（软删除）；取值范围：false未删除/true已删除；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN public.im_sensitive_word.deleted_time IS '业务含义：删除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_sensitive_word.deleter IS '业务含义：删除人；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_sensitive_word.version IS '业务含义：版本号（乐观锁）；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON CONSTRAINT fk_im_sensitive_word_type ON public.im_sensitive_word IS '业务含义：敏感词类型外键；取值范围：type_id 必须存在；单位：无；必填：是；默认值：无';

CREATE UNIQUE INDEX uk_im_sensitive_word_word ON public.im_sensitive_word USING btree (word) WHERE (deleted = false);
COMMENT ON INDEX public.uk_im_sensitive_word_word IS '业务含义：敏感词唯一索引（软删除可复用）；取值范围：word；单位：无；必填：是；默认值：无';
CREATE INDEX idx_im_sensitive_word_type_id ON public.im_sensitive_word USING btree (type_id) WHERE (deleted = false);
COMMENT ON INDEX public.idx_im_sensitive_word_type_id IS '业务含义：按类型查询敏感词索引；取值范围：type_id；单位：无；必填：是；默认值：无';
CREATE INDEX idx_im_sensitive_word_status ON public.im_sensitive_word USING btree (status) WHERE (deleted = false);
COMMENT ON INDEX public.idx_im_sensitive_word_status IS '业务含义：按状态查询敏感词索引；取值范围：status；单位：无；必填：是；默认值：无';

DROP TRIGGER IF EXISTS trg_im_sensitive_word_set_update_time ON public.im_sensitive_word;
CREATE TRIGGER trg_im_sensitive_word_set_update_time
BEFORE UPDATE ON public.im_sensitive_word
FOR EACH ROW
EXECUTE FUNCTION public.fn_im_set_update_time();

CREATE TABLE public.im_group_base (
    group_id bigint NOT NULL,
    group_type smallint NOT NULL DEFAULT 1,
    group_status smallint NOT NULL DEFAULT 1,
    group_name varchar(64) NOT NULL,
    group_avatar varchar(255) NULL,
    owner_id bigint NOT NULL,
    max_member_count int NOT NULL DEFAULT 500,
    member_count int NOT NULL DEFAULT 0,
    last_message_time timestamp(3) NULL,
    last_message_id bigint NULL,
    notice_version bigint NOT NULL DEFAULT 0,
    group_remark varchar(500) NULL,
    shard_key bigint NOT NULL DEFAULT 0,
    creator varchar(64) NOT NULL DEFAULT '',
    create_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updater varchar(64) NOT NULL DEFAULT '',
    update_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    deleted boolean NOT NULL DEFAULT false,
    deleted_time timestamp(3) NULL,
    deleter varchar(64) NULL,
    version int NOT NULL DEFAULT 0,
    CONSTRAINT pk_im_group_base PRIMARY KEY (group_id),
    CONSTRAINT fk_im_group_base_owner FOREIGN KEY (owner_id) REFERENCES public.im_user(user_id)
);

COMMENT ON TABLE public.im_group_base IS '业务含义：群组基础表；取值范围：每个群一行；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_group_base.group_id IS '业务含义：群ID（雪花ID）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_group_base.group_type IS '业务含义：群类型；取值范围：1群聊/2聊天室/3频道；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN public.im_group_base.group_status IS '业务含义：群状态；取值范围：-1已删除/0已封禁/1正常/2已合并；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN public.im_group_base.group_name IS '业务含义：群名称；取值范围：长度<=64；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_group_base.group_avatar IS '业务含义：群头像URL；取值范围：长度<=255；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_group_base.owner_id IS '业务含义：群主用户ID；取值范围：存在于 im_user；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_group_base.max_member_count IS '业务含义：最大成员数；取值范围：>=1；单位：人；必填：是；默认值：500';
COMMENT ON COLUMN public.im_group_base.member_count IS '业务含义：当前成员数；取值范围：>=0；单位：人；必填：是；默认值：0';
COMMENT ON COLUMN public.im_group_base.last_message_time IS '业务含义：最后消息时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_group_base.last_message_id IS '业务含义：最后消息ID；取值范围：>0 或 NULL；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_group_base.notice_version IS '业务含义：公告版本号；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN public.im_group_base.group_remark IS '业务含义：群备注；取值范围：长度<=500；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_group_base.shard_key IS '业务含义：分片键预留；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN public.im_group_base.creator IS '业务含义：创建者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN public.im_group_base.create_time IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_group_base.updater IS '业务含义：更新者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN public.im_group_base.update_time IS '业务含义：更新时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_group_base.deleted IS '业务含义：是否删除（软删除）；取值范围：false未删除/true已删除；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN public.im_group_base.deleted_time IS '业务含义：删除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_group_base.deleter IS '业务含义：删除人；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_group_base.version IS '业务含义：版本号（乐观锁）；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON CONSTRAINT fk_im_group_base_owner ON public.im_group_base IS '业务含义：群主引用用户外键；取值范围：owner_id 必须存在；单位：无；必填：是；默认值：无';

CREATE INDEX idx_im_group_base_status ON public.im_group_base USING btree (group_status) WHERE (deleted = false);
COMMENT ON INDEX public.idx_im_group_base_status IS '业务含义：按群状态查询索引；取值范围：group_status；单位：无；必填：是；默认值：无';
CREATE INDEX idx_im_group_base_owner ON public.im_group_base USING btree (owner_id) WHERE (deleted = false);
COMMENT ON INDEX public.idx_im_group_base_owner IS '业务含义：按群主查询索引；取值范围：owner_id；单位：无；必填：是；默认值：无';
CREATE INDEX idx_im_group_base_update_time ON public.im_group_base USING btree (update_time) WHERE (deleted = false);
COMMENT ON INDEX public.idx_im_group_base_update_time IS '业务含义：按更新时间查询索引；取值范围：update_time；单位：无；必填：是；默认值：无';

DROP TRIGGER IF EXISTS trg_im_group_base_set_update_time ON public.im_group_base;
CREATE TRIGGER trg_im_group_base_set_update_time
BEFORE UPDATE ON public.im_group_base
FOR EACH ROW
EXECUTE FUNCTION public.fn_im_set_update_time();

CREATE TABLE public.im_group_ext (
    group_id bigint NOT NULL,
    allow_mute smallint NOT NULL DEFAULT 1,
    allow_image smallint NOT NULL DEFAULT 1,
    allow_voice smallint NOT NULL DEFAULT 1,
    join_type smallint NOT NULL DEFAULT 1,
    invite_type smallint NOT NULL DEFAULT 1,
    search_type smallint NOT NULL DEFAULT 1,
    allow_at_all smallint NOT NULL DEFAULT 0,
    allow_recall smallint NOT NULL DEFAULT 1,
    recall_timeout_sec int NOT NULL DEFAULT 120,
    mute_all smallint NOT NULL DEFAULT 0,
    mute_all_until timestamp(3) NULL,
    max_statement int NOT NULL DEFAULT 0,
    allow_image_level varchar(255) NULL,
    allow_voice_level varchar(255) NULL,
    allow_mute_level varchar(255) NULL,
    shard_key bigint NOT NULL DEFAULT 0,
    creator varchar(64) NOT NULL DEFAULT '',
    create_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updater varchar(64) NOT NULL DEFAULT '',
    update_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    deleted boolean NOT NULL DEFAULT false,
    deleted_time timestamp(3) NULL,
    deleter varchar(64) NULL,
    version int NOT NULL DEFAULT 0,
    CONSTRAINT pk_im_group_ext PRIMARY KEY (group_id),
    CONSTRAINT fk_im_group_ext_group FOREIGN KEY (group_id) REFERENCES public.im_group_base(group_id)
);

COMMENT ON TABLE public.im_group_ext IS '业务含义：群组扩展配置表；取值范围：与群一对一；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_group_ext.group_id IS '业务含义：群ID；取值范围：存在于 im_group_base；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_group_ext.allow_mute IS '业务含义：是否允许发言；取值范围：0否/1是；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN public.im_group_ext.allow_image IS '业务含义：是否允许发图片；取值范围：0否/1是；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN public.im_group_ext.allow_voice IS '业务含义：是否允许发语音；取值范围：0否/1是；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN public.im_group_ext.join_type IS '业务含义：入群方式；取值范围：1自由加入/2审核加入/3邀请加入；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN public.im_group_ext.invite_type IS '业务含义：邀请方式；取值范围：1群主/管理员可邀请/2所有成员可邀请；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN public.im_group_ext.search_type IS '业务含义：搜索权限；取值范围：0不可搜索/1可搜索；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN public.im_group_ext.allow_at_all IS '业务含义：是否允许@全体成员；取值范围：0否/1是；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN public.im_group_ext.allow_recall IS '业务含义：是否允许撤回消息；取值范围：0否/1是；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN public.im_group_ext.recall_timeout_sec IS '业务含义：撤回时间窗口；取值范围：>=0；单位：秒；必填：是；默认值：120';
COMMENT ON COLUMN public.im_group_ext.mute_all IS '业务含义：是否全员禁言；取值范围：0否/1是；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN public.im_group_ext.mute_all_until IS '业务含义：全员禁言截止时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_group_ext.max_statement IS '业务含义：最大发言限制；取值范围：>=0；单位：条；必填：是；默认值：0';
COMMENT ON COLUMN public.im_group_ext.allow_image_level IS '业务含义：允许发图等级；取值范围：长度<=255；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_group_ext.allow_voice_level IS '业务含义：允许发语音等级；取值范围：长度<=255；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_group_ext.allow_mute_level IS '业务含义：允许发言等级；取值范围：长度<=255；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_group_ext.shard_key IS '业务含义：分片键预留；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN public.im_group_ext.creator IS '业务含义：创建者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN public.im_group_ext.create_time IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_group_ext.updater IS '业务含义：更新者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN public.im_group_ext.update_time IS '业务含义：更新时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_group_ext.deleted IS '业务含义：是否删除（软删除）；取值范围：false未删除/true已删除；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN public.im_group_ext.deleted_time IS '业务含义：删除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_group_ext.deleter IS '业务含义：删除人；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_group_ext.version IS '业务含义：版本号（乐观锁）；取值范围：>=0；单位：无；必填：是；默认值：0';

DROP TRIGGER IF EXISTS trg_im_group_ext_set_update_time ON public.im_group_ext;
CREATE TRIGGER trg_im_group_ext_set_update_time
BEFORE UPDATE ON public.im_group_ext
FOR EACH ROW
EXECUTE FUNCTION public.fn_im_set_update_time();

CREATE TABLE public.im_group_notice (
    id bigint NOT NULL,
    group_id bigint NOT NULL,
    group_notice text NULL,
    is_top smallint NOT NULL DEFAULT 0,
    publisher_id bigint NULL,
    notice_version bigint NOT NULL DEFAULT 0,
    shard_key bigint NOT NULL DEFAULT 0,
    creator varchar(64) NOT NULL DEFAULT '',
    create_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updater varchar(64) NOT NULL DEFAULT '',
    update_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    deleted boolean NOT NULL DEFAULT false,
    deleted_time timestamp(3) NULL,
    deleter varchar(64) NULL,
    version int NOT NULL DEFAULT 0,
    CONSTRAINT pk_im_group_notice PRIMARY KEY (id),
    CONSTRAINT fk_im_group_notice_group FOREIGN KEY (group_id) REFERENCES public.im_group_base(group_id),
    CONSTRAINT fk_im_group_notice_publisher FOREIGN KEY (publisher_id) REFERENCES public.im_user(user_id)
);

COMMENT ON TABLE public.im_group_notice IS '业务含义：群公告表；取值范围：每条公告一行；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_group_notice.id IS '业务含义：主键ID（雪花ID）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_group_notice.group_id IS '业务含义：群ID；取值范围：存在于 im_group_base；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_group_notice.group_notice IS '业务含义：群公告内容；取值范围：文本；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_group_notice.is_top IS '业务含义：是否置顶；取值范围：0否/1是；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN public.im_group_notice.publisher_id IS '业务含义：发布人ID；取值范围：存在于 im_user 或 NULL；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_group_notice.notice_version IS '业务含义：公告版本号；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN public.im_group_notice.shard_key IS '业务含义：分片键预留；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN public.im_group_notice.creator IS '业务含义：创建者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN public.im_group_notice.create_time IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_group_notice.updater IS '业务含义：更新者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN public.im_group_notice.update_time IS '业务含义：更新时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_group_notice.deleted IS '业务含义：是否删除（软删除）；取值范围：false未删除/true已删除；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN public.im_group_notice.deleted_time IS '业务含义：删除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_group_notice.deleter IS '业务含义：删除人；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_group_notice.version IS '业务含义：版本号（乐观锁）；取值范围：>=0；单位：无；必填：是；默认值：0';

CREATE INDEX idx_im_group_notice_group_id ON public.im_group_notice USING btree (group_id) WHERE (deleted = false);
COMMENT ON INDEX public.idx_im_group_notice_group_id IS '业务含义：按群查询公告索引；取值范围：group_id；单位：无；必填：是；默认值：无';
CREATE INDEX idx_im_group_notice_update_time ON public.im_group_notice USING btree (update_time) WHERE (deleted = false);
COMMENT ON INDEX public.idx_im_group_notice_update_time IS '业务含义：公告按更新时间索引；取值范围：update_time；单位：无；必填：是；默认值：无';

DROP TRIGGER IF EXISTS trg_im_group_notice_set_update_time ON public.im_group_notice;
CREATE TRIGGER trg_im_group_notice_set_update_time
BEFORE UPDATE ON public.im_group_notice
FOR EACH ROW
EXECUTE FUNCTION public.fn_im_set_update_time();

CREATE TABLE public.im_group_apply (
    id bigint NOT NULL,
    apply_id bigint NOT NULL,
    group_id bigint NOT NULL,
    apply_user_id bigint NOT NULL,
    apply_reason varchar(500) NULL,
    status smallint NOT NULL DEFAULT 0,
    operator_id bigint NULL,
    handle_time timestamp(3) NULL,
    handle_remark varchar(500) NULL,
    expire_time timestamp(3) NULL,
    shard_key bigint NOT NULL DEFAULT 0,
    creator varchar(64) NOT NULL DEFAULT '',
    create_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updater varchar(64) NOT NULL DEFAULT '',
    update_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    deleted boolean NOT NULL DEFAULT false,
    deleted_time timestamp(3) NULL,
    deleter varchar(64) NULL,
    version int NOT NULL DEFAULT 0,
    CONSTRAINT pk_im_group_apply PRIMARY KEY (id),
    CONSTRAINT uk_im_group_apply_apply_id UNIQUE (apply_id),
    CONSTRAINT fk_im_group_apply_group FOREIGN KEY (group_id) REFERENCES public.im_group_base(group_id),
    CONSTRAINT fk_im_group_apply_user FOREIGN KEY (apply_user_id) REFERENCES public.im_user(user_id),
    CONSTRAINT fk_im_group_apply_operator FOREIGN KEY (operator_id) REFERENCES public.im_user(user_id)
);

COMMENT ON TABLE public.im_group_apply IS '业务含义：群申请记录表；取值范围：每次入群申请一行；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_group_apply.id IS '业务含义：主键ID（雪花ID）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_group_apply.apply_id IS '业务含义：申请单号（雪花ID）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_group_apply.group_id IS '业务含义：群ID；取值范围：存在于 im_group_base；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_group_apply.apply_user_id IS '业务含义：申请人ID；取值范围：存在于 im_user；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_group_apply.apply_reason IS '业务含义：申请理由；取值范围：长度<=500；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_group_apply.status IS '业务含义：状态；取值范围：0待处理/1已同意/2已拒绝/3已过期/4已撤销；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN public.im_group_apply.operator_id IS '业务含义：处理人ID；取值范围：存在于 im_user 或 NULL；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_group_apply.handle_time IS '业务含义：处理时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_group_apply.handle_remark IS '业务含义：处理备注；取值范围：长度<=500；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_group_apply.expire_time IS '业务含义：过期时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_group_apply.shard_key IS '业务含义：分片键预留；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN public.im_group_apply.creator IS '业务含义：创建者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN public.im_group_apply.create_time IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_group_apply.updater IS '业务含义：更新者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN public.im_group_apply.update_time IS '业务含义：更新时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_group_apply.deleted IS '业务含义：是否删除（软删除）；取值范围：false未删除/true已删除；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN public.im_group_apply.deleted_time IS '业务含义：删除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_group_apply.deleter IS '业务含义：删除人；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_group_apply.version IS '业务含义：版本号（乐观锁）；取值范围：>=0；单位：无；必填：是；默认值：0';

CREATE INDEX idx_im_group_apply_group_status ON public.im_group_apply USING btree (group_id, status) WHERE (deleted = false);
COMMENT ON INDEX public.idx_im_group_apply_group_status IS '业务含义：按群+状态查询申请索引；取值范围：group_id+status；单位：无；必填：是；默认值：无';
CREATE INDEX idx_im_group_apply_apply_user ON public.im_group_apply USING btree (apply_user_id) WHERE (deleted = false);
COMMENT ON INDEX public.idx_im_group_apply_apply_user IS '业务含义：按申请人查询索引；取值范围：apply_user_id；单位：无；必填：是；默认值：无';
CREATE INDEX idx_im_group_apply_create_time ON public.im_group_apply USING btree (create_time) WHERE (deleted = false);
COMMENT ON INDEX public.idx_im_group_apply_create_time IS '业务含义：申请按创建时间索引；取值范围：create_time；单位：无；必填：是；默认值：无';

DROP TRIGGER IF EXISTS trg_im_group_apply_set_update_time ON public.im_group_apply;
CREATE TRIGGER trg_im_group_apply_set_update_time
BEFORE UPDATE ON public.im_group_apply
FOR EACH ROW
EXECUTE FUNCTION public.fn_im_set_update_time();

CREATE TABLE public.im_group_member (
    id bigint NOT NULL,
    group_id bigint NOT NULL,
    user_id bigint NOT NULL,
    member_status smallint NOT NULL DEFAULT 1,
    group_role smallint NOT NULL DEFAULT 0,
    is_virtual smallint NOT NULL DEFAULT 1,
    nickname_ingroup varchar(64) NULL,
    member_profile varchar(255) NULL,
    logo_icon varchar(255) NULL,
    logo_color varchar(32) NULL,
    join_time timestamp(3) NULL,
    exit_time timestamp(3) NULL,
    be_invite_user_id bigint NULL,
    be_owner_time timestamp(3) NULL,
    last_speak_time timestamp(3) NULL,
    msg_time_start timestamp(3) NULL,
    join_source varchar(255) NULL,
    member_sort bigint NOT NULL DEFAULT 0,
    group_notice_top smallint NOT NULL DEFAULT 0,
    is_allow_mute smallint NOT NULL DEFAULT 1,
    is_allow_image smallint NOT NULL DEFAULT 1,
    is_allow_voice smallint NOT NULL DEFAULT 1,
    max_statement int NOT NULL DEFAULT 2000,
    shard_key bigint NOT NULL DEFAULT 0,
    creator varchar(64) NOT NULL DEFAULT '',
    create_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updater varchar(64) NOT NULL DEFAULT '',
    update_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    deleted boolean NOT NULL DEFAULT false,
    deleted_time timestamp(3) NULL,
    deleter varchar(64) NULL,
    version int NOT NULL DEFAULT 0,
    CONSTRAINT pk_im_group_member PRIMARY KEY (id),
    CONSTRAINT fk_im_group_member_group FOREIGN KEY (group_id) REFERENCES public.im_group_base(group_id),
    CONSTRAINT fk_im_group_member_user FOREIGN KEY (user_id) REFERENCES public.im_user(user_id),
    CONSTRAINT fk_im_group_member_inviter FOREIGN KEY (be_invite_user_id) REFERENCES public.im_user(user_id)
);

COMMENT ON TABLE public.im_group_member IS '业务含义：群成员表；取值范围：每个成员一行；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_group_member.id IS '业务含义：主键ID（雪花ID）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_group_member.group_id IS '业务含义：群ID；取值范围：存在于 im_group_base；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_group_member.user_id IS '业务含义：成员用户ID；取值范围：存在于 im_user；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_group_member.member_status IS '业务含义：成员状态；取值范围：1正常/2已退出/3已踢出/4后台移除/5已封禁；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN public.im_group_member.group_role IS '业务含义：群角色；取值范围：0普通成员/1群主/2群管理员；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN public.im_group_member.is_virtual IS '业务含义：是否虚拟成员；取值范围：1真实/0虚拟；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN public.im_group_member.nickname_ingroup IS '业务含义：群内昵称；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_group_member.member_profile IS '业务含义：群成员头像URL；取值范围：长度<=255；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_group_member.logo_icon IS '业务含义：群成员标识图标；取值范围：长度<=255；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_group_member.logo_color IS '业务含义：群成员标识颜色；取值范围：长度<=32；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_group_member.join_time IS '业务含义：入群时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_group_member.exit_time IS '业务含义：退群/移除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_group_member.be_invite_user_id IS '业务含义：邀请人ID；取值范围：存在于 im_user 或 NULL；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_group_member.be_owner_time IS '业务含义：成为群主时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_group_member.last_speak_time IS '业务含义：最后发言时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_group_member.msg_time_start IS '业务含义：消息接收起始时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_group_member.join_source IS '业务含义：进群来源；取值范围：长度<=255；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_group_member.member_sort IS '业务含义：成员排序值；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN public.im_group_member.group_notice_top IS '业务含义：是否群公告置顶；取值范围：0否/1是；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN public.im_group_member.is_allow_mute IS '业务含义：是否允许发言；取值范围：0否/1是；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN public.im_group_member.is_allow_image IS '业务含义：是否允许发图；取值范围：0否/1是；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN public.im_group_member.is_allow_voice IS '业务含义：是否允许发语音；取值范围：0否/1是；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN public.im_group_member.max_statement IS '业务含义：最大发言限制；取值范围：>=0；单位：条；必填：是；默认值：2000';
COMMENT ON COLUMN public.im_group_member.shard_key IS '业务含义：分片键预留；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN public.im_group_member.creator IS '业务含义：创建者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN public.im_group_member.create_time IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_group_member.updater IS '业务含义：更新者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN public.im_group_member.update_time IS '业务含义：更新时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_group_member.deleted IS '业务含义：是否删除（软删除）；取值范围：false未删除/true已删除；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN public.im_group_member.deleted_time IS '业务含义：删除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_group_member.deleter IS '业务含义：删除人；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_group_member.version IS '业务含义：版本号（乐观锁）；取值范围：>=0；单位：无；必填：是；默认值：0';

CREATE UNIQUE INDEX uk_im_group_member_group_user ON public.im_group_member USING btree (group_id, user_id) WHERE (deleted = false);
COMMENT ON INDEX public.uk_im_group_member_group_user IS '业务含义：群-成员唯一索引（软删除可复用）；取值范围：group_id+user_id；单位：无；必填：是；默认值：无';
CREATE INDEX idx_im_group_member_user ON public.im_group_member USING btree (user_id) WHERE (deleted = false);
COMMENT ON INDEX public.idx_im_group_member_user IS '业务含义：按用户查询群成员索引；取值范围：user_id；单位：无；必填：是；默认值：无';
CREATE INDEX idx_im_group_member_group_role ON public.im_group_member USING btree (group_id, group_role) WHERE (deleted = false);
COMMENT ON INDEX public.idx_im_group_member_group_role IS '业务含义：按群+角色查询索引；取值范围：group_id+group_role；单位：无；必填：是；默认值：无';
CREATE INDEX idx_im_group_member_group_last_speak ON public.im_group_member USING btree (group_id, last_speak_time) WHERE (deleted = false);
COMMENT ON INDEX public.idx_im_group_member_group_last_speak IS '业务含义：按群最近发言时间索引；取值范围：group_id+last_speak_time；单位：无；必填：是；默认值：无';

DROP TRIGGER IF EXISTS trg_im_group_member_set_update_time ON public.im_group_member;
CREATE TRIGGER trg_im_group_member_set_update_time
BEFORE UPDATE ON public.im_group_member
FOR EACH ROW
EXECUTE FUNCTION public.fn_im_set_update_time();

CREATE TABLE public.im_group_forbid (
    id bigint NOT NULL,
    group_id bigint NOT NULL,
    forbid_status smallint NOT NULL DEFAULT 1,
    forbid_id bigint NULL,
    forbid_time timestamp(3) NULL,
    forbid_cause varchar(500) NULL,
    lift_id bigint NULL,
    lift_time timestamp(3) NULL,
    shard_key bigint NOT NULL DEFAULT 0,
    creator varchar(64) NOT NULL DEFAULT '',
    create_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updater varchar(64) NOT NULL DEFAULT '',
    update_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    deleted boolean NOT NULL DEFAULT false,
    deleted_time timestamp(3) NULL,
    deleter varchar(64) NULL,
    version int NOT NULL DEFAULT 0,
    CONSTRAINT pk_im_group_forbid PRIMARY KEY (id),
    CONSTRAINT fk_im_group_forbid_group FOREIGN KEY (group_id) REFERENCES public.im_group_base(group_id),
    CONSTRAINT fk_im_group_forbid_operator FOREIGN KEY (forbid_id) REFERENCES public.im_user(user_id),
    CONSTRAINT fk_im_group_forbid_lifter FOREIGN KEY (lift_id) REFERENCES public.im_user(user_id)
);

COMMENT ON TABLE public.im_group_forbid IS '业务含义：群封禁表；取值范围：每次封禁/解禁记录一行；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_group_forbid.id IS '业务含义：主键ID（雪花ID）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_group_forbid.group_id IS '业务含义：群ID；取值范围：存在于 im_group_base；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_group_forbid.forbid_status IS '业务含义：封禁状态；取值范围：1封禁中/0已解除；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN public.im_group_forbid.forbid_id IS '业务含义：操作人ID；取值范围：存在于 im_user 或 NULL；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_group_forbid.forbid_time IS '业务含义：封禁时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_group_forbid.forbid_cause IS '业务含义：封禁原因；取值范围：长度<=500；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_group_forbid.lift_id IS '业务含义：解封人ID；取值范围：存在于 im_user 或 NULL；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_group_forbid.lift_time IS '业务含义：解封时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_group_forbid.shard_key IS '业务含义：分片键预留；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN public.im_group_forbid.creator IS '业务含义：创建者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN public.im_group_forbid.create_time IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_group_forbid.updater IS '业务含义：更新者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN public.im_group_forbid.update_time IS '业务含义：更新时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_group_forbid.deleted IS '业务含义：是否删除（软删除）；取值范围：false未删除/true已删除；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN public.im_group_forbid.deleted_time IS '业务含义：删除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_group_forbid.deleter IS '业务含义：删除人；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_group_forbid.version IS '业务含义：版本号（乐观锁）；取值范围：>=0；单位：无；必填：是；默认值：0';

CREATE INDEX idx_im_group_forbid_group_id ON public.im_group_forbid USING btree (group_id) WHERE (deleted = false);
COMMENT ON INDEX public.idx_im_group_forbid_group_id IS '业务含义：按群查询封禁索引；取值范围：group_id；单位：无；必填：是；默认值：无';
CREATE INDEX idx_im_group_forbid_forbid_time ON public.im_group_forbid USING btree (forbid_time) WHERE (deleted = false);
COMMENT ON INDEX public.idx_im_group_forbid_forbid_time IS '业务含义：按封禁时间索引；取值范围：forbid_time；单位：无；必填：否；默认值：无';

DROP TRIGGER IF EXISTS trg_im_group_forbid_set_update_time ON public.im_group_forbid;
CREATE TRIGGER trg_im_group_forbid_set_update_time
BEFORE UPDATE ON public.im_group_forbid
FOR EACH ROW
EXECUTE FUNCTION public.fn_im_set_update_time();

CREATE TABLE public.im_group_member_policy (
    id bigint NOT NULL,
    group_id bigint NOT NULL,
    user_id bigint NOT NULL,
    allow_mute smallint NULL,
    allow_image smallint NULL,
    allow_voice smallint NULL,
    mute_until timestamp(3) NULL,
    speak_level int NULL,
    allow_at_all smallint NULL,
    allow_invite smallint NULL,
    shard_key bigint NOT NULL DEFAULT 0,
    creator varchar(64) NOT NULL DEFAULT '',
    create_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updater varchar(64) NOT NULL DEFAULT '',
    update_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    deleted boolean NOT NULL DEFAULT false,
    deleted_time timestamp(3) NULL,
    deleter varchar(64) NULL,
    version int NOT NULL DEFAULT 0,
    CONSTRAINT pk_im_group_member_policy PRIMARY KEY (id),
    CONSTRAINT fk_im_group_member_policy_group FOREIGN KEY (group_id) REFERENCES public.im_group_base(group_id),
    CONSTRAINT fk_im_group_member_policy_user FOREIGN KEY (user_id) REFERENCES public.im_user(user_id)
);

COMMENT ON TABLE public.im_group_member_policy IS '业务含义：群成员权限表；取值范围：对群内成员的覆盖权限（NULL 继承群）；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_group_member_policy.id IS '业务含义：主键ID（雪花ID）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_group_member_policy.group_id IS '业务含义：群ID；取值范围：存在于 im_group_base；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_group_member_policy.user_id IS '业务含义：用户ID；取值范围：存在于 im_user；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_group_member_policy.allow_mute IS '业务含义：是否允许发言（NULL 继承群）；取值范围：0否/1是/NULL；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_group_member_policy.allow_image IS '业务含义：是否允许发图（NULL 继承群）；取值范围：0否/1是/NULL；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_group_member_policy.allow_voice IS '业务含义：是否允许发语音（NULL 继承群）；取值范围：0否/1是/NULL；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_group_member_policy.mute_until IS '业务含义：禁言截止时间；取值范围：合法时间或 NULL；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_group_member_policy.speak_level IS '业务含义：发言等级；取值范围：>=0 或 NULL；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_group_member_policy.allow_at_all IS '业务含义：是否允许@全体（NULL 继承群）；取值范围：0否/1是/NULL；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_group_member_policy.allow_invite IS '业务含义：是否允许邀请他人（NULL 继承群）；取值范围：0否/1是/NULL；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_group_member_policy.shard_key IS '业务含义：分片键预留；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN public.im_group_member_policy.creator IS '业务含义：创建者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN public.im_group_member_policy.create_time IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_group_member_policy.updater IS '业务含义：更新者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN public.im_group_member_policy.update_time IS '业务含义：更新时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_group_member_policy.deleted IS '业务含义：是否删除（软删除）；取值范围：false未删除/true已删除；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN public.im_group_member_policy.deleted_time IS '业务含义：删除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_group_member_policy.deleter IS '业务含义：删除人；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_group_member_policy.version IS '业务含义：版本号（乐观锁）；取值范围：>=0；单位：无；必填：是；默认值：0';

CREATE UNIQUE INDEX uk_im_group_member_policy_group_user ON public.im_group_member_policy USING btree (group_id, user_id) WHERE (deleted = false);
COMMENT ON INDEX public.uk_im_group_member_policy_group_user IS '业务含义：群-用户权限唯一索引（软删除可复用）；取值范围：group_id+user_id；单位：无；必填：是；默认值：无';
CREATE INDEX idx_im_group_member_policy_group_id ON public.im_group_member_policy USING btree (group_id) WHERE (deleted = false);
COMMENT ON INDEX public.idx_im_group_member_policy_group_id IS '业务含义：按群查询成员权限索引；取值范围：group_id；单位：无；必填：是；默认值：无';

DROP TRIGGER IF EXISTS trg_im_group_member_policy_set_update_time ON public.im_group_member_policy;
CREATE TRIGGER trg_im_group_member_policy_set_update_time
BEFORE UPDATE ON public.im_group_member_policy
FOR EACH ROW
EXECUTE FUNCTION public.fn_im_set_update_time();

CREATE TABLE public.im_session (
    session_id bigint NOT NULL,
    session_type smallint NOT NULL,
    user_a_id bigint NULL,
    user_b_id bigint NULL,
    group_id bigint NULL,
    session_status smallint NOT NULL DEFAULT 1,
    shard_key bigint NOT NULL DEFAULT 0,
    creator varchar(64) NOT NULL DEFAULT '',
    create_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updater varchar(64) NOT NULL DEFAULT '',
    update_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    deleted boolean NOT NULL DEFAULT false,
    deleted_time timestamp(3) NULL,
    deleter varchar(64) NULL,
    version int NOT NULL DEFAULT 0,
    CONSTRAINT pk_im_session PRIMARY KEY (session_id),
    CONSTRAINT fk_im_session_user_a FOREIGN KEY (user_a_id) REFERENCES public.im_user(user_id),
    CONSTRAINT fk_im_session_user_b FOREIGN KEY (user_b_id) REFERENCES public.im_user(user_id),
    CONSTRAINT fk_im_session_group FOREIGN KEY (group_id) REFERENCES public.im_group_base(group_id),
    CONSTRAINT ck_im_session_type_target CHECK (
        (session_type = 1 AND user_a_id IS NOT NULL AND user_b_id IS NOT NULL AND group_id IS NULL)
        OR (session_type = 2 AND group_id IS NOT NULL AND user_a_id IS NULL AND user_b_id IS NULL)
    )
);

COMMENT ON TABLE public.im_session IS '业务含义：会话主表（统一承载单聊/群聊的消息序列与路由）；取值范围：每个会话一行；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_session.session_id IS '业务含义：会话ID（雪花ID）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_session.session_type IS '业务含义：会话类型；取值范围：1单聊/2群聊；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_session.user_a_id IS '业务含义：单聊用户A；取值范围：存在于 im_user 或 NULL；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_session.user_b_id IS '业务含义：单聊用户B；取值范围：存在于 im_user 或 NULL；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_session.group_id IS '业务含义：群聊群ID；取值范围：存在于 im_group_base 或 NULL；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_session.session_status IS '业务含义：会话状态；取值范围：0禁用/1正常；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN public.im_session.shard_key IS '业务含义：分片键预留；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN public.im_session.creator IS '业务含义：创建者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN public.im_session.create_time IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_session.updater IS '业务含义：更新者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN public.im_session.update_time IS '业务含义：更新时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_session.deleted IS '业务含义：是否删除（软删除）；取值范围：false未删除/true已删除；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN public.im_session.deleted_time IS '业务含义：删除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_session.deleter IS '业务含义：删除人；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_session.version IS '业务含义：版本号（乐观锁）；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON CONSTRAINT ck_im_session_type_target ON public.im_session IS '业务含义：会话类型与目标一致性约束；取值范围：单聊必须有 user_a_id/user_b_id，群聊必须有 group_id；单位：无；必填：是；默认值：无';

CREATE UNIQUE INDEX uk_im_session_single_pair ON public.im_session USING btree (LEAST(user_a_id, user_b_id), GREATEST(user_a_id, user_b_id)) WHERE (session_type = 1 AND deleted = false);
COMMENT ON INDEX public.uk_im_session_single_pair IS '业务含义：单聊会话按用户对唯一索引（软删除可复用）；取值范围：user_a_id+user_b_id；单位：无；必填：是；默认值：无';
CREATE UNIQUE INDEX uk_im_session_group_id ON public.im_session USING btree (group_id) WHERE (session_type = 2 AND group_id IS NOT NULL AND deleted = false);
COMMENT ON INDEX public.uk_im_session_group_id IS '业务含义：群聊会话按群唯一索引（软删除可复用）；取值范围：group_id；单位：无；必填：是；默认值：无';

DROP TRIGGER IF EXISTS trg_im_session_set_update_time ON public.im_session;
CREATE TRIGGER trg_im_session_set_update_time
BEFORE UPDATE ON public.im_session
FOR EACH ROW
EXECUTE FUNCTION public.fn_im_set_update_time();

CREATE TABLE public.im_chat (
    chat_id bigint NOT NULL,
    user_id bigint NOT NULL,
    session_id bigint NOT NULL,
    is_mute smallint NOT NULL DEFAULT 0,
    is_top smallint NOT NULL DEFAULT 0,
    last_message_id bigint NULL,
    last_sequence bigint NOT NULL DEFAULT 0,
    read_sequence bigint NOT NULL DEFAULT 0,
    unread_count bigint NOT NULL DEFAULT 0,
    last_chat_time timestamp(3) NULL,
    shard_key bigint NOT NULL DEFAULT 0,
    creator varchar(64) NOT NULL DEFAULT '',
    create_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updater varchar(64) NOT NULL DEFAULT '',
    update_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    deleted boolean NOT NULL DEFAULT false,
    deleted_time timestamp(3) NULL,
    deleter varchar(64) NULL,
    version int NOT NULL DEFAULT 0,
    CONSTRAINT pk_im_chat PRIMARY KEY (chat_id),
    CONSTRAINT fk_im_chat_user FOREIGN KEY (user_id) REFERENCES public.im_user(user_id),
    CONSTRAINT fk_im_chat_session FOREIGN KEY (session_id) REFERENCES public.im_session(session_id)
);

COMMENT ON TABLE public.im_chat IS '业务含义：会话-用户视角表（会话列表/置顶/免打扰/未读数/已读游标）；取值范围：每个用户-会话一行；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_chat.chat_id IS '业务含义：会话视图ID（雪花ID）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_chat.user_id IS '业务含义：用户ID；取值范围：存在于 im_user；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_chat.session_id IS '业务含义：会话ID；取值范围：存在于 im_session；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_chat.is_mute IS '业务含义：是否免打扰；取值范围：0否/1是；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN public.im_chat.is_top IS '业务含义：是否置顶；取值范围：0否/1是；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN public.im_chat.last_message_id IS '业务含义：最后消息ID；取值范围：>0 或 NULL；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_chat.last_sequence IS '业务含义：最后消息序列；取值范围：>=0；单位：条；必填：是；默认值：0';
COMMENT ON COLUMN public.im_chat.read_sequence IS '业务含义：已读消息序列；取值范围：>=0；单位：条；必填：是；默认值：0';
COMMENT ON COLUMN public.im_chat.unread_count IS '业务含义：未读消息数；取值范围：>=0；单位：条；必填：是；默认值：0';
COMMENT ON COLUMN public.im_chat.last_chat_time IS '业务含义：最近聊天时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_chat.shard_key IS '业务含义：分片键预留；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN public.im_chat.creator IS '业务含义：创建者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN public.im_chat.create_time IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_chat.updater IS '业务含义：更新者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN public.im_chat.update_time IS '业务含义：更新时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_chat.deleted IS '业务含义：是否删除（软删除）；取值范围：false未删除/true已删除；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN public.im_chat.deleted_time IS '业务含义：删除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_chat.deleter IS '业务含义：删除人；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_chat.version IS '业务含义：版本号（乐观锁）；取值范围：>=0；单位：无；必填：是；默认值：0';

CREATE UNIQUE INDEX uk_im_chat_user_session ON public.im_chat USING btree (user_id, session_id) WHERE (deleted = false);
COMMENT ON INDEX public.uk_im_chat_user_session IS '业务含义：用户-会话唯一索引（软删除可复用）；取值范围：user_id+session_id；单位：无；必填：是；默认值：无';
CREATE INDEX idx_im_chat_user_last_chat_time ON public.im_chat USING btree (user_id, last_chat_time) WHERE (deleted = false);
COMMENT ON INDEX public.idx_im_chat_user_last_chat_time IS '业务含义：会话列表按用户最近时间索引；取值范围：user_id+last_chat_time；单位：无；必填：是；默认值：无';

DROP TRIGGER IF EXISTS trg_im_chat_set_update_time ON public.im_chat;
CREATE TRIGGER trg_im_chat_set_update_time
BEFORE UPDATE ON public.im_chat
FOR EACH ROW
EXECUTE FUNCTION public.fn_im_set_update_time();

CREATE TABLE public.im_private_message (
    message_id bigint NOT NULL,
    session_id bigint NOT NULL,
    from_user_id bigint NOT NULL,
    to_user_id bigint NOT NULL,
    message_content_type smallint NOT NULL,
    message text NOT NULL,
    message_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    sequence bigint NOT NULL,
    message_temp_id varchar(64) NULL,
    reply_to_message_id bigint NULL,
    extra text NULL,
    shard_key bigint NOT NULL DEFAULT 0,
    creator varchar(64) NOT NULL DEFAULT '',
    create_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updater varchar(64) NOT NULL DEFAULT '',
    update_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    deleted boolean NOT NULL DEFAULT false,
    deleted_time timestamp(3) NULL,
    deleter varchar(64) NULL,
    version int NOT NULL DEFAULT 0,
    CONSTRAINT pk_im_private_message PRIMARY KEY (message_id),
    CONSTRAINT fk_im_private_message_session FOREIGN KEY (session_id) REFERENCES public.im_session(session_id),
    CONSTRAINT fk_im_private_message_from_user FOREIGN KEY (from_user_id) REFERENCES public.im_user(user_id),
    CONSTRAINT fk_im_private_message_to_user FOREIGN KEY (to_user_id) REFERENCES public.im_user(user_id),
    CONSTRAINT uk_im_private_message_session_seq UNIQUE (session_id, sequence)
);
COMMENT ON TABLE public.im_private_message IS '私聊消息表';

CREATE INDEX idx_im_private_message_session ON public.im_private_message USING btree (session_id);

CREATE TABLE public.im_group_message (
    message_id bigint NOT NULL,
    session_id bigint NOT NULL,
    from_user_id bigint NOT NULL,
    group_id bigint NOT NULL,
    message_content_type smallint NOT NULL,
    message text NOT NULL,
    message_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    sequence bigint NOT NULL,
    message_temp_id varchar(64) NULL,
    reply_to_message_id bigint NULL,
    extra text NULL,
    shard_key bigint NOT NULL DEFAULT 0,
    creator varchar(64) NOT NULL DEFAULT '',
    create_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updater varchar(64) NOT NULL DEFAULT '',
    update_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    deleted boolean NOT NULL DEFAULT false,
    deleted_time timestamp(3) NULL,
    deleter varchar(64) NULL,
    version int NOT NULL DEFAULT 0,
    CONSTRAINT pk_im_group_message PRIMARY KEY (message_id),
    CONSTRAINT fk_im_group_message_session FOREIGN KEY (session_id) REFERENCES public.im_session(session_id),
    CONSTRAINT fk_im_group_message_from_user FOREIGN KEY (from_user_id) REFERENCES public.im_user(user_id),
    CONSTRAINT fk_im_group_message_group FOREIGN KEY (group_id) REFERENCES public.im_group_base(group_id),
    CONSTRAINT uk_im_group_message_session_seq UNIQUE (session_id, sequence)
);
COMMENT ON TABLE public.im_group_message IS '群聊消息表';

CREATE INDEX idx_im_group_message_session ON public.im_group_message USING btree (session_id);

CREATE TABLE public.im_sticker_pack (
    id varchar(64) NOT NULL,
    code varchar(64) NOT NULL,
    name varchar(128) NOT NULL,
    description varchar(512) NULL,
    bucket varchar(128) NULL,
    object_key varchar(512) NULL,
    url varchar(1024) NULL,
    enabled boolean NOT NULL DEFAULT true,
    heat bigint NOT NULL DEFAULT 0,
    create_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    update_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    CONSTRAINT pk_im_sticker_pack PRIMARY KEY (id),
    CONSTRAINT uk_im_sticker_pack_code UNIQUE (code)
);
COMMENT ON TABLE public.im_sticker_pack IS '表情包表';
CREATE INDEX idx_im_sticker_pack_enabled_heat ON public.im_sticker_pack USING btree (enabled, heat DESC);

DROP TRIGGER IF EXISTS trg_im_sticker_pack_set_update_time ON public.im_sticker_pack;
CREATE TRIGGER trg_im_sticker_pack_set_update_time
BEFORE UPDATE ON public.im_sticker_pack
FOR EACH ROW
EXECUTE FUNCTION public.fn_im_set_update_time();

CREATE TABLE public.im_sticker (
    id varchar(64) NOT NULL,
    pack_id varchar(64) NOT NULL,
    name varchar(128) NOT NULL,
    tags varchar(512) NULL,
    bucket varchar(128) NULL,
    object_key varchar(512) NULL,
    url varchar(1024) NULL,
    sort int NOT NULL DEFAULT 0,
    content_type varchar(128) NULL,
    file_size bigint NULL,
    create_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    update_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    CONSTRAINT pk_im_sticker PRIMARY KEY (id),
    CONSTRAINT fk_im_sticker_pack FOREIGN KEY (pack_id) REFERENCES public.im_sticker_pack(id) ON DELETE CASCADE,
    CONSTRAINT uk_im_sticker_pack_name UNIQUE (pack_id, name)
);
COMMENT ON TABLE public.im_sticker IS '表情条目表';
CREATE INDEX idx_im_sticker_pack_sort ON public.im_sticker USING btree (pack_id, sort, id);

DROP TRIGGER IF EXISTS trg_im_sticker_set_update_time ON public.im_sticker;
CREATE TRIGGER trg_im_sticker_set_update_time
BEFORE UPDATE ON public.im_sticker
FOR EACH ROW
EXECUTE FUNCTION public.fn_im_set_update_time();

CREATE TABLE public.im_system_message (
    message_id bigint NOT NULL,
    to_user_id bigint NOT NULL,
    message_content_type smallint NOT NULL,
    message text NOT NULL,
    message_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    message_temp_id varchar(64) NULL,
    extra text NULL,
    shard_key bigint NOT NULL DEFAULT 0,
    creator varchar(64) NOT NULL DEFAULT '',
    create_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updater varchar(64) NOT NULL DEFAULT '',
    update_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    deleted boolean NOT NULL DEFAULT false,
    deleted_time timestamp(3) NULL,
    deleter varchar(64) NULL,
    version int NOT NULL DEFAULT 0,
    CONSTRAINT pk_im_system_message PRIMARY KEY (message_id),
    CONSTRAINT fk_im_system_message_to_user FOREIGN KEY (to_user_id) REFERENCES public.im_user(user_id)
);
COMMENT ON TABLE public.im_system_message IS '系统消息表';

CREATE TABLE public.im_message_delivery (
    id bigint NOT NULL,
    message_id bigint NOT NULL,
    user_id bigint NOT NULL,
    broker_id varchar(128) NOT NULL,
    status smallint NOT NULL DEFAULT 0,
    attempts int NOT NULL DEFAULT 0,
    last_attempt_time timestamp(3) NULL,
    delivered_time timestamp(3) NULL,
    shard_key bigint NOT NULL DEFAULT 0,
    creator varchar(64) NOT NULL DEFAULT '',
    create_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updater varchar(64) NOT NULL DEFAULT '',
    update_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    deleted boolean NOT NULL DEFAULT false,
    deleted_time timestamp(3) NULL,
    deleter varchar(64) NULL,
    version int NOT NULL DEFAULT 0,
    CONSTRAINT pk_im_message_delivery PRIMARY KEY (id),
    CONSTRAINT fk_im_message_delivery_user FOREIGN KEY (user_id) REFERENCES public.im_user(user_id),
    CONSTRAINT uk_im_message_delivery_message_user UNIQUE (message_id, user_id)
);

COMMENT ON TABLE public.im_message_delivery IS '业务含义：消息投递状态表（按用户记录投递流程与状态）；取值范围：每条消息-用户一行；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_message_delivery.id IS '业务含义：主键ID（雪花ID）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_message_delivery.message_id IS '业务含义：消息ID（雪花ID，对应私聊/群聊/系统消息分表）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_message_delivery.user_id IS '业务含义：接收用户ID；取值范围：存在于 im_user；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_message_delivery.broker_id IS '业务含义：投递到的 im-connect 实例ID；取值范围：长度<=128；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_message_delivery.status IS '业务含义：投递状态；取值范围：0待投递/1已发送/2已送达/3失败；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN public.im_message_delivery.attempts IS '业务含义：投递尝试次数；取值范围：>=0；单位：次；必填：是；默认值：0';
COMMENT ON COLUMN public.im_message_delivery.last_attempt_time IS '业务含义：最后一次尝试时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_message_delivery.delivered_time IS '业务含义：客户端确认接收时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_message_delivery.shard_key IS '业务含义：分片键预留；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN public.im_message_delivery.creator IS '业务含义：创建者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN public.im_message_delivery.create_time IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_message_delivery.updater IS '业务含义：更新者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN public.im_message_delivery.update_time IS '业务含义：更新时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_message_delivery.deleted IS '业务含义：是否删除（软删除）；取值范围：false未删除/true已删除；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN public.im_message_delivery.deleted_time IS '业务含义：删除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_message_delivery.deleter IS '业务含义：删除人；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_message_delivery.version IS '业务含义：版本号（乐观锁）；取值范围：>=0；单位：无；必填：是；默认值：0';

CREATE INDEX idx_im_message_delivery_status ON public.im_message_delivery USING btree (status, update_time) WHERE (deleted = false);
COMMENT ON INDEX public.idx_im_message_delivery_status IS '业务含义：按状态与更新时间查询索引（重试/巡检）；取值范围：status+update_time；单位：无；必填：是；默认值：无';
CREATE INDEX idx_im_message_delivery_message_id ON public.im_message_delivery USING btree (message_id) WHERE (deleted = false);
COMMENT ON INDEX public.idx_im_message_delivery_message_id IS '业务含义：按消息查询投递索引；取值范围：message_id；单位：无；必填：是；默认值：无';
CREATE INDEX idx_im_message_delivery_user_id ON public.im_message_delivery USING btree (user_id) WHERE (deleted = false);
COMMENT ON INDEX public.idx_im_message_delivery_user_id IS '业务含义：按用户查询投递索引；取值范围：user_id；单位：无；必填：是；默认值：无';

DROP TRIGGER IF EXISTS trg_im_message_delivery_set_update_time ON public.im_message_delivery;
CREATE TRIGGER trg_im_message_delivery_set_update_time
BEFORE UPDATE ON public.im_message_delivery
FOR EACH ROW
EXECUTE FUNCTION public.fn_im_set_update_time();

CREATE TABLE public.im_offline_message (
    id bigint NOT NULL,
    user_id bigint NOT NULL,
    message_id bigint NOT NULL,
    payload json NOT NULL,
    created_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    expire_time timestamp(3) NOT NULL,
    shard_key bigint NOT NULL DEFAULT 0,
    creator varchar(64) NOT NULL DEFAULT '',
    create_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updater varchar(64) NOT NULL DEFAULT '',
    update_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    deleted boolean NOT NULL DEFAULT false,
    deleted_time timestamp(3) NULL,
    deleter varchar(64) NULL,
    version int NOT NULL DEFAULT 0,
    CONSTRAINT pk_im_offline_message PRIMARY KEY (id),
    CONSTRAINT fk_im_offline_message_user FOREIGN KEY (user_id) REFERENCES public.im_user(user_id)
);

COMMENT ON TABLE public.im_offline_message IS '业务含义：离线消息持久化表；取值范围：用户离线期间需恢复的消息队列；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_offline_message.id IS '业务含义：主键ID（雪花ID）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_offline_message.user_id IS '业务含义：离线用户ID；取值范围：存在于 im_user；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_offline_message.message_id IS '业务含义：消息ID（雪花ID，对应私聊/群聊/系统消息分表）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_offline_message.payload IS '业务含义：离线消息负载（JSON，可裁剪为路由+message_id）；取值范围：json；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_offline_message.created_time IS '业务含义：入库时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_offline_message.expire_time IS '业务含义：过期时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：无';
COMMENT ON COLUMN public.im_offline_message.shard_key IS '业务含义：分片键预留；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN public.im_offline_message.creator IS '业务含义：创建者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN public.im_offline_message.create_time IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_offline_message.updater IS '业务含义：更新者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN public.im_offline_message.update_time IS '业务含义：更新时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_offline_message.deleted IS '业务含义：是否删除（软删除）；取值范围：false未删除/true已删除；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN public.im_offline_message.deleted_time IS '业务含义：删除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_offline_message.deleter IS '业务含义：删除人；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_offline_message.version IS '业务含义：版本号（乐观锁）；取值范围：>=0；单位：无；必填：是；默认值：0';

CREATE INDEX idx_im_offline_message_expire_time ON public.im_offline_message USING btree (expire_time) WHERE (deleted = false);
COMMENT ON INDEX public.idx_im_offline_message_expire_time IS '业务含义：离线消息过期清理索引；取值范围：expire_time；单位：无；必填：是；默认值：无';
CREATE INDEX idx_im_offline_message_user_created_time ON public.im_offline_message USING btree (user_id, created_time DESC) WHERE (deleted = false);
COMMENT ON INDEX public.idx_im_offline_message_user_created_time IS '业务含义：按用户拉取离线消息索引；取值范围：user_id+created_time；单位：无；必填：是；默认值：无';

DROP TRIGGER IF EXISTS trg_im_offline_message_set_update_time ON public.im_offline_message;
CREATE TRIGGER trg_im_offline_message_set_update_time
BEFORE UPDATE ON public.im_offline_message
FOR EACH ROW
EXECUTE FUNCTION public.fn_im_set_update_time();

CREATE TABLE public.im_outbox (
    id bigint NOT NULL,
    message_id bigint NOT NULL,
    payload json NOT NULL,
    exchange varchar(128) NOT NULL,
    routing_key varchar(128) NOT NULL,
    attempts int NOT NULL DEFAULT 0,
    status smallint NOT NULL DEFAULT 0,
    last_error text NULL,
    next_try_time timestamp(3) NULL,
    shard_key bigint NOT NULL DEFAULT 0,
    creator varchar(64) NOT NULL DEFAULT '',
    create_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updater varchar(64) NOT NULL DEFAULT '',
    update_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    deleted boolean NOT NULL DEFAULT false,
    deleted_time timestamp(3) NULL,
    deleter varchar(64) NULL,
    version int NOT NULL DEFAULT 0,
    CONSTRAINT pk_im_outbox PRIMARY KEY (id)
);

COMMENT ON TABLE public.im_outbox IS '业务含义：Outbox 表（持久化要投递到 MQ 的消息，支持重试/幂等/确认回写）；取值范围：每次投递任务一行；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_outbox.id IS '业务含义：主键ID（雪花ID）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_outbox.message_id IS '业务含义：消息ID（雪花ID，对应私聊/群聊/系统消息分表）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_outbox.payload IS '业务含义：投递负载（JSON）；取值范围：json；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_outbox.exchange IS '业务含义：目标交换机名称；取值范围：长度<=128；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_outbox.routing_key IS '业务含义：目标路由键/队列名；取值范围：长度<=128；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_outbox.attempts IS '业务含义：累积投递次数；取值范围：>=0；单位：次；必填：是；默认值：0';
COMMENT ON COLUMN public.im_outbox.status IS '业务含义：投递状态；取值范围：0待投递/1已确认/2失败/3死信；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN public.im_outbox.last_error IS '业务含义：错误信息；取值范围：文本或 NULL；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_outbox.next_try_time IS '业务含义：下一次重试时间；取值范围：合法时间或 NULL；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_outbox.shard_key IS '业务含义：分片键预留；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN public.im_outbox.creator IS '业务含义：创建者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN public.im_outbox.create_time IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_outbox.updater IS '业务含义：更新者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN public.im_outbox.update_time IS '业务含义：更新时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_outbox.deleted IS '业务含义：是否删除（软删除）；取值范围：false未删除/true已删除；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN public.im_outbox.deleted_time IS '业务含义：删除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_outbox.deleter IS '业务含义：删除人；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_outbox.version IS '业务含义：版本号（乐观锁）；取值范围：>=0；单位：无；必填：是；默认值：0';

CREATE INDEX idx_im_outbox_message_id ON public.im_outbox USING btree (message_id) WHERE (deleted = false);
COMMENT ON INDEX public.idx_im_outbox_message_id IS '业务含义：按消息查询 outbox 索引；取值范围：message_id；单位：无；必填：是；默认值：无';
CREATE INDEX idx_im_outbox_status_next_try ON public.im_outbox USING btree (status, next_try_time) WHERE (deleted = false);
COMMENT ON INDEX public.idx_im_outbox_status_next_try IS '业务含义：按状态与重试时间索引（调度重试）；取值范围：status+next_try_time；单位：无；必填：是；默认值：无';

DROP TRIGGER IF EXISTS trg_im_outbox_set_update_time ON public.im_outbox;
CREATE TRIGGER trg_im_outbox_set_update_time
BEFORE UPDATE ON public.im_outbox
FOR EACH ROW
EXECUTE FUNCTION public.fn_im_set_update_time();

CREATE TABLE public.im_system_notice (
    notice_id bigint NOT NULL,
    notice_type smallint NOT NULL,
    title varchar(256) NULL,
    content text NOT NULL,
    payload json NULL,
    priority smallint NOT NULL DEFAULT 0,
    status smallint NOT NULL DEFAULT 1,
    publish_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    expire_time timestamp(3) NULL,
    shard_key bigint NOT NULL DEFAULT 0,
    creator varchar(64) NOT NULL DEFAULT '',
    create_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updater varchar(64) NOT NULL DEFAULT '',
    update_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    deleted boolean NOT NULL DEFAULT false,
    deleted_time timestamp(3) NULL,
    deleter varchar(64) NULL,
    version int NOT NULL DEFAULT 0,
    CONSTRAINT pk_im_system_notice PRIMARY KEY (notice_id)
);

COMMENT ON TABLE public.im_system_notice IS '业务含义：系统通知表（全站公告/运营通知/安全提醒等）；取值范围：每条通知一行；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_system_notice.notice_id IS '业务含义：通知ID（雪花ID）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_system_notice.notice_type IS '业务含义：通知类型；取值范围：smallint，具体值见字典；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_system_notice.title IS '业务含义：通知标题；取值范围：长度<=256；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_system_notice.content IS '业务含义：通知内容；取值范围：文本；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_system_notice.payload IS '业务含义：附加负载（JSON）；取值范围：json；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_system_notice.priority IS '业务含义：优先级；取值范围：0普通/1重要/2紧急；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN public.im_system_notice.status IS '业务含义：状态；取值范围：0下线/1上线；单位：无；必填：是；默认值：1';
COMMENT ON COLUMN public.im_system_notice.publish_time IS '业务含义：发布时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_system_notice.expire_time IS '业务含义：过期时间；取值范围：合法时间或 NULL；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_system_notice.shard_key IS '业务含义：分片键预留；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN public.im_system_notice.creator IS '业务含义：创建者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN public.im_system_notice.create_time IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_system_notice.updater IS '业务含义：更新者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN public.im_system_notice.update_time IS '业务含义：更新时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_system_notice.deleted IS '业务含义：是否删除（软删除）；取值范围：false未删除/true已删除；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN public.im_system_notice.deleted_time IS '业务含义：删除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_system_notice.deleter IS '业务含义：删除人；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_system_notice.version IS '业务含义：版本号（乐观锁）；取值范围：>=0；单位：无；必填：是；默认值：0';

CREATE INDEX idx_im_system_notice_status_time ON public.im_system_notice USING btree (status, publish_time DESC) WHERE (deleted = false);
COMMENT ON INDEX public.idx_im_system_notice_status_time IS '业务含义：通知按状态与发布时间索引；取值范围：status+publish_time；单位：无；必填：是；默认值：无';

DROP TRIGGER IF EXISTS trg_im_system_notice_set_update_time ON public.im_system_notice;
CREATE TRIGGER trg_im_system_notice_set_update_time
BEFORE UPDATE ON public.im_system_notice
FOR EACH ROW
EXECUTE FUNCTION public.fn_im_set_update_time();

CREATE TABLE public.im_system_notice_user (
    id bigint NOT NULL,
    notice_id bigint NOT NULL,
    user_id bigint NOT NULL,
    read_status smallint NOT NULL DEFAULT 0,
    read_time timestamp(3) NULL,
    shard_key bigint NOT NULL DEFAULT 0,
    creator varchar(64) NOT NULL DEFAULT '',
    create_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updater varchar(64) NOT NULL DEFAULT '',
    update_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    deleted boolean NOT NULL DEFAULT false,
    deleted_time timestamp(3) NULL,
    deleter varchar(64) NULL,
    version int NOT NULL DEFAULT 0,
    CONSTRAINT pk_im_system_notice_user PRIMARY KEY (id),
    CONSTRAINT fk_im_system_notice_user_notice FOREIGN KEY (notice_id) REFERENCES public.im_system_notice(notice_id),
    CONSTRAINT fk_im_system_notice_user_user FOREIGN KEY (user_id) REFERENCES public.im_user(user_id),
    CONSTRAINT uk_im_system_notice_user UNIQUE (notice_id, user_id)
);

COMMENT ON TABLE public.im_system_notice_user IS '业务含义：系统通知-用户表（已读状态/已读时间）；取值范围：每条通知-用户一行；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_system_notice_user.id IS '业务含义：主键ID（雪花ID）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_system_notice_user.notice_id IS '业务含义：通知ID；取值范围：存在于 im_system_notice；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_system_notice_user.user_id IS '业务含义：用户ID；取值范围：存在于 im_user；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_system_notice_user.read_status IS '业务含义：已读状态；取值范围：0未读/1已读；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN public.im_system_notice_user.read_time IS '业务含义：已读时间；取值范围：合法时间或 NULL；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_system_notice_user.shard_key IS '业务含义：分片键预留；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN public.im_system_notice_user.creator IS '业务含义：创建者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN public.im_system_notice_user.create_time IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_system_notice_user.updater IS '业务含义：更新者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN public.im_system_notice_user.update_time IS '业务含义：更新时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_system_notice_user.deleted IS '业务含义：是否删除（软删除）；取值范围：false未删除/true已删除；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN public.im_system_notice_user.deleted_time IS '业务含义：删除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_system_notice_user.deleter IS '业务含义：删除人；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_system_notice_user.version IS '业务含义：版本号（乐观锁）；取值范围：>=0；单位：无；必填：是；默认值：0';

CREATE INDEX idx_im_system_notice_user_user_status ON public.im_system_notice_user USING btree (user_id, read_status) WHERE (deleted = false);
COMMENT ON INDEX public.idx_im_system_notice_user_user_status IS '业务含义：用户通知按已读状态索引；取值范围：user_id+read_status；单位：无；必填：是；默认值：无';

DROP TRIGGER IF EXISTS trg_im_system_notice_user_set_update_time ON public.im_system_notice_user;
CREATE TRIGGER trg_im_system_notice_user_set_update_time
BEFORE UPDATE ON public.im_system_notice_user
FOR EACH ROW
EXECUTE FUNCTION public.fn_im_set_update_time();

CREATE TABLE public.im_session_read_cursor (
    id bigint NOT NULL,
    user_id bigint NOT NULL,
    session_id bigint NOT NULL,
    read_sequence bigint NOT NULL DEFAULT 0,
    last_read_time timestamp(3) NULL,
    shard_key bigint NOT NULL DEFAULT 0,
    creator varchar(64) NOT NULL DEFAULT '',
    create_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updater varchar(64) NOT NULL DEFAULT '',
    update_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    deleted boolean NOT NULL DEFAULT false,
    deleted_time timestamp(3) NULL,
    deleter varchar(64) NULL,
    version int NOT NULL DEFAULT 0,
    CONSTRAINT pk_im_session_read_cursor PRIMARY KEY (id),
    CONSTRAINT uk_im_session_read_cursor_user_session UNIQUE (user_id, session_id),
    CONSTRAINT fk_im_session_read_cursor_user FOREIGN KEY (user_id) REFERENCES public.im_user(user_id),
    CONSTRAINT fk_im_session_read_cursor_session FOREIGN KEY (session_id) REFERENCES public.im_session(session_id)
);

COMMENT ON TABLE public.im_session_read_cursor IS '业务含义：已读游标表（用于快速记录用户在会话内的已读位置）；取值范围：每个用户-会话一行；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_session_read_cursor.id IS '业务含义：主键ID（雪花ID）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_session_read_cursor.user_id IS '业务含义：用户ID；取值范围：存在于 im_user；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_session_read_cursor.session_id IS '业务含义：会话ID；取值范围：存在于 im_session；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_session_read_cursor.read_sequence IS '业务含义：已读消息序列；取值范围：>=0；单位：条；必填：是；默认值：0';
COMMENT ON COLUMN public.im_session_read_cursor.last_read_time IS '业务含义：最后已读时间；取值范围：合法时间或 NULL；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_session_read_cursor.shard_key IS '业务含义：分片键预留；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN public.im_session_read_cursor.creator IS '业务含义：创建者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN public.im_session_read_cursor.create_time IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_session_read_cursor.updater IS '业务含义：更新者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN public.im_session_read_cursor.update_time IS '业务含义：更新时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_session_read_cursor.deleted IS '业务含义：是否删除（软删除）；取值范围：false未删除/true已删除；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN public.im_session_read_cursor.deleted_time IS '业务含义：删除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_session_read_cursor.deleter IS '业务含义：删除人；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_session_read_cursor.version IS '业务含义：版本号（乐观锁）；取值范围：>=0；单位：无；必填：是；默认值：0';

CREATE INDEX idx_im_session_read_cursor_user ON public.im_session_read_cursor USING btree (user_id) WHERE (deleted = false);
COMMENT ON INDEX public.idx_im_session_read_cursor_user IS '业务含义：按用户查询已读游标索引；取值范围：user_id；单位：无；必填：是；默认值：无';

DROP TRIGGER IF EXISTS trg_im_session_read_cursor_set_update_time ON public.im_session_read_cursor;
CREATE TRIGGER trg_im_session_read_cursor_set_update_time
BEFORE UPDATE ON public.im_session_read_cursor
FOR EACH ROW
EXECUTE FUNCTION public.fn_im_set_update_time();

CREATE TABLE public.im_group_member_log (
    id bigint NOT NULL,
    group_id bigint NOT NULL,
    user_id bigint NOT NULL,
    change_type smallint NOT NULL,
    change_reason varchar(500) NULL,
    operator_id bigint NULL,
    create_snapshot json NULL,
    shard_key bigint NOT NULL DEFAULT 0,
    creator varchar(64) NOT NULL DEFAULT '',
    create_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updater varchar(64) NOT NULL DEFAULT '',
    update_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    deleted boolean NOT NULL DEFAULT false,
    deleted_time timestamp(3) NULL,
    deleter varchar(64) NULL,
    version int NOT NULL DEFAULT 0,
    CONSTRAINT pk_im_group_member_log PRIMARY KEY (id),
    CONSTRAINT fk_im_group_member_log_group FOREIGN KEY (group_id) REFERENCES public.im_group_base(group_id),
    CONSTRAINT fk_im_group_member_log_user FOREIGN KEY (user_id) REFERENCES public.im_user(user_id),
    CONSTRAINT fk_im_group_member_log_operator FOREIGN KEY (operator_id) REFERENCES public.im_user(user_id)
);

COMMENT ON TABLE public.im_group_member_log IS '业务含义：群成员变更日志表；取值范围：记录成员加入/退出/踢出/禁言等变更；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_group_member_log.id IS '业务含义：主键ID（雪花ID）；取值范围：>0；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_group_member_log.group_id IS '业务含义：群ID；取值范围：存在于 im_group_base；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_group_member_log.user_id IS '业务含义：成员用户ID；取值范围：存在于 im_user；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_group_member_log.change_type IS '业务含义：变动类型；取值范围：1加入/2主动退出/3管理员踢出/4后台移除/5转让群主/6禁言/7解禁/8修改资料；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_group_member_log.change_reason IS '业务含义：变动原因/备注；取值范围：长度<=500；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_group_member_log.operator_id IS '业务含义：操作人ID；取值范围：存在于 im_user 或 NULL；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_group_member_log.create_snapshot IS '业务含义：变更快照（JSON，记录关键字段以便审计回溯）；取值范围：json；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_group_member_log.shard_key IS '业务含义：分片键预留；取值范围：>=0；单位：无；必填：是；默认值：0';
COMMENT ON COLUMN public.im_group_member_log.creator IS '业务含义：创建者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN public.im_group_member_log.create_time IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_group_member_log.updater IS '业务含义：更新者；取值范围：长度<=64；单位：无；必填：是；默认值：空字符串';
COMMENT ON COLUMN public.im_group_member_log.update_time IS '业务含义：更新时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';
COMMENT ON COLUMN public.im_group_member_log.deleted IS '业务含义：是否删除（软删除）；取值范围：false未删除/true已删除；单位：无；必填：是；默认值：false';
COMMENT ON COLUMN public.im_group_member_log.deleted_time IS '业务含义：删除时间；取值范围：合法时间；单位：毫秒；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_group_member_log.deleter IS '业务含义：删除人；取值范围：长度<=64；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_group_member_log.version IS '业务含义：版本号（乐观锁）；取值范围：>=0；单位：无；必填：是；默认值：0';

CREATE INDEX idx_im_group_member_log_group_time ON public.im_group_member_log USING btree (group_id, create_time) WHERE (deleted = false);
COMMENT ON INDEX public.idx_im_group_member_log_group_time IS '业务含义：群成员变更日志按群与时间索引；取值范围：group_id+create_time；单位：无；必填：是；默认值：无';
CREATE INDEX idx_im_group_member_log_user_time ON public.im_group_member_log USING btree (user_id, create_time) WHERE (deleted = false);
COMMENT ON INDEX public.idx_im_group_member_log_user_time IS '业务含义：群成员变更日志按用户与时间索引；取值范围：user_id+create_time；单位：无；必填：是；默认值：无';

DROP TRIGGER IF EXISTS trg_im_group_member_log_set_update_time ON public.im_group_member_log;
CREATE TRIGGER trg_im_group_member_log_set_update_time
BEFORE UPDATE ON public.im_group_member_log
FOR EACH ROW
EXECUTE FUNCTION public.fn_im_set_update_time();

CREATE TABLE public.im_oss_file (
    id varchar(36) NOT NULL,
    upload_id varchar(128) NULL,
    bucket_name varchar(128) NULL,
    identifier varchar(64) NOT NULL,
    file_name varchar(512) NULL,
    file_type varchar(128) NULL,
    object_key varchar(512) NULL,
    content_type varchar(128) NULL,
    suffix varchar(10) NULL,
    file_size bigint NULL,
    part_size bigint NULL,
    part_num int NOT NULL,
    is_finish int DEFAULT 0,
    create_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    CONSTRAINT pk_im_oss_file PRIMARY KEY (id)
);

COMMENT ON TABLE public.im_oss_file IS '业务含义：OSS 文件元数据表；取值范围：每个文件/分片上传任务一行；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_oss_file.id IS '业务含义：主键ID（UUID）；取值范围：长度<=36；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_oss_file.upload_id IS '业务含义：分片上传ID；取值范围：长度<=128；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_oss_file.bucket_name IS '业务含义：桶名称；取值范围：长度<=128；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_oss_file.identifier IS '业务含义：文件唯一标识（MD5）；取值范围：长度<=64；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_oss_file.file_name IS '业务含义：原始文件名；取值范围：长度<=512；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_oss_file.file_type IS '业务含义：文件业务类型；取值范围：长度<=128；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_oss_file.object_key IS '业务含义：对象存储Key；取值范围：长度<=512；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_oss_file.content_type IS '业务含义：MIME 类型；取值范围：长度<=128；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_oss_file.suffix IS '业务含义：文件后缀；取值范围：长度<=10；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_oss_file.file_size IS '业务含义：文件大小；取值范围：>=0；单位：byte；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_oss_file.part_size IS '业务含义：分片大小；取值范围：>=0；单位：byte；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_oss_file.part_num IS '业务含义：分片数量；取值范围：>=1；单位：个；必填：是；默认值：无';
COMMENT ON COLUMN public.im_oss_file.is_finish IS '业务含义：是否已完成上传；取值范围：0否/1是；单位：无；必填：否；默认值：0';
COMMENT ON COLUMN public.im_oss_file.create_time IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';

CREATE UNIQUE INDEX uk_im_oss_file_identifier ON public.im_oss_file USING btree (identifier);
CREATE INDEX idx_im_oss_file_finish_time ON public.im_oss_file USING btree (is_finish, create_time);
CREATE INDEX idx_im_oss_file_bucket_object ON public.im_oss_file USING btree (bucket_name, object_key);

CREATE TABLE public.im_oss_file_image (
    id varchar(36) NOT NULL,
    upload_id varchar(128) NULL,
    bucket_name varchar(128) NULL,
    identifier varchar(64) NOT NULL,
    file_name varchar(512) NULL,
    file_type varchar(128) NULL,
    object_key varchar(512) NULL,
    content_type varchar(128) NULL,
    suffix varchar(10) NULL,
    file_size bigint NULL,
    has_thumbnail boolean NULL,
    create_time timestamp(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    CONSTRAINT pk_im_oss_file_image PRIMARY KEY (id)
);

COMMENT ON TABLE public.im_oss_file_image IS '业务含义：OSS 图片/媒体文件元数据表；取值范围：每个图片/媒体文件一行；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_oss_file_image.id IS '业务含义：主键ID（UUID）；取值范围：长度<=36；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_oss_file_image.upload_id IS '业务含义：分片上传ID；取值范围：长度<=128；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_oss_file_image.bucket_name IS '业务含义：桶名称；取值范围：长度<=128；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_oss_file_image.identifier IS '业务含义：文件唯一标识（MD5）；取值范围：长度<=64；单位：无；必填：是；默认值：无';
COMMENT ON COLUMN public.im_oss_file_image.file_name IS '业务含义：原始文件名；取值范围：长度<=512；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_oss_file_image.file_type IS '业务含义：文件业务类型；取值范围：长度<=128；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_oss_file_image.object_key IS '业务含义：对象存储Key；取值范围：长度<=512；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_oss_file_image.content_type IS '业务含义：MIME 类型；取值范围：长度<=128；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_oss_file_image.suffix IS '业务含义：文件后缀；取值范围：长度<=10；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_oss_file_image.file_size IS '业务含义：文件大小；取值范围：>=0；单位：byte；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_oss_file_image.has_thumbnail IS '业务含义：是否生成缩略图；取值范围：false否/true是；单位：无；必填：否；默认值：NULL';
COMMENT ON COLUMN public.im_oss_file_image.create_time IS '业务含义：创建时间；取值范围：合法时间；单位：毫秒；必填：是；默认值：CURRENT_TIMESTAMP(3)';

CREATE UNIQUE INDEX uk_im_oss_file_image_identifier ON public.im_oss_file_image USING btree (identifier);

INSERT INTO public.im_schema_version(version_tag, description)
VALUES ('im_pgsql_v2_20260512', 'IM 核心数据模型（PGSQL）：好友/群组/敏感词/会话/消息/离线/投递/系统通知')
ON CONFLICT (version_tag) DO NOTHING;

COMMIT;

/* 回滚脚本（按需单独执行）
BEGIN;
DROP TABLE IF EXISTS public.im_system_notice_user CASCADE;
DROP TABLE IF EXISTS public.im_system_notice CASCADE;
DROP TABLE IF EXISTS public.im_oss_file_image CASCADE;
DROP TABLE IF EXISTS public.im_oss_file CASCADE;
DROP TABLE IF EXISTS public.im_outbox CASCADE;
DROP TABLE IF EXISTS public.im_offline_message CASCADE;
DROP TABLE IF EXISTS public.im_message_delivery CASCADE;
DROP TABLE IF EXISTS public.im_system_message CASCADE;
DROP TABLE IF EXISTS public.im_group_message CASCADE;
DROP TABLE IF EXISTS public.im_private_message CASCADE;
DROP TABLE IF EXISTS public.im_session_read_cursor CASCADE;
DROP TABLE IF EXISTS public.im_chat CASCADE;
DROP TABLE IF EXISTS public.im_session CASCADE;
DROP TABLE IF EXISTS public.im_group_member_log CASCADE;
DROP TABLE IF EXISTS public.im_group_member_policy CASCADE;
DROP TABLE IF EXISTS public.im_group_forbid CASCADE;
DROP TABLE IF EXISTS public.im_group_member CASCADE;
DROP TABLE IF EXISTS public.im_group_apply CASCADE;
DROP TABLE IF EXISTS public.im_group_notice CASCADE;
DROP TABLE IF EXISTS public.im_group_ext CASCADE;
DROP TABLE IF EXISTS public.im_group_base CASCADE;
DROP TABLE IF EXISTS public.im_sensitive_word CASCADE;
DROP TABLE IF EXISTS public.im_sensitive_word_type CASCADE;
DROP TABLE IF EXISTS public.im_friend_apply CASCADE;
DROP TABLE IF EXISTS public.im_friend_blacklist CASCADE;
DROP TABLE IF EXISTS public.im_friend_relation_ext CASCADE;
DROP TABLE IF EXISTS public.im_friend_relation CASCADE;
DROP TABLE IF EXISTS public.im_auth_token CASCADE;
DROP TABLE IF EXISTS public.im_user_device CASCADE;
DROP TABLE IF EXISTS public.im_user_data CASCADE;
DROP TABLE IF EXISTS public.im_user CASCADE;
COMMIT;
*/

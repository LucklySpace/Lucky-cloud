

DROP TABLE IF EXISTS `im_friend_relation`;
DROP TABLE IF EXISTS `im_friend_relation_ext`;
DROP TABLE IF EXISTS `im_friend_blacklist`;
DROP TABLE IF EXISTS `im_friend_apply`;


CREATE TABLE `im_friend_relation` (
    `id`                BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',

    `user_id`          BIGINT       NOT NULL COMMENT '当前用户ID',
    `friend_id`        BIGINT       NOT NULL COMMENT '好友用户ID',

    `relation_status`   TINYINT      NOT NULL DEFAULT 1 COMMENT '关系状态：1正常好友，2已删除，3已拉黑，4已屏蔽',
    `source_type`       TINYINT      DEFAULT NULL COMMENT '来源类型：1搜索添加，2手机号，3群聊，4名片，5二维码，6系统推荐',
    `source_id`         VARCHAR(64)  DEFAULT NULL COMMENT '来源ID，如群ID、名片ID、推荐ID等',

    `friend_since_time` DATETIME(3)  DEFAULT NULL COMMENT '成为好友时间',
    `last_chat_time`    DATETIME(3)  DEFAULT NULL COMMENT '最近聊天时间',
    `last_read_sequence`     BIGINT       NOT NULL DEFAULT 0 COMMENT '该好友会话已读消息序号',

    `creator` varchar(64) DEFAULT '' COMMENT '创建者',
    `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updater` varchar(64) DEFAULT '' COMMENT '更新者',
    `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
    `deleted_time`      DATETIME(3)  DEFAULT NULL COMMENT '删除时间',
    `deleter`        VARCHAR(64)  DEFAULT NULL COMMENT '删除人',
    `version`         INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',

    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_user_friend` (`user_id`, `friend_id`),
    KEY `idx_user` (`user_id`),
    KEY `idx_friend` (`friend_id`),
    KEY `idx_status` (`relation_status`),
    KEY `idx_last_chat_time` (`user_id`, `last_chat_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='好友关系主表';

CREATE TABLE `im_friend_relation_ext` (
     `id`                BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',

     `user_id`          BIGINT       NOT NULL COMMENT '当前用户ID',
     `friend_id`        BIGINT       NOT NULL COMMENT '好友用户ID',

     `remark_name`       VARCHAR(64)  DEFAULT NULL COMMENT '好友备注名',
     `remark_mobile`     VARCHAR(32)  DEFAULT NULL COMMENT '备注手机号',
     `remark_description` VARCHAR(255) DEFAULT NULL COMMENT '备注说明',

     `friend_group_id`   BIGINT       DEFAULT NULL COMMENT '好友分组ID',
     `friend_group_name` VARCHAR(64)  DEFAULT NULL COMMENT '好友分组名称',

     `is_star`           TINYINT      NOT NULL DEFAULT 0 COMMENT '特别关心：0否，1是',
     `is_disturb`        TINYINT      NOT NULL DEFAULT 0 COMMENT '消息免打扰：0否，1是',
     `is_top`            TINYINT      NOT NULL DEFAULT 0 COMMENT '置顶：0否，1是',
     `is_hidden`         TINYINT      NOT NULL DEFAULT 0 COMMENT '是否隐藏：0否，1是',

     `label_ids`         VARCHAR(255) DEFAULT NULL COMMENT '标签ID集合',
     `extension_json`        JSON         DEFAULT NULL COMMENT '扩展信息JSON',

     `creator` varchar(64) DEFAULT '' COMMENT '创建者',
     `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
     `updater` varchar(64) DEFAULT '' COMMENT '更新者',
     `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
     `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
     `deleted_time`      DATETIME(3)  DEFAULT NULL COMMENT '删除时间',
     `deleter`        VARCHAR(64)  DEFAULT NULL COMMENT '删除人',
     `version`         INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',

     PRIMARY KEY (`id`),
     UNIQUE KEY `uk_user_friend` (`user_id`, `friend_id`),
     KEY `idx_group` (`friend_group_id`),
     KEY `idx_user` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='好友关系扩展表';

CREATE TABLE `im_friend_blacklist` (
    `id`            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',

    `user_id`      BIGINT       NOT NULL COMMENT '拉黑人ID',
    `target_id`    BIGINT       NOT NULL COMMENT '被拉黑人ID',

    `black_reason`  VARCHAR(255) DEFAULT NULL COMMENT '拉黑原因',
    `black_source`  TINYINT      DEFAULT NULL COMMENT '来源：1手动，2系统风控，3投诉触发',
    `black_until`   DATETIME(3)  DEFAULT NULL COMMENT '拉黑截止时间，NULL表示永久',

    `creator` varchar(64) DEFAULT '' COMMENT '创建者',
    `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updater` varchar(64) DEFAULT '' COMMENT '更新者',
    `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
    `deleted_time`      DATETIME(3)  DEFAULT NULL COMMENT '删除时间',
    `deleter`        VARCHAR(64)  DEFAULT NULL COMMENT '删除人',
    `version`         INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',

    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_user_target` (`user_id`, `target_id`),
    KEY `idx_target_id` (`target_id`),
    KEY `idx_user_time` (`user_id`, `create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='好友黑名单表';

CREATE TABLE `im_friend_apply` (
    `id`            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',

    `apply_id`         BIGINT  NOT NULL COMMENT '申请单号，全局唯一',
    `user_id`          BIGINT       NOT NULL COMMENT '申请人ID',
    `target_id`        BIGINT       NOT NULL COMMENT '被申请人ID',

    `apply_reason`      VARCHAR(255) DEFAULT NULL COMMENT '申请理由',
    `apply_source`      TINYINT      DEFAULT NULL COMMENT '申请来源：1搜索添加，2手机号，3群聊，4名片，5二维码',
    `apply_source_id`   VARCHAR(64)  DEFAULT NULL COMMENT '来源ID',
    `verify_type`       TINYINT      NOT NULL DEFAULT 1 COMMENT '验证类型：1需要验证，2无需验证，3回答问题',
    `verify_question`   VARCHAR(255) DEFAULT NULL COMMENT '验证问题',
    `verify_answer`     VARCHAR(255) DEFAULT NULL COMMENT '验证答案',

    `status`            TINYINT      NOT NULL DEFAULT 0 COMMENT '状态：0待处理，1已同意，2已拒绝，3已过期，4已撤销',
    `handle_time`       DATETIME(3)  DEFAULT NULL COMMENT '处理时间',
    `handle_id`        BIGINT       DEFAULT NULL COMMENT '处理人ID',
    `handle_remark`     VARCHAR(255) DEFAULT NULL COMMENT '处理备注',

    `expire_time`       DATETIME(3)  DEFAULT NULL COMMENT '过期时间',

    `creator` varchar(64) DEFAULT '' COMMENT '创建者',
    `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updater` varchar(64) DEFAULT '' COMMENT '更新者',
    `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
    `deleted_time`      DATETIME(3)  DEFAULT NULL COMMENT '删除时间',
    `deleter`        VARCHAR(64)  DEFAULT NULL COMMENT '删除人',
    `version`         INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',

    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_user_id` (`user_id`),
    KEY `idx_target_status` (`target_id`, `status`),
    KEY `idx_user_id_time` (`user_id`, `create_time`),
    KEY `idx_target_time` (`target_id`, `create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='好友申请表';
/* =========================================================
   1) 清理旧表
   ========================================================= */

DROP TABLE IF EXISTS `im_group_member_policy`;
DROP TABLE IF EXISTS `im_group_member_log`;
DROP TABLE IF EXISTS `im_group_member`;
DROP TABLE IF EXISTS `im_group_notice`;
DROP TABLE IF EXISTS `im_group_apply`;
DROP TABLE IF EXISTS `im_group_ext`;
DROP TABLE IF EXISTS `im_group_forbid`;
DROP TABLE IF EXISTS `im_group_base`;

CREATE TABLE `im_group_base` (
     `group_id`        VARCHAR(32)  NOT NULL COMMENT '群ID，主键',

     `group_type`      TINYINT      NOT NULL DEFAULT 1 COMMENT '群类型：1群聊，2聊天室，3频道',
     `group_status`    TINYINT      NOT NULL DEFAULT 1 COMMENT '状态：-1已删除，0已封禁，1正常，2已合并',
     `group_name`      VARCHAR(64)  NOT NULL COMMENT '群名称',
     `group_avatar`    VARCHAR(255)  DEFAULT NULL COMMENT '群头像',
     `owner_id`       BIGINT       NOT NULL COMMENT '群主用户ID',

     `max_member_count` INT UNSIGNED NOT NULL DEFAULT 500 COMMENT '最大成员数',
     `member_count`     INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '当前成员数',
     `last_message_time` DATETIME(3) DEFAULT NULL COMMENT '最后消息时间',
     `last_message_id`  VARCHAR(64)  DEFAULT NULL COMMENT '最后消息ID',

     `notice_version`   BIGINT       NOT NULL DEFAULT 0 COMMENT '公告版本号',
     `group_remark`    VARCHAR(500)  DEFAULT NULL COMMENT '备注',

     `creator` varchar(64) DEFAULT '' COMMENT '创建者',
     `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
     `updater` varchar(64) DEFAULT '' COMMENT '更新者',
     `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
     `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
     `deleted_time`      DATETIME(3)  DEFAULT NULL COMMENT '删除时间',
     `deleter`        VARCHAR(64)  DEFAULT NULL COMMENT '删除人',
     `version`  INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',

     PRIMARY KEY (`group_id`),
     KEY `idx_status` (`group_status`),
     KEY `idx_owner` (`owner_id`),
     KEY `idx_update_time` (`update_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='群组基础表';

CREATE TABLE `im_group_ext` (
     `group_id`           VARCHAR(32) NOT NULL COMMENT '群ID',

     `allow_mute`         TINYINT     NOT NULL DEFAULT 1 COMMENT '是否允许发言：0否，1是',
     `allow_image`        TINYINT     NOT NULL DEFAULT 1 COMMENT '是否允许发图片：0否，1是',
     `allow_voice`        TINYINT     NOT NULL DEFAULT 1 COMMENT '是否允许发语音：0否，1是',

     `join_type`          TINYINT     NOT NULL DEFAULT 1 COMMENT '入群方式：1自由加入，2审核加入，3邀请加入',
     `invite_type`        TINYINT     NOT NULL DEFAULT 1 COMMENT '邀请方式：1群主/管理员可邀请，2所有成员可邀请',
     `search_type`        TINYINT     NOT NULL DEFAULT 1 COMMENT '搜索权限：0不可搜索，1可搜索',

     `allow_at_all`       TINYINT     NOT NULL DEFAULT 0 COMMENT '是否允许@全体成员：0否，1是',
     `allow_recall`       TINYINT     NOT NULL DEFAULT 1 COMMENT '是否允许撤回消息：0否，1是',
     `recall_timeout_sec` INT UNSIGNED NOT NULL DEFAULT 120 COMMENT '撤回时间窗口（秒）',

     `mute_all`           TINYINT     NOT NULL DEFAULT 0 COMMENT '是否全员禁言：0否，1是',
     `mute_all_until`     DATETIME(3) DEFAULT NULL COMMENT '全员禁言截止时间',
     `max_statement`      INT         NOT NULL DEFAULT 0 COMMENT '最大发言限制（业务自定义）',

     `allow_image_level`  VARCHAR(255) DEFAULT NULL COMMENT '允许发图等级',
     `allow_voice_level`  VARCHAR(255) DEFAULT NULL COMMENT '允许发语音等级',
     `allow_mute_level`   VARCHAR(255) DEFAULT NULL COMMENT '允许发言等级',

     `creator` varchar(64) DEFAULT '' COMMENT '创建者',
     `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
     `updater` varchar(64) DEFAULT '' COMMENT '更新者',
     `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
     `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
     `deleted_time`      DATETIME(3)  DEFAULT NULL COMMENT '删除时间',
     `deleter`        VARCHAR(64)  DEFAULT NULL COMMENT '删除人',
     `version`            INT         NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',

     PRIMARY KEY (`group_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='群组扩展配置表';

CREATE TABLE `im_group_notice` (
     `id`            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
     `group_id`      VARCHAR(32)  NOT NULL COMMENT '群ID',
     `group_notice`  VARCHAR(2000) DEFAULT NULL COMMENT '群公告内容',
     `is_top`        TINYINT      NOT NULL DEFAULT 0 COMMENT '是否置顶：0否，1是',
     `publisher_id` BIGINT       DEFAULT NULL COMMENT '发布人ID',
     `notice_version` BIGINT       NOT NULL DEFAULT 0 COMMENT '公告版本号',

     `creator` varchar(64) DEFAULT '' COMMENT '创建者',
     `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
     `updater` varchar(64) DEFAULT '' COMMENT '更新者',
     `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
     `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
     `deleted_time`      DATETIME(3)  DEFAULT NULL COMMENT '删除时间',
     `deleter`        VARCHAR(64)  DEFAULT NULL COMMENT '删除人',
     `version`       INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',

     PRIMARY KEY (`id`),
     UNIQUE KEY `uk_group` (`id`, `group_id`),
     KEY `idx_update_time` (`update_time`),
     KEY `idx_group_id` (`group_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='群公告表';

CREATE TABLE `im_group_apply` (
     `id`             BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
     `apply_id`       VARCHAR(64)  NOT NULL COMMENT '申请单号',
     `group_id`       VARCHAR(32)  NOT NULL COMMENT '群ID',
     `apply_user_id`  BIGINT       NOT NULL COMMENT '申请人ID',
     `apply_reason`   VARCHAR(500) DEFAULT NULL COMMENT '申请理由',
     `status`         TINYINT      NOT NULL DEFAULT 0 COMMENT '状态：0待处理，1已同意，2已拒绝，3已过期，4已撤销',
     `operator_id`    BIGINT       DEFAULT NULL COMMENT '处理人ID',
     `handle_time`    DATETIME(3)  DEFAULT NULL COMMENT '处理时间',
     `handle_remark`  VARCHAR(500) DEFAULT NULL COMMENT '处理备注',
     `expire_time`    DATETIME(3)  DEFAULT NULL COMMENT '过期时间',

     `creator` varchar(64) DEFAULT '' COMMENT '创建者',
     `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
     `updater` varchar(64) DEFAULT '' COMMENT '更新者',
     `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
     `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
     `deleted_time`      DATETIME(3)  DEFAULT NULL COMMENT '删除时间',
     `deleter`        VARCHAR(64)  DEFAULT NULL COMMENT '删除人',
     `version`        INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',

     PRIMARY KEY (`id`),
     UNIQUE KEY `uk_apply_id` (`apply_id`),
     KEY `idx_group_status` (`group_id`, `status`),
     KEY `idx_apply_user` (`apply_user_id`),
     KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='群申请记录表';

CREATE TABLE `im_group_member` (
     `id`               BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
     `group_id`         VARCHAR(32)  NOT NULL COMMENT '群ID',
     `user_id`         BIGINT       NOT NULL COMMENT '成员用户ID',

     `member_status`    TINYINT      NOT NULL DEFAULT 1 COMMENT '成员状态：1正常，2已退出，3已踢出，4后台移除，5已封禁',
     `group_role`       TINYINT      NOT NULL DEFAULT 0 COMMENT '群角色：0普通成员，1群主，2群管理员',
     `is_virtual`       TINYINT      NOT NULL DEFAULT 1 COMMENT '是否虚拟成员：1真实，0虚拟',

     `nickname_ingroup`  VARCHAR(64)  DEFAULT NULL COMMENT '群内昵称',
     `member_profile`    VARCHAR(255) DEFAULT NULL COMMENT '群成员头像',
     `logo_icon`         VARCHAR(255) DEFAULT NULL COMMENT '群成员标识图标',
     `logo_color`        VARCHAR(32)  DEFAULT NULL COMMENT '群成员标识颜色',

     `join_time`         DATETIME(3)  DEFAULT NULL COMMENT '入群时间',
     `exit_time`         DATETIME(3)  DEFAULT NULL COMMENT '退群/移除时间',
     `be_invite_user_id` BIGINT       DEFAULT NULL COMMENT '邀请人ID',
     `be_owner_time`     DATETIME(3)  DEFAULT NULL COMMENT '成为群主时间',
     `last_speak_time`   DATETIME(3)  DEFAULT NULL COMMENT '最后发言时间',

     `msg_time_start`    DATETIME(3)  DEFAULT NULL COMMENT '消息接收起始时间',
     `join_source`       VARCHAR(255) DEFAULT NULL COMMENT '进群来源',
     `member_sort`       BIGINT       DEFAULT 0 COMMENT '成员排序值',
     `group_notice_top`  TINYINT      DEFAULT 0 COMMENT '是否群公告置顶：0否，1是',

     `is_allow_mute`     TINYINT      DEFAULT 1 COMMENT '是否允许发言：0否，1是',
     `is_allow_image`    TINYINT      DEFAULT 1 COMMENT '是否允许发图：0否，1是',
     `is_allow_voice`    TINYINT      DEFAULT 1 COMMENT '是否允许发语音：0否，1是',
     `max_statement`     INT          DEFAULT 2000 COMMENT '最大发言限制',

     `creator` varchar(64) DEFAULT '' COMMENT '创建者',
     `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
     `updater` varchar(64) DEFAULT '' COMMENT '更新者',
     `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
     `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
     `deleted_time`      DATETIME(3)  DEFAULT NULL COMMENT '删除时间',
     `deleter`        VARCHAR(64)  DEFAULT NULL COMMENT '删除人',
     `version`           INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',

     PRIMARY KEY (`id`),
     UNIQUE KEY `uk_group_user` (`group_id`, `user_id`),
     KEY `idx_user` (`user_id`),
     KEY `idx_group_role` (`group_id`, `group_role`),
     KEY `idx_group_last_speak` (`group_id`, `last_speak_time`),
     KEY `idx_group_id` (`group_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='群成员表';

CREATE TABLE `im_group_forbid` (
    `id`            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `group_id`      VARCHAR(32)  NOT NULL COMMENT '群ID',

    `forbid_status` TINYINT      NOT NULL DEFAULT 1 COMMENT '封禁状态：1封禁中，0已解除',
    `forbid_id`    BIGINT       DEFAULT NULL COMMENT '操作人ID',
    `forbid_time`   DATETIME(3)  DEFAULT NULL COMMENT '封禁时间',
    `forbid_cause`  VARCHAR(500) DEFAULT NULL COMMENT '封禁原因',
    `lift_id`      BIGINT       DEFAULT NULL COMMENT '解封人ID',
    `lift_time`     DATETIME(3)  DEFAULT NULL COMMENT '解封时间',

    `creator` varchar(64) DEFAULT '' COMMENT '创建者',
    `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updater` varchar(64) DEFAULT '' COMMENT '更新者',
    `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
    `deleted_time`      DATETIME(3)  DEFAULT NULL COMMENT '删除时间',
    `deleter`        VARCHAR(64)  DEFAULT NULL COMMENT '删除人',
    `version`       INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',

    PRIMARY KEY (`id`),
    KEY `idx_group` (`group_id`),
    KEY `idx_forbid_time` (`forbid_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='群封禁表';

CREATE TABLE `im_group_member_log` (
  `id`               BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
  `group_id`         VARCHAR(32)  NOT NULL COMMENT '群ID',
  `user_id`         BIGINT       NOT NULL COMMENT '成员用户ID',

  `change_type`      TINYINT      NOT NULL COMMENT '变动类型：1加入，2主动退出，3管理员踢出，4后台移除，5转让群主，6禁言，7解禁，8修改资料',
  `change_reason`    VARCHAR(500) DEFAULT NULL COMMENT '变动原因/备注',
  `operator_id`     BIGINT       DEFAULT NULL COMMENT '操作人ID',

  `nickname_ingroup`  VARCHAR(64)  DEFAULT '' COMMENT '群内昵称',
  `join_time`         DATETIME(3)  DEFAULT NULL COMMENT '入群时间',
  `last_speak_time`   DATETIME(3)  DEFAULT NULL COMMENT '最后发言时间',
  `group_role`        TINYINT      DEFAULT NULL COMMENT '群角色',
  `is_virtual`        TINYINT      DEFAULT NULL COMMENT '是否虚拟成员',
  `is_allow_mute`     TINYINT      DEFAULT NULL COMMENT '是否允许发言',
  `is_allow_image`    TINYINT      DEFAULT NULL COMMENT '是否允许发图',
  `is_allow_voice`    TINYINT      DEFAULT NULL COMMENT '是否允许发语音',
  `logo_icon`         VARCHAR(255) DEFAULT NULL COMMENT '标识图标',
  `logo_color`        VARCHAR(32)  DEFAULT NULL COMMENT '标识色值',
  `member_profile`    VARCHAR(255) DEFAULT NULL COMMENT '群成员头像',
  `join_source`       VARCHAR(255) DEFAULT NULL COMMENT '来源',
  `member_sort`       BIGINT       DEFAULT 0 COMMENT '成员排序',
  `group_notice_top`  TINYINT      DEFAULT 0 COMMENT '群公告是否置顶',
  `max_statement`     INT          DEFAULT NULL COMMENT '最大发言限制',

  `creator` varchar(64) DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `deleted_time`      DATETIME(3)  DEFAULT NULL COMMENT '删除时间',
  `deleter`        VARCHAR(64)  DEFAULT NULL COMMENT '删除人',
  `version`           INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',

  PRIMARY KEY (`id`),
  KEY `idx_group_time` (`id`, `group_id`, `create_time`),
  KEY `idx_user_time` (`id`, `user_id`, `create_time`),
  KEY `idx_operator_time` (`id`, `operator_id`, `create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='群成员变更日志表';


CREATE TABLE `im_group_member_policy` (
     `id`              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
     `group_id`        VARCHAR(32)  NOT NULL COMMENT '群ID',
     `user_id`        BIGINT       NOT NULL COMMENT '用户ID',
     `allow_mute`      TINYINT      DEFAULT NULL COMMENT '是否允许发言（NULL继承群）',
     `allow_image`     TINYINT      DEFAULT NULL COMMENT '是否允许发图',
     `allow_voice`     TINYINT      DEFAULT NULL COMMENT '是否允许语音',
     `mute_until`      DATETIME(3)  DEFAULT NULL COMMENT '禁言截止时间',
     `speak_level`     INT          DEFAULT NULL COMMENT '发言等级',
     `allow_at_all`    TINYINT      DEFAULT NULL COMMENT '是否允许@全体',
     `allow_invite`    TINYINT      DEFAULT NULL COMMENT '是否允许邀请人',

     `creator` varchar(64) DEFAULT '' COMMENT '创建者',
     `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
     `updater` varchar(64) DEFAULT '' COMMENT '更新者',
     `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
     `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
     `deleted_time`      DATETIME(3)  DEFAULT NULL COMMENT '删除时间',
     `deleter`        VARCHAR(64)  DEFAULT NULL COMMENT '删除人',
     `version`         INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',

     PRIMARY KEY (`id`),
     UNIQUE KEY `uk_group_user` (`group_id`, `user_id`),
     KEY `idx_group_id` (`group_id`)
) ENGINE=InnoDB COMMENT='群成员权限表';

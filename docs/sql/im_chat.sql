DROP TABLE IF EXISTS `im_conversation`;
DROP TABLE IF EXISTS `im_offline_message`;
DROP TABLE IF EXISTS `im_message_single`;
DROP TABLE IF EXISTS `im_message_group`;
DROP TABLE IF EXISTS `im_message_receipt`;
DROP TABLE IF EXISTS `im_message_read`;

CREATE TABLE `im_conversation` (
      `id`                 BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',

      `conversation_type`  TINYINT      NOT NULL COMMENT '会话类型：1单聊，2群聊，3系统会话，4客服会话,5聊天室',
      `user_id`           BIGINT       NOT NULL COMMENT '会话所属用户ID',

      `peer_id`           BIGINT       DEFAULT NULL COMMENT '对聊用户ID',
      `group_id`           VARCHAR(32)  DEFAULT NULL COMMENT '群聊群ID',

      `conversation_key`   VARCHAR(128) NOT NULL COMMENT '会话唯一键',
      `conversation_name`  VARCHAR(64)  DEFAULT NULL COMMENT '会话显示名称',
      `conversation_avatar` VARCHAR(255) DEFAULT NULL COMMENT '会话头像',

      `last_message_id`        VARCHAR(64)  DEFAULT NULL COMMENT '最后一条消息ID',
      `last_message_sequence`       BIGINT       NOT NULL DEFAULT 0 COMMENT '最后一条消息序号',
      `last_message_type`      TINYINT      DEFAULT NULL COMMENT '最后一条消息类型',
      `last_message_preview`    VARCHAR(500) DEFAULT NULL COMMENT '最后一条消息摘要',
      `last_sender_id`    BIGINT       DEFAULT NULL COMMENT '最后消息发送人ID',
      `last_message_time`      DATETIME(3)  DEFAULT NULL COMMENT '最后消息时间',

      `read_sequence`           BIGINT       NOT NULL DEFAULT 0 COMMENT '已读消息最大序号',
      `unread_count`       INT          NOT NULL DEFAULT 0 COMMENT '未读数',
      `mention_count`      INT          NOT NULL DEFAULT 0 COMMENT '@我的未读数',

      `stick_top`          TINYINT      NOT NULL DEFAULT 0 COMMENT '是否置顶：0否，1是',
      `stick_top_time`     DATETIME(3)  DEFAULT NULL COMMENT '置顶时间',
      `disturb`            TINYINT      NOT NULL DEFAULT 0 COMMENT '消息免打扰：0否，1是',
      `archive_status`     TINYINT      NOT NULL DEFAULT 0 COMMENT '归档状态：0未归档，1已归档',

      `draft_content`      TEXT         DEFAULT NULL COMMENT '草稿内容',
      `draft_update_time`  DATETIME(3)  DEFAULT NULL COMMENT '草稿更新时间',

      `last_active_time`   DATETIME(3)  DEFAULT NULL COMMENT '会话最后活跃时间',
      `last_read_time`     DATETIME(3)  DEFAULT NULL COMMENT '最后阅读时间',

      `creator` varchar(64) DEFAULT '' COMMENT '创建者',
      `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
      `updater` varchar(64) DEFAULT '' COMMENT '更新者',
      `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
      `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
      `deleted_time`      DATETIME(3)  DEFAULT NULL COMMENT '删除时间',
      `deleter`        VARCHAR(64)  DEFAULT NULL COMMENT '删除人',
      `version`         INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',

      PRIMARY KEY (`id`),
      UNIQUE KEY `uk_conversation_key` (`conversation_key`),
      UNIQUE KEY `uk_user_conversation` (`user_id`, `conversation_type`, `peer_id`, `group_id`),
      KEY `idx_user_top_time` (`user_id`, `stick_top`, `update_time`),
      KEY `idx_user_last_message_time` (`user_id`, `last_message_time`),
      KEY `idx_group_id` (`group_id`),
      KEY `idx_peer_id` (`peer_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='IM会话表';


CREATE TABLE `im_offline_message` (
     `id`                 BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',

     `message_id`         VARCHAR(64)  NOT NULL COMMENT '消息ID，全局唯一',
     `client_message_id`      VARCHAR(64)  DEFAULT NULL COMMENT '客户端消息ID，用于幂等去重',
     `conversation_type`  TINYINT      NOT NULL COMMENT '会话类型：1单聊，2群聊，3系统会话，4客服会话',
     `conversation_key`   VARCHAR(128) NOT NULL COMMENT '会话唯一键',

     `sender_id`         BIGINT       NOT NULL COMMENT '发送人ID',
     `receiver_id`       BIGINT       NOT NULL COMMENT '接收人ID',
     `group_id`           VARCHAR(32)  DEFAULT NULL COMMENT '群ID，群聊时使用',

     `message_sequence`            BIGINT       NOT NULL DEFAULT 0 COMMENT '消息序号',
     `message_type`           TINYINT      NOT NULL COMMENT '消息类型',
     `message_snapshot`       JSON         DEFAULT NULL COMMENT '消息快照(JSON)，用于补发/降级展示',
     `message_summary`        VARCHAR(500)  DEFAULT NULL COMMENT '消息摘要',

     `deliver_status`     TINYINT      NOT NULL DEFAULT 0 COMMENT '投递状态：0待投递，1已投递，2已ACK，3失败，4已过期',
     `retry_count`        INT          NOT NULL DEFAULT 0 COMMENT '重试次数',
     `max_retry_count`    INT          NOT NULL DEFAULT 5 COMMENT '最大重试次数',
     `next_retry_time`    DATETIME(3)  DEFAULT NULL COMMENT '下次重试时间',
     `last_retry_time`    DATETIME(3)  DEFAULT NULL COMMENT '最后重试时间',
     `last_error_message`     VARCHAR(500) DEFAULT NULL COMMENT '最后一次失败原因',

     `ack_time`           DATETIME(3)  DEFAULT NULL COMMENT '接收方ACK时间',
     `deliver_time`       DATETIME(3)  DEFAULT NULL COMMENT '实际投递时间',
     `expire_time`        DATETIME(3)  DEFAULT NULL COMMENT '过期时间',

     `device_id`          VARCHAR(128) DEFAULT NULL COMMENT '接收设备ID',
     `device_type`        TINYINT      DEFAULT NULL COMMENT '设备类型：1iOS，2Android，3PC，4Web，5小程序',
     `push_status`        TINYINT      NOT NULL DEFAULT 0 COMMENT '推送状态：0未推送，1已推送，2推送失败',
     `push_time`          DATETIME(3)  DEFAULT NULL COMMENT '推送时间',

     `creator` varchar(64) DEFAULT '' COMMENT '创建者',
     `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
     `updater` varchar(64) DEFAULT '' COMMENT '更新者',
     `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
     `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
     `deleted_time`      DATETIME(3)  DEFAULT NULL COMMENT '删除时间',
     `deleter`        VARCHAR(64)  DEFAULT NULL COMMENT '删除人',
     `version`         INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',

     PRIMARY KEY (`id`),
     UNIQUE KEY `uk_message_receiver` (`message_id`, `receiver_id`),
     UNIQUE KEY `uk_client_message` (`client_message_id`, `sender_id`),
     KEY `idx_receiver_status_time` (`receiver_id`, `deliver_status`, `create_time`),
     KEY `idx_receiver_retry_time` (`receiver_id`, `next_retry_time`),
     KEY `idx_conversation_sequence` (`conversation_key`, `message_sequence`),
     KEY `idx_group_id` (`group_id`),
     KEY `idx_expire_time` (`expire_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='IM离线消息投递表';

CREATE TABLE `im_message_single` (
  `id`                 BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',

  `message_id`         VARCHAR(64)  NOT NULL COMMENT '消息ID，全局唯一',
  `client_message_id`      VARCHAR(64)  DEFAULT NULL COMMENT '客户端消息ID，用于幂等去重',

  `conversation_type`  TINYINT      NOT NULL COMMENT '会话类型：1单聊，3系统会话',
  `conversation_key`   VARCHAR(128) NOT NULL COMMENT '会话唯一键',

  `sender_id`         BIGINT       NOT NULL COMMENT '发送人ID',
  `receiver_id`       BIGINT       NOT NULL COMMENT '接收人ID',
  `group_id`           VARCHAR(32)  DEFAULT NULL COMMENT '群ID，系统会话可为空',

  `message_sequence`            BIGINT       NOT NULL DEFAULT 0 COMMENT '会话内消息序号，单调递增',
  `message_type`           TINYINT      NOT NULL COMMENT '消息类型：文本、图片、语音、文件、系统、撤回、引用等',
  `content_preview`    VARCHAR(500) DEFAULT NULL COMMENT '消息摘要，用于会话列表和离线补偿展示',
  `message_body`           JSON         DEFAULT NULL COMMENT '消息正文(JSON)，存放消息具体内容',
  `message_extension`            JSON         DEFAULT NULL COMMENT '消息扩展(JSON)，存放客户端/业务扩展字段',

  `reply_message_id`   VARCHAR(64)  DEFAULT NULL COMMENT '回复的原消息ID',
  `quote_message_id`   VARCHAR(64)  DEFAULT NULL COMMENT '引用的原消息ID',
  `mention_all`        TINYINT      NOT NULL DEFAULT 0 COMMENT '是否@全体成员：0否，1是',
  `mention_user_ids`  JSON         DEFAULT NULL COMMENT '被@的用户ID列表(JSON)',

  `message_status`     TINYINT      NOT NULL DEFAULT 1 COMMENT '消息状态：1正常，2已撤回，3已删除，4已过期，5发送失败',
  `recalled_time`      DATETIME(3)  DEFAULT NULL COMMENT '撤回时间',
  `expire_time`        DATETIME(3)  DEFAULT NULL COMMENT '过期时间',

  `business_type`           VARCHAR(64)  DEFAULT NULL COMMENT '业务类型，如聊天、客服、通知、机器人',
  `business_id`             VARCHAR(64)  DEFAULT NULL COMMENT '业务ID，便于和外部系统关联',

  `creator` varchar(64) DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `deleted_time`      DATETIME(3)  DEFAULT NULL COMMENT '删除时间',
  `deleter`        VARCHAR(64)  DEFAULT NULL COMMENT '删除人',
  `version`         INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',

  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_message_id` (`message_id`),
  UNIQUE KEY `uk_client_message` (`sender_id`, `client_message_id`),
  UNIQUE KEY `uk_conversation_sequence` (`conversation_key`, `message_sequence`),
  KEY `idx_conversation_time` (`conversation_key`, `create_time`),
  KEY `idx_sender_time` (`sender_id`, `create_time`),
  KEY `idx_receiver_sequence` (`receiver_id`, `message_sequence`),
  KEY `idx_business` (`business_type`, `business_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='IM单聊消息表';

CREATE TABLE `im_message_group` (
  `id`                 BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',

  `message_id`         VARCHAR(64)  NOT NULL COMMENT '消息ID，全局唯一',
  `client_message_id`      VARCHAR(64)  DEFAULT NULL COMMENT '客户端消息ID，用于幂等去重',

  `conversation_type`  TINYINT      NOT NULL COMMENT '会话类型：2群聊，聊天室',
  `conversation_key`   VARCHAR(128) NOT NULL COMMENT '会话唯一键',

  `sender_id`         BIGINT       NOT NULL COMMENT '发送人ID',
  `receiver_id`       BIGINT       DEFAULT NULL COMMENT '接收人ID，群聊场景可为空',
  `group_id`           VARCHAR(32)  NOT NULL COMMENT '群ID',

  `message_sequence`            BIGINT       NOT NULL DEFAULT 0 COMMENT '会话内消息序号，单调递增',
  `message_type`           TINYINT      NOT NULL COMMENT '消息类型：文本、图片、语音、文件、系统、撤回、引用等',
  `content_preview`    VARCHAR(500) DEFAULT NULL COMMENT '消息摘要，用于会话列表和离线补偿展示',
  `message_body`           JSON         DEFAULT NULL COMMENT '消息正文(JSON)，存放消息具体内容',
  `message_extension`            JSON         DEFAULT NULL COMMENT '消息扩展(JSON)，存放客户端/业务扩展字段',

  `reply_message_id`   VARCHAR(64)  DEFAULT NULL COMMENT '回复的原消息ID',
  `quote_message_id`   VARCHAR(64)  DEFAULT NULL COMMENT '引用的原消息ID',
  `mention_all`        TINYINT      NOT NULL DEFAULT 0 COMMENT '是否@全体成员：0否，1是',
  `mention_ids`  JSON         DEFAULT NULL COMMENT '被@的用户ID列表(JSON)',

  `message_status`     TINYINT      NOT NULL DEFAULT 1 COMMENT '消息状态：1正常，2已撤回，3已删除，4已过期，5发送失败',
  `recalled_time`      DATETIME(3)  DEFAULT NULL COMMENT '撤回时间',
  `expire_time`        DATETIME(3)  DEFAULT NULL COMMENT '过期时间',

  `business_type`           VARCHAR(64)  DEFAULT NULL COMMENT '业务类型，如聊天、客服、通知、机器人',
  `business_id`             VARCHAR(64)  DEFAULT NULL COMMENT '业务ID，便于和外部系统关联',

  `creator` varchar(64) DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `deleted_time`      DATETIME(3)  DEFAULT NULL COMMENT '删除时间',
  `deleter`        VARCHAR(64)  DEFAULT NULL COMMENT '删除人',
  `version`         INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',

  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_message_id` (`message_id`),
  UNIQUE KEY `uk_client_message` (`sender_id`, `client_message_id`),
  UNIQUE KEY `uk_conversation_sequence` (`conversation_key`, `message_sequence`),
  KEY `idx_conversation_time` (`conversation_key`, `create_time`),
  KEY `idx_sender_time` (`sender_id`, `create_time`),
  KEY `idx_group_seq` (`group_id`, `message_sequence`),
  KEY `idx_business` (`business_type`, `business_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='IM群聊消息表';

CREATE TABLE `im_message_receipt` (
     `id`                 BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',

     `message_id`         VARCHAR(64)  NOT NULL COMMENT '消息ID',
     `conversation_type`  TINYINT      NOT NULL COMMENT '会话类型：1单聊，2群聊，3系统会话，4客服会话',
     `conversation_key`   VARCHAR(128) NOT NULL COMMENT '会话唯一键',

     `sender_id`         BIGINT       NOT NULL COMMENT '发送人ID',
     `receiver_id`       BIGINT       NOT NULL COMMENT '接收人ID',
     `group_id`           VARCHAR(32)  DEFAULT NULL COMMENT '群ID，群聊时使用',

     `device_id`          VARCHAR(128) NOT NULL DEFAULT '' COMMENT '接收设备ID，允许同一用户多端分别回执',
     `device_type`        TINYINT      DEFAULT NULL COMMENT '设备类型：1iOS，2Android，3PC，4Web，5小程序',
     `gateway_id`         VARCHAR(64)  DEFAULT NULL COMMENT '网关节点ID',
     `node_id`            VARCHAR(64)  DEFAULT NULL COMMENT '服务节点ID',
     `conn_id`            VARCHAR(128) DEFAULT NULL COMMENT '连接ID，便于排查和重试',

     `deliver_status`     TINYINT      NOT NULL DEFAULT 0 COMMENT '投递状态：0待投递，1已投递，2已ACK，3失败，4过期，5已撤回',
     `push_status`        TINYINT      NOT NULL DEFAULT 0 COMMENT '推送状态：0未推送，1已推送，2推送失败',
     `retry_count`        INT          NOT NULL DEFAULT 0 COMMENT '重试次数',
     `max_retry_count`    INT          NOT NULL DEFAULT 5 COMMENT '最大重试次数',

     `first_deliver_time` DATETIME(3)  DEFAULT NULL COMMENT '首次投递时间',
     `last_deliver_time`  DATETIME(3)  DEFAULT NULL COMMENT '最后一次投递时间',
     `ack_time`           DATETIME(3)  DEFAULT NULL COMMENT '接收端ACK时间',
     `push_time`          DATETIME(3)  DEFAULT NULL COMMENT '推送时间',
     `next_retry_time`    DATETIME(3)  DEFAULT NULL COMMENT '下次重试时间',
     `expire_time`        DATETIME(3)  DEFAULT NULL COMMENT '过期时间',

     `last_error_code`    VARCHAR(64)  DEFAULT NULL COMMENT '最后一次错误码',
     `last_error_message`     VARCHAR(500) DEFAULT NULL COMMENT '最后一次错误信息',

     `creator` varchar(64) DEFAULT '' COMMENT '创建者',
     `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
     `updater` varchar(64) DEFAULT '' COMMENT '更新者',
     `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
     `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
     `deleted_time`      DATETIME(3)  DEFAULT NULL COMMENT '删除时间',
     `deleter`        VARCHAR(64)  DEFAULT NULL COMMENT '删除人',
     `version`         INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',

     PRIMARY KEY (`id`),
     UNIQUE KEY `uk_message_receiver_device` (`message_id`, `receiver_id`, `device_id`),
     KEY `idx_receiver_status_time` (`receiver_id`, `deliver_status`, `create_time`),
     KEY `idx_group_message` (`group_id`, `message_id`),
     KEY `idx_conversation_sequence` (`conversation_key`, `create_time`),
     KEY `idx_retry_time` (`receiver_id`, `next_retry_time`),
     KEY `idx_gateway_conn` (`gateway_id`, `conn_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='IM消息投递回执表';

CREATE TABLE `im_message_read` (
    `id`                 BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',

    `conversation_type`  TINYINT      NOT NULL COMMENT '会话类型：1单聊，2群聊，3系统会话，4客服会话',
    `conversation_key`   VARCHAR(128) NOT NULL COMMENT '会话唯一键',

    `user_id`           BIGINT       NOT NULL COMMENT '读消息的用户ID',
    `last_read_sequence`      BIGINT       NOT NULL DEFAULT 0 COMMENT '已读到的最大消息序号',
    `last_read_message_id` VARCHAR(64) DEFAULT NULL COMMENT '已读到的最后一条消息ID',
    `last_read_time`     DATETIME(3)  DEFAULT NULL COMMENT '最后已读时间',

    `last_read_device_id` VARCHAR(128) DEFAULT NULL COMMENT '最后一次已读设备ID',
    `sync_time`          DATETIME(3)  DEFAULT NULL COMMENT '同步时间',
    `read_all_flag`      TINYINT      NOT NULL DEFAULT 0 COMMENT '是否已读到底：0否，1是',

    `creator` varchar(64) DEFAULT '' COMMENT '创建者',
    `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updater` varchar(64) DEFAULT '' COMMENT '更新者',
    `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
    `deleted_time`      DATETIME(3)  DEFAULT NULL COMMENT '删除时间',
    `deleter`        VARCHAR(64)  DEFAULT NULL COMMENT '删除人',
    `version`         INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',

    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_conversation_user` (`conversation_key`, `user_id`),
    KEY `idx_user_time` (`user_id`, `update_time`),
    KEY `idx_conversation_sequence` (`conversation_key`, `last_read_sequence`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='IM已读回执表';


DROP TABLE IF EXISTS `im_message_cs`;
CREATE TABLE `im_message_cs` (
  `id`                 BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',

  `message_id`         VARCHAR(64)  NOT NULL COMMENT '消息ID，全局唯一',
  `client_message_id`      VARCHAR(64)  DEFAULT NULL COMMENT '客户端消息ID，用于幂等去重',

  `conversation_type`  TINYINT      NOT NULL DEFAULT 4 COMMENT '会话类型：4客服会话',
  `conversation_key`   VARCHAR(128) NOT NULL COMMENT '会话唯一键',
  `session_id`         BIGINT       NOT NULL COMMENT '客服会话ID（关联im_cs_session.id）',

  `user_id`            BIGINT       NOT NULL COMMENT '用户ID',
  `staff_id`           BIGINT       NOT NULL COMMENT '客服ID（关联im_cs_staff.id）',

  `sender_id`          BIGINT       NOT NULL COMMENT '发送方ID',
  `sender_role`        TINYINT      NOT NULL COMMENT '发送方角色：1用户，2客服，3系统',
  `receiver_id`        BIGINT       DEFAULT NULL COMMENT '接收方ID（系统消息可为空）',
  `receiver_role`      TINYINT      DEFAULT NULL COMMENT '接收方角色：1用户，2客服',

  `message_sequence`            BIGINT       NOT NULL DEFAULT 0 COMMENT '会话内消息序号，单调递增',
  `message_type`           TINYINT      NOT NULL COMMENT '消息类型：文本、图片、语音、文件、系统等',
  `content_preview`    VARCHAR(500) DEFAULT NULL COMMENT '消息摘要',
  `message_body`           JSON         DEFAULT NULL COMMENT '消息正文(JSON)',
  `message_extension`            JSON         DEFAULT NULL COMMENT '消息扩展(JSON)',

  `message_status`     TINYINT      NOT NULL DEFAULT 1 COMMENT '消息状态：1正常，2已撤回，3已删除，4已过期，5发送失败',
  `recalled_time`      DATETIME(3)  DEFAULT NULL COMMENT '撤回时间',
  `expire_time`        DATETIME(3)  DEFAULT NULL COMMENT '过期时间',

  `business_type`           VARCHAR(64)  DEFAULT NULL COMMENT '业务类型，如客服、机器人、质检',
  `business_id`             VARCHAR(64)  DEFAULT NULL COMMENT '业务ID，便于关联外部系统',

  `creator`            VARCHAR(64)  DEFAULT '' COMMENT '创建者',
  `create_time`        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater`            VARCHAR(64)  DEFAULT '' COMMENT '更新者',
  `update_time`        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted`            BIT(1)       NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `deleted_time`       DATETIME(3)  DEFAULT NULL COMMENT '删除时间',
  `deleter`            VARCHAR(64)  DEFAULT NULL COMMENT '删除人',
  `version`            INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',

  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_message_id` (`message_id`),
  UNIQUE KEY `uk_client_message` (`sender_id`, `client_message_id`),
  UNIQUE KEY `uk_customer_service_session_sequence` (`session_id`, `message_sequence`),
  KEY `idx_session_time` (`session_id`, `create_time`),
  KEY `idx_user_time` (`user_id`, `create_time`),
  KEY `idx_staff_time` (`staff_id`, `create_time`),
  KEY `idx_conversation_sequence` (`conversation_key`, `message_sequence`),
  KEY `idx_business` (`business_type`, `business_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='IM客服消息表（用户-客服对话）';

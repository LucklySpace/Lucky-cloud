DROP TABLE IF EXISTS `im_cs_staff`;
CREATE TABLE `im_cs_staff`
(
    `id`                    BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键ID',

    `customer_service_id`                 VARCHAR(32) NOT NULL COMMENT '客服ID（业务唯一，如CS10001）',
    `user_id`               BIGINT               DEFAULT NULL COMMENT '关联用户ID（可为空，支持机器人）',

    `customer_service_name`               VARCHAR(64) NOT NULL COMMENT '客服名称',
    `job_number`                VARCHAR(32) NOT NULL COMMENT '工号',
    `account`               VARCHAR(64) NOT NULL COMMENT '客服账号（登录账号）',

    `customer_service_type`               TINYINT     NOT NULL COMMENT '客服类型（1在线客服 2技术支持 3投诉处理）',

    `service_scope`         VARCHAR(255)         DEFAULT NULL COMMENT '服务领域（多个逗号分隔，如：支付,登录,订单）',

    `max_service_count`     INT                  DEFAULT 50 COMMENT '最大同时服务人数',
    `current_service_count` INT                  DEFAULT 0 COMMENT '当前服务人数',

    `total_service_count`   BIGINT               DEFAULT 0 COMMENT '累计服务客户数',

    `avg_score`             DECIMAL(3, 2)        DEFAULT 5.00 COMMENT '平均评分（0-5）',
    `score_count`           INT                  DEFAULT 0 COMMENT '评分次数',

    `status`                TINYINT              DEFAULT 1 COMMENT '状态（0离职 1在职 2禁用）',
    `online_status`         TINYINT              DEFAULT 0 COMMENT '在线状态（0离线 1在线 2忙碌）',

    `last_online_time`      DATETIME             DEFAULT NULL COMMENT '最后上线时间',

    `promotion_link`        VARCHAR(255)         DEFAULT NULL COMMENT '推广链接',
    `promotion_channel`     VARCHAR(64)          DEFAULT NULL COMMENT '推广渠道',

    `priority`              INT                  DEFAULT 0 COMMENT '分配优先级',

    `remark`                VARCHAR(255)         DEFAULT NULL COMMENT '备注',

    `creator`      varchar(64)       DEFAULT '' COMMENT '创建者',
    `create_time`  datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updater`      varchar(64)       DEFAULT '' COMMENT '更新者',
    `update_time`  datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`      bit(1)   NOT NULL DEFAULT b'0' COMMENT '是否删除',
    `deleted_time` DATETIME(3)  DEFAULT NULL COMMENT '删除时间',
    `deleter`      VARCHAR(64)       DEFAULT NULL COMMENT '删除人',
    `version`      INT      NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',

    UNIQUE KEY `uk_customer_service_id` (`customer_service_id`),
    UNIQUE KEY `uk_job_number` (`job_number`),
    KEY                     `idx_account` (`account`),
    KEY                     `idx_status` (`status`),
    KEY                     `idx_online_status` (`online_status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='客服主表';

DROP TABLE IF EXISTS `im_cs_staff_ext`;
CREATE TABLE `im_cs_staff_ext`
(
    `id` BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键ID',

    `customer_service_id` VARCHAR(32) NOT NULL COMMENT '客服ID',

    `skill_tags`        VARCHAR(255)  DEFAULT NULL COMMENT '技能标签（如：退款,风控,技术）',
    `language`          VARCHAR(64)   DEFAULT NULL COMMENT '语言（中文,英文等）',

    `response_speed`    INT           DEFAULT 0 COMMENT '平均响应秒数',
    `satisfaction_rate` DECIMAL(5, 2) DEFAULT 100.00 COMMENT '满意率',

    `auto_assign`       TINYINT       DEFAULT 1 COMMENT '是否参与自动分配（1是 0否）',

    `creator`      varchar(64)       DEFAULT '' COMMENT '创建者',
    `create_time`  datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updater`      varchar(64)       DEFAULT '' COMMENT '更新者',
    `update_time`  datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`      bit(1)   NOT NULL DEFAULT b'0' COMMENT '是否删除',
    `deleted_time` DATETIME(3)  DEFAULT NULL COMMENT '删除时间',
    `deleter`      VARCHAR(64)       DEFAULT NULL COMMENT '删除人',
    `version`      INT      NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',

    UNIQUE KEY `uk_customer_service_id` (`customer_service_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='客服扩展信息';

DROP TABLE IF EXISTS `im_cs_session`;
CREATE TABLE `im_cs_session`
(
    `id` BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键ID',

    `session_id`  VARCHAR(64) NOT NULL COMMENT '会话ID',

    `customer_service_id`       VARCHAR(32) NOT NULL COMMENT '客服ID',
    `user_id`     BIGINT      NOT NULL COMMENT '用户ID',

    `status`      TINYINT  DEFAULT 1 COMMENT '状态（1进行中 2已结束）',

    `start_time` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '开始时间',
    `end_time` DATETIME DEFAULT NULL COMMENT '结束时间',

    `creator`      varchar(64)       DEFAULT '' COMMENT '创建者',
    `create_time`  datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updater`      varchar(64)       DEFAULT '' COMMENT '更新者',
    `update_time`  datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`      bit(1)   NOT NULL DEFAULT b'0' COMMENT '是否删除',
    `deleted_time` DATETIME(3)  DEFAULT NULL COMMENT '删除时间',
    `deleter`      VARCHAR(64)       DEFAULT NULL COMMENT '删除人',
    `version`      INT      NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',

    UNIQUE KEY `uk_session` (`session_id`),
    KEY           `idx_customer_service` (`customer_service_id`),
    KEY            `idx_user` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='客服会话表';


DROP TABLE IF EXISTS `im_cs_score`;
CREATE TABLE `im_cs_score`
(
    `id` BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键ID',

    `customer_service_id` VARCHAR(32) NOT NULL COMMENT '客服ID',
    `user_id` BIGINT      NOT NULL COMMENT '用户ID',
    `session_id` VARCHAR(64) COMMENT '会话ID',

    `score`       INT         NOT NULL COMMENT '评分（1-5）',
    `content`     VARCHAR(255) DEFAULT NULL COMMENT '评价内容',

    `creator`      varchar(64)       DEFAULT '' COMMENT '创建者',
    `create_time`  datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updater`      varchar(64)       DEFAULT '' COMMENT '更新者',
    `update_time`  datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`      bit(1)   NOT NULL DEFAULT b'0' COMMENT '是否删除',
    `deleted_time` DATETIME(3)  DEFAULT NULL COMMENT '删除时间',
    `deleter`      VARCHAR(64)       DEFAULT NULL COMMENT '删除人',
    `version`      INT      NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',

    KEY           `idx_customer_service` (`customer_service_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='客服评分表';
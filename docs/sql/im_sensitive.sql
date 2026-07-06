DROP TABLE IF EXISTS `im_sensitive_word`;
CREATE TABLE `im_sensitive_word`
(
    `id`           BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键ID',

    `word`         VARCHAR(128) NOT NULL COMMENT '敏感词内容',
    `type_id`      BIGINT       NOT NULL COMMENT '类型ID',

    `match_type`   TINYINT               DEFAULT 1 COMMENT '匹配方式（1精确 2包含 3正则）',
    `replace_word` VARCHAR(128)          DEFAULT NULL COMMENT '替换词（如***）',

    `status`       TINYINT               DEFAULT 1 COMMENT '状态（0禁用 1启用）',
    `hit_count`    BIGINT                DEFAULT 0 COMMENT '命中次数（统计用）',

    `creator`      VARCHAR(64)           DEFAULT '' COMMENT '创建者',
    `create_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updater`      VARCHAR(64)           DEFAULT '' COMMENT '更新者',
    `update_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`      BIT(1)       NOT NULL DEFAULT b'0' COMMENT '是否删除',
    `deleted_time` DATETIME(3) DEFAULT NULL COMMENT '删除时间',
    `deleter`      VARCHAR(64)           DEFAULT NULL COMMENT '删除人',
    `version`      INT          NOT NULL DEFAULT 0 COMMENT '乐观锁',

    UNIQUE KEY `uk_word` (`word`),
    KEY            `idx_type` (`type_id`),
    KEY            `idx_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='敏感词主表';


DROP TABLE IF EXISTS `im_sensitive_word_type`;
CREATE TABLE `im_sensitive_word_type`
(
    `id`          BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键ID',

    `type_code`   VARCHAR(32) NOT NULL COMMENT '类型编码（如：AD, PORN, POLITICS）',
    `type_name`   VARCHAR(64) NOT NULL COMMENT '类型名称',

    `action_type` TINYINT     NOT NULL COMMENT '处理策略（1替换 2拦截 3审核）',

    `level`       INT                  DEFAULT 1 COMMENT '风险等级（1低 2中 3高）',

    `description` VARCHAR(255)         DEFAULT NULL COMMENT '描述',

    `status`      TINYINT              DEFAULT 1 COMMENT '状态（0禁用 1启用）',


    `create_time` DATETIME             DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME             DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',

    UNIQUE KEY `uk_code` (`type_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='敏感词类型表';
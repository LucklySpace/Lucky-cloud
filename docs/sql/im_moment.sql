

DROP TABLE IF EXISTS `im_moment`;
DROP TABLE IF EXISTS `im_moment_media`;
DROP TABLE IF EXISTS `im_moment_like`;
DROP TABLE IF EXISTS `im_moment_comment`;
DROP TABLE IF EXISTS `im_moment_visibility_user`;
DROP TABLE IF EXISTS `im_moment_audit_log`;

-- 朋友圈动态
CREATE TABLE `im_moment` (
    `id` bigint NOT NULL AUTO_INCREMENT COMMENT 'id',
    `user_id` varchar(64) NOT NULL COMMENT '发布人 UID',
    `moment_content` varchar(2000) DEFAULT NULL COMMENT '文本内容（已过滤）',
    `moment_visibility` tinyint NOT NULL COMMENT '可见范围：1公开 2仅自己 3白名单 4黑名单',
    `moment_status` tinyint NOT NULL DEFAULT 1 COMMENT '状态：1启用 0下架',
    `location_name` varchar(255) DEFAULT NULL COMMENT '位置（可选）',

    `creator` varchar(64) DEFAULT '' COMMENT '创建者',
    `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updater` varchar(64) DEFAULT '' COMMENT '更新者',
    `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
    `deleted_time` DATETIME(3) DEFAULT NULL COMMENT '删除时间',
    `deleter` VARCHAR(64) DEFAULT NULL COMMENT '删除人',
    `version` INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',

    PRIMARY KEY (`id`),
    KEY `idx_im_moment_create_time` (`create_time`),
    KEY `idx_im_moment_id` (`user_id`),
    KEY `idx_im_moment_status_visibility` (`moment_status`, `moment_visibility`)
    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='朋友圈动态表';

-- 朋友圈动态媒体（图片/视频）
CREATE TABLE `im_moment_media` (
    `id` bigint NOT NULL AUTO_INCREMENT COMMENT '媒体编号',
    `moment_id` bigint NOT NULL COMMENT 'id',
    `media_type` tinyint NOT NULL COMMENT '媒体类型：1图片 2视频',
    `media_url` varchar(1024) NOT NULL COMMENT '媒体地址',
    `media_sort` int NOT NULL DEFAULT 0 COMMENT '排序',

    `creator` varchar(64) DEFAULT '' COMMENT '创建者',
    `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updater` varchar(64) DEFAULT '' COMMENT '更新者',
    `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
    `deleted_time` DATETIME(3) DEFAULT NULL COMMENT '删除时间',
    `deleter` VARCHAR(64) DEFAULT NULL COMMENT '删除人',
    `version` INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',

    PRIMARY KEY (`id`),
    KEY `idx_im_moment_media_moment_sort` (`moment_id`, `media_sort`),
    KEY `idx_im_moment_media_moment` (`moment_id`)
    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='朋友圈动态媒体表';

-- 朋友圈动态点赞
CREATE TABLE `im_moment_like` (
    `id` bigint NOT NULL AUTO_INCREMENT COMMENT '点赞编号',
    `moment_id` bigint NOT NULL COMMENT 'id',
    `user_id` varchar(64) NOT NULL COMMENT '点赞人 UID',

    `creator` varchar(64) DEFAULT '' COMMENT '创建者',
    `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updater` varchar(64) DEFAULT '' COMMENT '更新者',
    `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
    `deleted_time` DATETIME(3) DEFAULT NULL COMMENT '删除时间',
    `deleter` VARCHAR(64) DEFAULT NULL COMMENT '删除人',
    `version` INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',

    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_im_moment_like_moment_id` (`moment_id`, `user_id`),
    KEY `idx_im_moment_like_moment` (`moment_id`),
    KEY `idx_im_moment_like_id` (`user_id`)
    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='朋友圈动态点赞表';

-- 朋友圈动态评论
CREATE TABLE `im_moment_comment` (
    `id` bigint NOT NULL AUTO_INCREMENT COMMENT '评论编号',
    `moment_id` bigint NOT NULL COMMENT 'id',
    `user_id` varchar(64) NOT NULL COMMENT '评论人 UID',
    `reply_to_id` varchar(64) DEFAULT NULL COMMENT '回复目标 UID（可选）',
    `parent_comment_id` bigint DEFAULT NULL COMMENT '父评论编号（可选）',
    `comment_content` varchar(1000) NOT NULL COMMENT '评论内容（已过滤）',
    `comment_status` tinyint NOT NULL DEFAULT 1 COMMENT '状态：1启用 0下架',

    `creator` varchar(64) DEFAULT '' COMMENT '创建者',
    `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updater` varchar(64) DEFAULT '' COMMENT '更新者',
    `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
    `deleted_time` DATETIME(3) DEFAULT NULL COMMENT '删除时间',
    `deleter` VARCHAR(64) DEFAULT NULL COMMENT '删除人',
    `version` INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',

    PRIMARY KEY (`id`),
    KEY `idx_im_moment_comment_moment_id` (`moment_id`, `id`),
    KEY `idx_im_moment_comment_id` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='朋友圈动态评论表';

-- 朋友圈动态可见范围用户（白/黑名单）
CREATE TABLE `im_moment_visibility_user` (
    `id` bigint NOT NULL AUTO_INCREMENT COMMENT '编号',
    `moment_id` bigint NOT NULL COMMENT 'id',
    `user_id` varchar(64) NOT NULL COMMENT '用户 UID',
    `list_type` tinyint NOT NULL COMMENT '列表类型：1白名单 2黑名单',

    `creator` varchar(64) DEFAULT '' COMMENT '创建者',
    `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updater` varchar(64) DEFAULT '' COMMENT '更新者',
    `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
    `deleted_time` DATETIME(3) DEFAULT NULL COMMENT '删除时间',
    `deleter` VARCHAR(64) DEFAULT NULL COMMENT '删除人',
    `version` INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',

    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_im_moment_visibility_moment_id_type` (`moment_id`, `user_id`, `list_type`),
    KEY `idx_im_moment_visibility_moment_type` (`moment_id`, `list_type`)
    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='朋友圈动态可见范围用户表';

-- 朋友圈后台审计日志
CREATE TABLE `im_moment_audit_log` (
    `id` bigint NOT NULL AUTO_INCREMENT COMMENT '日志ID',
    `moment_id` bigint NOT NULL COMMENT '动态ID',
    `action_type` tinyint NOT NULL COMMENT '动作类型：1审核通过 2审核驳回 3内容撤回 4内容删除',
    `before_status` tinyint DEFAULT NULL COMMENT '操作前状态',
    `after_status` tinyint DEFAULT NULL COMMENT '操作后状态',
    `operator_id` bigint NOT NULL COMMENT '操作人ID',
    `reason` varchar(500) DEFAULT NULL COMMENT '原因',

    `creator` varchar(64) DEFAULT '' COMMENT '创建者',
    `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updater` varchar(64) DEFAULT '' COMMENT '更新者',
    `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
    `deleted_time` DATETIME(3) DEFAULT NULL COMMENT '删除时间',
    `deleter` VARCHAR(64) DEFAULT NULL COMMENT '删除人',
    `version` INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',

    PRIMARY KEY (`id`),
    KEY `idx_im_moment_audit_log_moment` (`moment_id`, `id`),
    KEY `idx_im_moment_audit_log_operator` (`operator_id`, `id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='朋友圈后台审计日志表';

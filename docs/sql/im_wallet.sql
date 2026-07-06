DROP TABLE IF EXISTS `im_wallet`;
CREATE TABLE `im_wallet` (
  `id`                BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键ID',
 
  `user_id`          BIGINT        NOT NULL COMMENT '用户ID',

  `balance`          BIGINT  NOT NULL DEFAULT 0 COMMENT '可用余额（分）',
  `freeze_amount`     BIGINT  NOT NULL DEFAULT 0 COMMENT '冻结金额（分）',

  `total_income`      BIGINT  NOT NULL DEFAULT 0 COMMENT '累计收入（分）',
  `total_expense`     BIGINT  NOT NULL DEFAULT 0 COMMENT '累计支出（分）',

  `status`            TINYINT       NOT NULL DEFAULT 1 COMMENT '状态：1正常，2冻结，3注销',

  `version`           INT           NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',

  `extension_json`          JSON          DEFAULT NULL COMMENT '扩展信息（预留）',

  `creator` varchar(64) DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `deleted_time` DATETIME(3) DEFAULT NULL COMMENT '删除时间',
  `deleter` VARCHAR(64) DEFAULT NULL COMMENT '删除人',

  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_wallet` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户钱包账户表';


DROP TABLE IF EXISTS `im_wallet_flow`;
CREATE TABLE `im_wallet_flow` (
  `id`              BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键ID',
 
  `flow_id`         VARCHAR(64)   NOT NULL COMMENT '流水ID（全局唯一）',
  `user_id`        BIGINT        NOT NULL COMMENT '用户ID',

  `business_type`        TINYINT       NOT NULL COMMENT '业务类型：1充值，2转账，3红包支出，4红包收入，5退款等',
  `business_id`          VARCHAR(64)   NOT NULL COMMENT '业务ID（红包ID/订单ID等）',

  `change_type`     TINYINT       NOT NULL COMMENT '变动类型：1增加，2减少',

  `amount`          BIGINT  NOT NULL COMMENT '变动金额（分）',
  `balance_before`  BIGINT  NOT NULL COMMENT '变动前余额',
  `balance_after`   BIGINT  NOT NULL COMMENT '变动后余额',

  `remark`          VARCHAR(255)  DEFAULT NULL COMMENT '备注',

  `creator` varchar(64) DEFAULT '' COMMENT '创建者',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` varchar(64) DEFAULT '' COMMENT '更新者',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` bit(1) NOT NULL DEFAULT b'0' COMMENT '是否删除',
  `deleted_time` DATETIME(3) DEFAULT NULL COMMENT '删除时间',
  `deleter` VARCHAR(64) DEFAULT NULL COMMENT '删除人',
  `version` INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',

  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_flow_id` (`flow_id`),
  KEY `idx_user_time` (`user_id`, `create_time`),
  KEY `idx_business` (`business_type`, `business_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='钱包资金流水表';
DROP TABLE IF EXISTS `im_ai_agent`;
DROP TABLE IF EXISTS `im_ai_agent_tool`;
DROP TABLE IF EXISTS `im_ai_agent_route`;
DROP TABLE IF EXISTS `im_ai_agent_prompt`;
DROP TABLE IF EXISTS `im_ai_agent_version`;
DROP TABLE IF EXISTS `im_ai_run_instance`;
DROP TABLE IF EXISTS `im_ai_event_store`;
DROP TABLE IF EXISTS `im_ai_context_snapshot`;
DROP TABLE IF EXISTS `im_ai_plugin`;

CREATE TABLE `im_ai_agent` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
  `agent_code` VARCHAR(64) NOT NULL COMMENT '智能体编码',
  `agent_name` VARCHAR(128) NOT NULL COMMENT '智能体名称',
  `description` VARCHAR(512) DEFAULT NULL COMMENT '智能体描述',
  `agent_type` VARCHAR(32) NOT NULL COMMENT '智能体类型（single、react、workflow、planner）',
  `status` TINYINT NOT NULL DEFAULT 1 COMMENT '状态：1启用，0禁用',
  `current_version` VARCHAR(32) DEFAULT NULL COMMENT '当前发布版本',
  `memory_enabled` TINYINT NOT NULL DEFAULT 1 COMMENT '是否启用记忆',
  `tool_enabled` TINYINT NOT NULL DEFAULT 1 COMMENT '是否启用工具',
  `workflow_enabled` TINYINT NOT NULL DEFAULT 1 COMMENT '是否启用工作流',
  `creator` VARCHAR(64) DEFAULT NULL COMMENT '创建者',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` VARCHAR(64) DEFAULT NULL COMMENT '更新者',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '是否删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_agent_code` (`agent_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='智能体主表';

CREATE TABLE `im_ai_agent_tool` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
  `agent_code` VARCHAR(64) NOT NULL COMMENT '智能体编码',
  `tool_name` VARCHAR(64) NOT NULL COMMENT '工具名称',
  `tool_alias` VARCHAR(64) DEFAULT NULL COMMENT '工具别名',
  `sort_order` INT NOT NULL DEFAULT 0 COMMENT '排序值',
  `enabled` TINYINT NOT NULL DEFAULT 1 COMMENT '是否启用',
  `config_json` JSON DEFAULT NULL COMMENT '工具配置JSON',
  `creator` VARCHAR(64) DEFAULT NULL COMMENT '创建者',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` VARCHAR(64) DEFAULT NULL COMMENT '更新者',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '是否删除',
  PRIMARY KEY (`id`),
  KEY `idx_agent_tool` (`agent_code`, `tool_name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='智能体工具配置表';

CREATE TABLE `im_ai_agent_route` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
  `route_code` VARCHAR(64) NOT NULL COMMENT '路由编码',
  `route_name` VARCHAR(128) NOT NULL COMMENT '路由名称',
  `match_expr` VARCHAR(512) NOT NULL COMMENT '匹配表达式，如 intent == order',
  `agent_code` VARCHAR(64) NOT NULL COMMENT '目标智能体编码',
  `priority` INT NOT NULL DEFAULT 0 COMMENT '优先级，值越大越优先',
  `enabled` TINYINT NOT NULL DEFAULT 1 COMMENT '是否启用',
  `creator` VARCHAR(64) DEFAULT NULL COMMENT '创建者',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` VARCHAR(64) DEFAULT NULL COMMENT '更新者',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '是否删除',
  PRIMARY KEY (`id`),
  KEY `idx_route` (`route_code`, `priority`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='智能体路由规则表';

CREATE TABLE `im_ai_agent_prompt` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
  `agent_code` VARCHAR(64) NOT NULL COMMENT '智能体编码',
  `prompt_type` VARCHAR(32) NOT NULL COMMENT '提示词类型（system、role、scene、guardrail）',
  `prompt_name` VARCHAR(128) NOT NULL COMMENT '提示词名称',
  `content` TEXT NOT NULL COMMENT '提示词内容',
  `version` VARCHAR(32) NOT NULL COMMENT '提示词版本',
  `enabled` TINYINT NOT NULL DEFAULT 1 COMMENT '是否启用',
  `creator` VARCHAR(64) DEFAULT NULL COMMENT '创建者',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` VARCHAR(64) DEFAULT NULL COMMENT '更新者',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '是否删除',
  PRIMARY KEY (`id`),
  KEY `idx_agent_type` (`agent_code`, `prompt_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='智能体提示词表';

CREATE TABLE `im_ai_agent_version` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
  `agent_code` VARCHAR(64) NOT NULL COMMENT '智能体编码',
  `version` VARCHAR(32) NOT NULL COMMENT '版本号',
  `version_name` VARCHAR(128) DEFAULT NULL COMMENT '版本名称',
  `publish_status` TINYINT NOT NULL DEFAULT 0 COMMENT '发布状态：0草稿，1已发布，2已下线',
  `snapshot_json` JSON NOT NULL COMMENT '智能体快照JSON',
  `creator` VARCHAR(64) DEFAULT NULL COMMENT '创建者',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater` VARCHAR(64) DEFAULT NULL COMMENT '更新者',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '是否删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_agent_version` (`agent_code`, `version`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='智能体版本表';

CREATE TABLE `im_ai_run_instance` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
  `run_id` VARCHAR(64) NOT NULL COMMENT '运行实例ID',
  `workflow_code` VARCHAR(64) DEFAULT NULL COMMENT '工作流编码',
  `agent_code` VARCHAR(64) DEFAULT NULL COMMENT '智能体编码',
  `session_id` VARCHAR(64) DEFAULT NULL COMMENT '会话ID',
  `user_id` VARCHAR(64) DEFAULT NULL COMMENT '用户ID',
  `status` VARCHAR(32) NOT NULL COMMENT '运行状态：created、running、suspended、resumed、terminated、archived、failed',
  `input_json` JSON DEFAULT NULL COMMENT '输入参数JSON',
  `output_json` JSON DEFAULT NULL COMMENT '输出结果JSON',
  `error_json` JSON DEFAULT NULL COMMENT '错误信息JSON',
  `start_time` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '开始时间',
  `end_time` DATETIME DEFAULT NULL COMMENT '结束时间',
  `creator` VARCHAR(64) DEFAULT NULL COMMENT '创建者',
  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '是否删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_run_id` (`run_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='运行实例表';

CREATE TABLE `im_ai_event_store` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
  `event_id` VARCHAR(64) NOT NULL COMMENT '事件ID',
  `run_id` VARCHAR(64) NOT NULL COMMENT '运行实例ID',
  `event_type` VARCHAR(64) NOT NULL COMMENT '事件类型',
  `node_code` VARCHAR(64) DEFAULT NULL COMMENT '节点编码',
  `payload_json` JSON NOT NULL COMMENT '事件负载JSON',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_event_id` (`event_id`),
  KEY `idx_run_id` (`run_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='事件存储表';

CREATE TABLE `im_ai_context_snapshot` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
  `session_id` VARCHAR(64) NOT NULL COMMENT '会话ID',
  `run_id` VARCHAR(64) DEFAULT NULL COMMENT '运行实例ID',
  `snapshot_version` INT NOT NULL DEFAULT 1 COMMENT '快照版本号',
  `context_json` JSON NOT NULL COMMENT '上下文快照JSON',
  `creator` VARCHAR(64) DEFAULT NULL COMMENT '创建者',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_session_run` (`session_id`, `run_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='上下文快照表';

CREATE TABLE `im_ai_plugin` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
  `plugin_code` VARCHAR(64) NOT NULL COMMENT '插件编码',
  `plugin_name` VARCHAR(128) NOT NULL COMMENT '插件名称',
  `plugin_type` VARCHAR(32) NOT NULL COMMENT '插件类型（rag、http、database、ticket、emotion）',
  `schema_json` JSON NOT NULL COMMENT '插件参数结构JSON',
  `timeout_seconds` INT NOT NULL DEFAULT 5 COMMENT '超时时间（秒）',
  `retry_times` INT NOT NULL DEFAULT 0 COMMENT '重试次数',
  `fallback_policy` VARCHAR(64) DEFAULT NULL COMMENT '失败兜底策略',
  `enabled` TINYINT NOT NULL DEFAULT 1 COMMENT '是否启用',
  `creator` VARCHAR(64) DEFAULT NULL COMMENT '创建者',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted` TINYINT NOT NULL DEFAULT 0 COMMENT '是否删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_plugin_code` (`plugin_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='插件配置表';

-- 1) 工作流主表
CREATE TABLE im_ai_workflow_definition (
     id VARCHAR(128) NOT NULL COMMENT '工作流业务 ID',
     workflow_name VARCHAR(128) NOT NULL COMMENT '工作流名称',
     version VARCHAR(32) NOT NULL COMMENT '版本',
     metadata_json JSON NULL COMMENT '元数据 JSON',
     created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
     updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
     PRIMARY KEY (id),
     UNIQUE KEY uk_workflow_name (workflow_name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='AI 工作流定义主表';

-- 2) 工作流节点表
CREATE TABLE im_ai_workflow_node (
     id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
     node_id VARCHAR(128) NOT NULL COMMENT '节点 ID',
     node_type VARCHAR(64) NOT NULL COMMENT '节点类型',
     flow_id VARCHAR(128) NULL COMMENT '工作流业务 ID',
     agent_id BIGINT NULL COMMENT '绑定的 Agent 主键 ID，当 nodeType=agent 时生效',
     relevance_id VARCHAR(128) NULL COMMENT '关联子流程id 当 nodeType=subgraph 时生效',
     label VARCHAR(255) NULL COMMENT '节点标签',
     skill VARCHAR(128) NULL COMMENT '节点技能',
     x DOUBLE NULL COMMENT '节点 X 坐标',
     y DOUBLE NULL COMMENT '节点 Y 坐标',
     node_index INT NOT NULL DEFAULT 0 COMMENT '节点顺序',
     data_json JSON NULL COMMENT '节点扩展数据 JSON',
     created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
     updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
     PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='AI 工作流节点表';

-- 历史库升级：若已存在 im_ai_workflow_node 但缺少 agent_id 字段，可执行以下语句
ALTER TABLE im_ai_workflow_node
    ADD COLUMN IF NOT EXISTS agent_id BIGINT NULL COMMENT '绑定的 Agent 主键 ID，当 nodeType=agent 时生效' AFTER flow_id;

-- 3) 工作流边表
CREATE TABLE im_ai_workflow_edge (
   id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
   flow_id VARCHAR(128) NULL COMMENT '工作流业务 ID',
   edge_id VARCHAR(128) NOT NULL COMMENT '边 ID',
   from_node VARCHAR(128) NOT NULL COMMENT '起始节点',
   to_node VARCHAR(128) NOT NULL COMMENT '目标节点',
   label VARCHAR(255) NULL COMMENT '边标签',
   condition_expr VARCHAR(255) NULL COMMENT '条件表达式',
   edge_type VARCHAR(64) NOT NULL DEFAULT 'normal' COMMENT '边类型',
   edge_index INT NOT NULL DEFAULT 0 COMMENT '边顺序',
   data_json JSON NULL COMMENT '边扩展数据 JSON',
   created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
   updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
   PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='AI 工作流边表';

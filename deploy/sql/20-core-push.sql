-- ============================================================
-- Lucky Cloud · 业务 · 离线推送域（设备 / 任务 / 投递 / 模板 / 偏好）
-- 目标库：im-core（docker initdb 默认库 POSTGRES_DB，无需切库）
-- 列注释：业务含义[：码值][（单位…）]；默认值/必填见 DDL。
-- 建表用 IF NOT EXISTS，随 initdb 主序列在 im-core 库执行。
-- ============================================================

CREATE TABLE IF NOT EXISTS im_push_device (
    id BIGSERIAL PRIMARY KEY,
    user_id VARCHAR(64) NOT NULL,
    device_id VARCHAR(128) NOT NULL,
    platform VARCHAR(32) NOT NULL,
    channel VARCHAR(32) NOT NULL,
    token TEXT NOT NULL,
    token_hash VARCHAR(64) NOT NULL,
    app_code VARCHAR(64) NOT NULL DEFAULT 'default',
    package_name VARCHAR(128),
    device_name VARCHAR(128),
    device_model VARCHAR(128),
    os_version VARCHAR(64),
    app_version VARCHAR(64),
    language VARCHAR(32),
    timezone VARCHAR(64),
    notification_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    status SMALLINT NOT NULL DEFAULT 1,
    metadata TEXT,
    last_register_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    last_active_time TIMESTAMP,
    invalid_time TIMESTAMP,
    invalid_reason VARCHAR(256),
    create_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted BOOLEAN NOT NULL DEFAULT FALSE
);

COMMENT ON TABLE im_push_device IS '离线推送设备 Token';
COMMENT ON COLUMN im_push_device.token IS '推送 Token，加密存储；token_hash 用于查询与去重';
COMMENT ON COLUMN im_push_device.app_code IS '应用编码，用于多 App/多包名隔离';
COMMENT ON COLUMN im_push_device.status IS '状态：1 启用，0 禁用，-1 失效';

CREATE UNIQUE INDEX IF NOT EXISTS uk_push_device_user_app_device_channel
    ON im_push_device (user_id, app_code, device_id, channel)
    WHERE deleted = FALSE;
CREATE INDEX IF NOT EXISTS idx_push_device_user_status ON im_push_device (user_id, status) WHERE deleted = FALSE;
CREATE INDEX IF NOT EXISTS idx_push_device_token_hash ON im_push_device (token_hash) WHERE deleted = FALSE;
CREATE INDEX IF NOT EXISTS idx_push_device_channel_status ON im_push_device (channel, status) WHERE deleted = FALSE;

CREATE TABLE IF NOT EXISTS im_push_task (
    id BIGSERIAL PRIMARY KEY,
    task_id VARCHAR(64) NOT NULL,
    message_id VARCHAR(128),
    envelope_code INTEGER,
    category VARCHAR(32) NOT NULL,
    priority VARCHAR(16) NOT NULL,
    sender_id VARCHAR(64),
    receiver_id VARCHAR(64) NOT NULL,
    session_id VARCHAR(128),
    title VARCHAR(128),
    body VARCHAR(512),
    badge INTEGER,
    silent BOOLEAN NOT NULL DEFAULT FALSE,
    collapse_key VARCHAR(128),
    ttl_seconds INTEGER NOT NULL DEFAULT 86400,
    data_json TEXT,
    status VARCHAR(32) NOT NULL,
    attempt_count INTEGER NOT NULL DEFAULT 0,
    next_retry_time TIMESTAMP,
    sent_time TIMESTAMP,
    fail_reason VARCHAR(512),
    create_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted BOOLEAN NOT NULL DEFAULT FALSE
);

COMMENT ON TABLE im_push_task IS '离线推送任务';

CREATE UNIQUE INDEX IF NOT EXISTS uk_push_task_task_id ON im_push_task (task_id) WHERE deleted = FALSE;
CREATE INDEX IF NOT EXISTS idx_push_task_receiver_status ON im_push_task (receiver_id, status, create_time DESC) WHERE deleted = FALSE;
CREATE INDEX IF NOT EXISTS idx_push_task_message ON im_push_task (message_id) WHERE deleted = FALSE;
CREATE INDEX IF NOT EXISTS idx_push_task_retry ON im_push_task (status, next_retry_time) WHERE deleted = FALSE;
CREATE INDEX IF NOT EXISTS idx_push_task_dispatch_lease ON im_push_task (status, update_time) WHERE deleted = FALSE;

CREATE TABLE IF NOT EXISTS im_push_attempt (
    id BIGSERIAL PRIMARY KEY,
    task_id VARCHAR(64) NOT NULL,
    device_id BIGINT NOT NULL,
    user_id VARCHAR(64) NOT NULL,
    channel VARCHAR(32) NOT NULL,
    provider_message_id VARCHAR(128),
    status VARCHAR(32) NOT NULL,
    error_code VARCHAR(128),
    error_message VARCHAR(512),
    cost_ms BIGINT,
    create_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

COMMENT ON TABLE im_push_attempt IS '离线推送单设备投递记录';

CREATE INDEX IF NOT EXISTS idx_push_attempt_task ON im_push_attempt (task_id, create_time DESC);
CREATE INDEX IF NOT EXISTS idx_push_attempt_user ON im_push_attempt (user_id, create_time DESC);
CREATE INDEX IF NOT EXISTS idx_push_attempt_channel_status ON im_push_attempt (channel, status, create_time DESC);

CREATE TABLE IF NOT EXISTS im_push_template (
    id BIGSERIAL PRIMARY KEY,
    template_code VARCHAR(64) NOT NULL,
    channel VARCHAR(16) NOT NULL DEFAULT 'PUSH',
    category VARCHAR(32) NOT NULL,
    locale VARCHAR(32) NOT NULL,
    title_template VARCHAR(255) NOT NULL DEFAULT '',
    body_template VARCHAR(4000) NOT NULL,
    content_type VARCHAR(16) NOT NULL DEFAULT 'TEXT',
    variables VARCHAR(1024),
    preview_sensitive BOOLEAN NOT NULL DEFAULT FALSE,
    status SMALLINT NOT NULL DEFAULT 1,
    create_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted BOOLEAN NOT NULL DEFAULT FALSE
);

COMMENT ON TABLE im_push_template IS '通知文案模板（多渠道：PUSH/SMS/EMAIL/INBOX）';
COMMENT ON COLUMN im_push_template.channel IS '渠道：PUSH/SMS/EMAIL/INBOX';
COMMENT ON COLUMN im_push_template.title_template IS '标题/主题模板（EMAIL=主题、PUSH/INBOX=标题、SMS 忽略）';
COMMENT ON COLUMN im_push_template.content_type IS '正文类型：TEXT/HTML（EMAIL 用）';
COMMENT ON COLUMN im_push_template.variables IS '声明的占位符清单（JSON 数组，供后台校验/提示）';

CREATE UNIQUE INDEX IF NOT EXISTS uk_push_template_code_channel_locale
    ON im_push_template (template_code, channel, locale)
    WHERE deleted = FALSE;
CREATE INDEX IF NOT EXISTS idx_push_template_category_status ON im_push_template (category, status) WHERE deleted = FALSE;

CREATE TABLE IF NOT EXISTS im_push_preference (
    id BIGSERIAL PRIMARY KEY,
    user_id VARCHAR(64) NOT NULL,
    app_code VARCHAR(64) NOT NULL DEFAULT 'default',
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    show_preview BOOLEAN NOT NULL DEFAULT FALSE,
    quiet_start VARCHAR(8),
    quiet_end VARCHAR(8),
    timezone VARCHAR(64),
    muted_session_ids TEXT,
    create_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted BOOLEAN NOT NULL DEFAULT FALSE
);

COMMENT ON TABLE im_push_preference IS '用户离线推送偏好';

CREATE UNIQUE INDEX IF NOT EXISTS uk_push_preference_user_app
    ON im_push_preference (user_id, app_code)
    WHERE deleted = FALSE;

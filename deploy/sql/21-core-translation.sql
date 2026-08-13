-- ============================================================
-- Lucky Cloud · 业务 · 消息翻译域
-- 目标库：im-core（docker initdb 默认库 POSTGRES_DB，无需切库）
-- 原消息只存一份；翻译按需生成，Redis 热缓存，DB 持久缓存。
-- 建表用 IF NOT EXISTS，随 initdb 主序列在 im-core 库执行。
-- ============================================================

CREATE TABLE IF NOT EXISTS im_message_translation (
    id BIGSERIAL PRIMARY KEY,
    message_id VARCHAR(128) NOT NULL,
    source_lang VARCHAR(16) NOT NULL DEFAULT 'und',
    target_lang VARCHAR(16) NOT NULL,
    source_text_hash VARCHAR(64) NOT NULL,
    translated_text TEXT NOT NULL DEFAULT '',
    provider VARCHAR(32) NOT NULL,
    provider_code VARCHAR(64) NOT NULL DEFAULT 'default',
    model_name VARCHAR(128),
    style VARCHAR(32) NOT NULL DEFAULT 'DEFAULT',
    status VARCHAR(32) NOT NULL DEFAULT 'SUCCESS',
    fail_reason VARCHAR(512),
    create_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted BOOLEAN NOT NULL DEFAULT FALSE
);

COMMENT ON TABLE im_message_translation IS '消息翻译结果缓存';
COMMENT ON COLUMN im_message_translation.message_id IS '消息 ID；翻译不回写消息体';
COMMENT ON COLUMN im_message_translation.source_text_hash IS '原文 SHA-256，用于避免消息内容变化后的脏翻译';
COMMENT ON COLUMN im_message_translation.provider IS '供应商类型：NOOP/OPENAI_COMPATIBLE/CUSTOM_HTTP/DEEPL/GOOGLE 等';
COMMENT ON COLUMN im_message_translation.provider_code IS '供应商实例编码，用于区分多套自定义翻译中间件';
COMMENT ON COLUMN im_message_translation.style IS '翻译风格：DEFAULT/BUSINESS/CASUAL/FORMAL';
COMMENT ON COLUMN im_message_translation.status IS '状态：PENDING/SUCCESS/FAILED/SKIPPED';

CREATE UNIQUE INDEX IF NOT EXISTS uk_message_translation_lang_provider
    ON im_message_translation (message_id, target_lang, style, source_text_hash, provider_code)
    WHERE deleted = FALSE;
CREATE INDEX IF NOT EXISTS idx_message_translation_message
    ON im_message_translation (message_id, create_time DESC)
    WHERE deleted = FALSE;
CREATE INDEX IF NOT EXISTS idx_message_translation_lang_status
    ON im_message_translation (target_lang, status, create_time DESC)
    WHERE deleted = FALSE;
CREATE INDEX IF NOT EXISTS idx_message_translation_provider
    ON im_message_translation (provider, provider_code, create_time DESC)
    WHERE deleted = FALSE;

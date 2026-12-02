-- 通知中心：im_push_template 从「推送专用」泛化为「多渠道通知模板」。
-- 存量行 channel 默认 PUSH，唯一键由 (code,locale) 改为 (code,channel,locale)。幂等可重复执行。

ALTER TABLE im_push_template ADD COLUMN IF NOT EXISTS channel VARCHAR(16) NOT NULL DEFAULT 'PUSH';
ALTER TABLE im_push_template ADD COLUMN IF NOT EXISTS content_type VARCHAR(16) NOT NULL DEFAULT 'TEXT';
ALTER TABLE im_push_template ADD COLUMN IF NOT EXISTS variables VARCHAR(1024);
-- 放宽标题/正文长度以容纳邮件主题与 HTML 正文
ALTER TABLE im_push_template ALTER COLUMN title_template TYPE VARCHAR(255);
ALTER TABLE im_push_template ALTER COLUMN title_template SET DEFAULT '';
ALTER TABLE im_push_template ALTER COLUMN body_template TYPE VARCHAR(4000);

-- 唯一键含 channel（先删旧键再建新键）
DROP INDEX IF EXISTS uk_push_template_code_locale;
CREATE UNIQUE INDEX IF NOT EXISTS uk_push_template_code_channel_locale
    ON im_push_template (template_code, channel, locale)
    WHERE deleted = FALSE;

COMMENT ON TABLE im_push_template IS '通知文案模板（多渠道：PUSH/SMS/EMAIL/INBOX）';
COMMENT ON COLUMN im_push_template.channel IS '渠道：PUSH/SMS/EMAIL/INBOX';
COMMENT ON COLUMN im_push_template.content_type IS '正文类型：TEXT/HTML（EMAIL 用）';
COMMENT ON COLUMN im_push_template.variables IS '声明的占位符清单（JSON 数组，供后台校验/提示）';

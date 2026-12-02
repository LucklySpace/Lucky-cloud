-- 短信发送能力从 im-auth 收口到 im-push 通知中心：im_config.sms.channels 消费方与 JSON 形状变化
--   aliyun.templateCode → aliyun.templates{通知模板code: 阿里模板code}
--   tencent.templateId  → tencent.templates{通知模板code: {id, params[变量名序]}}
--   twilio/vonage 去 textTemplate（正文来自 im_push_template）；新增 genericHttp 段
-- 本脚本只更新说明文案（幂等）；已有非空 config_value 需按上述形状人工迁移后在后台重新保存发布。
UPDATE "public"."im_config"
SET description = '短信多渠道(国内 aliyun/tencent、国际 twilio/vonage、通用 genericHttp)凭证/路由/厂商模板映射，im-push 通知中心 SMS 渠道消费(登录验证码亦经此)。JSON 段整段覆盖 im-push yml 兜底；空对象 {} 表示全走 yml。结构见 deploy/sql/19-core-config.sql 注释。',
    update_time = CURRENT_TIMESTAMP(3)
WHERE config_key = 'sms.channels' AND deleted = false;

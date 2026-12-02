package com.xy.lucky.push.notify;

import java.util.Map;

/**
 * 渲染后的通知内容（渠道无关）：模板占位符已按变量替换完毕，渠道实现直接投递即可。
 *
 * <p>各渠道按需取字段：EMAIL 用 {@code subject}（主题）+ {@code body}（正文，{@code contentType=HTML} 时按 HTML 发）；
 * PUSH/INBOX 用 {@code subject}（标题）+ {@code body}（正文）；SMS 用 {@code body}（文本渠道）或
 * {@code templateCode}+{@code variables}（阿里云/腾讯云等厂商侧模板渠道，须映射为厂商模板）。
 * {@code variables} 原样透传，供渠道内部需要时二次使用（如埋点）；{@code context} 是调用方审计上下文
 * （见 {@code NotificationContext}），不进模板。</p>
 *
 * @param templateCode  通知模板 code（渠道侧做厂商模板映射 / 审计场景兜底用）
 * @param context       调用方上下文（永不为 null，缺省空 Map）
 * @param expireSeconds 投递时效（秒，null = 渠道默认）：超时仍未投出则放弃，验证码类靠它避免送达已过期的码
 */
public record RenderedMessage(String subject,
                              String body,
                              String contentType,
                              String category,
                              Map<String, String> variables,
                              String templateCode,
                              Map<String, String> context,
                              Integer expireSeconds) {

    public RenderedMessage {
        variables = variables == null ? Map.of() : variables;
        context = context == null ? Map.of() : context;
    }

    /** 无模板 code / 上下文 / 时效的简写（多数渠道与单测用）。 */
    public RenderedMessage(String subject, String body, String contentType, String category,
                           Map<String, String> variables) {
        this(subject, body, contentType, category, variables, null, null, null);
    }

    /** 正文是否为 HTML（EMAIL 渲染分支用）。 */
    public boolean isHtml() {
        return contentType != null && "HTML".equalsIgnoreCase(contentType.trim());
    }
}

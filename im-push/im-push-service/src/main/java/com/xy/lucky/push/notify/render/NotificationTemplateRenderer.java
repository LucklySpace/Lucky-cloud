package com.xy.lucky.push.notify.render;

import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * 通知模板占位符渲染器（无引擎依赖，跨渠道共用）。
 *
 * <p>支持三种占位写法，覆盖存量推送模板与主流平台习惯：{@code {key}} / {@code ${key}} / {@code {{key}}}。
 * 只做变量替换，不支持条件/循环（通知文案无此需要，避免引入 freemarker 等重依赖与注入面）。
 * 未提供的变量原样保留占位（便于排查漏传），空模板/空变量原样返回。</p>
 */
@Component
public class NotificationTemplateRenderer {

    public String render(String template, Map<String, String> variables) {
        if (template == null || template.isEmpty() || variables == null || variables.isEmpty()) {
            return template;
        }
        String result = template;
        for (Map.Entry<String, String> entry : variables.entrySet()) {
            String key = entry.getKey();
            if (key == null || key.isEmpty()) {
                continue;
            }
            String value = entry.getValue() == null ? "" : entry.getValue();
            result = result
                    .replace("{{" + key + "}}", value)
                    .replace("${" + key + "}", value)
                    .replace("{" + key + "}", value);
        }
        return result;
    }
}

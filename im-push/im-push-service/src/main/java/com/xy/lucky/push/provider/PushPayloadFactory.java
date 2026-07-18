package com.xy.lucky.push.provider;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xy.lucky.push.domain.PushDevicePo;
import com.xy.lucky.push.domain.PushPreferencePo;
import com.xy.lucky.push.domain.PushTaskPo;
import com.xy.lucky.push.domain.PushTemplatePo;
import com.xy.lucky.push.mapper.PushPreferenceMapper;
import com.xy.lucky.push.mapper.PushTemplateMapper;
import com.xy.lucky.rpc.api.push.enums.PushCategory;
import com.xy.lucky.rpc.api.push.enums.PushPriority;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

@Component
@RequiredArgsConstructor
public class PushPayloadFactory {

    private static final TypeReference<Map<String, String>> STRING_MAP = new TypeReference<>() {
    };
    private static final short STATUS_ENABLED = 1;

    private final ObjectMapper objectMapper;
    private final PushTemplateMapper pushTemplateMapper;
    private final PushPreferenceMapper pushPreferenceMapper;
    private final Map<String, Optional<PushTemplatePo>> templateCache = new ConcurrentHashMap<>();

    /**
     * 构建跨 APNs/FCM/国内厂商通用的推送载荷，再由各通道适配为厂商报文。
     */
    public PushMessagePayload build(PushTaskPo task, PushDevicePo device) {
        Map<String, String> data = readData(task.getDataJson());
        putIfText(data, "taskId", task.getTaskId());
        putIfText(data, "messageId", task.getMessageId());
        putIfText(data, "sessionId", task.getSessionId());
        putIfText(data, "senderId", task.getSenderId());
        putIfText(data, "receiverId", task.getReceiverId());
        putIfText(data, "category", task.getCategory());
        if (task.getEnvelopeCode() != null) {
            data.putIfAbsent("envelopeCode", String.valueOf(task.getEnvelopeCode()));
        }
        String category = StringUtils.hasText(task.getCategory()) ? task.getCategory() : PushCategory.MESSAGE.name();
        PushTemplatePo template = findTemplate(category, device == null ? null : device.getLanguage());
        int ttlSeconds = task.getTtlSeconds() == null || task.getTtlSeconds() <= 0 ? 86400 : task.getTtlSeconds();
        boolean highPriority = !PushPriority.NORMAL.name().equalsIgnoreCase(task.getPriority());
        boolean showPreview = showPreview(device, task);
        String templateBody = render(template == null ? null : template.getBodyTemplate(), data);
        return new PushMessagePayload(
                valueOrDefault(task.getTitle(), render(template == null ? null : template.getTitleTemplate(), data), defaultTitle(category)),
                showPreview ? valueOrDefault(task.getBody(), templateBody, "你收到一条新消息") : valueOrDefault(templateBody, "你收到一条新消息"),
                task.getCollapseKey(),
                ttlSeconds,
                task.getBadge(),
                Boolean.TRUE.equals(task.getSilent()),
                highPriority,
                data
        );
    }

    private PushTemplatePo findTemplate(String category, String language) {
        String normalized = normalizeLocale(language);
        PushTemplatePo template = findTemplateByLocale(category, normalized);
        if (template != null) {
            return template;
        }
        // 模板按客户端语言优先，兜底 zh-CN，再兜底 en-US。
        if (!"zh-CN".equals(normalized)) {
            template = findTemplateByLocale(category, "zh-CN");
        }
        if (template != null) {
            return template;
        }
        return findTemplateByLocale(category, "en-US");
    }

    private boolean showPreview(PushDevicePo device, PushTaskPo task) {
        String userId = device == null ? task.getReceiverId() : device.getUserId();
        if (!StringUtils.hasText(userId)) {
            return true;
        }
        String appCode = device == null ? null : device.getAppCode();
        PushPreferencePo preference = null;
        if (StringUtils.hasText(appCode)) {
            preference = pushPreferenceMapper.selectOne(new LambdaQueryWrapper<PushPreferencePo>()
                    .eq(PushPreferencePo::getUserId, userId)
                    .eq(PushPreferencePo::getAppCode, appCode)
                    .eq(PushPreferencePo::getDeleted, false)
                    .orderByDesc(PushPreferencePo::getId)
                    .last("limit 1"));
        }
        if (preference == null) {
            preference = pushPreferenceMapper.selectOne(new LambdaQueryWrapper<PushPreferencePo>()
                    .eq(PushPreferencePo::getUserId, userId)
                    .and(w -> w.eq(PushPreferencePo::getAppCode, "default").or().isNull(PushPreferencePo::getAppCode))
                    .eq(PushPreferencePo::getDeleted, false)
                    .orderByDesc(PushPreferencePo::getId)
                    .last("limit 1"));
        }
        return preference == null || Boolean.TRUE.equals(preference.getShowPreview());
    }

    private PushTemplatePo findTemplateByLocale(String category, String locale) {
        String key = category + ":" + locale;
        return templateCache.computeIfAbsent(key, ignored -> Optional.ofNullable(pushTemplateMapper.selectOne(
                new LambdaQueryWrapper<PushTemplatePo>()
                        .eq(PushTemplatePo::getCategory, category)
                        .eq(PushTemplatePo::getLocale, locale)
                        .eq(PushTemplatePo::getStatus, STATUS_ENABLED)
                        .eq(PushTemplatePo::getDeleted, false)
                        .orderByDesc(PushTemplatePo::getId)
                        .last("limit 1")
        ))).orElse(null);
    }

    private String normalizeLocale(String language) {
        if (!StringUtils.hasText(language)) {
            return "zh-CN";
        }
        String value = language.trim().replace('_', '-');
        int split = value.indexOf(',');
        if (split > 0) {
            value = value.substring(0, split);
        }
        if (value.equalsIgnoreCase("zh")) {
            return "zh-CN";
        }
        if (value.equalsIgnoreCase("en")) {
            return "en-US";
        }
        return value;
    }

    private String render(String template, Map<String, String> data) {
        if (!StringUtils.hasText(template) || data.isEmpty()) {
            return template;
        }
        String result = template;
        for (Map.Entry<String, String> entry : data.entrySet()) {
            result = result
                    .replace("{" + entry.getKey() + "}", entry.getValue())
                    .replace("${" + entry.getKey() + "}", entry.getValue());
        }
        return result;
    }

    private Map<String, String> readData(String json) {
        if (!StringUtils.hasText(json)) {
            return new LinkedHashMap<>();
        }
        try {
            return new LinkedHashMap<>(objectMapper.readValue(json, STRING_MAP));
        } catch (Exception ignored) {
            return new LinkedHashMap<>();
        }
    }

    private void putIfText(Map<String, String> data, String key, String value) {
        if (StringUtils.hasText(value)) {
            data.putIfAbsent(key, value);
        }
    }

    private String valueOrDefault(String value, String defaultValue) {
        return StringUtils.hasText(value) ? value : defaultValue;
    }

    private String valueOrDefault(String value, String templateValue, String defaultValue) {
        if (StringUtils.hasText(value)) {
            return value;
        }
        return valueOrDefault(templateValue, defaultValue);
    }

    private String defaultTitle(String category) {
        return PushCategory.CALL.name().equalsIgnoreCase(category) ? "音视频通话" : "新消息";
    }
}

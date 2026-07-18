package com.xy.lucky.push.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xy.lucky.push.domain.PushDevicePo;
import com.xy.lucky.push.domain.PushPreferencePo;
import com.xy.lucky.push.domain.PushTaskPo;
import com.xy.lucky.push.mapper.PushPreferenceMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Arrays;
import java.util.List;

@Service
@RequiredArgsConstructor
public class PushDeliveryPolicyService {

    private static final TypeReference<List<String>> STRING_LIST = new TypeReference<>() {
    };

    private final PushPreferenceMapper pushPreferenceMapper;
    private final ObjectMapper objectMapper;

    /**
     * 在真正调用厂商 SDK 前做轻量策略判断，避免无效请求消耗通道配额。
     */
    public PushDeliveryDecision evaluate(PushDevicePo device, PushTaskPo task) {
        PushPreferencePo preference = findPreference(device, task);
        if (preference == null) {
            return PushDeliveryDecision.allow();
        }
        if (Boolean.FALSE.equals(preference.getEnabled())) {
            return PushDeliveryDecision.skipped("user disabled push");
        }
        if (muted(preference.getMutedSessionIds(), task.getSessionId())) {
            return PushDeliveryDecision.skipped("session muted");
        }
        if (inQuietWindow(preference, device)) {
            return PushDeliveryDecision.skipped("quiet time");
        }
        return PushDeliveryDecision.allow();
    }

    private PushPreferencePo findPreference(PushDevicePo device, PushTaskPo task) {
        String userId = device == null ? task.getReceiverId() : device.getUserId();
        if (!StringUtils.hasText(userId)) {
            return null;
        }
        String appCode = device == null ? null : device.getAppCode();
        // 先查应用级偏好，再回退 default，支持多端 App 共用一个推送服务。
        if (StringUtils.hasText(appCode)) {
            PushPreferencePo exact = pushPreferenceMapper.selectOne(baseWrapper(userId)
                    .eq(PushPreferencePo::getAppCode, appCode)
                    .last("limit 1"));
            if (exact != null) {
                return exact;
            }
        }
        return pushPreferenceMapper.selectOne(baseWrapper(userId)
                .and(w -> w.eq(PushPreferencePo::getAppCode, "default").or().isNull(PushPreferencePo::getAppCode))
                .last("limit 1"));
    }

    private LambdaQueryWrapper<PushPreferencePo> baseWrapper(String userId) {
        return new LambdaQueryWrapper<PushPreferencePo>()
                .eq(PushPreferencePo::getUserId, userId)
                .eq(PushPreferencePo::getDeleted, false)
                .orderByDesc(PushPreferencePo::getId);
    }

    private boolean muted(String mutedSessionIds, String sessionId) {
        if (!StringUtils.hasText(mutedSessionIds) || !StringUtils.hasText(sessionId)) {
            return false;
        }
        String raw = mutedSessionIds.trim();
        try {
            if (raw.startsWith("[")) {
                return objectMapper.readValue(raw, STRING_LIST).contains(sessionId);
            }
        } catch (Exception ignored) {
            // Fall through to comma separated compatibility.
        }
        return Arrays.stream(raw.split(","))
                .map(String::trim)
                .anyMatch(sessionId::equals);
    }

    private boolean inQuietWindow(PushPreferencePo preference, PushDevicePo device) {
        if (!StringUtils.hasText(preference.getQuietStart()) || !StringUtils.hasText(preference.getQuietEnd())) {
            return false;
        }
        try {
            LocalTime start = LocalTime.parse(preference.getQuietStart());
            LocalTime end = LocalTime.parse(preference.getQuietEnd());
            LocalTime now = ZonedDateTime.now(resolveZone(preference, device)).toLocalTime();
            if (start.equals(end)) {
                return false;
            }
            if (start.isBefore(end)) {
                return !now.isBefore(start) && now.isBefore(end);
            }
            return !now.isBefore(start) || now.isBefore(end);
        } catch (Exception ignored) {
            return false;
        }
    }

    private ZoneId resolveZone(PushPreferencePo preference, PushDevicePo device) {
        String zone = StringUtils.hasText(preference.getTimezone())
                ? preference.getTimezone()
                : device == null ? null : device.getTimezone();
        try {
            return StringUtils.hasText(zone) ? ZoneId.of(zone) : ZoneId.systemDefault();
        } catch (Exception ignored) {
            return ZoneId.systemDefault();
        }
    }
}

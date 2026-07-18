package com.xy.lucky.push.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xy.lucky.push.api.dto.PushDevicePageQuery;
import com.xy.lucky.push.api.vo.PushDeviceVo;
import com.xy.lucky.push.config.PushProperties;
import com.xy.lucky.push.converter.PushApiConverter;
import com.xy.lucky.push.domain.PushDevicePo;
import com.xy.lucky.push.mapper.PushDeviceMapper;
import com.xy.lucky.push.security.PushTokenCodec;
import com.xy.lucky.push.service.PushDeviceService;
import com.xy.lucky.rpc.api.push.dto.PushDeviceRegisterCommand;
import com.xy.lucky.rpc.api.push.dto.PushDeviceUnregisterCommand;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.DigestUtils;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
@RequiredArgsConstructor
public class PushDeviceServiceImpl implements PushDeviceService {

    private static final String DEVICE_CACHE_PREFIX = "im:push:device:";
    private static final short STATUS_ENABLED = 1;
    private static final short STATUS_DISABLED = 0;

    private final PushDeviceMapper pushDeviceMapper;
    private final PushProperties pushProperties;
    private final RedisTemplate<String, Object> redisTemplate;
    private final ObjectMapper objectMapper;
    private final PushTokenCodec pushTokenCodec;
    private final PushApiConverter pushApiConverter;

    @Override
    public void register(PushDeviceRegisterCommand command) {
        if (command == null || !StringUtils.hasText(command.getUserId())
                || !StringUtils.hasText(command.getDeviceId())
                || command.getChannel() == null
                || !StringUtils.hasText(command.getToken())) {
            log.warn("推送设备注册参数不完整，忽略");
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        String appCode = normalizeAppCode(command.getAppCode());
        PushDevicePo current = pushDeviceMapper.selectOne(new LambdaQueryWrapper<PushDevicePo>()
                .eq(PushDevicePo::getUserId, command.getUserId())
                .eq(PushDevicePo::getDeviceId, command.getDeviceId())
                .eq(PushDevicePo::getChannel, command.getChannel().name())
                .and(w -> w.eq(PushDevicePo::getAppCode, appCode).or().isNull(PushDevicePo::getAppCode))
                .eq(PushDevicePo::getDeleted, false)
                .last("limit 1"));
        if (current == null) {
            current = new PushDevicePo();
            current.setUserId(command.getUserId());
            current.setDeviceId(command.getDeviceId());
            current.setChannel(command.getChannel().name());
            current.setCreateTime(now);
            current.setDeleted(false);
        }
        current.setPlatform(command.getPlatform() == null ? null : command.getPlatform().name());
        current.setToken(pushTokenCodec.encode(command.getToken()));
        current.setTokenHash(tokenHash(command.getToken()));
        current.setAppCode(appCode);
        current.setPackageName(command.getPackageName());
        current.setDeviceName(command.getDeviceName());
        current.setDeviceModel(command.getDeviceModel());
        current.setOsVersion(command.getOsVersion());
        current.setAppVersion(command.getAppVersion());
        current.setLanguage(command.getLanguage());
        current.setTimezone(command.getTimezone());
        current.setNotificationEnabled(command.getNotificationEnabled() == null || command.getNotificationEnabled());
        current.setMetadata(writeJson(command.getMetadata()));
        current.setStatus(STATUS_ENABLED);
        current.setInvalidTime(null);
        current.setInvalidReason(null);
        current.setLastRegisterTime(now);
        current.setLastActiveTime(now);
        current.setUpdateTime(now);
        if (current.getId() == null) {
            pushDeviceMapper.insert(current);
        } else {
            pushDeviceMapper.updateById(current);
        }
        cacheDevice(current);
    }

    @Override
    public void unregister(PushDeviceUnregisterCommand command) {
        if (command == null || !StringUtils.hasText(command.getUserId()) || !StringUtils.hasText(command.getDeviceId())) {
            return;
        }
        LambdaQueryWrapper<PushDevicePo> wrapper = new LambdaQueryWrapper<PushDevicePo>()
                .eq(PushDevicePo::getUserId, command.getUserId())
                .eq(PushDevicePo::getDeviceId, command.getDeviceId())
                .eq(PushDevicePo::getDeleted, false);
        if (command.getChannel() != null) {
            wrapper.eq(PushDevicePo::getChannel, command.getChannel().name());
        }
        List<PushDevicePo> devices = pushDeviceMapper.selectList(wrapper);
        LocalDateTime now = LocalDateTime.now();
        for (PushDevicePo device : devices) {
            device.setStatus(STATUS_DISABLED);
            device.setNotificationEnabled(false);
            device.setUpdateTime(now);
            pushDeviceMapper.updateById(device);
            redisTemplate.delete(cacheKey(device.getUserId()));
        }
    }

    @Override
    public IPage<PushDeviceVo> pageDevices(PushDevicePageQuery query) {
        PushDevicePageQuery pageQuery = query == null ? new PushDevicePageQuery() : query;
        Page<PushDevicePo> page = pushDeviceMapper.selectPage(Page.of(pageQuery.getCurrent(), pageQuery.getSize()),
                new LambdaQueryWrapper<PushDevicePo>()
                        .eq(PushDevicePo::getDeleted, false)
                        .eq(StringUtils.hasText(pageQuery.getUserId()), PushDevicePo::getUserId, pageQuery.getUserId())
                        .eq(StringUtils.hasText(pageQuery.getPlatform()), PushDevicePo::getPlatform, pageQuery.getPlatform())
                        .eq(StringUtils.hasText(pageQuery.getChannel()), PushDevicePo::getChannel, pageQuery.getChannel())
                        .eq(pageQuery.getStatus() != null, PushDevicePo::getStatus, pageQuery.getStatus())
                        .orderByDesc(PushDevicePo::getUpdateTime));
        return page.convert(pushApiConverter::toVo);
    }

    @Override
    public void invalidate(Long deviceId, String reason) {
        if (deviceId == null) {
            return;
        }
        PushDevicePo device = pushDeviceMapper.selectById(deviceId);
        if (device == null) {
            return;
        }
        device.setStatus(STATUS_DISABLED);
        device.setNotificationEnabled(false);
        device.setInvalidTime(LocalDateTime.now());
        device.setInvalidReason(reason);
        device.setUpdateTime(LocalDateTime.now());
        pushDeviceMapper.updateById(device);
        redisTemplate.delete(cacheKey(device.getUserId()));
    }

    @Override
    public List<PushDevicePo> listEnabledByUser(String userId) {
        if (!StringUtils.hasText(userId)) {
            return List.of();
        }
        return pushDeviceMapper.selectList(new LambdaQueryWrapper<PushDevicePo>()
                .eq(PushDevicePo::getUserId, userId)
                .eq(PushDevicePo::getStatus, STATUS_ENABLED)
                .eq(PushDevicePo::getNotificationEnabled, true)
                .eq(PushDevicePo::getDeleted, false))
                .stream()
                .map(this::decodeToken)
                .filter(device -> StringUtils.hasText(device.getToken()))
                .toList();
    }

    private void cacheDevice(PushDevicePo device) {
        redisTemplate.opsForHash().put(cacheKey(device.getUserId()),
                normalizeAppCode(device.getAppCode()) + ":" + device.getChannel() + ":" + device.getDeviceId(),
                device.getId());
        redisTemplate.expire(cacheKey(device.getUserId()), Math.max(1, pushProperties.getTokenTtlDays()), TimeUnit.DAYS);
    }

    private String cacheKey(String userId) {
        return DEVICE_CACHE_PREFIX + userId;
    }

    private String tokenHash(String token) {
        return DigestUtils.md5DigestAsHex(token.getBytes(StandardCharsets.UTF_8));
    }

    private PushDevicePo decodeToken(PushDevicePo device) {
        device.setToken(pushTokenCodec.decode(device.getToken()));
        return device;
    }

    private String normalizeAppCode(String appCode) {
        return StringUtils.hasText(appCode) ? appCode.trim() : "default";
    }

    private String writeJson(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            return null;
        }
    }
}

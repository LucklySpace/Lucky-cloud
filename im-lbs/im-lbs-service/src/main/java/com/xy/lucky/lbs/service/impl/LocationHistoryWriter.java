package com.xy.lucky.lbs.service.impl;

import com.xy.lucky.lbs.converter.LocationConverter;
import com.xy.lucky.lbs.domain.dto.LocationUpdateDto;
import com.xy.lucky.lbs.domain.po.LocationHistoryPo;
import com.xy.lucky.lbs.mapper.LocationHistoryMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;

/**
 * 位置历史落库（独立 Bean）。
 *
 * <p>必须放在与调用方 {@link LocationServiceImpl} 不同的 Bean 里，{@code @Async} 才会经由代理真正异步；
 * 此前 {@code this.saveToHistoryAsync(...)} 的同类自调用绕过了代理，写入实际同步跑在请求线程且报错被吞。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LocationHistoryWriter {

    private final LocationConverter converter;
    private final LocationHistoryMapper locationHistoryMapper;

    @Async("lbsHistoryExecutor")
    public void write(String userId, LocationUpdateDto dto, String geohash) {
        if (!StringUtils.hasText(userId)) {
            return;
        }
        Long numericUserId;
        try {
            numericUserId = Long.valueOf(userId.trim());
        } catch (NumberFormatException e) {
            log.warn("位置历史落库跳过：非法 userId={}", userId);
            return;
        }
        try {
            LocationHistoryPo history = converter.toPo(dto);
            history.setUserId(numericUserId);
            history.setGeohash(geohash);
            history.setCreateTime(LocalDateTime.now());
            locationHistoryMapper.insert(history);
        } catch (Exception e) {
            log.error("保存用户位置历史失败 user {}", userId, e);
        }
    }
}

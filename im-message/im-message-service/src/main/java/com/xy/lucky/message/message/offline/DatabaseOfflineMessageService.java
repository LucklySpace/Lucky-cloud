package com.xy.lucky.message.message.offline;

import com.xy.lucky.domain.po.ImOfflineMessagePo;
import com.xy.lucky.message.common.LeafIdGenerator;
import com.xy.lucky.message.config.IdGeneratorConstant;
import com.xy.lucky.rpc.api.database.offline.ImOfflineMessageDubboService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 基于数据库的离线消息存储实现。
 * 数据库存储失败时自动降级到 Redis，优先保证离线消息不丢失。
 */
@Slf4j
@Primary
@Service
@RequiredArgsConstructor
public class DatabaseOfflineMessageService implements OfflineMessageService {

    private static final int MAX_PULL_LIMIT = 500;
    private static final Duration OFFLINE_TTL = Duration.ofDays(7);

    @DubboReference
    private ImOfflineMessageDubboService offlineMessageDubboService;
    private final RedisOfflineMessageService redisOfflineMessageService;
    private final LeafIdGenerator leafIdGenerator;

    @Override
    public void store(String userId, OfflineMessageRecord record) {
        if (!StringUtils.hasText(userId) || record == null || !StringUtils.hasText(record.messageId()) || !StringUtils.hasText(record.payload())) {
            return;
        }
        Long targetUserId = parseLongId(userId);
        Long messageId = parseLongId(record.messageId());
        if (targetUserId == null || messageId == null) {
            log.warn("忽略非法离线消息入库请求: userId={}, messageId={}", userId, record.messageId());
            return;
        }
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        ImOfflineMessagePo po = new ImOfflineMessagePo()
                .setId(leafIdGenerator.nextLong(IdGeneratorConstant.offline_message_id))
                .setUserId(targetUserId)
                .setMessageId(messageId)
                .setPayload(record.payload())
                .setCreatedTime(now)
                .setExpireTime(now.plus(OFFLINE_TTL));
        try {
            Boolean created = offlineMessageDubboService.create(po);
            if (!Boolean.TRUE.equals(created)) {
                log.warn("离线消息入库返回失败: userId={}, messageId={}", userId, record.messageId());
                redisOfflineMessageService.store(userId, record);
            }
        } catch (Exception e) {
            log.error("离线消息入库失败: userId={}, messageId={}", userId, record.messageId(), e);
            redisOfflineMessageService.store(userId, record);
        }
    }

    @Override
    public List<OfflineMessageRecord> pull(String userId, int max) {
        if (!StringUtils.hasText(userId) || max <= 0) {
            return Collections.emptyList();
        }
        Long targetUserId = parseLongId(userId);
        if (targetUserId == null) {
            log.warn("忽略非法离线消息拉取请求: userId={}", userId);
            return Collections.emptyList();
        }
        int pullLimit = Math.min(MAX_PULL_LIMIT, max);
        List<OfflineMessageRecord> result = new ArrayList<>(pullLimit);
        List<ImOfflineMessagePo> records;
        try {
            records = offlineMessageDubboService.pullAndRemoveByUserId(
                    targetUserId,
                    pullLimit,
                    LocalDateTime.now(ZoneOffset.UTC)
            );
        } catch (Exception e) {
            log.error("离线消息拉取失败: userId={}", userId, e);
            return redisOfflineMessageService.pull(userId, pullLimit);
        }
        if (!CollectionUtils.isEmpty(records)) {
            result.addAll(records.stream()
                    .filter(record -> record.getMessageId() != null && record.getPayload() != null)
                    .map(record -> OfflineMessageRecord.builder()
                            .messageId(String.valueOf(record.getMessageId()))
                            .payload(String.valueOf(record.getPayload()))
                            .build())
                    .toList());
        }
        int remain = pullLimit - result.size();
        if (remain > 0) {
            result.addAll(redisOfflineMessageService.pull(userId, remain));
        }
        if (result.isEmpty()) {
            return Collections.emptyList();
        }
        return result;
    }

    private Long parseLongId(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}

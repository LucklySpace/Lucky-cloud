package com.xy.lucky.message.message.offline;

import com.xy.lucky.domain.po.ImOfflineMessagePo;
import com.xy.lucky.message.config.MessageRpcClients;
import com.xy.lucky.message.domain.mapper.OfflineMessageMapper;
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
import java.util.Objects;
import java.util.UUID;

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
    private static final Duration CLAIM_TTL = Duration.ofMinutes(5);

    @DubboReference
    private ImOfflineMessageDubboService offlineMessageDubboService;
    private final RedisOfflineMessageService redisOfflineMessageService;
    private final OfflineMessageMapper offlineMessageMapper;
    private final MessageRpcClients messageRpcClients;

    @Override
    public void store(String userId, OfflineMessageRecord record) {
        if (!StringUtils.hasText(userId) || record == null || record.messageId() == null || !StringUtils.hasText(record.payload())) {
            return;
        }
        Long targetUserId = parseLongId(userId);
        Long messageId = record.messageId();
        if (targetUserId == null || messageId == null) {
            log.warn("忽略非法离线消息入库请求: userId={}, messageId={}", userId, record.messageId());
            return;
        }
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        ImOfflineMessagePo po = offlineMessageMapper.toPo(
                targetUserId,
                messageId,
                record,
                now,
                now.plus(OFFLINE_TTL)
        ).setId(messageRpcClients.getBizIdService().nextOfflineMessageId());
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
        String lockToken = UUID.randomUUID().toString();
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        try {
            records = offlineMessageDubboService.claimByUserId(
                    targetUserId,
                    pullLimit,
                    now,
                    lockToken,
                    now.plus(CLAIM_TTL)
            );
        } catch (Exception e) {
            log.error("离线消息拉取失败: userId={}", userId, e);
            return redisOfflineMessageService.pull(userId, pullLimit);
        }
        if (!CollectionUtils.isEmpty(records)) {
            result.addAll(records.stream()
                    .filter(record -> record.getMessageId() != null && record.getPayload() != null)
                    .map(offlineMessageMapper::toRecord)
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

    @Override
    public void ack(String userId, List<OfflineMessageRecord> records) {
        if (!StringUtils.hasText(userId) || CollectionUtils.isEmpty(records)) {
            return;
        }
        Long targetUserId = parseLongId(userId);
        if (targetUserId == null) {
            return;
        }
        List<OfflineMessageRecord> databaseRecords = records.stream()
                .filter(record -> record != null && record.offlineId() != null && StringUtils.hasText(record.lockToken()))
                .toList();
        if (databaseRecords.isEmpty()) {
            return;
        }
        String lockToken = databaseRecords.get(0).lockToken();
        List<Long> ids = databaseRecords.stream()
                .filter(record -> Objects.equals(record.lockToken(), lockToken))
                .map(OfflineMessageRecord::offlineId)
                .toList();
        try {
            Boolean acknowledged = offlineMessageDubboService.ackByIds(targetUserId, ids, lockToken);
            if (!Boolean.TRUE.equals(acknowledged)) {
                log.warn("离线消息确认失败: userId={}, ids={}", userId, ids);
            }
        } catch (Exception e) {
            log.error("离线消息确认异常: userId={}, ids={}", userId, ids, e);
        }
    }

    @Override
    public void acknowledgeDelivered(String userId, String messageId) {
        Long targetUserId = parseLongId(userId);
        Long targetMessageId = parseLongId(messageId);
        if (targetUserId == null || targetMessageId == null) {
            return;
        }
        try {
            offlineMessageDubboService.ackByUserMessageIds(targetUserId, List.of(targetMessageId));
        } catch (Exception e) {
            log.warn("客户端 ACK 后清理离线消息失败: userId={}, messageId={}", userId, messageId, e);
        }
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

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

    /**
     * 批量入库：一次批量发号 + 一次 createBatch，把逐条路径的 2N 次 RPC 压成 2 次。
     * 任一环节失败则整批回退 Redis 兜底，语义与逐条实现一致（不丢消息）。
     */
    @Override
    public void storeBatch(List<PendingOfflineMessage> items) {
        if (CollectionUtils.isEmpty(items)) {
            return;
        }
        // 过滤非法项，保留 (收件人, 记录, 解析后的 userId)
        List<PendingOfflineMessage> valid = new ArrayList<>(items.size());
        List<Long> targetUserIds = new ArrayList<>(items.size());
        for (PendingOfflineMessage item : items) {
            OfflineMessageRecord record = item == null ? null : item.record();
            if (item == null || !StringUtils.hasText(item.userId()) || record == null
                    || record.messageId() == null || !StringUtils.hasText(record.payload())) {
                continue;
            }
            Long targetUserId = parseLongId(item.userId());
            if (targetUserId == null) {
                log.warn("忽略非法离线消息入库请求: userId={}, messageId={}", item.userId(), record.messageId());
                continue;
            }
            valid.add(item);
            targetUserIds.add(targetUserId);
        }
        if (valid.isEmpty()) {
            return;
        }

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        LocalDateTime expireTime = now.plus(OFFLINE_TTL);
        try {
            List<Long> offlineIds = messageRpcClients.getBizIdService().nextOfflineMessageIds(valid.size());
            if (offlineIds == null || offlineIds.size() < valid.size()) {
                throw new IllegalStateException("批量发号数量不足: expected=" + valid.size()
                        + ", actual=" + (offlineIds == null ? 0 : offlineIds.size()));
            }
            List<ImOfflineMessagePo> pos = new ArrayList<>(valid.size());
            for (int i = 0; i < valid.size(); i++) {
                OfflineMessageRecord record = valid.get(i).record();
                pos.add(offlineMessageMapper
                        .toPo(targetUserIds.get(i), record.messageId(), record, now, expireTime)
                        .setId(offlineIds.get(i)));
            }
            if (!Boolean.TRUE.equals(offlineMessageDubboService.createBatch(pos))) {
                log.warn("离线消息批量入库返回失败，回退 Redis: size={}", pos.size());
                fallbackToRedis(valid);
            }
        } catch (Exception e) {
            log.error("离线消息批量入库失败，回退 Redis: size={}", valid.size(), e);
            fallbackToRedis(valid);
        }
    }

    private void fallbackToRedis(List<PendingOfflineMessage> items) {
        for (PendingOfflineMessage item : items) {
            redisOfflineMessageService.store(item.userId(), item.record());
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
        // 仅处理 DB claim 记录（含 offlineId + lockToken）；Redis 兜底记录无此二字段，天然过滤。
        List<OfflineMessageRecord> databaseRecords = records.stream()
                .filter(record -> record != null && record.offlineId() != null && StringUtils.hasText(record.lockToken()))
                .toList();
        if (databaseRecords.isEmpty()) {
            return;
        }
        // 同一批 pull 共用一个 lockToken（claimByUserId 单次 claim），按 token 聚合后一次 ackByIds 释放。
        String lockToken = databaseRecords.get(0).lockToken();
        List<Long> ids = databaseRecords.stream()
                .filter(record -> Objects.equals(record.lockToken(), lockToken))
                .map(OfflineMessageRecord::offlineId)
                .toList();
        try {
            Boolean acknowledged = offlineMessageDubboService.ackByIds(targetUserId, ids, lockToken);
            if (!Boolean.TRUE.equals(acknowledged)) {
                log.warn("离线消息 claim 释放失败: event=offline.claim action=ack status=failed userId={} count={}",
                        userId, ids.size());
            }
        } catch (Exception e) {
            log.error("离线消息 claim 释放异常: event=offline.claim action=ack status=failed userId={} count={} reason={}",
                    userId, ids.size(), e.getMessage(), e);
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
        // DB 故障期间可能曾降级写入 Redis；即使 DB 此刻恢复，也必须同时清理兜底记录。
        // Redis ACK 失败不吞掉：让上游感知失败并重试 ACK，避免兜底记录长期重复补投。
        redisOfflineMessageService.acknowledgeDelivered(userId, messageId);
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

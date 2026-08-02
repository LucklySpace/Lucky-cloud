package com.xy.lucky.database.web.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.xy.lucky.database.web.mapper.ImOfflineMessagePoMapper;
import com.xy.lucky.database.web.utils.DateTimeUtils;
import com.xy.lucky.domain.po.ImOfflineMessagePo;
import com.xy.lucky.rpc.api.database.offline.ImOfflineMessageDubboService;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboService;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

@Slf4j
@DubboService
public class ImOfflineMessageService extends ServiceImpl<ImOfflineMessagePoMapper, ImOfflineMessagePo> implements ImOfflineMessageDubboService {

    private static final int DEFAULT_PULL_LIMIT = 100;
    private static final int MAX_PULL_LIMIT = 500;
    private static final short STATUS_PENDING = 0;
    private static final short STATUS_IN_FLIGHT = 1;

    @Value("${offline.message.cleanup.enabled:true}")
    private boolean cleanupEnabled;
    @Value("${offline.message.cleanup.batch-size:1000}")
    private int cleanupBatchSize;
    @Value("${offline.message.cleanup.skip-on-missing-table:true}")
    private boolean skipOnMissingTable;

    private volatile boolean missingTableWarned;

    @Override
    public Boolean create(ImOfflineMessagePo offlineMessagePo) {
        if (offlineMessagePo == null || offlineMessagePo.getUserId() == null || offlineMessagePo.getMessageId() == null) {
            log.warn("离线消息写入跳过: event=database.offline-message action=create status=skipped reason=invalid_record");
            return false;
        }
        boolean saved = super.save(offlineMessagePo);
        log.debug("离线消息写入完成: event=database.offline-message action=create status={} userId={} messageId={}",
                saved ? "success" : "failed", offlineMessagePo.getUserId(), offlineMessagePo.getMessageId());
        return saved;
    }

    @Override
    public Boolean createBatch(List<ImOfflineMessagePo> list) {
        if (CollectionUtils.isEmpty(list)) {
            log.debug("离线消息批量写入跳过: event=database.offline-message action=create-batch status=skipped reason=empty_batch");
            return false;
        }
        boolean saved = super.saveBatch(list);
        log.debug("离线消息批量写入完成: event=database.offline-message action=create-batch status={} batchSize={}",
                saved ? "success" : "failed", list.size());
        return saved;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public List<ImOfflineMessagePo> pullAndRemoveByUserId(Long userId, Integer limit, LocalDateTime nowTime) {
        List<ImOfflineMessagePo> records = claimByUserId(
                userId,
                limit,
                nowTime,
                "legacy-pull-" + System.nanoTime(),
                nowTime == null ? DateTimeUtils.getUtcLocalDateTime().plusMinutes(5) : nowTime.plusMinutes(5)
        );
        if (CollectionUtils.isEmpty(records)) {
            return Collections.emptyList();
        }
        List<Long> ids = records.stream()
                .map(ImOfflineMessagePo::getId)
                .filter(Objects::nonNull)
                .toList();
        ackByIds(userId, ids, records.get(0).getLockToken());
        log.debug("离线消息兼容拉取并删除完成: event=database.offline-message action=legacy-pull-remove status=success userId={} pulled={}",
                userId, records.size());
        return records;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public List<ImOfflineMessagePo> claimByUserId(Long userId, Integer limit, LocalDateTime nowTime,
                                                  String lockToken, LocalDateTime lockedUntil) {
        if (userId == null) {
            return Collections.emptyList();
        }
        int queryLimit = normalizeLimit(limit);
        LocalDateTime now = nowTime == null ? DateTimeUtils.getUtcLocalDateTime() : nowTime;
        purgeExpiredByUser(userId, now);
        List<ImOfflineMessagePo> records = super.list(
                Wrappers.<ImOfflineMessagePo>lambdaQuery()
                        .eq(ImOfflineMessagePo::getUserId, userId)
                        .and(w -> w.isNull(ImOfflineMessagePo::getExpireTime).or().gt(ImOfflineMessagePo::getExpireTime, now))
                        .and(w -> w.isNull(ImOfflineMessagePo::getDeliveryStatus)
                                .or()
                                .eq(ImOfflineMessagePo::getDeliveryStatus, STATUS_PENDING)
                                .or(nested -> nested.eq(ImOfflineMessagePo::getDeliveryStatus, STATUS_IN_FLIGHT)
                                        .le(ImOfflineMessagePo::getLockedUntil, now)))
                        .orderByAsc(ImOfflineMessagePo::getCreatedTime)
                        .last("for update skip locked limit " + queryLimit)
        );
        if (CollectionUtils.isEmpty(records)) {
            return Collections.emptyList();
        }
        List<Long> ids = records.stream()
                .map(ImOfflineMessagePo::getId)
                .filter(Objects::nonNull)
                .toList();
        if (CollectionUtils.isEmpty(ids)) {
            return Collections.emptyList();
        }
        LocalDateTime lockExpireAt = lockedUntil == null ? now.plusMinutes(5) : lockedUntil;
        String token = lockToken == null ? "" : lockToken;
        boolean claimed = super.update(
                Wrappers.<ImOfflineMessagePo>lambdaUpdate()
                        .set(ImOfflineMessagePo::getDeliveryStatus, STATUS_IN_FLIGHT)
                        .set(ImOfflineMessagePo::getLockToken, token)
                        .set(ImOfflineMessagePo::getLockedUntil, lockExpireAt)
                        .setSql("attempts = coalesce(attempts, 0) + 1")
                        .eq(ImOfflineMessagePo::getUserId, userId)
                        .in(ImOfflineMessagePo::getId, ids)
        );
        if (!claimed) {
            log.debug("离线消息认领失败: event=database.offline-message action=claim status=failed userId={} candidateCount={}",
                    userId, ids.size());
            return Collections.emptyList();
        }
        records.forEach(record -> record
                .setDeliveryStatus(STATUS_IN_FLIGHT)
                .setLockToken(token)
                .setLockedUntil(lockExpireAt));
        log.debug("离线消息认领成功: event=database.offline-message action=claim status=success userId={} claimedCount={} limit={}",
                userId, records.size(), queryLimit);
        return records;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Boolean ackByIds(Long userId, List<Long> ids, String lockToken) {
        if (userId == null || CollectionUtils.isEmpty(ids) || lockToken == null) {
            return false;
        }
        boolean removed = super.remove(
                Wrappers.<ImOfflineMessagePo>lambdaQuery()
                        .eq(ImOfflineMessagePo::getUserId, userId)
                        .eq(ImOfflineMessagePo::getLockToken, lockToken)
                        .in(ImOfflineMessagePo::getId, ids)
        );
        log.debug("离线消息确认完成: event=database.offline-message action=ack status={} userId={} ackCount={}",
                removed ? "success" : "failed", userId, ids.size());
        return removed;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Boolean ackByUserMessageIds(Long userId, List<Long> messageIds) {
        if (userId == null || CollectionUtils.isEmpty(messageIds)) {
            return false;
        }
        List<Long> normalizedIds = messageIds.stream()
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (CollectionUtils.isEmpty(normalizedIds)) {
            return false;
        }
        boolean removed = super.remove(
                Wrappers.<ImOfflineMessagePo>lambdaQuery()
                        .eq(ImOfflineMessagePo::getUserId, userId)
                        .in(ImOfflineMessagePo::getMessageId, normalizedIds)
        );
        log.debug("离线消息按 messageId 确认完成: event=database.offline-message action=ack-message-ids status={} userId={} messageCount={}",
                removed ? "success" : "failed", userId, normalizedIds.size());
        return removed;
    }

    private int normalizeLimit(Integer limit) {
        int value = limit == null ? DEFAULT_PULL_LIMIT : limit;
        if (value <= 0) {
            return DEFAULT_PULL_LIMIT;
        }
        return Math.min(MAX_PULL_LIMIT, value);
    }

    private void purgeExpiredByUser(Long userId, LocalDateTime nowTime) {
        if (userId == null || nowTime == null) {
            return;
        }
        boolean removed = super.remove(
                Wrappers.<ImOfflineMessagePo>lambdaQuery()
                        .eq(ImOfflineMessagePo::getUserId, userId)
                        .isNotNull(ImOfflineMessagePo::getExpireTime)
                        .le(ImOfflineMessagePo::getExpireTime, nowTime)
        );
        if (removed) {
            log.debug("用户过期离线消息清理完成: event=database.offline-message action=purge-expired-user status=success userId={}",
                    userId);
        }
    }

    @Scheduled(
            fixedDelayString = "${offline.message.cleanup.fixed-delay-ms:600000}",
            initialDelayString = "${offline.message.cleanup.initial-delay-ms:60000}"
    )
    public void cleanupExpiredMessages() {
        if (!cleanupEnabled) {
            return;
        }
        try {
            cleanupExpiredMessagesInternal();
        } catch (BadSqlGrammarException e) {
            if (skipOnMissingTable && isMissingOfflineMessageTable(e)) {
                warnMissingTableOnce(e);
                return;
            }
            throw e;
        }
    }

    private void cleanupExpiredMessagesInternal() {
        LocalDateTime now = DateTimeUtils.getUtcLocalDateTime();
        int batchSize = Math.max(100, cleanupBatchSize);
        while (true) {
            List<Long> ids = super.list(
                            Wrappers.<ImOfflineMessagePo>lambdaQuery()
                                    .select(ImOfflineMessagePo::getId)
                                    .isNotNull(ImOfflineMessagePo::getExpireTime)
                                    .le(ImOfflineMessagePo::getExpireTime, now)
                                    .orderByAsc(ImOfflineMessagePo::getId)
                                    .last("limit " + batchSize)
                    ).stream()
                    .map(ImOfflineMessagePo::getId)
                    .filter(Objects::nonNull)
                    .toList();
            if (CollectionUtils.isEmpty(ids)) {
                return;
            }
            super.removeByIds(ids);
            log.info("过期离线消息清理批次完成: event=database.offline-message action=cleanup-expired status=success batchSize={}",
                    ids.size());
            if (ids.size() < batchSize) {
                return;
            }
        }
    }

    private boolean isMissingOfflineMessageTable(BadSqlGrammarException e) {
        String message = e.getMostSpecificCause().getMessage();
        return message != null && message.toLowerCase().contains("im_offline_message");
    }

    private void warnMissingTableOnce(BadSqlGrammarException e) {
        if (missingTableWarned) {
            return;
        }
        missingTableWarned = true;
        log.warn("离线消息清理跳过: event=database.offline-message action=cleanup-expired status=skipped reason=missing_table detail={}",
                e.getMostSpecificCause().getMessage());
    }
}

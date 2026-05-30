package com.xy.lucky.database.web.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.xy.lucky.database.web.mapper.ImOfflineMessagePoMapper;
import com.xy.lucky.database.web.utils.DateTimeUtils;
import com.xy.lucky.domain.po.ImOfflineMessagePo;
import com.xy.lucky.rpc.api.database.offline.ImOfflineMessageDubboService;
import org.apache.dubbo.config.annotation.DubboService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

@DubboService
public class ImOfflineMessageService extends ServiceImpl<ImOfflineMessagePoMapper, ImOfflineMessagePo> implements ImOfflineMessageDubboService {

    private static final int DEFAULT_PULL_LIMIT = 100;
    private static final int MAX_PULL_LIMIT = 500;

    @Value("${offline.message.cleanup.enabled:true}")
    private boolean cleanupEnabled;
    @Value("${offline.message.cleanup.batch-size:1000}")
    private int cleanupBatchSize;

    @Override
    public Boolean create(ImOfflineMessagePo offlineMessagePo) {
        if (offlineMessagePo == null || offlineMessagePo.getUserId() == null || offlineMessagePo.getMessageId() == null) {
            return false;
        }
        return super.save(offlineMessagePo);
    }

    @Override
    public Boolean createBatch(List<ImOfflineMessagePo> list) {
        if (CollectionUtils.isEmpty(list)) {
            return false;
        }
        return super.saveBatch(list);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public List<ImOfflineMessagePo> pullAndRemoveByUserId(Long userId, Integer limit, LocalDateTime nowTime) {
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
        super.remove(
                Wrappers.<ImOfflineMessagePo>lambdaQuery()
                        .eq(ImOfflineMessagePo::getUserId, userId)
                        .in(ImOfflineMessagePo::getId, ids)
        );
        return records;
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
        super.remove(
                Wrappers.<ImOfflineMessagePo>lambdaQuery()
                        .eq(ImOfflineMessagePo::getUserId, userId)
                        .isNotNull(ImOfflineMessagePo::getExpireTime)
                        .le(ImOfflineMessagePo::getExpireTime, nowTime)
        );
    }

    @Scheduled(
            fixedDelayString = "${offline.message.cleanup.fixed-delay-ms:600000}",
            initialDelayString = "${offline.message.cleanup.initial-delay-ms:60000}"
    )
    public void cleanupExpiredMessages() {
        if (!cleanupEnabled) {
            return;
        }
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
            if (ids.size() < batchSize) {
                return;
            }
        }
    }
}

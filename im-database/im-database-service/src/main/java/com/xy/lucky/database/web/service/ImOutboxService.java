package com.xy.lucky.database.web.service;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.xy.lucky.database.web.mapper.ImOutboxPoMapper;
import com.xy.lucky.domain.po.ImOutboxPo;
import com.xy.lucky.rpc.api.database.outbox.ImOutboxDubboService;
import lombok.RequiredArgsConstructor;
import org.apache.dubbo.config.annotation.DubboService;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;


@DubboService
@RequiredArgsConstructor
public class ImOutboxService extends ServiceImpl<ImOutboxPoMapper, ImOutboxPo> implements ImOutboxDubboService {

    private final ImOutboxPoMapper imOutboxPoMapper;

    @Override
    public List<ImOutboxPo> queryList() {
        return super.list();
    }

    @Override
    public ImOutboxPo queryOne(Long id) {
        return super.getById(id);
    }

    @Override
    public ImOutboxPo queryOneByShard(Long id, Long shardKey) {
        // eq(shard_key) 让 ShardingSphere 路由到单一分片，避免按 id 全分片扫描
        return super.getOne(Wrappers.<ImOutboxPo>lambdaQuery()
                .eq(ImOutboxPo::getId, id)
                .eq(ImOutboxPo::getShardKey, shardKey), false);
    }

    @Override
    public Boolean modifyByShard(ImOutboxPo fields, Long id, Long shardKey) {
        // fields 仅含待更新列（不含 id）→ SET；WHERE 用 id + shard_key 精确路由
        return super.update(fields, Wrappers.<ImOutboxPo>lambdaUpdate()
                .eq(ImOutboxPo::getId, id)
                .eq(ImOutboxPo::getShardKey, shardKey));
    }

    @Override
    public boolean createOrModify(ImOutboxPo outboxPo) {
        return super.saveOrUpdate(outboxPo);
    }

    @Override
    public Boolean create(ImOutboxPo outboxPo) {
        return super.save(outboxPo);
    }

    @Override
    public Boolean createBatch(List<ImOutboxPo> list) {
        return super.saveBatch(list);
    }

    @Override
    public Boolean modify(ImOutboxPo outboxPo) {
        return super.updateById(outboxPo);
    }

    @Override
    public Boolean removeOne(Long id) {
        return super.removeById(id);
    }

    @Override
    public Boolean modifyStatus(Long id, Short status, Integer attempts) {
        int a = attempts == null ? 0 : Math.max(0, attempts);
        Wrapper<ImOutboxPo> updateWrapper = Wrappers.<ImOutboxPo>lambdaUpdate()
                .eq(ImOutboxPo::getId, id)
                .set(ImOutboxPo::getOutboxStatus, status)
                .set(ImOutboxPo::getAttempts, a);
        return super.update(updateWrapper);
    }

    @Override
    public Boolean modifyToFailed(Long id, String lastError, Integer attempts) {
        String err = lastError == null ? null : (lastError.length() > 1024 ? lastError.substring(0, 1024) : lastError);
        int a = attempts == null ? 0 : Math.max(0, attempts);

        Wrapper<ImOutboxPo> updateWrapper = Wrappers.<ImOutboxPo>lambdaUpdate()
                .eq(ImOutboxPo::getId, id)
                .set(ImOutboxPo::getLastError, err)
                .set(ImOutboxPo::getAttempts, a);
        return super.update(updateWrapper);
    }

    @Override
    public List<ImOutboxPo> queryByStatus(Short status, Integer limit) {
        int lim = limit == null ? 100 : limit;
        lim = Math.max(1, Math.min(lim, 1000));

        Wrapper<ImOutboxPo> updateWrapper = Wrappers.<ImOutboxPo>lambdaQuery()
                .eq(ImOutboxPo::getOutboxStatus, status)
                .last("limit " + lim);
        return super.list(updateWrapper);
    }

    @Override
    public boolean claimForRecovery(Long id, Long shardKey, Short status, Long dueBeforeEpochMs, Long leaseUntilEpochMs) {
        if (id == null || leaseUntilEpochMs == null) {
            return false;
        }
        LocalDateTime dueBefore = dueBeforeEpochMs == null
                ? LocalDateTime.now(ZoneOffset.UTC)
                : LocalDateTime.ofInstant(Instant.ofEpochMilli(dueBeforeEpochMs), ZoneOffset.UTC);
        LocalDateTime leaseUntil = LocalDateTime.ofInstant(Instant.ofEpochMilli(leaseUntilEpochMs), ZoneOffset.UTC);
        // 条件更新：状态匹配 + next_try_time 仍陈旧(或为空) 才领取；命中即把 next_try_time 续租到 leaseUntil。
        // 并发下第一条 UPDATE 命中后，其余实例的 WHERE(next_try_time<=dueBefore) 因已被推进而不成立 → 只领一次。
        Wrapper<ImOutboxPo> wrapper = Wrappers.<ImOutboxPo>lambdaUpdate()
                .eq(ImOutboxPo::getId, id)
                .eq(shardKey != null, ImOutboxPo::getShardKey, shardKey)
                .eq(status != null, ImOutboxPo::getOutboxStatus, status)
                .and(w -> w.le(ImOutboxPo::getNextTryTime, dueBefore).or().isNull(ImOutboxPo::getNextTryTime))
                .set(ImOutboxPo::getNextTryTime, leaseUntil);
        return super.update(wrapper);
    }

    @Override
    public List<ImOutboxPo> queryRecoverable(Short status, Long dueBeforeEpochMs, Integer limit) {
        int lim = limit == null ? 100 : limit;
        lim = Math.max(1, Math.min(lim, 1000));
        LocalDateTime dueBefore = dueBeforeEpochMs == null
                ? LocalDateTime.now(ZoneOffset.UTC)
                : LocalDateTime.ofInstant(Instant.ofEpochMilli(dueBeforeEpochMs), ZoneOffset.UTC);
        // 命中 (outbox_status, next_try_time) 复合索引：只取“到期/陈旧”的记录，
        // 按 next_try_time 升序（老的先补投，避免大表下老记录被饥饿）。null next_try 视为可补投（防丢）。
        Wrapper<ImOutboxPo> wrapper = Wrappers.<ImOutboxPo>lambdaQuery()
                .eq(ImOutboxPo::getOutboxStatus, status)
                .and(w -> w.le(ImOutboxPo::getNextTryTime, dueBefore).or().isNull(ImOutboxPo::getNextTryTime))
                .orderByAsc(ImOutboxPo::getNextTryTime)
                .last("limit " + lim);
        return super.list(wrapper);
    }

    @Override
    public List<ImOutboxPo> queryByMessageIdAndStatus(Long messageId, Short status, Integer limit) {
        int lim = limit == null ? 100 : limit;
        lim = Math.max(1, Math.min(lim, 1000));

        Wrapper<ImOutboxPo> queryWrapper = Wrappers.<ImOutboxPo>lambdaQuery()
                .eq(ImOutboxPo::getMessageId, messageId)
                .eq(ImOutboxPo::getOutboxStatus, status)
                .last("limit " + lim);
        return super.list(queryWrapper);
    }

}

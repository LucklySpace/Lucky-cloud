package com.xy.lucky.database.web.service;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.xy.lucky.database.web.mapper.ImFriendBlacklistMapper;
import com.xy.lucky.domain.BasePo;
import com.xy.lucky.domain.po.ImFriendBlacklistPo;
import com.xy.lucky.rpc.api.database.friend.ImFriendBlacklistDubboService;
import lombok.RequiredArgsConstructor;
import org.apache.dubbo.config.annotation.DubboService;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.List;

/**
 * 好友黑名单数据服务。
 * <p>
 * {@code black_until} 为临时拉黑的截止时间（NULL=永久）：所有读取都过滤掉**已到期**的记录，
 * 使其自然失效，不必依赖定时任务清理。
 */
@DubboService
@RequiredArgsConstructor
public class ImFriendBlacklistService extends ServiceImpl<ImFriendBlacklistMapper, ImFriendBlacklistPo>
        implements ImFriendBlacklistDubboService {

    @Override
    public List<ImFriendBlacklistPo> queryList(Long userId) {
        if (userId == null) {
            return Collections.emptyList();
        }
        return super.list(activeQuery(userId));
    }

    @Override
    public ImFriendBlacklistPo queryOne(Long userId, Long targetId) {
        if (userId == null || targetId == null) {
            return null;
        }
        return super.getOne(activeQuery(userId).eq(ImFriendBlacklistPo::getTargetId, targetId), false);
    }

    @Override
    public List<Long> queryBlockedIds(Long userId, List<Long> targetIds) {
        if (userId == null || targetIds == null || targetIds.isEmpty()) {
            return Collections.emptyList();
        }
        return super.list(activeQuery(userId).in(ImFriendBlacklistPo::getTargetId, targetIds))
                .stream()
                .map(ImFriendBlacklistPo::getTargetId)
                .toList();
    }

    /**
     * 拉黑（upsert 语义）。
     * <p>
     * 唯一索引 {@code uk_im_friend_blacklist_user_target} 只排除软删行，不排除<b>已到期</b>的临时拉黑行；
     * 而所有读取都过滤已到期行，上层「查不到→插新行」就会撞索引。故同 (user,target) 存在未软删旧行时
     * 直接复活/覆盖它（原因/来源/截止时间按新值写，{@code black_until=null} 即转永久），否则才插入。
     */
    @Override
    public Boolean create(ImFriendBlacklistPo po) {
        if (po == null || po.getUserId() == null || po.getTargetId() == null) {
            return false;
        }
        ImFriendBlacklistPo existing = super.getOne(Wrappers.<ImFriendBlacklistPo>lambdaQuery()
                .eq(ImFriendBlacklistPo::getUserId, po.getUserId())
                .eq(ImFriendBlacklistPo::getTargetId, po.getTargetId())
                .eq(BasePo::getDeleted, false), false);
        if (existing == null) {
            return super.save(po);
        }
        // 显式 set：全局 field-strategy=NOT_EMPTY 会跳过 null，而 black_until 置空（永久）必须写得进去
        Wrapper<ImFriendBlacklistPo> updateWrapper = Wrappers.<ImFriendBlacklistPo>lambdaUpdate()
                .eq(ImFriendBlacklistPo::getId, existing.getId())
                .set(ImFriendBlacklistPo::getBlackReason, po.getBlackReason())
                .set(ImFriendBlacklistPo::getBlackSource, po.getBlackSource())
                .set(ImFriendBlacklistPo::getBlackUntil, po.getBlackUntil())
                .set(BasePo::getUpdateTime, LocalDateTime.now(ZoneOffset.UTC));
        return super.update(updateWrapper);
    }

    @Override
    public Boolean removeOne(Long userId, Long targetId) {
        Wrapper<ImFriendBlacklistPo> updateWrapper = Wrappers.<ImFriendBlacklistPo>lambdaUpdate()
                .eq(ImFriendBlacklistPo::getUserId, userId)
                .eq(ImFriendBlacklistPo::getTargetId, targetId)
                .set(BasePo::getDeleted, true)
                .set(BasePo::getDeletedTime, LocalDateTime.now(ZoneOffset.UTC));
        return super.update(updateWrapper);
    }

    /** 未软删 + 未到期（black_until 为 NULL 表示永久拉黑）。 */
    private com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<ImFriendBlacklistPo> activeQuery(
            Long userId) {
        return Wrappers.<ImFriendBlacklistPo>lambdaQuery()
                .eq(ImFriendBlacklistPo::getUserId, userId)
                .eq(BasePo::getDeleted, false)
                .and(w -> w.isNull(ImFriendBlacklistPo::getBlackUntil)
                        .or()
                        .gt(ImFriendBlacklistPo::getBlackUntil, LocalDateTime.now(ZoneOffset.UTC)));
    }
}

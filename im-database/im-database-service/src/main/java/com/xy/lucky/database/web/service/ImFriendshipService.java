package com.xy.lucky.database.web.service;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.xy.lucky.database.web.mapper.ImFriendshipMapper;
import com.xy.lucky.database.web.utils.DateTimeUtils;
import com.xy.lucky.domain.BasePo;
import com.xy.lucky.domain.po.ImFriendshipPo;
import com.xy.lucky.rpc.api.database.friend.ImFriendshipDubboService;
import lombok.RequiredArgsConstructor;
import org.apache.dubbo.config.annotation.DubboService;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

@DubboService
@RequiredArgsConstructor
public class ImFriendshipService extends ServiceImpl<ImFriendshipMapper, ImFriendshipPo>
        implements ImFriendshipDubboService {

    private final ImFriendshipMapper imFriendshipMapper;

    @Override
    public List<ImFriendshipPo> queryList(Long userId, Long minUpdateTimeMs) {
        LocalDateTime minUpdateTime = null;
        if (minUpdateTimeMs != null) {
            minUpdateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(minUpdateTimeMs), ZoneOffset.UTC);
        }
        return imFriendshipMapper.selectFriendList(userId, minUpdateTime);
    }

    @Override
    public List<ImFriendshipPo> queryListByIds(Long userId, List<Long> friendIds) {
        Wrapper<ImFriendshipPo> queryWrapper = Wrappers.<ImFriendshipPo>lambdaQuery()
                .eq(ImFriendshipPo::getUserId, userId)
                .in(ImFriendshipPo::getFriendId, friendIds);
        return super.list(queryWrapper);
    }

    @Override
    public ImFriendshipPo queryOne(Long userId, Long friendId) {
        Wrapper<ImFriendshipPo> queryWrapper = Wrappers.<ImFriendshipPo>lambdaQuery()
                .eq(ImFriendshipPo::getUserId, userId)
                .eq(ImFriendshipPo::getFriendId, friendId);
        return super.getOne(queryWrapper);
    }

    @Override
    public Boolean create(ImFriendshipPo friendship) {
        return super.save(friendship);
    }

    @Override
    public Boolean modify(ImFriendshipPo friendship) {
        return super.updateById(friendship);
    }

    @Override
    public Boolean updateRemark(Long userId, Long friendId, String remark) {
        // 用显式 set 而非 updateById：全局 field-strategy=NOT_EMPTY 会跳过 null/""，清空备注将写不进去。
        // updateTime 也必须显式写——update(Wrapper) 不带实体时 MetaObjectHandler.updateFill 不触发，
        // 而好友列表增量同步靠 update_time > cursor 拉取，漏 bump 就等于备注同步不到该用户的其它端。
        Wrapper<ImFriendshipPo> updateWrapper = Wrappers.<ImFriendshipPo>lambdaUpdate()
                .eq(ImFriendshipPo::getUserId, userId)
                .eq(ImFriendshipPo::getFriendId, friendId)
                .set(ImFriendshipPo::getRemark, remark)
                .set(BasePo::getUpdateTime, DateTimeUtils.getUtcLocalDateTime());
        return super.update(updateWrapper);
    }

    @Override
    public Boolean removeOne(Long userId, Long friendId) {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        // 软删同时 bump update_time（同 updateRemark：update(Wrapper) 不触发 updateFill），
        // 让删除动作在增量游标(update_time)上留下水位，客户端游标不会因删除而「倒退/漏项」。
        Wrapper<ImFriendshipPo> updateWrapper = Wrappers.<ImFriendshipPo>lambdaUpdate()
                .eq(ImFriendshipPo::getUserId, userId)
                .eq(ImFriendshipPo::getFriendId, friendId)
                .set(BasePo::getDeleted, true)
                .set(BasePo::getDeletedTime, now)
                .set(BasePo::getUpdateTime, now);
        return super.update(updateWrapper);
    }
}

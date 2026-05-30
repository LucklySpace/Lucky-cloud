package com.xy.lucky.database.web.service;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.xy.lucky.database.web.mapper.ImFriendshipMapper;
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
    public Boolean removeOne(Long userId, Long friendId) {
        Wrapper<ImFriendshipPo> updateWrapper = Wrappers.<ImFriendshipPo>lambdaUpdate()
                .eq(ImFriendshipPo::getUserId, userId)
                .eq(ImFriendshipPo::getFriendId, friendId)
                .set(BasePo::getDeleted, true)
                .set(BasePo::getDeletedTime, LocalDateTime.now(ZoneOffset.UTC));
        return super.update(updateWrapper);
    }
}

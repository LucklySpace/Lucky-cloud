package com.xy.lucky.database.web.service;


import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.xy.lucky.database.web.mapper.ImFriendshipRequestMapper;
import com.xy.lucky.domain.BasePo;
import com.xy.lucky.domain.po.ImFriendshipRequestPo;
import com.xy.lucky.rpc.api.database.friend.ImFriendshipRequestDubboService;
import lombok.RequiredArgsConstructor;
import org.apache.dubbo.config.annotation.DubboService;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;


@DubboService
@RequiredArgsConstructor
public class ImFriendshipRequestService extends ServiceImpl<ImFriendshipRequestMapper, ImFriendshipRequestPo>
        implements ImFriendshipRequestDubboService {

    private final ImFriendshipRequestMapper imFriendshipRequestMapper;

    @Override
    public List<ImFriendshipRequestPo> queryList(Long targetId, Long minUpdateTimeMs) {
        LocalDateTime minUpdateTime = null;
        if (minUpdateTimeMs != null) {
            minUpdateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(minUpdateTimeMs), ZoneOffset.UTC);
        }
        Wrapper<ImFriendshipRequestPo> queryWrapper = Wrappers.<ImFriendshipRequestPo>lambdaQuery()
                .eq(ImFriendshipRequestPo::getTargetId, targetId);
        if (minUpdateTime != null) {
            queryWrapper = Wrappers.<ImFriendshipRequestPo>lambdaQuery()
                    .eq(ImFriendshipRequestPo::getTargetId, targetId)
                    .gt(BasePo::getUpdateTime, minUpdateTime);
        }
        return super.list(queryWrapper);
    }

    @Override
    public ImFriendshipRequestPo queryOne(Long applyId) {
        Wrapper<ImFriendshipRequestPo> queryWrapper = Wrappers.<ImFriendshipRequestPo>lambdaQuery()
                .eq(ImFriendshipRequestPo::getApplyId, applyId);
        return super.getOne(queryWrapper);
    }

    @Override
    public Boolean create(ImFriendshipRequestPo requestPo) {
        return super.save(requestPo);
    }

    @Override
    public Boolean modify(ImFriendshipRequestPo requestPo) {
        return super.updateById(requestPo);
    }

    @Override
    public Boolean modifyStatus(Long applyId, Short status) {
        Wrapper<ImFriendshipRequestPo> updateWrapper = Wrappers.<ImFriendshipRequestPo>lambdaUpdate()
                .eq(ImFriendshipRequestPo::getApplyId, applyId)
                .set(ImFriendshipRequestPo::getApplyStatus, status);
        return super.update(null, updateWrapper);
    }

    @Override
    public Boolean removeOne(Long id) {
        return super.removeById(id);
    }


}




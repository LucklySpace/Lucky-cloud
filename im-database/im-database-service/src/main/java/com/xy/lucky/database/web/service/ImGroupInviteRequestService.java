package com.xy.lucky.database.web.service;


import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.xy.lucky.database.web.mapper.ImGroupInviteRequestMapper;
import com.xy.lucky.domain.po.ImGroupInviteRequestPo;
import com.xy.lucky.rpc.api.database.group.ImGroupInviteRequestDubboService;
import lombok.RequiredArgsConstructor;
import org.apache.dubbo.config.annotation.DubboService;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

@DubboService
@RequiredArgsConstructor
public class ImGroupInviteRequestService extends ServiceImpl<ImGroupInviteRequestMapper, ImGroupInviteRequestPo> implements ImGroupInviteRequestDubboService {

    @Override
    public List<ImGroupInviteRequestPo> queryList(Long groupId, Short status, Long minUpdateTimeMs) {
        LocalDateTime minUpdateTime = null;
        if (minUpdateTimeMs != null) {
            minUpdateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(minUpdateTimeMs), ZoneOffset.UTC);
        }
        var wrapper = Wrappers.<ImGroupInviteRequestPo>lambdaQuery()
                .eq(ImGroupInviteRequestPo::getGroupId, groupId);
        if (status != null) {
            wrapper.eq(ImGroupInviteRequestPo::getInviteStatus, status);
        }
        if (minUpdateTime != null) {
            wrapper.gt(ImGroupInviteRequestPo::getUpdateTime, minUpdateTime);
        }
        return super.list(wrapper);
    }

    @Override
    public ImGroupInviteRequestPo queryOne(Long applyId) {
        Wrapper<ImGroupInviteRequestPo> queryWrapper = Wrappers.<ImGroupInviteRequestPo>lambdaQuery()
                .eq(ImGroupInviteRequestPo::getApplyId, applyId);
        return super.getOne(queryWrapper);
    }

    @Override
    public Boolean create(ImGroupInviteRequestPo imGroupInviteRequestPo) {
        return super.save(imGroupInviteRequestPo);
    }

    @Override
    public Boolean modify(ImGroupInviteRequestPo imGroupInviteRequestPo) {
        return super.updateById(imGroupInviteRequestPo);
    }

    @Override
    public Boolean removeOne(Long id) {
        return super.removeById(id);
    }

    @Override
    public Boolean createBatch(List<ImGroupInviteRequestPo> list) {
        return super.saveBatch(list);
    }
}

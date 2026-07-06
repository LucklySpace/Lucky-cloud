package com.xy.lucky.database.web.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.xy.lucky.database.web.mapper.ImGroupNoticeMapper;
import com.xy.lucky.domain.po.ImGroupNoticePo;
import com.xy.lucky.rpc.api.database.group.ImGroupNoticeDubboService;
import org.apache.dubbo.config.annotation.DubboService;
import org.springframework.util.CollectionUtils;

import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 群公告服务。
 */
@DubboService
public class ImGroupNoticeService extends ServiceImpl<ImGroupNoticeMapper, ImGroupNoticePo>
        implements ImGroupNoticeDubboService {

    @Override
    public List<ImGroupNoticePo> queryList(Long groupId) {
        return this.list(Wrappers.<ImGroupNoticePo>lambdaQuery()
                .eq(ImGroupNoticePo::getGroupId, groupId)
                .orderByDesc(ImGroupNoticePo::getIsTop)
                .orderByDesc(ImGroupNoticePo::getNoticeVersion)
                .orderByDesc(ImGroupNoticePo::getId));
    }

    @Override
    public ImGroupNoticePo queryOne(Long id) {
        return this.getById(id);
    }

    @Override
    public ImGroupNoticePo queryTopOne(Long groupId) {
        return this.getOne(Wrappers.<ImGroupNoticePo>lambdaQuery()
                .eq(ImGroupNoticePo::getGroupId, groupId)
                .eq(ImGroupNoticePo::getIsTop, (short) 1)
                .orderByDesc(ImGroupNoticePo::getNoticeVersion)
                .last("limit 1"));
    }

    @Override
    public List<ImGroupNoticePo> queryTopByGroupIds(List<Long> groupIds) {
        if (CollectionUtils.isEmpty(groupIds)) {
            return Collections.emptyList();
        }
        List<ImGroupNoticePo> notices = this.list(Wrappers.<ImGroupNoticePo>lambdaQuery()
                .in(ImGroupNoticePo::getGroupId, groupIds)
                .eq(ImGroupNoticePo::getIsTop, (short) 1));
        if (CollectionUtils.isEmpty(notices)) {
            return Collections.emptyList();
        }
        return notices.stream()
                .collect(Collectors.groupingBy(ImGroupNoticePo::getGroupId))
                .values()
                .stream()
                .map(groupNotices -> groupNotices.stream()
                        .max(Comparator
                                .comparing(ImGroupNoticePo::getNoticeVersion, Comparator.nullsFirst(Long::compareTo))
                                .thenComparing(ImGroupNoticePo::getId, Comparator.nullsFirst(Long::compareTo)))
                        .orElse(null))
                .filter(notice -> notice != null)
                .toList();
    }

    @Override
    public Boolean create(ImGroupNoticePo noticePo) {
        return this.save(noticePo);
    }

    @Override
    public Boolean modify(ImGroupNoticePo noticePo) {
        return this.updateById(noticePo);
    }

    @Override
    public Boolean removeOne(Long id) {
        return this.removeById(id);
    }
}

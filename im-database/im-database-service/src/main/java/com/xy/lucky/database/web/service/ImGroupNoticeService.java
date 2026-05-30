package com.xy.lucky.database.web.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.xy.lucky.database.web.mapper.ImGroupNoticeMapper;
import com.xy.lucky.domain.po.ImGroupNoticePo;
import com.xy.lucky.rpc.api.database.group.ImGroupNoticeDubboService;
import org.apache.dubbo.config.annotation.DubboService;

import java.util.List;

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

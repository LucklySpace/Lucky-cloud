package com.xy.lucky.database.web.service;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.xy.lucky.database.web.mapper.ImSystemNoticeMapper;
import com.xy.lucky.domain.po.ImSystemNoticePo;
import com.xy.lucky.rpc.api.database.notice.ImSystemNoticeDubboService;
import lombok.RequiredArgsConstructor;
import org.apache.dubbo.config.annotation.DubboService;

import java.util.List;

@DubboService
@RequiredArgsConstructor
public class ImSystemNoticeService extends ServiceImpl<ImSystemNoticeMapper, ImSystemNoticePo>
        implements ImSystemNoticeDubboService {

    @Override
    public ImSystemNoticePo queryOne(Long noticeId) {
        return super.getById(noticeId);
    }

    @Override
    public List<ImSystemNoticePo> queryListByIds(List<Long> noticeIds) {
        return super.listByIds(noticeIds);
    }

    @Override
    public Boolean create(ImSystemNoticePo noticePo) {
        return super.save(noticePo);
    }

    @Override
    public Boolean createBatch(List<ImSystemNoticePo> noticePoList) {
        return super.saveBatch(noticePoList);
    }

    @Override
    public Boolean modify(ImSystemNoticePo noticePo) {
        return super.updateById(noticePo);
    }

    @Override
    public Boolean removeOne(Long noticeId) {
        return super.removeById(noticeId);
    }
}


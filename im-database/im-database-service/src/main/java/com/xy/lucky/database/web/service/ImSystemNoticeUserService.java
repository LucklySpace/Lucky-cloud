package com.xy.lucky.database.web.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.xy.lucky.database.web.mapper.ImSystemNoticeUserMapper;
import com.xy.lucky.domain.po.ImSystemNoticeUserPo;
import com.xy.lucky.rpc.api.database.notice.ImSystemNoticeUserDubboService;
import lombok.RequiredArgsConstructor;
import org.apache.dubbo.config.annotation.DubboService;

import java.util.List;

@DubboService
@RequiredArgsConstructor
public class ImSystemNoticeUserService extends ServiceImpl<ImSystemNoticeUserMapper, ImSystemNoticeUserPo>
        implements ImSystemNoticeUserDubboService {

    @Override
    public ImSystemNoticeUserPo queryOne(Long id) {
        return super.getById(id);
    }

    @Override
    public List<ImSystemNoticeUserPo> queryListByUserId(Long userId, Short readStatus) {
        var wrapper = Wrappers.<ImSystemNoticeUserPo>lambdaQuery()
                .eq(ImSystemNoticeUserPo::getUserId, userId);
        if (readStatus != null) {
            wrapper.eq(ImSystemNoticeUserPo::getReadStatus, readStatus);
        }
        return super.list(wrapper);
    }

    @Override
    public Boolean create(ImSystemNoticeUserPo noticeUserPo) {
        return super.save(noticeUserPo);
    }

    @Override
    public Boolean createBatch(List<ImSystemNoticeUserPo> noticeUserPoList) {
        return super.saveBatch(noticeUserPoList);
    }

    @Override
    public Boolean modify(ImSystemNoticeUserPo noticeUserPo) {
        return super.updateById(noticeUserPo);
    }

    @Override
    public Boolean removeOne(Long id) {
        return super.removeById(id);
    }
}


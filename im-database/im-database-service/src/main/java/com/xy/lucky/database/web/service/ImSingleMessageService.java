package com.xy.lucky.database.web.service;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.xy.lucky.database.web.mapper.ImSingleMessageMapper;
import com.xy.lucky.domain.po.ImMessagePo;
import com.xy.lucky.rpc.api.database.message.ImSingleMessageDubboService;
import lombok.RequiredArgsConstructor;
import org.apache.dubbo.config.annotation.DubboService;

import java.util.List;

@DubboService
@RequiredArgsConstructor
public class ImSingleMessageService extends ServiceImpl<ImSingleMessageMapper, ImMessagePo>
        implements ImSingleMessageDubboService {

    private final ImSingleMessageMapper imSingleMessageMapper;


    @Override
    public List<ImMessagePo> queryList(Long sessionId, Long minSequence, Integer limit) {
        return imSingleMessageMapper.selectBySession(sessionId, minSequence, limit);
    }

    @Override
    public ImMessagePo queryOne(Long messageId) {
        return super.getById(messageId);
    }

    @Override
    public Long queryMaxSequenceBySession(Long sessionId) {
        return imSingleMessageMapper.selectMaxSequenceBySession(sessionId);
    }

    @Override
    public Boolean create(ImMessagePo messagePo) {
        return super.save(messagePo);
    }

    @Override
    public Boolean createBatch(List<ImMessagePo> messagePoList) {
        return super.saveBatch(messagePoList);
    }

    @Override
    public Boolean modify(ImMessagePo messagePo) {
        return super.updateById(messagePo);
    }

    @Override
    public Boolean removeOne(Long messageId) {
        return super.removeById(messageId);
    }
}

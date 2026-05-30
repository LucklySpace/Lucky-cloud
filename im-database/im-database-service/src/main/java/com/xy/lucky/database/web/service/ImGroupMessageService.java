package com.xy.lucky.database.web.service;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.xy.lucky.database.web.mapper.ImGroupMessageMapper;
import com.xy.lucky.domain.po.ImMessagePo;
import com.xy.lucky.rpc.api.database.message.ImGroupMessageDubboService;
import lombok.RequiredArgsConstructor;
import org.apache.dubbo.config.annotation.DubboService;

import java.util.List;

@DubboService
@RequiredArgsConstructor
public class ImGroupMessageService extends ServiceImpl<ImGroupMessageMapper, ImMessagePo>
        implements ImGroupMessageDubboService {

    private final ImGroupMessageMapper imGroupMessageMapper;

    @Override
    public List<ImMessagePo> queryList(Long sessionId, Long minSequence, Integer limit) {
        return imGroupMessageMapper.selectBySession(sessionId, minSequence, limit);
    }

    @Override
    public ImMessagePo queryOne(Long messageId) {
        return super.getById(messageId);
    }

    @Override
    public Long queryMaxSequenceBySession(Long sessionId) {
        return imGroupMessageMapper.selectMaxSequenceBySession(sessionId);
    }

    @Override
    public boolean create(ImMessagePo messagePo) {
        return super.save(messagePo);
    }

    @Override
    public boolean createBatch(List<ImMessagePo> messagePoList) {
        return super.saveBatch(messagePoList);
    }

    @Override
    public boolean modify(ImMessagePo messagePo) {
        return super.updateById(messagePo);
    }

    @Override
    public boolean removeOne(Long messageId) {
        return super.removeById(messageId);
    }

}

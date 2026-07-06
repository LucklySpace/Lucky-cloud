package com.xy.lucky.database.web.service;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.xy.lucky.database.web.mapper.ImSystemMessageMapper;
import com.xy.lucky.domain.po.ImSystemMessagePo;
import com.xy.lucky.rpc.api.database.message.ImSystemMessageDubboService;
import lombok.RequiredArgsConstructor;
import org.apache.dubbo.config.annotation.DubboService;

import java.util.List;

@DubboService
@RequiredArgsConstructor
public class ImSystemMessageService extends ServiceImpl<ImSystemMessageMapper, ImSystemMessagePo>
        implements ImSystemMessageDubboService {

    private final ImSystemMessageMapper imSystemMessageMapper;

    @Override
    public List<ImSystemMessagePo> queryListByToUser(Long toUserId, Long minSequence, Integer limit) {
        return imSystemMessageMapper.selectByToUser(toUserId, minSequence, limit);
    }

    @Override
    public ImSystemMessagePo queryOne(Long messageId) {
        return super.getById(messageId);
    }

    @Override
    public Long queryMaxSequenceByToUser(Long toUserId) {
        return imSystemMessageMapper.selectMaxSequenceByToUser(toUserId);
    }

    @Override
    public Boolean create(ImSystemMessagePo messagePo) {
        return super.save(messagePo);
    }

    @Override
    public Boolean createBatch(List<ImSystemMessagePo> messagePoList) {
        return super.saveBatch(messagePoList);
    }

    @Override
    public Boolean modify(ImSystemMessagePo messagePo) {
        return super.updateById(messagePo);
    }

    @Override
    public Boolean removeOne(Long messageId) {
        return super.removeById(messageId);
    }
}

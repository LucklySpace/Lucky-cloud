package com.xy.lucky.database.web.service;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.xy.lucky.database.web.mapper.ImPrivateMessageMapper;
import com.xy.lucky.domain.po.ImPrivateMessagePo;
import com.xy.lucky.rpc.api.database.message.ImPrivateMessageDubboService;
import lombok.RequiredArgsConstructor;
import org.apache.dubbo.config.annotation.DubboService;

import java.util.List;

@DubboService
@RequiredArgsConstructor
public class ImPrivateMessageService extends ServiceImpl<ImPrivateMessageMapper, ImPrivateMessagePo>
        implements ImPrivateMessageDubboService {

    private final ImPrivateMessageMapper imPrivateMessageMapper;

    @Override
    public List<ImPrivateMessagePo> queryList(Long sessionId, Long minSequence, Integer limit) {
        return imPrivateMessageMapper.selectBySession(sessionId, minSequence, limit);
    }

    @Override
    public ImPrivateMessagePo queryOne(Long messageId) {
        return super.getById(messageId);
    }

    @Override
    public ImPrivateMessagePo queryOneBySenderRequest(Long fromId, String messageTempId) {
        return imPrivateMessageMapper.selectBySenderRequest(fromId, messageTempId);
    }

    @Override
    public Long queryMaxSequenceBySession(Long sessionId) {
        return imPrivateMessageMapper.selectMaxSequenceBySession(sessionId);
    }

    @Override
    public Boolean create(ImPrivateMessagePo messagePo) {
        return super.save(messagePo);
    }

    @Override
    public Boolean createIgnoreDuplicateMessageId(ImPrivateMessagePo messagePo) {
        return imPrivateMessageMapper.insertIgnoreDuplicateMessageId(messagePo) > 0;
    }

    @Override
    public Boolean createIgnoreDuplicateRequest(ImPrivateMessagePo messagePo) {
        return imPrivateMessageMapper.insertIgnoreDuplicateRequest(messagePo) > 0;
    }

    @Override
    public Boolean createBatch(List<ImPrivateMessagePo> messagePoList) {
        return super.saveBatch(messagePoList);
    }

    @Override
    public Boolean modify(ImPrivateMessagePo messagePo) {
        return super.updateById(messagePo);
    }

    @Override
    public Boolean removeOne(Long messageId) {
        return super.removeById(messageId);
    }
}

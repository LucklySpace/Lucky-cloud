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
    public List<ImPrivateMessagePo> queryListByIds(List<Long> messageIds) {
        // 空集合守卫：MyBatis-Plus 对空 ids 会生成非法的 IN () （PG 直接报错），须提前短路
        if (messageIds == null || messageIds.isEmpty()) {
            return List.of();
        }
        return super.listByIds(messageIds);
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

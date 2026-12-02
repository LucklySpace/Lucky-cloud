package com.xy.lucky.database.web.service;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.xy.lucky.database.web.mapper.ImGroupMessageMapper;
import com.xy.lucky.domain.po.ImGroupMessagePo;
import com.xy.lucky.rpc.api.database.message.ImGroupMessageDubboService;
import lombok.RequiredArgsConstructor;
import org.apache.dubbo.config.annotation.DubboService;

import java.util.List;

@DubboService
@RequiredArgsConstructor
public class ImGroupMessageService extends ServiceImpl<ImGroupMessageMapper, ImGroupMessagePo>
        implements ImGroupMessageDubboService {

    private final ImGroupMessageMapper imGroupMessageMapper;

    @Override
    public List<ImGroupMessagePo> queryList(Long sessionId, Long minSequence, Integer limit) {
        return imGroupMessageMapper.selectBySession(sessionId, minSequence, limit);
    }

    @Override
    public ImGroupMessagePo queryOne(Long messageId) {
        return super.getById(messageId);
    }

    @Override
    public List<ImGroupMessagePo> queryListByIds(List<Long> messageIds) {
        // 空集合守卫：MyBatis-Plus 对空 ids 会生成非法的 IN () （PG 直接报错），须提前短路
        if (messageIds == null || messageIds.isEmpty()) {
            return List.of();
        }
        return super.listByIds(messageIds);
    }

    @Override
    public ImGroupMessagePo queryOneBySenderRequest(Long fromId, String messageTempId) {
        return imGroupMessageMapper.selectBySenderRequest(fromId, messageTempId);
    }

    @Override
    public Long queryMaxSequenceBySession(Long sessionId) {
        return imGroupMessageMapper.selectMaxSequenceBySession(sessionId);
    }

    @Override
    public Boolean create(ImGroupMessagePo messagePo) {
        return super.save(messagePo);
    }

    @Override
    public Boolean createIgnoreDuplicateRequest(ImGroupMessagePo messagePo) {
        return imGroupMessageMapper.insertIgnoreDuplicateRequest(messagePo) > 0;
    }

    @Override
    public Boolean createBatch(List<ImGroupMessagePo> messagePoList) {
        return super.saveBatch(messagePoList);
    }

    @Override
    public Boolean modify(ImGroupMessagePo messagePo) {
        return super.updateById(messagePo);
    }

    @Override
    public Boolean removeOne(Long messageId) {
        return super.removeById(messageId);
    }

}

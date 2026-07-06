package com.xy.lucky.database.web.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.xy.lucky.database.web.mapper.ImChatMapper;
import com.xy.lucky.domain.po.ImChatPo;
import com.xy.lucky.rpc.api.database.chat.ImChatDubboService;
import lombok.RequiredArgsConstructor;
import org.apache.dubbo.config.annotation.DubboService;
import org.springframework.util.CollectionUtils;

import java.util.Collections;
import java.util.List;

@DubboService
@RequiredArgsConstructor
public class ImChatService extends ServiceImpl<ImChatMapper, ImChatPo>
        implements ImChatDubboService {

    private final ImChatMapper imChatMapper;

    @Override
    public List<ImChatPo> queryList(Long userId, Long minLastSequence) {
        return imChatMapper.getChatList(userId, minLastSequence);
    }

    @Override
    public ImChatPo queryOne(Long userId, Long sessionId) {
        LambdaQueryWrapper<ImChatPo> wrapper = Wrappers.<ImChatPo>lambdaQuery()
                .eq(ImChatPo::getOwnerId, userId)
                .eq(ImChatPo::getSessionId, sessionId);
        return super.getOne(wrapper);
    }

    @Override
    public List<ImChatPo> queryByUserAndSessionIds(Long userId, List<Long> sessionIds) {
        if (userId == null || CollectionUtils.isEmpty(sessionIds)) {
            return Collections.emptyList();
        }
        return super.list(Wrappers.<ImChatPo>lambdaQuery()
                .eq(ImChatPo::getOwnerId, userId)
                .in(ImChatPo::getSessionId, sessionIds));
    }

    @Override
    public List<ImChatPo> queryBySessionIdAndUserIds(Long sessionId, List<Long> userIds) {
        if (sessionId == null || CollectionUtils.isEmpty(userIds)) {
            return Collections.emptyList();
        }
        return super.list(Wrappers.<ImChatPo>lambdaQuery()
                .eq(ImChatPo::getSessionId, sessionId)
                .in(ImChatPo::getOwnerId, userIds));
    }

    @Override
    public Boolean createOrModifyBatch(List<ImChatPo> chatList) {
        if (CollectionUtils.isEmpty(chatList)) {
            return true;
        }
        return super.saveOrUpdateBatch(chatList);
    }

    @Override
    public Boolean create(ImChatPo chatPo) {
        return super.save(chatPo);
    }

    @Override
    public Boolean modify(ImChatPo chatPo) {
        return super.updateById(chatPo);
    }

    @Override
    public Boolean createOrModify(ImChatPo chatPo) {
        return super.saveOrUpdate(chatPo);
    }

    @Override
    public Boolean removeOne(Long chatId) {
        return super.removeById(chatId);
    }
}

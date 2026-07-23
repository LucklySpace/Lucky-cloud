package com.xy.lucky.database.web.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.xy.lucky.database.web.mapper.ImChatMapper;
import com.xy.lucky.domain.po.ImChatPo;
import com.xy.lucky.rpc.api.database.chat.ImChatDubboService;
import lombok.RequiredArgsConstructor;
import org.apache.dubbo.config.annotation.DubboService;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.util.CollectionUtils;

import java.util.Collections;
import java.util.List;
import java.util.Optional;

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
    public Boolean incrementChatViewIfExists(ImChatPo head, boolean senderView) {
        long seq = Optional.ofNullable(head.getSequence()).orElse(0L);
        // 仅按 (owner_id, session_id) 定位并原子更新；@TableLogic 自动附加 deleted=false。
        // 用 wrapper-only update（entity=null）绕过 @Version 乐观锁，得到无冲突的原子自增。
        LambdaUpdateWrapper<ImChatPo> uw = Wrappers.<ImChatPo>lambdaUpdate()
                .eq(ImChatPo::getOwnerId, head.getOwnerId())
                .eq(ImChatPo::getSessionId, head.getSessionId())
                .set(ImChatPo::getLastMessageId, head.getLastMessageId())
                .set(ImChatPo::getLastChatTime, head.getLastChatTime())
                // sequence 取 GREATEST 防乱序回退，保护会话列表按 sequence 增量拉取的游标
                .setSql("sequence = GREATEST(sequence, " + seq + ")");
        if (senderView) {
            // 发送方自己的会话：视为已读到本条 —— 未读清零、读游标推进
            uw.setSql("read_seq = GREATEST(read_seq, " + seq + ")");
            uw.setSql("unread_count = 0");
        } else {
            // 接收方：真实未读 +1（与序号是否连续无关，天然容忍序号本地化产生的空洞）
            uw.setSql("unread_count = unread_count + 1");
        }
        return baseMapper.update(null, uw) > 0;
    }

    /**
     * 合并版原子更新：接收方未读一次 +delta（上游把短窗口内 N 条消息合并成一次刷写）；
     * 发送方视图与 {@link #incrementChatViewIfExists} 相同（已读推进、未读清零，delta 忽略）。
     */
    @Override
    public Boolean incrementChatViewBy(ImChatPo head, boolean senderView, int delta) {
        long seq = Optional.ofNullable(head.getSequence()).orElse(0L);
        LambdaUpdateWrapper<ImChatPo> uw = Wrappers.<ImChatPo>lambdaUpdate()
                .eq(ImChatPo::getOwnerId, head.getOwnerId())
                .eq(ImChatPo::getSessionId, head.getSessionId())
                .set(ImChatPo::getLastMessageId, head.getLastMessageId())
                .set(ImChatPo::getLastChatTime, head.getLastChatTime())
                .setSql("sequence = GREATEST(sequence, " + seq + ")");
        if (senderView) {
            uw.setSql("read_seq = GREATEST(read_seq, " + seq + ")");
            uw.setSql("unread_count = 0");
        } else {
            uw.setSql("unread_count = unread_count + " + Math.max(0, delta));
        }
        return baseMapper.update(null, uw) > 0;
    }

    @Override
    public Boolean createChatView(ImChatPo head) {
        try {
            return super.save(head);
        } catch (DuplicateKeyException e) {
            // 并发下另一线程已建同一 (owner_id, session_id) 视图 —— 交调用方回退为原子自增
            return false;
        }
    }

    @Override
    public Boolean removeOne(Long chatId) {
        return super.removeById(chatId);
    }
}

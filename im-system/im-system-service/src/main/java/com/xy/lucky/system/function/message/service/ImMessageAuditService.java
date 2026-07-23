package com.xy.lucky.system.function.message.service;

import com.xy.lucky.system.framework.common.service.AdminPageSupport;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xy.lucky.domain.po.ImGroupMessagePo;
import com.xy.lucky.domain.po.ImOfflineMessagePo;
import com.xy.lucky.domain.po.ImOutboxPo;
import com.xy.lucky.domain.po.ImPrivateMessagePo;
import com.xy.lucky.domain.po.ImSessionPo;
import com.xy.lucky.system.function.message.dto.MessageAuditQuery;
import com.xy.lucky.system.function.message.dto.SessionQuery;
import com.xy.lucky.system.function.message.mapper.ImGroupMessageAdminMapper;
import com.xy.lucky.system.function.message.mapper.ImOfflineMessageAdminMapper;
import com.xy.lucky.system.function.message.mapper.ImOutboxAdminMapper;
import com.xy.lucky.system.function.message.mapper.ImPrivateMessageAdminMapper;
import com.xy.lucky.system.function.message.mapper.ImSessionAdminMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ImMessageAuditService {

    private final ImPrivateMessageAdminMapper privateMessageMapper;
    private final ImGroupMessageAdminMapper groupMessageMapper;
    private final ImOfflineMessageAdminMapper offlineMessageMapper;
    private final ImSessionAdminMapper sessionMapper;
    private final ImOutboxAdminMapper outboxMapper;

    public Page<ImPrivateMessagePo> pagePrivateMessages(MessageAuditQuery query) {
        QueryWrapper<ImPrivateMessagePo> wrapper = new QueryWrapper<ImPrivateMessagePo>()
                .eq(query.messageId() != null, "message_id", query.messageId())
                .eq(query.sessionId() != null, "session_id", query.sessionId())
                .eq(query.fromUserId() != null, "from_id", query.fromUserId())
                .eq(query.toUserId() != null, "to_id", query.toUserId())
                .eq(query.contentType() != null, "message_content_type", query.contentType())
                .ge(query.startTime() != null, "message_time", query.startTime())
                .le(query.endTime() != null, "message_time", query.endTime())
                .orderByDesc("message_time");
        return AdminPageSupport.page(privateMessageMapper, wrapper, query);
    }

    public Page<ImGroupMessagePo> pageGroupMessages(MessageAuditQuery query) {
        QueryWrapper<ImGroupMessagePo> wrapper = new QueryWrapper<ImGroupMessagePo>()
                .eq(query.messageId() != null, "message_id", query.messageId())
                .eq(query.sessionId() != null, "session_id", query.sessionId())
                .eq(query.fromUserId() != null, "from_id", query.fromUserId())
                .eq(query.groupId() != null, "group_id", query.groupId())
                .eq(query.contentType() != null, "message_content_type", query.contentType())
                .ge(query.startTime() != null, "message_time", query.startTime())
                .le(query.endTime() != null, "message_time", query.endTime())
                .orderByDesc("message_time");
        return AdminPageSupport.page(groupMessageMapper, wrapper, query);
    }

    public Page<ImSessionPo> pageSessions(SessionQuery query) {
        QueryWrapper<ImSessionPo> wrapper = new QueryWrapper<ImSessionPo>()
                .eq(query.chatType() != null, "chat_type", query.chatType())
                .eq(query.groupId() != null, "group_id", query.groupId())
                .eq(query.status() != null, "session_status", query.status())
                .and(query.userId() != null, q -> q.eq("user_a_id", query.userId()).or().eq("user_b_id", query.userId()))
                .orderByDesc("update_time");
        return AdminPageSupport.page(sessionMapper, wrapper, query);
    }

    public Page<ImOfflineMessagePo> pageOfflineMessages(MessageAuditQuery query) {
        QueryWrapper<ImOfflineMessagePo> wrapper = new QueryWrapper<ImOfflineMessagePo>()
                .eq(query.toUserId() != null, "user_id", query.toUserId())
                .eq(query.messageId() != null, "message_id", query.messageId())
                .eq(query.sessionId() != null, "session_id", query.sessionId())
                .eq(query.deliveryStatus() != null, "delivery_status", query.deliveryStatus())
                .orderByDesc("create_time");
        return AdminPageSupport.page(offlineMessageMapper, wrapper, query);
    }

    public Page<ImOutboxPo> pageOutbox(MessageAuditQuery query) {
        QueryWrapper<ImOutboxPo> wrapper = new QueryWrapper<ImOutboxPo>()
                .eq(query.messageId() != null, "message_id", query.messageId())
                .eq(query.outboxStatus() != null, "outbox_status", query.outboxStatus())
                .orderByDesc("create_time");
        return AdminPageSupport.page(outboxMapper, wrapper, query);
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deletePrivateMessage(Long messageId) {
        return privateMessageMapper.deleteById(messageId) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deletePrivateMessages(List<Long> messageIds) {
        return privateMessageMapper.deleteBatchIds(messageIds) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteGroupMessage(Long messageId) {
        return groupMessageMapper.deleteById(messageId) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteGroupMessages(List<Long> messageIds) {
        return groupMessageMapper.deleteBatchIds(messageIds) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteSession(Long sessionId) {
        return sessionMapper.deleteById(sessionId) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteSessions(List<Long> sessionIds) {
        return sessionMapper.deleteBatchIds(sessionIds) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteOfflineMessage(Long id) {
        return offlineMessageMapper.deleteById(id) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteOfflineMessages(List<Long> ids) {
        return offlineMessageMapper.deleteBatchIds(ids) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteOutbox(Long id) {
        return outboxMapper.deleteById(id) > 0;
    }

    @Transactional(transactionManager = "imTransactionManager")
    public boolean deleteOutbox(List<Long> ids) {
        return outboxMapper.deleteBatchIds(ids) > 0;
    }
}

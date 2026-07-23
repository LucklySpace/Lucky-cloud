package com.xy.lucky.live.persistence;

import com.xy.lucky.core.enums.IMessageType;
import com.xy.lucky.core.model.IMGroupMessage;
import com.xy.lucky.core.model.IMSingleMessage;
import com.xy.lucky.domain.po.ImChatPo;
import com.xy.lucky.domain.po.ImGroupMemberPo;
import com.xy.lucky.domain.po.ImGroupMessagePo;
import com.xy.lucky.domain.po.ImPrivateMessagePo;
import com.xy.lucky.domain.po.ImSessionPo;
import com.xy.lucky.domain.support.ImChatViewSupport;
import com.xy.lucky.domain.support.SessionMessageHead;
import com.xy.lucky.live.mq.LiveDownlinkPublisher;
import com.xy.lucky.rpc.api.database.chat.ImChatDubboService;
import com.xy.lucky.rpc.api.database.group.ImGroupMemberDubboService;
import com.xy.lucky.rpc.api.database.message.ImGroupMessageDubboService;
import com.xy.lucky.rpc.api.database.message.ImPrivateMessageDubboService;
import com.xy.lucky.rpc.api.database.session.ImSessionDubboService;
import com.xy.lucky.rpc.api.leaf.ImBizIdDubboService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;

/**
 * 通话记录消息的自持落库与下发——im-live 不再经 im-message，而是<b>直接</b>用 im-database 的落库能力
 * （会话/消息/会话视图 Dubbo）+ Leaf 发号 + 自持下行发布器，把「通话时长 03:21 / 已取消」这类会话气泡
 * 写进双方（或群成员）的聊天里。
 *
 * <p>与 im-message 的发送口径逐字对齐，保证同一会话里通话记录与普通消息序号一致、视图未读一致：
 * <ul>
 *   <li><b>会话</b>：按 {@link ImSessionDubboService} 查/建（1:1 用 userA/B 字典序，群用 groupId）；</li>
 *   <li><b>消息ID</b>：Leaf（{@link ImBizIdDubboService#nextPrivateMessageId()}/{@code nextGroupMessageId()}），与 im-message 同源不冲突；</li>
 *   <li><b>序号</b>：{@link CallRecordSequenceRedis} 与 im-message <b>同键同脚本</b>，严格单调不重号；</li>
 *   <li><b>落库</b>：{@link ImPrivateMessageDubboService}/{@link ImGroupMessageDubboService}；</li>
 *   <li><b>会话视图</b>：复用 {@link ImChatViewSupport}（im-database-domain 共享）「自增→新建→并发回退」；</li>
 *   <li><b>下行</b>：{@link LiveDownlinkPublisher} 直投 connect（在线端实时可见）；离线端重连后经历史/会话列表看到（通话记录低频，无需实时离线补投）。</li>
 * </ul>
 * 全程在 {@link CallMessageNotifier} 的独立线程执行，任何失败只告警、绝不反噬通话。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CallRecordMessageWriter {

    private static final short SESSION_TYPE_SINGLE = 1;
    private static final short SESSION_TYPE_GROUP = 2;
    private static final short SESSION_STATUS_NORMAL = 1;
    private static final short MEMBER_STATUS_NORMAL = 1;

    @DubboReference
    private ImBizIdDubboService bizIdDubboService;
    @DubboReference
    private ImSessionDubboService sessionDubboService;
    @DubboReference
    private ImPrivateMessageDubboService privateMessageDubboService;
    @DubboReference
    private ImGroupMessageDubboService groupMessageDubboService;
    @DubboReference
    private ImChatDubboService chatDubboService;
    @DubboReference
    private ImGroupMemberDubboService groupMemberDubboService;

    private final CallRecordSequenceRedis sequenceRedis;
    private final LiveDownlinkPublisher downlinkPublisher;

    /** 1:1 通话记录：落私聊库 + 更新双方会话视图 + 下发双方。 */
    public void writeSingle(IMSingleMessage dto) {
        long from = Long.parseLong(dto.getFromId());
        long to = Long.parseLong(dto.getToId());
        ImSessionPo session = resolveOrCreateSingleSession(from, to);
        Long sessionId = session.getSessionId();

        // 先发号定序，messageTime 与发号同刻绑定，且发号前不夹任何慢 RPC（Leaf 挪到发号后）：
        // 否则本条通话记录序号会晚于「发号窗口内用户并发发送」的消息，出现序号更大(靠后)却时间更早(错位)。
        long sequence = sequenceRedis.next(sessionId, () -> privateMessageDubboService.queryMaxSequenceBySession(sessionId));
        long messageTime = System.currentTimeMillis();
        String messageId = bizIdDubboService.nextPrivateMessageId();
        dto.setMessageId(messageId);
        dto.setMessageTempId(messageId);
        dto.setSequence(sequence);
        dto.setMessageTime(messageTime);

        ImPrivateMessagePo po = new ImPrivateMessagePo();
        po.setMessageId(Long.valueOf(messageId));
        po.setSessionId(sessionId);
        po.setFromId(from);
        po.setToId(to);
        po.setMessageContentType(dto.getMessageContentType());
        po.setMessage(dto.getMessageBody());
        po.setMessageTime(toLocalDateTime(messageTime));
        po.setSequence(sequence);
        po.setMessageTempId(messageId);

        // Leaf 消息ID全局唯一，正常不会重复；createIgnoreDuplicate 兜底重复投递幂等
        privateMessageDubboService.createIgnoreDuplicateMessageId(po);

        SessionMessageHead head = SessionMessageHead.fromPrivate(po);
        upsertChatView(sessionId, from, head, true);
        upsertChatView(sessionId, to, head, false);

        downlinkPublisher.push(IMessageType.SINGLE_MESSAGE.getCode(), dto, dto.getFromId());
        downlinkPublisher.push(IMessageType.SINGLE_MESSAGE.getCode(), dto, dto.getToId());
        log.info("通话记录消息已落库+下发(单聊): sessionId={}, messageId={}, from={}, to={}, seq={}",
                sessionId, messageId, from, to, sequence);
    }

    /** 群通话记录：落群聊库 + 更新全体成员会话视图 + 下发全体成员。 */
    public void writeGroup(IMGroupMessage dto) {
        long from = Long.parseLong(dto.getFromId());
        long groupId = Long.parseLong(dto.getGroupId());
        ImSessionPo session = resolveOrCreateGroupSession(groupId);
        Long sessionId = session.getSessionId();
        List<Long> members = loadNormalMemberIds(groupId);

        // 同 writeSingle：先发号定序 + messageTime 同刻绑定 + Leaf 挪到发号后，避免序号与时间错位。
        long sequence = sequenceRedis.next(sessionId, () -> groupMessageDubboService.queryMaxSequenceBySession(sessionId));
        long messageTime = System.currentTimeMillis();
        String messageId = bizIdDubboService.nextGroupMessageId();
        dto.setMessageId(messageId);
        dto.setMessageTempId(messageId);
        dto.setSequence(sequence);
        dto.setMessageTime(messageTime);

        ImGroupMessagePo po = new ImGroupMessagePo();
        po.setMessageId(Long.valueOf(messageId));
        po.setSessionId(sessionId);
        po.setFromId(from);
        po.setGroupId(groupId);
        po.setMessageContentType(dto.getMessageContentType());
        po.setMessage(dto.getMessageBody());
        po.setMessageTime(toLocalDateTime(messageTime));
        po.setSequence(sequence);
        po.setMessageTempId(messageId);

        groupMessageDubboService.create(po);

        SessionMessageHead head = SessionMessageHead.fromGroup(po);
        // 发起人视图（已读）恒更新，即便不在成员列表里（边界防御）；其余成员未读 +1
        upsertChatView(sessionId, from, head, true);
        for (Long member : members) {
            if (!Objects.equals(member, from)) {
                upsertChatView(sessionId, member, head, false);
            }
        }
        for (Long member : members) {
            downlinkPublisher.push(IMessageType.GROUP_MESSAGE.getCode(), dto, String.valueOf(member));
        }
        log.info("通话记录消息已落库+下发(群聊): sessionId={}, messageId={}, from={}, groupId={}, members={}, seq={}",
                sessionId, messageId, from, groupId, members.size(), sequence);
    }

    /** 会话视图刷写：与 im-message ChatViewCoalescer 同「自增→新建→并发回退自增」语义。 */
    private void upsertChatView(Long sessionId, Long ownerId, SessionMessageHead head, boolean senderView) {
        ImChatPo chat = ImChatViewSupport.buildInboundHead(sessionId, ownerId, head);
        if (chat == null) {
            return;
        }
        if (Boolean.TRUE.equals(chatDubboService.incrementChatViewIfExists(chat, senderView))) {
            return;
        }
        ImChatViewSupport.initNewView(chat, senderView, bizIdDubboService::nextChatId);
        if (Boolean.TRUE.equals(chatDubboService.createChatView(chat))) {
            return;
        }
        // 并发新建竞态：他人已建，回退自增
        chatDubboService.incrementChatViewIfExists(chat, senderView);
    }

    private ImSessionPo resolveOrCreateSingleSession(long fromUserId, long toUserId) {
        ImSessionPo session = sessionDubboService.queryOneBySingleUsers(fromUserId, toUserId);
        if (session != null) {
            return session;
        }
        ImSessionPo created = new ImSessionPo()
                .setSessionId(bizIdDubboService.nextSessionId())
                .setChatType(SESSION_TYPE_SINGLE)
                .setUserAId(Math.min(fromUserId, toUserId))
                .setUserBId(Math.max(fromUserId, toUserId))
                .setSessionStatus(SESSION_STATUS_NORMAL);
        if (Boolean.TRUE.equals(sessionDubboService.create(created))) {
            return created;
        }
        ImSessionPo raced = sessionDubboService.queryOneBySingleUsers(fromUserId, toUserId);
        if (raced == null) {
            throw new IllegalStateException("创建单聊会话失败: from=" + fromUserId + ", to=" + toUserId);
        }
        return raced;
    }

    private ImSessionPo resolveOrCreateGroupSession(long groupId) {
        ImSessionPo session = sessionDubboService.queryOneByGroupId(groupId);
        if (session != null) {
            return session;
        }
        ImSessionPo created = new ImSessionPo()
                .setSessionId(bizIdDubboService.nextSessionId())
                .setChatType(SESSION_TYPE_GROUP)
                .setGroupId(groupId)
                .setSessionStatus(SESSION_STATUS_NORMAL);
        if (Boolean.TRUE.equals(sessionDubboService.create(created))) {
            return created;
        }
        ImSessionPo raced = sessionDubboService.queryOneByGroupId(groupId);
        if (raced == null) {
            throw new IllegalStateException("创建群聊会话失败: groupId=" + groupId);
        }
        return raced;
    }

    private List<Long> loadNormalMemberIds(long groupId) {
        List<ImGroupMemberPo> members = groupMemberDubboService.queryList(groupId);
        if (members == null || members.isEmpty()) {
            return List.of();
        }
        return members.stream()
                .filter(Objects::nonNull)
                .filter(m -> m.getUserId() != null)
                .filter(m -> m.getMemberStatus() == null || m.getMemberStatus() == MEMBER_STATUS_NORMAL)
                .map(ImGroupMemberPo::getUserId)
                .distinct()
                .toList();
    }

    /** epoch 毫秒 → LocalDateTime，与 im-message MessageMapper.epochMilliToLocalDateTime 同口径（UTC）。 */
    private static LocalDateTime toLocalDateTime(Long epochMilli) {
        long millis = epochMilli == null ? System.currentTimeMillis() : epochMilli;
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneOffset.UTC);
    }
}

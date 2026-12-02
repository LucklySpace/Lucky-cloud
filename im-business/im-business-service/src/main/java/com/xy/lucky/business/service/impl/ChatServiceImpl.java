package com.xy.lucky.business.service.impl;

import com.xy.lucky.business.api.dto.chat.*;
import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.business.api.vo.chat.ChatSessionListVo;
import com.xy.lucky.business.api.vo.chat.ChatSessionVo;
import com.xy.lucky.business.common.LockExecutor;
import com.xy.lucky.business.config.BusinessRpcClients;
import com.xy.lucky.business.domain.mapper.ChatMapper;
import com.xy.lucky.business.notification.NotificationCenter;
import com.xy.lucky.business.notification.NotificationEvent;
import com.xy.lucky.business.notification.NotificationEventType;
import com.xy.lucky.business.exception.ChatException;
import com.xy.lucky.business.repository.chat.ChatSessionRepository;
import com.xy.lucky.business.service.ChatService;
import com.xy.lucky.core.enums.IMessageType;
import com.xy.lucky.domain.po.ImFriendshipPo;
import com.xy.lucky.domain.po.ImGroupMemberPo;
import com.xy.lucky.domain.po.ImChatPo;
import com.xy.lucky.domain.po.ImGroupPo;
import com.xy.lucky.domain.po.ImGroupMessagePo;
import com.xy.lucky.domain.po.ImPrivateMessagePo;
import com.xy.lucky.domain.support.SessionMessageHead;
import com.xy.lucky.domain.po.ImSessionPo;
import com.xy.lucky.domain.po.ImSessionReadCursorPo;
import com.xy.lucky.domain.po.ImUserDataPo;
import com.xy.lucky.domain.support.ImSessionSupport;
import com.xy.lucky.rpc.api.message.MessageDubboService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class ChatServiceImpl implements ChatService {

    private static final String LOCK_PREFIX = "lock:chat:";

    private final LockExecutor lockExecutor;
    private final ChatMapper chatMapper;
    private final ChatSessionRepository chatSessionRepository;
    private final BusinessRpcClients businessRpcClients;
    private final NotificationCenter notificationCenter;
    /** 虚拟线程池：会话列表构建里彼此独立的批量取并行发出（构造参数名与 bean 名一致，按名注入）。 */
    private final Executor virtualThreadExecutor;

    /** 用于向用户全部在线设备推送控制消息（多端已读同步等） */
    @DubboReference
    private MessageDubboService messageDubboService;

    private static void rejectSelfSingleChat(Long fromId, Long toId) {
        try {
            ImSessionSupport.validateSingleUsers(fromId, toId);
        } catch (IllegalArgumentException ex) {
            throw new ChatException(ex.getMessage());
        }
    }

    @Override
    public ChatSessionListVo list(ChatListDto request) {
        List<ImChatPo> chatList = chatSessionRepository.listChatsByUserAndSequence(request.getOwnerId(), request.getSequence());
        if (CollectionUtils.isEmpty(chatList)) {
            return chatMapper.toListVo(Collections.emptyList());
        }
        ChatBuildContext context = buildContext(chatList, request.getOwnerId());
        List<ChatSessionVo> sessions = chatList.stream()
                .map(chatPo -> buildSessionVo(chatPo, context))
                .filter(vo -> vo.getChatId() != null && vo.getSessionId() != null)
                .toList();
        return chatMapper.toListVo(sessions);
    }

    @Override
    public void read(ChatReadDto request) {
        if (request.getOwnerId() == null || request.getToId() == null || request.getChatType() == null) {
            throw new ChatException(ResultCode.PARAM_ERROR, "参数不完整");
        }
        IMessageType type = IMessageType.getByCode(request.getChatType());
        if (type == null) {
            throw new ChatException(ResultCode.CHAT_MESSAGE_TYPE_UNSUPPORTED, "不支持的消息类型");
        }
        Long sessionId = resolveSessionId(request.getOwnerId(), request.getToId(), type);
        Long readSequence = Optional.ofNullable(request.getSequence()).orElse(0L);

        // 先确认调用者确有该会话（chat 行按 owner 存在）：群聊 resolveSessionId 仅按 groupId 找 session、
        // 不校验成员身份，若非成员（无 chat 行）就直接返回，不写读游标，避免任意 groupId 堆积垃圾游标。
        ImChatPo chatPo = chatSessionRepository.findChat(request.getOwnerId(), sessionId);
        if (chatPo == null) {
            return;
        }

        chatSessionRepository.createOrModifyReadCursor(
                new ImSessionReadCursorPo()
                        .setOwnerId(request.getOwnerId())
                        .setSessionId(sessionId)
                        .setReadSeq(readSequence)
        );

        long effectiveRead = Math.max(Optional.ofNullable(chatPo.getReadSeq()).orElse(0L), readSequence);
        // 已读即清零：未读为真实计数（收到消息时 DB 侧原子 +1 维护），不再用 lastSequence - readSeq 减法
        // ——序号本地化(block-size>1)会产生序号空洞，减法会虚高未读。读游标 effectiveRead 单调推进供多端同步。
        long unread = 0L;
        chatSessionRepository.modifyChat(
                new ImChatPo()
                        .setChatId(chatPo.getChatId())
                        .setReadSeq(effectiveRead)
                        .setUnreadCount(unread)
        );

        broadcastReadCursor(request, sessionId, effectiveRead, unread);
    }

    /**
     * 多端已读同步：把已读游标推送到该用户的所有在线设备，使各端未读一致清除。
     * 广播失败仅告警、不影响已读落库（最终一致由下次拉取兜底）。
     */
    private void broadcastReadCursor(ChatReadDto request, Long sessionId, long readSeq, long unread) {
        if (request.getOwnerId() == null) {
            return;
        }
        Map<String, Object> notice = new HashMap<>(6);
        notice.put("sessionId", sessionId);
        notice.put("toId", request.getToId());
        notice.put("chatType", request.getChatType());
        notice.put("readSeq", readSeq);
        notice.put("unread", unread);
        notice.put("timestamp", System.currentTimeMillis());
        try {
            messageDubboService.pushRealtimeToUser(
                    IMessageType.READ_CURSOR_UPDATED.getCode(), notice, String.valueOf(request.getOwnerId()));
        } catch (Exception e) {
            log.warn("会话已读同步通知失败: event=business.chat action=notify-read-cursor status=degraded ownerId={} sessionId={} reason={}",
                    request.getOwnerId(), sessionId, e.getMessage());
        }
    }

    /**
     * 会话级多端同步：业主在某端改会话（设置/新建/清空）后，向该业主全部在线设备广播一条业务通知，
     * 其余端据 {@code conversation.*} 前缀刷新本地会话列表（刷新式，与好友/群通知同一机制）。
     * 广播失败仅告警——最终一致由下次拉取兜底。
     */
    private void broadcastConversationSync(Long ownerId, NotificationEventType type,
                                           Long sessionId, Map<String, Object> extra) {
        if (ownerId == null || type == null) {
            return;
        }
        try {
            notificationCenter.notify(String.valueOf(ownerId), NotificationEvent.of(type)
                    .requestId(type.type() + ":" + sessionId + ":" + System.currentTimeMillis())
                    .entity("conversation", sessionId)
                    .attribute("sessionId", sessionId)
                    .attributes(extra)
                    .build());
        } catch (Exception e) {
            log.warn("会话多端同步通知失败: event=business.chat action=notify-conversation status=degraded ownerId={} sessionId={} type={} reason={}",
                    ownerId, sessionId, type, e.getMessage());
        }
    }

    @Override
    public ChatSessionVo create(ChatCreateDto request) {
        String lockKey = LOCK_PREFIX + "create:" + request.getOwnerId() + ":" + request.getToId() + ":" + request.getChatType();
        return lockExecutor.execute(lockKey, () -> {
            IMessageType type = IMessageType.getByCode(request.getChatType());
            if (type == null) {
                throw new ChatException(ResultCode.CHAT_MESSAGE_TYPE_UNSUPPORTED, "不支持的消息类型");
            }
            if (type == IMessageType.SINGLE_MESSAGE) {
                rejectSelfSingleChat(request.getOwnerId(), request.getToId());
            }
            Long sessionId = resolveOrCreateSessionId(request.getOwnerId(), request.getToId(), type);
            ImChatPo existing = chatSessionRepository.findChat(request.getOwnerId(), sessionId);
            ImChatPo chatPo = existing != null
                    ? existing
                    : createNewChat(request.getOwnerId(), sessionId, request);
            if (existing == null) {
                // 仅真正新建时广播，避免「打开已存在会话」的重复噪声
                broadcastConversationSync(request.getOwnerId(),
                        NotificationEventType.CONVERSATION_CREATED, sessionId, null);
                log.info("会话创建成功: event=business.chat action=create status=success ownerId={} sessionId={} chatType={}",
                        request.getOwnerId(), sessionId, request.getChatType());
            } else {
                log.debug("会话创建命中已有记录: event=business.chat action=create status=idempotent ownerId={} sessionId={} chatType={}",
                        request.getOwnerId(), sessionId, request.getChatType());
            }
            return requireSessionVo(chatPo);
        });
    }

    @Override
    public ChatSessionVo one(Long ownerId, Long sessionId) {
        ImChatPo chatPo = Optional.ofNullable(chatSessionRepository.findChat(ownerId, sessionId))
                .orElseThrow(() -> new ChatException(ResultCode.CHAT_NOT_FOUND, "会话不存在"));
        return requireSessionVo(chatPo);
    }

    @Override
    public ChatSessionVo updateSettings(ChatUpdateDto request) {
        if (request.getOwnerId() == null) {
            throw new ChatException(ResultCode.PARAM_ERROR, "参数不完整");
        }
        if (request.getIsMute() == null && request.getIsTop() == null) {
            throw new ChatException(ResultCode.CHAT_SETTING_REQUIRED, "请指定要更新的设置项");
        }

        Long sessionId = resolveSessionIdForUpdate(
                request.getOwnerId(), request.getSessionId(), request.getToId(), request.getChatType());
        String lockKey = LOCK_PREFIX + "update:" + request.getOwnerId() + ":" + sessionId;
        return lockExecutor.execute(lockKey, () -> {
            ImChatPo chatPo = Optional.ofNullable(chatSessionRepository.findChat(request.getOwnerId(), sessionId))
                    .orElseThrow(() -> new ChatException(ResultCode.CHAT_NOT_FOUND, "会话不存在"));

            ImChatPo update = chatMapper.toPatchPo(chatPo.getChatId(), request);
            if (request.getIsMute() != null) {
                chatPo.setIsMute(request.getIsMute().shortValue());
            }
            if (request.getIsTop() != null) {
                chatPo.setIsTop(request.getIsTop().shortValue());
            }
            if (!chatSessionRepository.modifyChat(update)) {
                throw new ChatException(ResultCode.CHAT_OPERATION_FAILED, "更新会话设置失败");
            }
            log.info("会话设置更新成功: event=business.chat action=update-settings status=success ownerId={} sessionId={} isTop={} isMute={}",
                    request.getOwnerId(), sessionId, request.getIsTop(), request.getIsMute());
            Map<String, Object> attrs = new HashMap<>(4);
            attrs.put("isTop", chatPo.getIsTop());
            attrs.put("isMute", chatPo.getIsMute());
            broadcastConversationSync(request.getOwnerId(),
                    NotificationEventType.CONVERSATION_SETTING_UPDATED, sessionId, attrs);
            ImChatPo refreshed = chatSessionRepository.findChat(request.getOwnerId(), sessionId);
            return requireSessionVo(refreshed != null ? refreshed : chatPo);
        });
    }

    @Override
    public void clearHistory(ChatClearDto request) {
        if (request.getOwnerId() == null) {
            throw new ChatException(ResultCode.PARAM_ERROR, "参数不完整");
        }
        Long sessionId = resolveSessionIdForUpdate(
                request.getOwnerId(), request.getSessionId(), request.getToId(), request.getChatType());
        String lockKey = LOCK_PREFIX + "clear:" + request.getOwnerId() + ":" + sessionId;
        lockExecutor.execute(lockKey, () -> {
            ImChatPo chatPo = Optional.ofNullable(chatSessionRepository.findChat(request.getOwnerId(), sessionId))
                    .orElseThrow(() -> new ChatException(ResultCode.CHAT_NOT_FOUND, "会话不存在"));
            long lastSequence = Optional.ofNullable(chatPo.getSequence()).orElse(0L);
            chatSessionRepository.createOrModifyReadCursor(
                    new ImSessionReadCursorPo()
                            .setOwnerId(request.getOwnerId())
                            .setSessionId(sessionId)
                            .setReadSeq(lastSequence)
            );
            ImChatPo patch = new ImChatPo()
                    .setChatId(chatPo.getChatId())
                    .setUnreadCount(0L)
                    .setReadSeq(lastSequence);
            if (!chatSessionRepository.modifyChat(patch)) {
                throw new ChatException(ResultCode.CHAT_OPERATION_FAILED, "清空会话记录失败");
            }
            log.info("会话记录清空成功: event=business.chat action=clear-history status=success ownerId={} sessionId={} readSeq={}",
                    request.getOwnerId(), sessionId, lastSequence);
            broadcastConversationSync(request.getOwnerId(),
                    NotificationEventType.CONVERSATION_CLEARED, sessionId, null);
            return null;
        });
    }

    private ImChatPo createNewChat(Long userId, Long sessionId, ChatCreateDto request) {
        ImChatPo chatPo = chatMapper.toNewChatPo(userId, sessionId, request)
                .setChatId(businessRpcClients.getBizIdService().nextChatId());
        if (chatSessionRepository.createChat(chatPo)) {
            return chatPo;
        }
        ImChatPo existing = chatSessionRepository.findChat(userId, sessionId);
        if (existing != null) {
            return existing;
        }
        throw new ChatException(ResultCode.CHAT_OPERATION_FAILED, "创建会话失败");
    }

    private ChatSessionVo buildSessionVo(ImChatPo chatPo) {
        return buildSessionVo(chatPo, null);
    }

    private ChatSessionVo buildSessionVo(ImChatPo chatPo, ChatBuildContext context) {
        if (chatPo == null) {
            return new ChatSessionVo();
        }
        ImSessionPo session = Optional.ofNullable(context)
                .map(ChatBuildContext::sessions)
                .map(m -> m.get(chatPo.getSessionId()))
                .orElseGet(() -> chatSessionRepository.findSession(chatPo.getSessionId()));
        if (session == null) {
            return new ChatSessionVo();
        }
        IMessageType type = resolveSessionMessageType(session);
        if (type == null) {
            return new ChatSessionVo();
        }
        return switch (type) {
            case SINGLE_MESSAGE -> buildSingleSessionVo(chatPo, session, context);
            case GROUP_MESSAGE -> buildGroupSessionVo(chatPo, session, context);
            default -> new ChatSessionVo();
        };
    }

    private ChatSessionVo buildSingleSessionVo(ImChatPo chatPo, ImSessionPo session, ChatBuildContext context) {
        if (ImSessionSupport.isInvalidSelfSession(session)) {
            return new ChatSessionVo();
        }
        Long ownerId = chatPo.getOwnerId();
        Long targetUserId = ImSessionSupport.resolvePeerUserId(session, ownerId);
        if (targetUserId == null || targetUserId.equals(ownerId)) {
            return new ChatSessionVo();
        }
        ImUserDataPo user = loadUser(context, targetUserId);
        SessionMessageHead lastMessage = fetchLastMessage(chatPo, session.getSessionId(), IMessageType.SINGLE_MESSAGE, context);
        return chatMapper.toSessionVo(
                chatPo,
                IMessageType.SINGLE_MESSAGE.getCode(),
                targetUserId,
                user != null ? user.getUserId() : null,
                // 会话标题按统一显示口径：我给他的备注 > 他的昵称
                resolveDisplayName(loadFriendRemark(context, ownerId, targetUserId),
                        user != null ? user.getNickname() : null),
                user != null ? user.getAvatar() : null,
                lastMessage
        );
    }

    private ChatSessionVo buildGroupSessionVo(ImChatPo chatPo, ImSessionPo session, ChatBuildContext context) {
        Long groupId = session.getGroupId();
        ImGroupPo group = groupId == null ? null : loadGroup(context, groupId);
        SessionMessageHead lastMessage = fetchLastMessage(chatPo, session.getSessionId(), IMessageType.GROUP_MESSAGE, context);
        return chatMapper.toSessionVo(
                chatPo,
                IMessageType.GROUP_MESSAGE.getCode(),
                groupId,
                group != null ? group.getGroupId() : null,
                // 会话标题按统一显示口径：我给这个群的私有备注 > 全群共享的群名称
                resolveDisplayName(loadGroupRemark(context, chatPo.getOwnerId(), groupId),
                        group != null ? group.getGroupName() : null),
                group != null ? group.getGroupAvatar() : null,
                lastMessage
        );
    }

    /**
     * 会话标题的显示口径：<b>我的叫法压过公共叫法</b>——单聊「好友备注 > 昵称」、群聊「我的群备注 > 群名」。
     * 与三端 resolveFriendName/resolveGroupName 同口径。空白视为未设置（清空写 NULL，但往返可能变空串）。
     */
    private String resolveDisplayName(String myRemark, String publicName) {
        return StringUtils.hasText(myRemark) ? myRemark.trim() : publicName;
    }

    /** 取「我给该好友的备注」：列表路径走 context 里批量备好的表；单会话路径（context 为 null）才回源一次。 */
    private String loadFriendRemark(ChatBuildContext context, Long ownerId, Long friendId) {
        if (context != null) {
            return context.friendRemarks().get(friendId);
        }
        return Optional.ofNullable(chatSessionRepository.listFriendships(ownerId, List.of(friendId)))
                .orElseGet(Collections::emptyList).stream()
                .filter(Objects::nonNull)
                .map(ImFriendshipPo::getRemark)
                // remark 可为空（未设备注）；不过滤则 findFirst 对 null 首元素会 Optional.of(null) 抛 NPE
                .filter(Objects::nonNull)
                .findFirst()
                .orElse(null);
    }

    /** 取「我给该群的备注」：同上，列表路径零回源。群备注私有，故必须按 ownerId 取。 */
    private String loadGroupRemark(ChatBuildContext context, Long ownerId, Long groupId) {
        if (context != null) {
            return context.groupRemarks().get(groupId);
        }
        return Optional.ofNullable(chatSessionRepository.listMyMemberships(ownerId, List.of(groupId)))
                .orElseGet(Collections::emptyList).stream()
                .filter(Objects::nonNull)
                .map(ImGroupMemberPo::getRemark)
                // 群备注可为空（未设备注）；不过滤则 findFirst 对 null 首元素会 Optional.of(null) 抛 NPE
                .filter(Objects::nonNull)
                .findFirst()
                .orElse(null);
    }

    private ImUserDataPo loadUser(ChatBuildContext context, Long userId) {
        return Optional.ofNullable(context)
                .map(ChatBuildContext::users)
                .map(m -> m.get(userId))
                .orElseGet(() -> chatSessionRepository.findUserData(userId));
    }

    private ImGroupPo loadGroup(ChatBuildContext context, Long groupId) {
        return Optional.ofNullable(context)
                .map(ChatBuildContext::groups)
                .map(m -> m.get(groupId))
                .orElseGet(() -> chatSessionRepository.findGroup(groupId));
    }

    private SessionMessageHead fetchLastMessage(ImChatPo chatPo, Long sessionId, IMessageType type, ChatBuildContext context) {
        // 常规路径：列表构建已按 last_message_id 批量预取，直接命中（未命中=该消息已删，无摘要）
        Long lastMessageId = chatPo.getLastMessageId();
        if (context != null && lastMessageId != null && lastMessageId > 0) {
            return context.lastMessages().get(lastMessageId);
        }
        // 回退路径：单会话构建（context 为空）或历史行未回填 last_message_id 时，按序号单查
        Long lastSequence = Optional.ofNullable(chatPo.getSequence()).orElse(0L);
        if (lastSequence <= 0) {
            return null;
        }
        if (type == IMessageType.SINGLE_MESSAGE) {
            List<ImPrivateMessagePo> last = chatSessionRepository.listPrivateMessages(sessionId, lastSequence - 1, 1);
            return CollectionUtils.isEmpty(last) ? null : SessionMessageHead.fromPrivate(last.get(0));
        }
        List<ImGroupMessagePo> last = chatSessionRepository.listGroupMessages(sessionId, lastSequence - 1, 1);
        return CollectionUtils.isEmpty(last) ? null : SessionMessageHead.fromGroup(last.get(0));
    }

    private ChatBuildContext buildContext(List<ImChatPo> chatList, Long ownerId) {
        List<Long> sessionIds = chatList.stream()
                .map(ImChatPo::getSessionId)
                .filter(id -> id != null && id > 0)
                .distinct()
                .toList();
        Map<Long, ImSessionPo> sessionMap = Optional.ofNullable(chatSessionRepository.listSessionsByIds(sessionIds))
                .orElseGet(Collections::emptyList)
                .stream()
                .collect(Collectors.toMap(ImSessionPo::getSessionId, Function.identity(), (a, b) -> a));

        Set<Long> userIds = new HashSet<>();
        Set<Long> groupIds = new HashSet<>();
        // 每会话最后一条消息改为按主键批量取（chat.last_message_id 由写路径维护），消灭逐会话查询的 N+1
        List<Long> privateLastIds = new ArrayList<>();
        List<Long> groupLastIds = new ArrayList<>();
        for (ImChatPo chat : chatList) {
            ImSessionPo s = sessionMap.get(chat.getSessionId());
            if (s == null || s.getChatType() == null) {
                continue;
            }
            if (ImSessionSupport.isInvalidSelfSession(s)) {
                continue;
            }
            Long lastMsgId = chat.getLastMessageId();
            if (ImSessionSupport.isSingleSession(s)) {
                Long targetUserId = ImSessionSupport.resolvePeerUserId(s, ownerId);
                if (targetUserId != null) {
                    userIds.add(targetUserId);
                }
                if (lastMsgId != null && lastMsgId > 0) {
                    privateLastIds.add(lastMsgId);
                }
            } else if (ImSessionSupport.isGroupSession(s) && s.getGroupId() != null) {
                groupIds.add(s.getGroupId());
                if (lastMsgId != null && lastMsgId > 0) {
                    groupLastIds.add(lastMsgId);
                }
            }
        }

        // 分类完成后，以下 6 次批量取只依赖上面算好的 id 集、彼此独立：并行发出把「6 波串行 RTT」压成「1 波」，
        // 这是会话列表在消灭 N+1 之后的主要剩余成本。承载在虚拟线程池上，阻塞等待不占事件循环。
        CompletableFuture<Map<Long, ImUserDataPo>> userF = supplyAsync(() -> fetchUserMap(userIds));
        CompletableFuture<Map<Long, ImGroupPo>> groupF = supplyAsync(() -> fetchGroupMap(groupIds));
        CompletableFuture<Map<Long, String>> friendRemarkF = supplyAsync(() -> fetchFriendRemarks(ownerId, userIds));
        CompletableFuture<Map<Long, String>> groupRemarkF = supplyAsync(() -> fetchGroupRemarks(ownerId, groupIds));
        CompletableFuture<Map<Long, SessionMessageHead>> lastMsgF = supplyAsync(() -> fetchLastMessages(privateLastIds, groupLastIds));
        try {
            CompletableFuture.allOf(userF, groupF, friendRemarkF, groupRemarkF, lastMsgF).join();
        } catch (CompletionException e) {
            // 保持与串行版一致的异常语义：把并行包装层剥掉，抛出底层业务/RPC 异常
            throw e.getCause() instanceof RuntimeException re ? re : e;
        }

        return new ChatBuildContext(sessionMap, userF.join(), groupF.join(),
                friendRemarkF.join(), groupRemarkF.join(), lastMsgF.join());
    }

    private <T> CompletableFuture<T> supplyAsync(Supplier<T> supplier) {
        return CompletableFuture.supplyAsync(supplier, virtualThreadExecutor);
    }

    private Map<Long, ImUserDataPo> fetchUserMap(Set<Long> userIds) {
        if (CollectionUtils.isEmpty(userIds)) {
            return Collections.emptyMap();
        }
        return Optional.ofNullable(chatSessionRepository.listUserDataByIds(new ArrayList<>(userIds)))
                .orElseGet(Collections::emptyList).stream()
                .collect(Collectors.toMap(ImUserDataPo::getUserId, Function.identity(), (a, b) -> a));
    }

    private Map<Long, ImGroupPo> fetchGroupMap(Set<Long> groupIds) {
        if (CollectionUtils.isEmpty(groupIds)) {
            return Collections.emptyMap();
        }
        return Optional.ofNullable(chatSessionRepository.listGroupsByIds(new ArrayList<>(groupIds)))
                .orElseGet(Collections::emptyList).stream()
                .collect(Collectors.toMap(ImGroupPo::getGroupId, Function.identity(), (a, b) -> a));
    }

    /** 会话标题按统一显示口径：好友备注 > 昵称，故一次性批量取本人对这些好友的备注。 */
    private Map<Long, String> fetchFriendRemarks(Long ownerId, Set<Long> userIds) {
        if (CollectionUtils.isEmpty(userIds)) {
            return Collections.emptyMap();
        }
        return Optional.ofNullable(chatSessionRepository.listFriendships(ownerId, new ArrayList<>(userIds)))
                .orElseGet(Collections::emptyList).stream()
                .filter(f -> f != null && f.getFriendId() != null && StringUtils.hasText(f.getRemark()))
                .collect(Collectors.toMap(ImFriendshipPo::getFriendId, ImFriendshipPo::getRemark, (a, b) -> a));
    }

    /** 会话标题按统一显示口径：我的群备注 > 群名，故一次性批量取本人在这些群的私有备注。 */
    private Map<Long, String> fetchGroupRemarks(Long ownerId, Set<Long> groupIds) {
        if (CollectionUtils.isEmpty(groupIds)) {
            return Collections.emptyMap();
        }
        return Optional.ofNullable(chatSessionRepository.listMyMemberships(ownerId, new ArrayList<>(groupIds)))
                .orElseGet(Collections::emptyList).stream()
                .filter(m -> m != null && m.getGroupId() != null && StringUtils.hasText(m.getRemark()))
                .collect(Collectors.toMap(ImGroupMemberPo::getGroupId, ImGroupMemberPo::getRemark, (a, b) -> a));
    }

    /** 两次批量取代替 N 次单查：messageId 是全局唯一雪花，两类消息合入同一张 id→摘要表不冲突。 */
    private Map<Long, SessionMessageHead> fetchLastMessages(List<Long> privateLastIds, List<Long> groupLastIds) {
        Map<Long, SessionMessageHead> lastMessages = new HashMap<>();
        for (ImPrivateMessagePo m : Optional.ofNullable(chatSessionRepository.listPrivateMessagesByIds(privateLastIds))
                .orElseGet(Collections::emptyList)) {
            if (m != null && m.getMessageId() != null) {
                lastMessages.put(m.getMessageId(), SessionMessageHead.fromPrivate(m));
            }
        }
        for (ImGroupMessagePo m : Optional.ofNullable(chatSessionRepository.listGroupMessagesByIds(groupLastIds))
                .orElseGet(Collections::emptyList)) {
            if (m != null && m.getMessageId() != null) {
                lastMessages.put(m.getMessageId(), SessionMessageHead.fromGroup(m));
            }
        }
        return lastMessages;
    }

    private Long resolveSessionId(Long fromId, Long toId, IMessageType type) {
        return switch (type) {
            case SINGLE_MESSAGE -> Optional.ofNullable(chatSessionRepository.findSessionBySingleUsers(fromId, toId))
                    .map(ImSessionPo::getSessionId)
                    .orElseThrow(() -> new ChatException(ResultCode.CHAT_NOT_FOUND, "会话不存在"));
            case GROUP_MESSAGE -> Optional.ofNullable(chatSessionRepository.findSessionByGroupId(toId))
                    .map(ImSessionPo::getSessionId)
                    .orElseThrow(() -> new ChatException(ResultCode.CHAT_NOT_FOUND, "会话不存在"));
            default -> throw new ChatException(ResultCode.CHAT_MESSAGE_TYPE_UNSUPPORTED, "不支持的消息类型");
        };
    }

    private IMessageType resolveSessionMessageType(ImSessionPo session) {
        if (session == null || session.getChatType() == null) {
            return null;
        }
        if (ImSessionSupport.isSingleSession(session)) {
            return IMessageType.SINGLE_MESSAGE;
        }
        if (ImSessionSupport.isGroupSession(session)) {
            return IMessageType.GROUP_MESSAGE;
        }
        return IMessageType.getByCode(session.getChatType().intValue());
    }

    private Long resolveOrCreateSessionId(Long fromId, Long toId, IMessageType type) {
        if (type == IMessageType.SINGLE_MESSAGE) {
            rejectSelfSingleChat(fromId, toId);
            ImSessionPo existing = chatSessionRepository.findSessionBySingleUsers(fromId, toId);
            if (existing != null) {
                return existing.getSessionId();
            }
            Long sessionId = businessRpcClients.getBizIdService().nextSessionId();
            ImSessionPo created = ImSessionSupport.buildSingleSession(sessionId, fromId, toId);
            if (chatSessionRepository.createSession(created)) {
                return sessionId;
            }
            existing = chatSessionRepository.findSessionBySingleUsers(fromId, toId);
            if (existing != null) {
                return existing.getSessionId();
            }
            throw new ChatException(ResultCode.CHAT_OPERATION_FAILED, "创建会话失败");
        }
        if (type == IMessageType.GROUP_MESSAGE) {
            ImSessionPo existing = chatSessionRepository.findSessionByGroupId(toId);
            if (existing != null) {
                return existing.getSessionId();
            }
            Long sessionId = businessRpcClients.getBizIdService().nextSessionId();
            ImSessionPo created = ImSessionSupport.buildGroupSession(sessionId, toId);
            if (chatSessionRepository.createSession(created)) {
                return sessionId;
            }
            existing = chatSessionRepository.findSessionByGroupId(toId);
            if (existing != null) {
                return existing.getSessionId();
            }
            throw new ChatException(ResultCode.CHAT_OPERATION_FAILED, "创建会话失败");
        }
        throw new ChatException(ResultCode.CHAT_MESSAGE_TYPE_UNSUPPORTED, "不支持的消息类型");
    }

    private Long resolveSessionIdForUpdate(Long fromId, Long sessionId, Long toId, Integer chatType) {
        if (sessionId != null) {
            return sessionId;
        }
        if (toId != null && chatType != null) {
            IMessageType type = IMessageType.getByCode(chatType);
            if (type == null) {
                throw new ChatException(ResultCode.CHAT_MESSAGE_TYPE_UNSUPPORTED, "不支持的消息类型");
            }
            return resolveSessionId(fromId, toId, type);
        }
        throw new ChatException(ResultCode.PARAM_ERROR, "参数不完整：需提供 sessionId 或 toId+chatType");
    }

    private ChatSessionVo requireSessionVo(ImChatPo chatPo) {
        ChatSessionVo vo = buildSessionVo(chatPo);
        if (vo.getChatId() == null || vo.getSessionId() == null) {
            throw new ChatException(ResultCode.CHAT_NOT_FOUND, "会话不存在");
        }
        return vo;
    }

    /**
     * 会话列表组装上下文：按 owner 一次性备好，避免逐会话回源。
     *
     * <p>{@code friendRemarks}/{@code groupRemarks} 是<b>私有</b>数据（仅 owner 本人那份），
     * 逐个请求者不同——绝不可跨 owner 缓存复用。
     *
     * @param friendRemarks 好友ID → 我给他的备注
     * @param groupRemarks  群ID → 我给这个群的备注
     */
    private record ChatBuildContext(Map<Long, ImSessionPo> sessions, Map<Long, ImUserDataPo> users,
                                    Map<Long, ImGroupPo> groups,
                                    Map<Long, String> friendRemarks,
                                    Map<Long, String> groupRemarks,
                                    Map<Long, SessionMessageHead> lastMessages) {
    }
}

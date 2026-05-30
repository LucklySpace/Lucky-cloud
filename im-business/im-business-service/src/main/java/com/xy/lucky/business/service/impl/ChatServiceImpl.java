package com.xy.lucky.business.service.impl;

import com.xy.lucky.business.common.LeafIdGenerator;
import com.xy.lucky.business.common.LockExecutor;
import com.xy.lucky.business.config.IdGeneratorConstant;
import com.xy.lucky.business.domain.dto.ChatDto;
import com.xy.lucky.business.domain.mapper.ChatBeanMapper;
import com.xy.lucky.business.domain.vo.ChatVo;
import com.xy.lucky.business.exception.ChatException;
import com.xy.lucky.business.repository.chat.ChatSessionRepository;
import com.xy.lucky.business.service.ChatService;
import com.xy.lucky.core.enums.IMessageType;
import com.xy.lucky.domain.po.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class ChatServiceImpl implements ChatService {

    private static final String LOCK_PREFIX = "lock:chat:";
    private static final short SESSION_TYPE_SINGLE = 1;
    private static final short SESSION_TYPE_GROUP = 2;

    private final LockExecutor lockExecutor;
    private final ChatBeanMapper chatBeanMapper;
    private final LeafIdGenerator leafIdGenerator;
    private final ChatSessionRepository chatSessionRepository;

    @Override
    public List<ChatVo> list(ChatDto dto) {
        List<ImChatPo> chatList = chatSessionRepository.listChatsByUserAndSequence(dto.getFromId(), dto.getSequence());
        if (CollectionUtils.isEmpty(chatList)) {
            return Collections.emptyList();
        }
        ChatBuildContext context = buildContext(chatList, dto.getFromId());
        return chatList.stream().map(chatPo -> buildChatVo(chatPo, context)).toList();
    }

    @Override
    public void read(ChatDto dto) {
        if (dto.getFromId() == null || dto.getToId() == null || dto.getChatType() == null) {
            throw new ChatException("参数不完整");
        }
        IMessageType type = IMessageType.getByCode(dto.getChatType());
        if (type == null) {
            throw new ChatException("不支持的消息类型");
        }
        Long sessionId = resolveSessionId(dto.getFromId(), dto.getToId(), type);
        Long readSequence = Optional.ofNullable(dto.getSequence()).orElse(0L);

        chatSessionRepository.createOrModifyReadCursor(
                new ImSessionReadCursorPo()
                        .setUserId(dto.getFromId())
                        .setSessionId(sessionId)
                        .setReadSequence(readSequence)
        );

        ImChatPo chatPo = chatSessionRepository.findChat(dto.getFromId(), sessionId);
        if (chatPo == null) {
            return;
        }

        Long lastSequence = Optional.ofNullable(chatPo.getLastSequence()).orElse(0L);
        long effectiveRead = Math.max(Optional.ofNullable(chatPo.getReadSequence()).orElse(0L), readSequence);
        long unreadCount = Math.max(0L, lastSequence - effectiveRead);
        chatSessionRepository.modifyChat(
                new ImChatPo()
                        .setChatId(chatPo.getChatId())
                        .setReadSequence(effectiveRead)
                        .setUnreadCount(unreadCount)
        );
    }

    @Override
    public ChatVo create(ChatDto dto) {
        String lockKey = LOCK_PREFIX + "create:" + dto.getFromId() + ":" + dto.getToId() + ":" + dto.getChatType();
        return lockExecutor.execute(lockKey, () -> {
            IMessageType type = IMessageType.getByCode(dto.getChatType());
            if (type == null) {
                throw new ChatException("不支持的消息类型");
            }
            Long sessionId = resolveOrCreateSessionId(dto.getFromId(), dto.getToId(), type);
            ImChatPo chatPo = Optional.ofNullable(chatSessionRepository.findChat(dto.getFromId(), sessionId))
                    .orElseGet(() -> createNewChat(dto.getFromId(), sessionId, dto));
            return enrichChatVo(chatPo, type);
        });
    }

    @Override
    public ChatVo one(Long ownerId, Long sessionId) {
        return Optional.ofNullable(chatSessionRepository.findChat(ownerId, sessionId))
                .map(this::buildChatVo)
                .orElseGet(ChatVo::new);
    }

    private ImChatPo createNewChat(Long userId, Long sessionId, ChatDto dto) {
        ImChatPo chatPo = new ImChatPo()
                .setChatId(leafIdGenerator.nextLong(IdGeneratorConstant.chat_id))
                .setUserId(userId)
                .setSessionId(sessionId)
                .setIsMute((short) Optional.ofNullable(dto.getIsMute()).orElse(0).intValue())
                .setIsTop((short) Optional.ofNullable(dto.getIsTop()).orElse(0).intValue())
                .setLastSequence(0L)
                .setReadSequence(0L)
                .setUnreadCount(0L);

        if (!chatSessionRepository.createChat(chatPo)) {
            throw new ChatException("创建会话失败");
        }
        return chatPo;
    }

    private ChatVo buildChatVo(ImChatPo chatPo) {
        return buildChatVo(chatPo, null);
    }

    private ChatVo buildChatVo(ImChatPo chatPo, ChatBuildContext context) {
        if (chatPo == null) {
            return new ChatVo();
        }
        ImSessionPo session = Optional.ofNullable(context)
                .map(ChatBuildContext::sessions)
                .map(m -> m.get(chatPo.getSessionId()))
                .orElseGet(() -> chatSessionRepository.findSession(chatPo.getSessionId()));
        if (session == null) {
            return new ChatVo();
        }
        IMessageType type = session.getSessionType() == null ? null : IMessageType.getByCode(session.getSessionType().intValue());
        if (type == null) {
            return new ChatVo();
        }
        return switch (type) {
            case SINGLE_MESSAGE -> buildSingleChatVo(chatPo, session, context);
            case GROUP_MESSAGE -> buildGroupChatVo(chatPo, session, context);
            default -> new ChatVo();
        };
    }

    private ChatVo buildSingleChatVo(ImChatPo chatPo, ImSessionPo session, ChatBuildContext context) {
        ChatVo vo = chatBeanMapper.toChatVo(chatPo);
        Long ownerId = chatPo.getUserId();
        Long targetUserId = resolveSingleTargetUserId(session, ownerId);
        vo.setChatType(IMessageType.SINGLE_MESSAGE.getCode());
        vo.setToId(targetUserId);
        if (targetUserId == null) {
            return vo;
        }

        ImUserDataPo user = Optional.ofNullable(context)
                .map(ChatBuildContext::users)
                .map(m -> m.get(targetUserId))
                .orElseGet(() -> chatSessionRepository.findUserData(targetUserId));
        if (user != null) {
            vo.setId(user.getUserId());
            vo.setName(user.getNickname());
            vo.setAvatar(user.getAvatar());
        }

        enrichLastMessage(vo, chatPo, session.getSessionId(), IMessageType.SINGLE_MESSAGE);
        return vo;
    }

    private ChatVo buildGroupChatVo(ImChatPo chatPo, ImSessionPo session, ChatBuildContext context) {
        ChatVo vo = chatBeanMapper.toChatVo(chatPo);
        Long groupId = session.getGroupId();
        vo.setChatType(IMessageType.GROUP_MESSAGE.getCode());
        vo.setToId(groupId);
        if (groupId == null) {
            return vo;
        }

        ImGroupPo group = Optional.ofNullable(context)
                .map(ChatBuildContext::groups)
                .map(m -> m.get(groupId))
                .orElseGet(() -> chatSessionRepository.findGroup(groupId));
        if (group != null) {
            vo.setId(group.getGroupId());
            vo.setName(group.getGroupName());
            vo.setAvatar(group.getGroupAvatar());
        }

        enrichLastMessage(vo, chatPo, session.getSessionId(), IMessageType.GROUP_MESSAGE);
        return vo;
    }

    private void enrichLastMessage(ChatVo vo, ImChatPo chatPo, Long sessionId, IMessageType type) {
        Long lastSequence = Optional.ofNullable(chatPo.getLastSequence()).orElse(0L);
        if (lastSequence <= 0) {
            return;
        }
        List<ImMessagePo> last = type == IMessageType.SINGLE_MESSAGE
                ? chatSessionRepository.listSingleMessages(sessionId, lastSequence - 1, 1)
                : chatSessionRepository.listGroupMessages(sessionId, lastSequence - 1, 1);
        if (CollectionUtils.isEmpty(last)) {
            return;
        }
        ImMessagePo msg = last.get(0);
        vo.setMessage(msg.getMessageBody());
        vo.setMessageContentType(msg.getMessageType() != null ? msg.getMessageType().intValue() : null);
        vo.setMessageTime(msg.getMessageTime());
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
        for (ImChatPo chat : chatList) {
            ImSessionPo s = sessionMap.get(chat.getSessionId());
            if (s == null || s.getSessionType() == null) {
                continue;
            }
            if (isSingleSession(s)) {
                Long targetUserId = resolveSingleTargetUserId(s, ownerId);
                if (targetUserId != null) {
                    userIds.add(targetUserId);
                }
            } else if (isGroupSession(s) && s.getGroupId() != null) {
                groupIds.add(s.getGroupId());
            }
        }

        Map<Long, ImUserDataPo> userMap = Collections.emptyMap();
        if (!CollectionUtils.isEmpty(userIds)) {
            userMap = Optional.ofNullable(chatSessionRepository.listUserDataByIds(new ArrayList<>(userIds)))
                    .orElseGet(Collections::emptyList)
                    .stream()
                    .collect(Collectors.toMap(ImUserDataPo::getUserId, Function.identity(), (a, b) -> a));
        }
        Map<Long, ImGroupPo> groupMap = Collections.emptyMap();
        if (!CollectionUtils.isEmpty(groupIds)) {
            groupMap = Optional.ofNullable(chatSessionRepository.listGroupsByIds(new ArrayList<>(groupIds)))
                    .orElseGet(Collections::emptyList)
                    .stream()
                    .collect(Collectors.toMap(ImGroupPo::getGroupId, Function.identity(), (a, b) -> a));
        }

        return new ChatBuildContext(sessionMap, userMap, groupMap);
    }

    private ChatVo enrichChatVo(ImChatPo chatPo, IMessageType type) {
        ImSessionPo session = chatSessionRepository.findSession(chatPo.getSessionId());
        if (session == null) {
            return new ChatVo();
        }
        return buildChatVo(chatPo, new ChatBuildContext(Map.of(session.getSessionId(), session), new HashMap<>(), new HashMap<>()));
    }

    private Long resolveSessionId(Long fromId, Long toId, IMessageType type) {
        return switch (type) {
            case SINGLE_MESSAGE -> Optional.ofNullable(chatSessionRepository.findSessionBySingleUsers(fromId, toId))
                    .map(ImSessionPo::getSessionId)
                    .orElseThrow(() -> new ChatException("会话不存在"));
            case GROUP_MESSAGE -> Optional.ofNullable(chatSessionRepository.findSessionByGroupId(toId))
                    .map(ImSessionPo::getSessionId)
                    .orElseThrow(() -> new ChatException("会话不存在"));
            default -> throw new ChatException("不支持的消息类型");
        };
    }

    private Long resolveOrCreateSessionId(Long fromId, Long toId, IMessageType type) {
        if (type == IMessageType.SINGLE_MESSAGE) {
            ImSessionPo existing = chatSessionRepository.findSessionBySingleUsers(fromId, toId);
            if (existing != null) {
                return existing.getSessionId();
            }
            Long sessionId = leafIdGenerator.nextLong(IdGeneratorConstant.session_id);
            ImSessionPo created = new ImSessionPo()
                    .setSessionId(sessionId)
                    .setSessionType(SESSION_TYPE_SINGLE)
                    .setUserAId(Math.min(fromId, toId))
                    .setUserBId(Math.max(fromId, toId))
                    .setSessionStatus((short) 1);
            if (!chatSessionRepository.createSession(created)) {
                throw new ChatException("创建会话失败");
            }
            return sessionId;
        }
        if (type == IMessageType.GROUP_MESSAGE) {
            ImSessionPo existing = chatSessionRepository.findSessionByGroupId(toId);
            if (existing != null) {
                return existing.getSessionId();
            }
            Long sessionId = leafIdGenerator.nextLong(IdGeneratorConstant.session_id);
            ImSessionPo created = new ImSessionPo()
                    .setSessionId(sessionId)
                    .setSessionType(SESSION_TYPE_GROUP)
                    .setGroupId(toId)
                    .setSessionStatus((short) 1);
            if (!chatSessionRepository.createSession(created)) {
                throw new ChatException("创建会话失败");
            }
            return sessionId;
        }
        throw new ChatException("不支持的消息类型");
    }

    private Long resolveSingleTargetUserId(ImSessionPo session, Long ownerId) {
        if (session == null || ownerId == null) {
            return null;
        }
        Long a = session.getUserAId();
        Long b = session.getUserBId();
        if (a == null || b == null) {
            return null;
        }
        return ownerId.equals(a) ? b : a;
    }

    /**
     * 判断是否为单聊会话。
     */
    private boolean isSingleSession(ImSessionPo session) {
        return session != null && Optional.ofNullable(session.getSessionType()).orElse((short) 0) == SESSION_TYPE_SINGLE;
    }

    /**
     * 判断是否为群聊会话。
     */
    private boolean isGroupSession(ImSessionPo session) {
        return session != null && Optional.ofNullable(session.getSessionType()).orElse((short) 0) == SESSION_TYPE_GROUP;
    }

    private record ChatBuildContext(Map<Long, ImSessionPo> sessions, Map<Long, ImUserDataPo> users,
                                    Map<Long, ImGroupPo> groups) {
    }
}

package com.xy.lucky.message.service.impl;

import com.xy.lucky.core.enums.IMessageContentType;
import com.xy.lucky.core.enums.IMessageReadStatus;
import com.xy.lucky.core.enums.IMessageType;
import com.xy.lucky.core.model.IMGroupAction;
import com.xy.lucky.core.model.IMGroupMessage;
import com.xy.lucky.core.model.IMSingleMessage;
import com.xy.lucky.core.model.IMVideoMessage;
import com.xy.lucky.core.model.IMessage;
import com.xy.lucky.core.model.IMessageAction;
import com.xy.lucky.domain.po.ImChatPo;
import com.xy.lucky.domain.po.ImGroupMemberPo;
import com.xy.lucky.domain.po.ImMessagePo;
import com.xy.lucky.domain.po.ImSessionPo;
import com.xy.lucky.message.common.LeafIdGenerator;
import com.xy.lucky.message.config.IdGeneratorConstant;
import com.xy.lucky.message.domain.dto.ChatDto;
import com.xy.lucky.message.domain.mapper.MessageBeanMapper;
import com.xy.lucky.message.exception.GroupException;
import com.xy.lucky.message.exception.MessageException;
import com.xy.lucky.message.message.MessageLifecycleOrchestrator;
import com.xy.lucky.message.repository.MessageDataRepository;
import com.xy.lucky.message.service.MessageService;
import com.xy.lucky.message.service.MuteService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.locks.LockSupport;

/**
 * 消息服务实现。
 * 统一承接消息落库、会话解析、聊天视图回写以及实时分发编排。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MessageServiceImpl implements MessageService {

    private static final short SESSION_TYPE_SINGLE = 1;
    private static final short SESSION_TYPE_GROUP = 2;
    private static final short SESSION_STATUS_NORMAL = 1;
    private static final short CHAT_SWITCH_OFF = 0;
    private static final short GROUP_ROLE_OWNER = 1;
    private static final short GROUP_ROLE_ADMIN = 2;
    private static final String SESSION_SEQUENCE_KEY_PREFIX = "im:message:session:sequence:";
    private static final String SESSION_SEQUENCE_INIT_LOCK_KEY_PREFIX = "im:message:session:sequence:init:";
    private static final Duration SESSION_SEQUENCE_INIT_LOCK_TTL = Duration.ofSeconds(5);

    private final MessageLifecycleOrchestrator messageLifecycleOrchestrator;
    private final MessageBeanMapper messageBeanMapper;
    private final MuteService muteService;
    private final RedisTemplate<String, Object> redisTemplate;
    private final LeafIdGenerator leafIdGenerator;
    private final MessageDataRepository messageDataRepository;

    @Override
    public IMSingleMessage sendSingleMessage(IMSingleMessage singleMessageDto) {
        validateSingleMessage(singleMessageDto);
        if (muteService.isMutedInPrivate(singleMessageDto.getFromId(), singleMessageDto.getToId())) {
            throw new MessageException("当前会话已被禁言");
        }

        Long fromUserId = parseRequiredLong(singleMessageDto.getFromId(), "fromId");
        Long toUserId = parseRequiredLong(singleMessageDto.getToId(), "toId");
        ImSessionPo session = resolveOrCreateSingleSession(fromUserId, toUserId);

        prepareMessage(singleMessageDto);
        ImMessagePo messagePo = messageBeanMapper.toImSingleMessagePo(singleMessageDto);
        messagePo.setMessageId(parseRequiredLong(singleMessageDto.getMessageId(), "messageId"));
        messagePo.setSessionId(session.getSessionId());
        messagePo.setSequence(nextSequence(session.getSessionId(), false));
        if (!messageDataRepository.createSingleMessage(messagePo)) {
            throw new MessageException("单聊消息保存失败");
        }

        singleMessageDto.setSequence(messagePo.getSequence());
        updateSingleChatViews(session.getSessionId(), messagePo, fromUserId, toUserId);

        List<String> targetUserIds = distinctUsers(List.of(singleMessageDto.getFromId(), singleMessageDto.getToId()));
        messageLifecycleOrchestrator.dispatch(singleMessageDto.getMessageType(), singleMessageDto, targetUserIds, singleMessageDto.getMessageId());
        log.info("单聊消息发送成功: sessionId={}, messageId={}, fromId={}, toId={}",
                session.getSessionId(), singleMessageDto.getMessageId(), singleMessageDto.getFromId(), singleMessageDto.getToId());
        return singleMessageDto;
    }

    @Override
    public IMGroupMessage sendGroupMessage(IMGroupMessage groupMessageDto) {
        validateGroupMessage(groupMessageDto);
        if (muteService.isMutedInGroup(groupMessageDto.getGroupId(), groupMessageDto.getFromId())) {
            throw new GroupException("当前群聊已被禁言");
        }

        Long groupId = parseRequiredLong(groupMessageDto.getGroupId(), "groupId");
        Long fromUserId = parseRequiredLong(groupMessageDto.getFromId(), "fromId");
        ImSessionPo session = resolveOrCreateGroupSession(groupId);
        List<Long> memberIds = loadNormalGroupMemberIds(groupId);
        if (CollectionUtils.isEmpty(memberIds)) {
            throw new GroupException("群组不存在或无有效成员");
        }

        prepareMessage(groupMessageDto);
        ImMessagePo messagePo = messageBeanMapper.toImGroupMessagePo(groupMessageDto);
        messagePo.setMessageId(parseRequiredLong(groupMessageDto.getMessageId(), "messageId"));
        messagePo.setSessionId(session.getSessionId());
        messagePo.setSequence(nextSequence(session.getSessionId(), true));
        if (!messageDataRepository.createGroupMessage(messagePo)) {
            throw new GroupException("群聊消息保存失败");
        }

        groupMessageDto.setSequence(messagePo.getSequence());
        List<String> targetUserIds = memberIds.stream().map(String::valueOf).distinct().toList();
        groupMessageDto.setToList(targetUserIds);
        updateGroupChatViews(session.getSessionId(), messagePo, fromUserId, memberIds);

        messageLifecycleOrchestrator.dispatch(groupMessageDto.getMessageType(), groupMessageDto, targetUserIds, groupMessageDto.getMessageId());
        log.info("群聊消息发送成功: sessionId={}, groupId={}, messageId={}, memberCount={}",
                session.getSessionId(), groupId, groupMessageDto.getMessageId(), targetUserIds.size());
        return groupMessageDto;
    }

    @Override
    public void sendVideoMessage(IMVideoMessage videoMessageDto) {
        if (videoMessageDto == null) {
            throw new MessageException("视频消息不能为空");
        }
        if (!StringUtils.hasText(videoMessageDto.getFromId()) || !StringUtils.hasText(videoMessageDto.getToId())) {
            throw new MessageException("视频消息发送人或接收人不能为空");
        }
        String messageId = StringUtils.hasText(videoMessageDto.getMessageId())
                ? videoMessageDto.getMessageId()
                : leafIdGenerator.nextString(IdGeneratorConstant.video_message_id);
        videoMessageDto.setMessageId(messageId);
        messageLifecycleOrchestrator.dispatch(IMessageType.VIDEO_MESSAGE.getCode(), videoMessageDto,
                distinctUsers(List.of(videoMessageDto.getFromId(), videoMessageDto.getToId())), messageId);
        log.info("视频消息已下发: messageId={}, fromId={}, toId={}", messageId, videoMessageDto.getFromId(), videoMessageDto.getToId());
    }

    @Override
    public void sendGroupAction(IMGroupAction groupActionDto) {
        validateGroupAction(groupActionDto);

        Long groupId = parseRequiredLong(groupActionDto.getGroupId(), "groupId");
        Long fromUserId = parseRequiredLong(groupActionDto.getFromId(), "fromId");
        ImSessionPo session = resolveOrCreateGroupSession(groupId);
        List<Long> memberIds = loadNormalGroupMemberIds(groupId);
        if (CollectionUtils.isEmpty(memberIds)) {
            throw new GroupException("群组不存在或无有效成员");
        }

        prepareMessage(groupActionDto);
        ImMessagePo messagePo = new ImMessagePo()
                .setMessageId(parseRequiredLong(groupActionDto.getMessageId(), "messageId"))
                .setSessionId(session.getSessionId())
                .setFromUserId(fromUserId)
                .setMessageType(toShort(groupActionDto.getMessageContentType()))
                .setMessageBody(messageBeanMapper.messageBodyToObject(groupActionDto.getMessageBody()))
                .setMessageTime(messageBeanMapper.epochMilliToLocalDateTime(groupActionDto.getMessageTime()))
                .setSequence(nextSequence(session.getSessionId(), true))
                .setClientMessageId(groupActionDto.getMessageTempId())
                .setExt(messageBeanMapper.mapToObject(groupActionDto.getExtra()));
        if (!messageDataRepository.createGroupMessage(messagePo)) {
            throw new GroupException("群操作消息保存失败");
        }

        groupActionDto.setSequence(messagePo.getSequence());
        List<String> targetUserIds = resolveGroupActionTargets(groupActionDto, memberIds);
        groupActionDto.setToList(targetUserIds);
        updateGroupChatViews(session.getSessionId(), messagePo, fromUserId, targetUserIds.stream()
                .map(userId -> parseRequiredLong(userId, "toList userId"))
                .toList());

        messageLifecycleOrchestrator.dispatch(IMessageType.GROUP_OPERATION.getCode(), groupActionDto, targetUserIds, groupActionDto.getMessageId());
        log.info("群操作消息发送成功: sessionId={}, groupId={}, messageId={}, targetCount={}",
                session.getSessionId(), groupId, groupActionDto.getMessageId(), targetUserIds.size());
    }

    @Override
    public void recallMessage(IMessageAction dto) {
        validateMessageAction(dto);
        prepareMessage(dto);
        Integer messageContentType = Optional.ofNullable(dto.getMessageContentType())
                .orElseThrow(() -> new MessageException("消息操作类型不能为空"));
        switch (messageContentType) {
            case 453 -> handleRecallAction(dto);
            case 451 -> handleEditAction(dto);
            default -> throw new MessageException("暂不支持的消息操作类型: " + messageContentType);
        }
    }

    private void handleRecallAction(IMessageAction dto) {
        IMessage.RecallMessageBody recallBody = extractRecallBody(dto);
        ImMessagePo originalMessage = loadTargetMessage(dto, recallBody.getMessageId());
        if (isRecalled(originalMessage)) {
            log.info("消息已处于撤回状态，忽略重复撤回: targetMessageId={}", originalMessage.getMessageId());
            return;
        }
        ensureRecallPermission(dto, originalMessage);
        persistRecallState(dto, recallBody, originalMessage);
        dispatchMessageAction(dto, recallBody.getMessageId(), "撤回");
    }

    private void handleEditAction(IMessageAction dto) {
        IMessage.EditMessageBody editBody = extractEditBody(dto);
        ImMessagePo originalMessage = loadTargetMessage(dto, editBody.getMessageId());
        if (isRecalled(originalMessage)) {
            throw new MessageException("已撤回消息不支持编辑");
        }
        ensureEditPermission(dto, editBody, originalMessage);
        persistEditState(dto, editBody, originalMessage);
        dispatchMessageAction(dto, editBody.getMessageId(), "编辑");
    }

    private void dispatchMessageAction(IMessageAction dto, String targetMessageId, String actionName) {
        List<String> targetUserIds = resolveActionTargets(dto);
        if (CollectionUtils.isEmpty(targetUserIds)) {
            throw new MessageException("消息操作目标不能为空");
        }
        messageLifecycleOrchestrator.dispatch(IMessageType.MESSAGE_OPERATION.getCode(), dto, targetUserIds, dto.getMessageId());
        log.info("消息{}成功: actionMessageId={}, targetMessageId={}, targetCount={}",
                actionName, dto.getMessageId(), targetMessageId, targetUserIds.size());
    }

    @Override
    public void acknowledge(String messageId, String userId) {
        messageLifecycleOrchestrator.acknowledge(messageId, userId);
    }

    @Override
    public void replayOfflineMessages(String userId) {
        messageLifecycleOrchestrator.replayOfflineMessages(userId);
    }

    @Override
    public List<ImMessagePo> singleList(ChatDto chatDto) {
        validateChatQuery(chatDto);
        return Optional.ofNullable(messageDataRepository.listSingleMessages(
                        chatDto.getSessionId(),
                        Optional.ofNullable(chatDto.getMinSequence()).orElse(0L),
                        normalizeLimit(chatDto.getLimit())))
                .orElseGet(List::of);
    }

    @Override
    public List<ImMessagePo> groupList(ChatDto chatDto) {
        validateChatQuery(chatDto);
        return Optional.ofNullable(messageDataRepository.listGroupMessages(
                        chatDto.getSessionId(),
                        Optional.ofNullable(chatDto.getMinSequence()).orElse(0L),
                        normalizeLimit(chatDto.getLimit())))
                .orElseGet(List::of);
    }

    private void validateSingleMessage(IMSingleMessage dto) {
        if (dto == null) {
            throw new MessageException("单聊消息不能为空");
        }
        if (!StringUtils.hasText(dto.getFromId()) || !StringUtils.hasText(dto.getToId())) {
            throw new MessageException("发送人或接收人不能为空");
        }
    }

    private void validateGroupMessage(IMGroupMessage dto) {
        if (dto == null) {
            throw new GroupException("群聊消息不能为空");
        }
        if (!StringUtils.hasText(dto.getFromId()) || !StringUtils.hasText(dto.getGroupId())) {
            throw new GroupException("发送人或群组不能为空");
        }
    }

    private void validateGroupAction(IMGroupAction dto) {
        if (dto == null) {
            throw new GroupException("群操作消息不能为空");
        }
        if (!StringUtils.hasText(dto.getFromId()) || !StringUtils.hasText(dto.getGroupId())) {
            throw new GroupException("发送人或群组不能为空");
        }
    }

    private void validateMessageAction(IMessageAction dto) {
        if (dto == null) {
            throw new MessageException("消息操作不能为空");
        }
        if (!StringUtils.hasText(dto.getFromId())) {
            throw new MessageException("消息操作者不能为空");
        }
        if (!StringUtils.hasText(dto.getToId()) && !StringUtils.hasText(dto.getGroupId())) {
            throw new MessageException("消息操作目标不能为空");
        }
        if (dto.getMessageBody() == null) {
            throw new MessageException("消息操作体不能为空");
        }
    }

    private void validateChatQuery(ChatDto chatDto) {
        if (chatDto == null || chatDto.getSessionId() == null) {
            throw new MessageException("会话ID不能为空");
        }
    }

    private void prepareMessage(IMessage message) {
        if (message == null) {
            return;
        }
        if (!StringUtils.hasText(message.getMessageId())) {
            message.setMessageId(nextMessageId(message));
        }
        if (!StringUtils.hasText(message.getMessageTempId())) {
            message.setMessageTempId(message.getMessageId());
        }
        if (message.getMessageTime() == null) {
            message.setMessageTime(System.currentTimeMillis());
        }
        if (message.getReadStatus() == null) {
            message.setReadStatus(IMessageReadStatus.UNREAD.getCode());
        }
    }

    private ImSessionPo resolveOrCreateSingleSession(Long fromUserId, Long toUserId) {
        ImSessionPo session = messageDataRepository.findSessionBySingleUsers(fromUserId, toUserId);
        if (session != null) {
            return session;
        }
        Long sessionId = leafIdGenerator.nextLong(IdGeneratorConstant.session_id);
        ImSessionPo created = new ImSessionPo()
                .setSessionId(sessionId)
                .setSessionType(SESSION_TYPE_SINGLE)
                .setUserAId(Math.min(fromUserId, toUserId))
                .setUserBId(Math.max(fromUserId, toUserId))
                .setSessionStatus(SESSION_STATUS_NORMAL);
        if (!messageDataRepository.createSession(created)) {
            throw new MessageException("创建单聊会话失败");
        }
        return created;
    }

    private ImSessionPo resolveOrCreateGroupSession(Long groupId) {
        ImSessionPo session = messageDataRepository.findSessionByGroupId(groupId);
        if (session != null) {
            return session;
        }
        Long sessionId = leafIdGenerator.nextLong(IdGeneratorConstant.session_id);
        ImSessionPo created = new ImSessionPo()
                .setSessionId(sessionId)
                .setSessionType(SESSION_TYPE_GROUP)
                .setGroupId(groupId)
                .setSessionStatus(SESSION_STATUS_NORMAL);
        if (!messageDataRepository.createSession(created)) {
            throw new GroupException("创建群聊会话失败");
        }
        return created;
    }

    private List<Long> loadNormalGroupMemberIds(Long groupId) {
        return Optional.ofNullable(messageDataRepository.listGroupMembers(groupId))
                .orElseGet(List::of)
                .stream()
                .filter(Objects::nonNull)
                .filter(member -> member.getUserId() != null)
                .filter(member -> member.getMemberStatus() == null || member.getMemberStatus() == SESSION_STATUS_NORMAL)
                .map(ImGroupMemberPo::getUserId)
                .distinct()
                .toList();
    }

    private void updateSingleChatViews(Long sessionId, ImMessagePo messagePo, Long fromUserId, Long toUserId) {
        updateChatView(sessionId, fromUserId, messagePo, true);
        updateChatView(sessionId, toUserId, messagePo, false);
    }

    private void updateGroupChatViews(Long sessionId, ImMessagePo messagePo, Long fromUserId, Collection<Long> memberIds) {
        for (Long memberId : memberIds) {
            updateChatView(sessionId, memberId, messagePo, Objects.equals(memberId, fromUserId));
        }
    }

    /**
     * 统一回写用户会话视图，保证 `im-business` 查询会话列表时能读到最新摘要与未读数。
     */
    private void updateChatView(Long sessionId, Long userId, ImMessagePo messagePo, boolean senderView) {
        if (sessionId == null || userId == null || messagePo == null) {
            return;
        }
        ImChatPo existing = messageDataRepository.findChat(userId, sessionId);
        long currentReadSequence = existing == null ? 0L : Optional.ofNullable(existing.getReadSequence()).orElse(0L);
        long readSequence = senderView ? Optional.ofNullable(messagePo.getSequence()).orElse(0L) : currentReadSequence;
        long lastSequence = Optional.ofNullable(messagePo.getSequence()).orElse(0L);
        long unreadCount = Math.max(0L, lastSequence - readSequence);
        LocalDateTime lastChatTime = Optional.ofNullable(messagePo.getMessageTime())
                .orElse(LocalDateTime.now(ZoneOffset.UTC));

        ImChatPo chatPo = new ImChatPo()
                .setChatId(existing == null ? leafIdGenerator.nextLong(IdGeneratorConstant.chat_id) : existing.getChatId())
                .setUserId(userId)
                .setSessionId(sessionId)
                .setIsMute(existing == null ? CHAT_SWITCH_OFF : existing.getIsMute())
                .setIsTop(existing == null ? CHAT_SWITCH_OFF : existing.getIsTop())
                .setLastMessageId(messagePo.getMessageId())
                .setLastSequence(lastSequence)
                .setReadSequence(readSequence)
                .setUnreadCount(unreadCount)
                .setLastChatTime(lastChatTime);

        if (!messageDataRepository.createOrModifyChat(chatPo)) {
            throw new MessageException("更新会话视图失败");
        }
    }

    private List<String> resolveActionTargets(IMessageAction action) {
        if (StringUtils.hasText(action.getGroupId())) {
            Long groupId = parseRequiredLong(action.getGroupId(), "groupId");
            return loadNormalGroupMemberIds(groupId).stream().map(String::valueOf).toList();
        }
        if (StringUtils.hasText(action.getToId())) {
            return distinctUsers(List.of(action.getFromId(), action.getToId()));
        }
        return List.of();
    }

    private List<String> resolveGroupActionTargets(IMGroupAction action, Collection<Long> memberIds) {
        List<String> validMembers = memberIds.stream().map(String::valueOf).toList();
        if (CollectionUtils.isEmpty(action.getToList())) {
            return validMembers;
        }
        return action.getToList().stream()
                .filter(validMembers::contains)
                .distinct()
                .toList();
    }

    private int normalizeLimit(Integer limit) {
        if (limit == null) {
            return 200;
        }
        return Math.max(1, Math.min(limit, 200));
    }

    private Long nextSequence(Long sessionId, boolean groupSession) {
        String key = SESSION_SEQUENCE_KEY_PREFIX + sessionId;
        ensureSequenceInitialized(sessionId, key, groupSession);
        ValueOperations<String, Object> valueOperations = redisTemplate.opsForValue();
        Long next = valueOperations.increment(key);
        if (next == null || next <= 0) {
            throw new MessageException("生成消息序列失败");
        }
        return next;
    }

    private void ensureSequenceInitialized(Long sessionId, String key, boolean groupSession) {
        if (Boolean.TRUE.equals(redisTemplate.hasKey(key))) {
            return;
        }
        String lockKey = SESSION_SEQUENCE_INIT_LOCK_KEY_PREFIX + sessionId;
        ValueOperations<String, Object> valueOperations = redisTemplate.opsForValue();
        for (int attempt = 0; attempt < 5; attempt++) {
            if (Boolean.TRUE.equals(redisTemplate.hasKey(key))) {
                return;
            }
            Boolean locked = valueOperations.setIfAbsent(lockKey, "1", SESSION_SEQUENCE_INIT_LOCK_TTL);
            if (Boolean.TRUE.equals(locked)) {
                try {
                    if (!Boolean.TRUE.equals(redisTemplate.hasKey(key))) {
                        valueOperations.set(key, loadPersistedMaxSequence(sessionId, groupSession));
                    }
                    return;
                } finally {
                    redisTemplate.delete(lockKey);
                }
            }
            LockSupport.parkNanos(Duration.ofMillis(10).toNanos());
        }
        valueOperations.setIfAbsent(key, loadPersistedMaxSequence(sessionId, groupSession));
    }

    private Long loadPersistedMaxSequence(Long sessionId, boolean groupSession) {
        Long maxSequence = groupSession
                ? messageDataRepository.maxSequenceForGroupSession(sessionId)
                : messageDataRepository.maxSequenceForSingleSession(sessionId);
        return Optional.ofNullable(maxSequence).orElse(0L);
    }

    private String nextMessageId(IMessage message) {
        if (message instanceof IMGroupAction) {
            return leafIdGenerator.nextString(IdGeneratorConstant.group_action_id);
        }
        if (message instanceof IMGroupMessage) {
            return leafIdGenerator.nextString(IdGeneratorConstant.group_message_id);
        }
        if (message instanceof IMSingleMessage) {
            return leafIdGenerator.nextString(IdGeneratorConstant.private_message_id);
        }
        if (message instanceof IMVideoMessage) {
            return leafIdGenerator.nextString(IdGeneratorConstant.video_message_id);
        }
        if (message instanceof IMessageAction) {
            return leafIdGenerator.nextString(IdGeneratorConstant.message_action_id);
        }
        return leafIdGenerator.nextString(IdGeneratorConstant.private_message_id);
    }

    private List<String> distinctUsers(Collection<String> userIds) {
        return new ArrayList<>(new LinkedHashSet<>(userIds.stream()
                .filter(StringUtils::hasText)
                .toList()));
    }

    private IMessage.RecallMessageBody extractRecallBody(IMessageAction action) {
        if (action.getMessageBody() instanceof IMessage.RecallMessageBody recallBody) {
            return recallBody;
        }
        throw new MessageException("消息操作体必须为撤回消息体");
    }

    private IMessage.EditMessageBody extractEditBody(IMessageAction action) {
        if (action.getMessageBody() instanceof IMessage.EditMessageBody editBody) {
            return editBody;
        }
        throw new MessageException("消息操作体必须为编辑消息体");
    }

    private ImMessagePo loadTargetMessage(IMessageAction action, String targetMessageIdValue) {
        Long targetMessageId = parseRequiredLong(targetMessageIdValue, "targetMessageId");
        if (StringUtils.hasText(action.getGroupId())) {
            Long groupId = parseRequiredLong(action.getGroupId(), "groupId");
            ImMessagePo messagePo = Optional.ofNullable(messageDataRepository.findGroupMessage(targetMessageId))
                    .orElseThrow(() -> new MessageException("待撤回消息不存在"));
            ImSessionPo session = Optional.ofNullable(messageDataRepository.findSession(messagePo.getSessionId()))
                    .orElseThrow(() -> new MessageException("消息所属会话不存在"));
            if (!Objects.equals(session.getGroupId(), groupId) || !Objects.equals(session.getSessionType(), SESSION_TYPE_GROUP)) {
                throw new MessageException("待撤回消息不属于当前群聊");
            }
            return messagePo;
        }

        Long fromUserId = parseRequiredLong(action.getFromId(), "fromId");
        Long toUserId = parseRequiredLong(action.getToId(), "toId");
        ImMessagePo messagePo = Optional.ofNullable(messageDataRepository.findSingleMessage(targetMessageId))
                .orElseThrow(() -> new MessageException("待撤回消息不存在"));
        ImSessionPo session = Optional.ofNullable(messageDataRepository.findSession(messagePo.getSessionId()))
                .orElseThrow(() -> new MessageException("消息所属会话不存在"));
        boolean sessionMatched = Objects.equals(session.getSessionType(), SESSION_TYPE_SINGLE)
                && ((Objects.equals(session.getUserAId(), Math.min(fromUserId, toUserId))
                && Objects.equals(session.getUserBId(), Math.max(fromUserId, toUserId))));
        if (!sessionMatched) {
            throw new MessageException("待撤回消息不属于当前单聊会话");
        }
        return messagePo;
    }

    private void ensureRecallPermission(IMessageAction action, ImMessagePo originalMessage) {
        Long operatorId = parseRequiredLong(action.getFromId(), "fromId");
        if (!StringUtils.hasText(action.getGroupId())) {
            ensureMessageOwner(operatorId, originalMessage, "仅支持撤回本人发送的消息");
            return;
        }
        Long groupId = parseRequiredLong(action.getGroupId(), "groupId");
        if (Objects.equals(originalMessage.getFromUserId(), operatorId)) {
            return;
        }
        ImGroupMemberPo operator = messageDataRepository.findGroupMember(groupId, operatorId);
        if (!isAdminRole(operator)) {
            throw new GroupException("无权限撤回群成员消息");
        }
    }

    private void ensureEditPermission(IMessageAction action, IMessage.EditMessageBody editBody, ImMessagePo originalMessage) {
        Long operatorId = parseRequiredLong(action.getFromId(), "fromId");
        Long editorId = StringUtils.hasText(editBody.getEditorId())
                ? parseRequiredLong(editBody.getEditorId(), "editorId")
                : operatorId;
        if (!Objects.equals(operatorId, editorId)) {
            throw new MessageException("编辑者与操作者不一致");
        }
        ensureMessageOwner(operatorId, originalMessage, "仅支持编辑本人发送的消息");
    }

    private void ensureMessageOwner(Long operatorId, ImMessagePo originalMessage, String errorMessage) {
        if (!Objects.equals(originalMessage.getFromUserId(), operatorId)) {
            throw new MessageException(errorMessage);
        }
    }

    private boolean isAdminRole(ImGroupMemberPo member) {
        if (member == null || member.getMemberStatus() == null || member.getMemberStatus() != SESSION_STATUS_NORMAL) {
            return false;
        }
        Short groupRole = member.getGroupRole();
        return Objects.equals(groupRole, GROUP_ROLE_OWNER) || Objects.equals(groupRole, GROUP_ROLE_ADMIN);
    }

    private void persistRecallState(IMessageAction action, IMessage.RecallMessageBody recallBody, ImMessagePo originalMessage) {
        IMessage.RecallMessageBody persistedBody = new IMessage.RecallMessageBody()
                .setMessageId(recallBody.getMessageId())
                .setOperatorId(StringUtils.hasText(recallBody.getOperatorId()) ? recallBody.getOperatorId() : action.getFromId())
                .setReason(recallBody.getReason())
                .setRecallTime(Optional.ofNullable(recallBody.getRecallTime()).orElse(action.getMessageTime()))
                .setChatId(StringUtils.hasText(recallBody.getChatId())
                        ? recallBody.getChatId()
                        : (StringUtils.hasText(action.getGroupId()) ? action.getGroupId() : action.getToId()))
                .setChatType(Optional.ofNullable(recallBody.getChatType())
                        .orElse(StringUtils.hasText(action.getGroupId()) ? SESSION_TYPE_GROUP + 0 : SESSION_TYPE_SINGLE + 0));

        ImMessagePo updated = new ImMessagePo()
                .setMessageId(originalMessage.getMessageId())
                .setMessageType(toShort(IMessageContentType.RECALL_MESSAGE.getCode()))
                .setMessageBody(messageBeanMapper.messageBodyToObject(persistedBody))
                .setExt(buildRecallExt(originalMessage, action, persistedBody));

        boolean modified = StringUtils.hasText(action.getGroupId())
                ? messageDataRepository.modifyGroupMessage(updated)
                : messageDataRepository.modifySingleMessage(updated);
        if (!modified) {
            throw new MessageException("撤回消息状态更新失败");
        }
    }

    private void persistEditState(IMessageAction action, IMessage.EditMessageBody editBody, ImMessagePo originalMessage) {
        Integer newMessageContentType = Optional.ofNullable(editBody.getNewMessageContentType())
                .orElseThrow(() -> new MessageException("新的消息内容类型不能为空"));
        Map<String, Object> newMessageBody = Optional.ofNullable(editBody.getNewMessageBody())
                .filter(body -> !body.isEmpty())
                .orElseThrow(() -> new MessageException("新的消息体不能为空"));

        ImMessagePo updated = new ImMessagePo()
                .setMessageId(originalMessage.getMessageId())
                .setMessageType(toShort(newMessageContentType))
                .setMessageBody(messageBeanMapper.mapToObject(newMessageBody))
                .setExt(buildEditExt(originalMessage, action, editBody));

        boolean modified = StringUtils.hasText(action.getGroupId())
                ? messageDataRepository.modifyGroupMessage(updated)
                : messageDataRepository.modifySingleMessage(updated);
        if (!modified) {
            throw new MessageException("编辑消息状态更新失败");
        }
    }

    private Map<String, Object> buildRecallExt(ImMessagePo originalMessage, IMessageAction action, IMessage.RecallMessageBody recallBody) {
        Map<String, Object> ext = new LinkedHashMap<>();
        ext.put("recalled", true);
        ext.put("recallActionMessageId", action.getMessageId());
        ext.put("recallOperatorId", recallBody.getOperatorId());
        ext.put("recallTime", recallBody.getRecallTime());
        ext.put("originalMessageType", originalMessage.getMessageType());
        ext.put("originalMessageBody", originalMessage.getMessageBody());
        if (originalMessage.getExt() != null) {
            ext.put("originalExt", originalMessage.getExt());
        }
        if (StringUtils.hasText(recallBody.getReason())) {
            ext.put("recallReason", recallBody.getReason());
        }
        return ext;
    }

    private Map<String, Object> buildEditExt(ImMessagePo originalMessage, IMessageAction action, IMessage.EditMessageBody editBody) {
        Map<String, Object> ext = new LinkedHashMap<>();
        ext.put("edited", true);
        ext.put("editActionMessageId", action.getMessageId());
        ext.put("editorId", StringUtils.hasText(editBody.getEditorId()) ? editBody.getEditorId() : action.getFromId());
        ext.put("editTime", Optional.ofNullable(editBody.getEditTime()).orElse(action.getMessageTime()));
        ext.put("originalMessageType", originalMessage.getMessageType());
        ext.put("originalMessageBody", originalMessage.getMessageBody());
        if (originalMessage.getExt() != null) {
            ext.put("originalExt", originalMessage.getExt());
        }
        if (StringUtils.hasText(editBody.getOldPreview())) {
            ext.put("oldPreview", editBody.getOldPreview());
        }
        return ext;
    }

    private boolean isRecalled(ImMessagePo messagePo) {
        return messagePo != null && Objects.equals(messagePo.getMessageType(), toShort(IMessageContentType.RECALL_MESSAGE.getCode()));
    }

    private Short toShort(Integer value) {
        return value == null ? null : value.shortValue();
    }

    private Long parseRequiredLong(String value, String fieldName) {
        if (!StringUtils.hasText(value)) {
            throw new MessageException(fieldName + " 不能为空");
        }
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException ex) {
            throw new MessageException(fieldName + " 必须为 Long 类型数值");
        }
    }
}

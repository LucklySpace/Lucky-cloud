package com.xy.lucky.message.service.impl;

import com.xy.lucky.core.enums.IMessageContentType;
import com.xy.lucky.core.enums.IMessageReadStatus;
import com.xy.lucky.core.enums.IMessageType;
import com.xy.lucky.core.model.*;
import com.xy.lucky.domain.po.*;
import com.xy.lucky.domain.support.ImChatViewSupport;
import com.xy.lucky.domain.support.SessionMessageHead;
import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.message.api.dto.MessageHistoryQueryDto;
import com.xy.lucky.message.api.vo.GroupMessageSendVo;
import com.xy.lucky.message.api.vo.MessageHistoryListVo;
import com.xy.lucky.message.api.vo.MessageRecordVo;
import com.xy.lucky.message.api.vo.SingleMessageSendVo;
import com.xy.lucky.message.config.MessageRpcClients;
import com.xy.lucky.message.config.SystemRuntimeConfigReader;
import com.xy.lucky.message.domain.mapper.MessageMapper;
import com.xy.lucky.message.exception.GroupException;
import com.xy.lucky.message.exception.MessageException;
import com.xy.lucky.message.group.GroupMemberPolicyGuard;
import com.xy.lucky.message.message.ChatViewAsyncUpdater;
import com.xy.lucky.message.message.ChatViewCoalescer;
import com.xy.lucky.message.message.MessageLifecycleOrchestrator;
import com.xy.lucky.message.relationship.RelationshipGuard;
import com.xy.lucky.message.repository.MessageDataRepository;
import com.xy.lucky.message.risk.MessageRiskFeatures;
import com.xy.lucky.message.risk.MessageRiskGuard;
import com.xy.lucky.message.sensitive.BlockSensitiveWordFilter;
import com.xy.lucky.message.sensitive.SensitiveHitAudit;
import com.xy.lucky.message.sensitive.SensitiveWordHitRecorder;
import com.xy.lucky.message.sequence.PrivateMessageIdBuffer;
import com.xy.lucky.message.sequence.SessionSequenceAllocator;
import com.xy.lucky.message.service.MessageService;
import com.xy.lucky.message.service.MuteService;
import com.xy.lucky.message.service.support.SingleSessionCache;
import com.xy.lucky.message.user.UserStateGuard;
import com.xy.lucky.sensitive.SensitiveWordFilter;
import com.xy.lucky.utils.json.JacksonUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.*;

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
    private static final short GROUP_ROLE_OWNER = 1;
    private static final short GROUP_ROLE_ADMIN = 2;

    /** 默认撤回时间窗口（秒），群扩展配置未设置时使用 */
    private static final int DEFAULT_RECALL_TIMEOUT_SEC = 120;

    /** 撤回消息内容类型常量，替代魔法数字 453 */
    private static final int CONTENT_TYPE_RECALL = 453;
    /** 编辑消息内容类型常量，替代魔法数字 451 */
    private static final int CONTENT_TYPE_EDIT = 451;
    /** 「正在输入」内容类型常量，替代魔法数字 457 */
    private static final int CONTENT_TYPE_TYPING = 457;
    private static final String CONFIG_MESSAGE_MAX_LENGTH = "im.message.max-length";
    private static final String CONFIG_IMAGE_ENABLED = "im.message.image.enabled";
    private static final String CONFIG_VOICE_ENABLED = "im.message.voice.enabled";
    private static final String CONFIG_RECALL_ENABLED = "im.message.recall.enabled";
    private static final String CONFIG_RECALL_TIMEOUT_SEC = "message.recall.timeout-sec";

    private final MessageLifecycleOrchestrator messageLifecycleOrchestrator;
    private final MessageMapper messageMapper;
    private final MuteService muteService;
    private final MessageRpcClients messageRpcClients;
    private final MessageDataRepository messageDataRepository;
    private final SessionSequenceAllocator sessionSequenceAllocator;
    /** 脱敏库（@Primary）：命中替换为掩码。 */
    private final SensitiveWordFilter sensitiveWordFilter;
    /** 拦截库（按 bean 名注入）：命中即拒发。 */
    private final BlockSensitiveWordFilter blockSensitiveWordFilter;
    private final SensitiveWordHitRecorder sensitiveWordHitRecorder;
    private final UserStateGuard userStateGuard;
    private final GroupMemberPolicyGuard groupMemberPolicyGuard;
    private final RelationshipGuard relationshipGuard;
    private final MessageRiskGuard messageRiskGuard;
    private final SingleSessionCache singleSessionCache;
    private final PrivateMessageIdBuffer privateMessageIdBuffer;
    private final ChatViewAsyncUpdater chatViewAsyncUpdater;
    private final ChatViewCoalescer chatViewCoalescer;
    private final SystemRuntimeConfigReader systemRuntimeConfigReader;

    @Override
    public SingleMessageSendVo sendSingleMessage(IMSingleMessage singleMessageDto) {
        validateSingleMessage(singleMessageDto);
        userStateGuard.assertActive(singleMessageDto.getFromId());
        // 关系闸：非好友/被拉黑拒发（删好友后仍能发消息的缺口在此堵上）
        relationshipGuard.assertCanSendPrivate(singleMessageDto.getFromId(), singleMessageDto.getToId());
        if (muteService.isMutedInPrivate(singleMessageDto.getFromId(), singleMessageDto.getToId())) {
            throw new MessageException(ResultCode.MSG_CHAT_MUTED, "当前会话已被禁言");
        }
        maskSensitiveContent(singleMessageDto);

        Long fromUserId = parseRequiredLong(singleMessageDto.getFromId(), "fromId");
        Long toUserId = parseRequiredLong(singleMessageDto.getToId(), "toId");
        ensureClientRequestId(singleMessageDto);
        messageRiskGuard.check(
                "message:" + fromUserId + ':' + singleMessageDto.getMessageTempId(),
                fromUserId,
                String.valueOf(toUserId),
                MessageRiskFeatures.extract(singleMessageDto, "SINGLE", 1));
        ImSessionPo session = resolveOrCreateSingleSession(fromUserId, toUserId);
        // 热路径不做幂等预查：createXxxIgnoreDuplicateRequest 本身即原子去重
        // （archive 开=INSERT..ON CONFLICT；archive 关=Redis SET NX），下面「插入失败→回读」的
        // 兜底分支已完整覆盖重复请求。预查在正常首发路径上纯属多花 1 次往返；代价仅是重复请求会
        // 先分配 messageId/sequence 再被去重（浪费一个 ID + 一个序号空洞，均属已声明可接受）。
        prepareMessage(singleMessageDto);
        ImPrivateMessagePo messagePo = messageMapper.toImPrivateMessagePo(singleMessageDto);
        messagePo.setMessageId(parseRequiredLong(singleMessageDto.getMessageId(), "messageId"));
        messagePo.setSessionId(session.getSessionId());
        messagePo.setSequence(nextSequence(session.getSessionId(), false));
        if (!messageDataRepository.createPrivateMessageIgnoreDuplicateRequest(messagePo)) {
            ImPrivateMessagePo existingMessage = messageDataRepository.findPrivateMessageBySenderRequest(
                    fromUserId, singleMessageDto.getMessageTempId());
            if (existingMessage != null) {
                fillSingleMessageFromExisting(singleMessageDto, existingMessage);
                log.info("并发命中单聊发送幂等: event=message.send action=idempotent scene=single status=raced-hit fromId={} requestId={} messageId={} sessionId={}",
                        fromUserId, singleMessageDto.getMessageTempId(), existingMessage.getMessageId(), existingMessage.getSessionId());
                // 幂等命中仍要 dispatch：客户端重发多因「首发已落库但下行/ACK 未达」，此处若直接返回，
                // 收件方将永远收不到这条消息（首发的 dispatch 可能根本没执行到）。链路本就 at-least-once，
                // 重复下行由客户端按 messageId 去重吸收；视图回写首发已做，不重做。
                messageLifecycleOrchestrator.dispatch(singleMessageDto.getMessageType(), singleMessageDto,
                        List.of(singleMessageDto.getFromId(), singleMessageDto.getToId()),
                        singleMessageDto.getMessageId(), String.valueOf(existingMessage.getSessionId()));
                return new SingleMessageSendVo(singleMessageDto);
            }
            throw new MessageException(ResultCode.MSG_OPERATION_FAILED, "单聊消息保存失败");
        }

        singleMessageDto.setSequence(messagePo.getSequence());
        // 视图回写（摘要+未读）合并刷写：同 (session,owner) 短窗口 N 次变更合一次 delta RPC
        final SessionMessageHead singleHead = SessionMessageHead.fromPrivate(messagePo);
        chatViewCoalescer.enqueue(session.getSessionId(), fromUserId, singleHead, true);
        chatViewCoalescer.enqueue(session.getSessionId(), toUserId, singleHead, false);

        // 去重/过滤交由 orchestrator.dispatch 的 normalizeTargetUsers 统一处理（from/to 已校验非空），
        // 避免最高频单聊路径上再多做一次 stream 去重。
        messageLifecycleOrchestrator.dispatch(singleMessageDto.getMessageType(), singleMessageDto,
                List.of(singleMessageDto.getFromId(), singleMessageDto.getToId()),
                singleMessageDto.getMessageId(), String.valueOf(session.getSessionId()));
        log.debug("单聊消息发送成功: event=message.send action=dispatch scene=single status=success sessionId={} messageId={} fromId={} toId={}",
                session.getSessionId(), singleMessageDto.getMessageId(), singleMessageDto.getFromId(), singleMessageDto.getToId());
        return new SingleMessageSendVo(singleMessageDto);
    }

    @Override
    public GroupMessageSendVo sendGroupMessage(IMGroupMessage groupMessageDto) {
        validateGroupMessage(groupMessageDto);
        userStateGuard.assertActive(groupMessageDto.getFromId());
        if (muteService.isMutedInGroup(groupMessageDto.getGroupId(), groupMessageDto.getFromId())) {
            throw new GroupException(ResultCode.MSG_GROUP_MUTED, "当前群聊已被禁言");
        }
        groupMemberPolicyGuard.enforce(groupMessageDto);
        maskSensitiveContent(groupMessageDto);

        Long groupId = parseRequiredLong(groupMessageDto.getGroupId(), "groupId");
        Long fromUserId = parseRequiredLong(groupMessageDto.getFromId(), "fromId");
        ensureClientRequestId(groupMessageDto);
        ImSessionPo session = resolveOrCreateGroupSession(groupId);
        List<Long> memberIds = loadNormalGroupMemberIds(groupId);
        if (CollectionUtils.isEmpty(memberIds)) {
            throw new GroupException(ResultCode.MSG_GROUP_NOT_FOUND, "群组不存在或无有效成员");
        }
        // 成员闸：发送者必须是该群正常成员，否则退群/被踢/从未入群者仍能向群里投递（fromId 由 connect 侧注入，
        // 但 groupId 是客户端任填的）。不为系统类消息放行：im-business 内部以用户身份发的群消息（建群/入群/邀请
        // TIP、禁言解除 TIP）fromId 都是当时仍在群内的成员，而退群/踢人走的是 GROUP_OPERATION(sendGroupAction)
        // 通道、不经此处，故此闸对既有服务端调用零误伤；放行 TIP 反而会给客户端伪造 contentType 绕闸的口子。
        if (!memberIds.contains(fromUserId)) {
            throw new GroupException(ResultCode.MSG_GROUP_FORBIDDEN, "您不是该群成员，无法发送消息");
        }
        // 风控放在成员加载之后：recipientCount 传真实成员数，让「群规模」特征参与频控/评分
        messageRiskGuard.check(
                "message:" + fromUserId + ':' + groupMessageDto.getMessageTempId(),
                fromUserId,
                "group:" + groupId,
                MessageRiskFeatures.extract(groupMessageDto, "GROUP", memberIds.size()));

        List<String> targetUserIds = memberIds.stream().map(String::valueOf).distinct().toList();
        // 同单聊：删除热路径幂等预查，去重由下方 createGroupMessageIgnoreDuplicateRequest 原子完成 + 失败回读兜底。
        prepareMessage(groupMessageDto);
        ImGroupMessagePo messagePo = messageMapper.toImGroupPo(groupMessageDto);
        messagePo.setMessageId(parseRequiredLong(groupMessageDto.getMessageId(), "messageId"));
        messagePo.setSessionId(session.getSessionId());
        messagePo.setSequence(nextSequence(session.getSessionId(), true));
        if (!messageDataRepository.createGroupMessageIgnoreDuplicateRequest(messagePo)) {
            ImGroupMessagePo racedMessage = messageDataRepository.findGroupMessageBySenderRequest(
                    fromUserId, groupMessageDto.getMessageTempId());
            if (racedMessage != null) {
                fillGroupMessageFromExisting(groupMessageDto, racedMessage);
                log.info("并发命中群聊发送幂等: event=message.send action=idempotent scene=group status=raced-hit fromId={} requestId={} messageId={} sessionId={}",
                        fromUserId, groupMessageDto.getMessageTempId(), racedMessage.getMessageId(), racedMessage.getSessionId());
                // 幂等命中仍要 dispatch（同单聊）：首发可能落库后未下行即中断，链路 at-least-once、客户端按 messageId 去重
                groupMessageDto.setToList(targetUserIds);
                messageLifecycleOrchestrator.dispatch(groupMessageDto.getMessageType(), groupMessageDto, targetUserIds,
                        groupMessageDto.getMessageId(), String.valueOf(racedMessage.getSessionId()));
                return new GroupMessageSendVo(groupMessageDto);
            }
            throw new GroupException(ResultCode.MSG_GROUP_OPERATION_FAILED, "群聊消息保存失败");
        }

        groupMessageDto.setSequence(messagePo.getSequence());
        groupMessageDto.setToList(targetUserIds);
        final Long groupViewSessionId = session.getSessionId();
        final SessionMessageHead groupHead = SessionMessageHead.fromGroup(messagePo);
        chatViewAsyncUpdater.submit(groupViewSessionId,
                () -> updateGroupChatViews(groupViewSessionId, groupHead, fromUserId, memberIds));

        messageLifecycleOrchestrator.dispatch(groupMessageDto.getMessageType(), groupMessageDto, targetUserIds, groupMessageDto.getMessageId(), String.valueOf(session.getSessionId()));
        log.debug("群聊消息发送成功: event=message.send action=dispatch scene=group status=success sessionId={} groupId={} messageId={} memberCount={}",
                session.getSessionId(), groupId, groupMessageDto.getMessageId(), targetUserIds.size());
        return new GroupMessageSendVo(groupMessageDto);
    }

    @Override
    public void pushRealtimeToUser(Integer code, Object data, String userId) {
        messageLifecycleOrchestrator.pushRealtimeToUser(code, data, userId);
    }

    @Override
    public List<IMOnlineDevice> queryOnlineDevices(String userId, String currentDevice) {
        return messageLifecycleOrchestrator.queryOnlineDevices(userId, currentDevice);
    }

    @Override
    public void forceLogoutDevice(String userId, String deviceType) {
        messageLifecycleOrchestrator.forceLogoutDevice(userId, deviceType);
    }

    @Override
    public void deliverNotification(Integer code, Object event, String recipientId, boolean persist) {
        messageLifecycleOrchestrator.deliverNotification(code, event, recipientId, persist);
    }

    @Override
    public void sendGroupAction(IMGroupAction groupActionDto) {
        validateGroupAction(groupActionDto);

        Long groupId = parseRequiredLong(groupActionDto.getGroupId(), "groupId");
        Long fromUserId = parseRequiredLong(groupActionDto.getFromId(), "fromId");
        ImSessionPo session = resolveOrCreateGroupSession(groupId);
        List<Long> memberIds = loadNormalGroupMemberIds(groupId);
        if (CollectionUtils.isEmpty(memberIds)) {
            throw new GroupException(ResultCode.MSG_GROUP_NOT_FOUND, "群组不存在或无有效成员");
        }

        prepareMessage(groupActionDto);
        ImGroupMessagePo existingMessage = messageDataRepository.findGroupMessage(
                parseRequiredLong(groupActionDto.getMessageId(), "messageId"));
        if (existingMessage != null) {
            groupActionDto.setSequence(existingMessage.getSequence());
            log.info("忽略重复群操作消息发送: event=message.action action=idempotent scene=group status=hit messageId={} sessionId={}",
                    groupActionDto.getMessageId(), existingMessage.getSessionId());
            return;
        }
        ImGroupMessagePo messagePo = new ImGroupMessagePo()
                .setMessageId(parseRequiredLong(groupActionDto.getMessageId(), "messageId"))
                .setSessionId(session.getSessionId())
                .setFromId(fromUserId)
                .setGroupId(groupId)
                .setMessageContentType(groupActionDto.getMessageContentType())
                .setMessage(messageMapper.messageBodyToObject(groupActionDto.getMessageBody()))
                .setMessageTime(messageMapper.epochMilliToLocalDateTime(groupActionDto.getMessageTime()))
                .setSequence(nextSequence(session.getSessionId(), true))
                .setMessageTempId(groupActionDto.getMessageTempId())
                .setExtra(messageMapper.mapToObject(groupActionDto.getExtra()));
        if (!messageDataRepository.createGroupMessage(messagePo)) {
            throw new GroupException(ResultCode.MSG_GROUP_OPERATION_FAILED, "群操作消息保存失败");
        }

        groupActionDto.setSequence(messagePo.getSequence());
        List<String> targetUserIds = resolveGroupActionTargets(groupActionDto, memberIds);
        groupActionDto.setToList(targetUserIds);
        final Long actionViewSessionId = session.getSessionId();
        final SessionMessageHead actionHead = SessionMessageHead.fromGroup(messagePo);
        final List<Long> actionViewTargets = targetUserIds.stream()
                .map(userId -> parseRequiredLong(userId, "toList userId"))
                .toList();
        chatViewAsyncUpdater.submit(actionViewSessionId,
                () -> updateGroupChatViews(actionViewSessionId, actionHead, fromUserId, actionViewTargets));

        messageLifecycleOrchestrator.dispatch(IMessageType.GROUP_OPERATION.getCode(), groupActionDto, targetUserIds, groupActionDto.getMessageId(), String.valueOf(session.getSessionId()));
        log.debug("群操作消息发送成功: event=message.action action=dispatch scene=group status=success sessionId={} groupId={} messageId={} targetCount={}",
                session.getSessionId(), groupId, groupActionDto.getMessageId(), targetUserIds.size());
    }

    @Override
    public void recallMessage(IMessageAction dto) {
        normalizeMessageActionType(dto);
        validateMessageAction(dto);
        prepareMessage(dto);
        Integer messageContentType = Optional.ofNullable(dto.getMessageContentType())
                .orElseThrow(() -> new MessageException(ResultCode.PARAM_ERROR, "消息操作类型不能为空"));
        switch (messageContentType) {
            case CONTENT_TYPE_RECALL -> handleRecallAction(dto);
            case CONTENT_TYPE_EDIT -> handleEditAction(dto);
            default -> throw new MessageException(ResultCode.MSG_UNSUPPORTED_OPERATION, "暂不支持的消息操作类型: " + messageContentType);
        }
    }

    @Override
    public void handleMessageAction(IMessageAction dto) {
        if (dto != null && Objects.equals(dto.getMessageContentType(), CONTENT_TYPE_TYPING)) {
            handleTypingAction(dto);
            return;
        }
        recallMessage(dto);
    }

    /**
     * 「正在输入」：瞬时控制信号，仅在线直推给对端，不落库、不补发、离线忽略。
     * <p>
     * 内部吞掉异常——typing 是尽力而为，不应触发上行失败回执(SEND_FAILED)去打扰发送方；
     * 群聊 typing 暂不转发（避免大群风暴），需要时可扩展为发给群在线成员。
     */
    private void handleTypingAction(IMessageAction dto) {
        try {
            String toId = dto.getToId();
            if (!StringUtils.hasText(toId)) {
                log.debug("typing 转发跳过: event=message.typing action=forward status=skipped fromId={} reason=empty_to_id",
                        dto.getFromId());
                return;
            }
            messageLifecycleOrchestrator.pushRealtimeToUser(
                    IMessageType.MESSAGE_OPERATION.getCode(), dto, toId);
        } catch (Exception e) {
            log.debug("typing 转发异常: event=message.typing action=forward status=failed reason={}",
                    e.getMessage());
        }
    }

    private void handleRecallAction(IMessageAction dto) {
        if (!systemRuntimeConfigReader.getBoolean(CONFIG_RECALL_ENABLED, true)) {
            throw new MessageException(ResultCode.MSG_UNSUPPORTED_OPERATION, "消息撤回已关闭");
        }
        IMessage.RecallMessageBody recallBody = extractRecallBody(dto);
        SessionMessageHead originalMessage = loadTargetMessage(dto, recallBody.getMessageId());
        if (isRecalled(originalMessage)) {
            log.info("忽略重复撤回: event=message.action action=recall status=idempotent targetMessageId={} operatorId={}",
                    originalMessage.messageId(), dto.getFromId());
            return;
        }
        ensureRecallPermission(dto, originalMessage);
        ensureRecallTimeWindow(dto, originalMessage);
        persistRecallState(dto, recallBody, originalMessage);
        dispatchMessageAction(dto, recallBody.getMessageId(), "撤回");
    }

    private void handleEditAction(IMessageAction dto) {
        IMessage.EditMessageBody editBody = extractEditBody(dto);
        SessionMessageHead originalMessage = loadTargetMessage(dto, editBody.getMessageId());
        if (isRecalled(originalMessage)) {
            throw new MessageException(ResultCode.MSG_EDIT_AFTER_RECALL, "已撤回消息不支持编辑");
        }
        ensureEditPermission(dto, editBody, originalMessage);
        persistEditState(dto, editBody, originalMessage);
        dispatchMessageAction(dto, editBody.getMessageId(), "编辑");
    }

    private void dispatchMessageAction(IMessageAction dto, String targetMessageId, String actionName) {
        List<String> targetUserIds = resolveActionTargets(dto);
        if (CollectionUtils.isEmpty(targetUserIds)) {
            throw new MessageException(ResultCode.PARAM_ERROR, "消息操作目标不能为空");
        }
        // 消息操作(撤回/编辑)自带独立 messageId，outbox 按其 messageId 兜底分片即可（无需与原会话共置）
        messageLifecycleOrchestrator.dispatch(IMessageType.MESSAGE_OPERATION.getCode(), dto, targetUserIds, dto.getMessageId(), null);
        log.debug("消息操作成功: event=message.action action={} status=success actionMessageId={} targetMessageId={} targetCount={}",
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
    public void replayForDevice(String userId, String deviceType) {
        messageLifecycleOrchestrator.replayForDevice(userId, deviceType);
    }

    @Override
    public void acknowledgeForDevice(String messageId, String userId, String deviceType) {
        messageLifecycleOrchestrator.acknowledgeForDevice(messageId, userId, deviceType);
    }

    @Override
    public MessageHistoryListVo singleList(MessageHistoryQueryDto query) {
        validateChatQuery(query);
        validateSessionAccess(query.getSessionId(), query.getUserId(), SESSION_TYPE_SINGLE);
        int limit = normalizeLimit(query.getLimit());
        long fromSequence = Optional.ofNullable(query.getMinSequence()).orElse(0L);
        List<ImPrivateMessagePo> messages = Optional.ofNullable(messageDataRepository.listPrivateMessages(
                        query.getSessionId(),
                        fromSequence,
                        limit + 1))
                .orElseGet(List::of);
        Long maxSequence = messageDataRepository.maxSequenceForPrivateSession(query.getSessionId());
        return buildHistoryVo(messageMapper.toPrivateMessageRecordList(trimPage(messages, limit)), messages.size() > limit, maxSequence, fromSequence);
    }

    @Override
    public MessageHistoryListVo groupList(MessageHistoryQueryDto query) {
        validateChatQuery(query);
        validateSessionAccess(query.getSessionId(), query.getUserId(), SESSION_TYPE_GROUP);
        int limit = normalizeLimit(query.getLimit());
        long fromSequence = Optional.ofNullable(query.getMinSequence()).orElse(0L);
        List<ImGroupMessagePo> messages = Optional.ofNullable(messageDataRepository.listGroupMessages(
                        query.getSessionId(),
                        fromSequence,
                        limit + 1))
                .orElseGet(List::of);
        Long maxSequence = messageDataRepository.maxSequenceForGroupSession(query.getSessionId());
        return buildHistoryVo(messageMapper.toGroupMessageRecordList(trimPage(messages, limit)), messages.size() > limit, maxSequence, fromSequence);
    }

    private void validateSingleMessage(IMSingleMessage dto) {
        if (dto == null) {
            throw new MessageException(ResultCode.PARAM_ERROR, "单聊消息不能为空");
        }
        if (!StringUtils.hasText(dto.getFromId()) || !StringUtils.hasText(dto.getToId())) {
            throw new MessageException(ResultCode.PARAM_ERROR, "发送人或接收人不能为空");
        }
        validateMessageFeature(dto.getMessageContentType(), dto.getMessageBody());
    }

    private void validateGroupMessage(IMGroupMessage dto) {
        if (dto == null) {
            throw new GroupException(ResultCode.PARAM_ERROR, "群聊消息不能为空");
        }
        if (!StringUtils.hasText(dto.getFromId()) || !StringUtils.hasText(dto.getGroupId())) {
            throw new GroupException(ResultCode.PARAM_ERROR, "发送人或群组不能为空");
        }
        validateMessageFeature(dto.getMessageContentType(), dto.getMessageBody());
    }

    private void validateGroupAction(IMGroupAction dto) {
        if (dto == null) {
            throw new GroupException(ResultCode.PARAM_ERROR, "群操作消息不能为空");
        }
        if (!StringUtils.hasText(dto.getFromId()) || !StringUtils.hasText(dto.getGroupId())) {
            throw new GroupException(ResultCode.PARAM_ERROR, "发送人或群组不能为空");
        }
    }

    private void validateMessageAction(IMessageAction dto) {
        if (dto == null) {
            throw new MessageException(ResultCode.PARAM_ERROR, "消息操作不能为空");
        }
        if (dto.getMessageType() != null && !Objects.equals(dto.getMessageType(), IMessageType.MESSAGE_OPERATION.getCode())) {
            throw new MessageException(ResultCode.PARAM_ERROR, "消息操作 messageType 必须为 " + IMessageType.MESSAGE_OPERATION.getCode());
        }
        if (!StringUtils.hasText(dto.getFromId())) {
            throw new MessageException(ResultCode.PARAM_ERROR, "消息操作者不能为空");
        }
        if (!StringUtils.hasText(dto.getToId()) && !StringUtils.hasText(dto.getGroupId())) {
            throw new MessageException(ResultCode.PARAM_ERROR, "消息操作目标不能为空");
        }
        if (dto.getMessageBody() == null) {
            throw new MessageException(ResultCode.PARAM_ERROR, "消息操作体不能为空");
        }
    }

    private void validateMessageFeature(Integer contentType, Object body) {
        if (isImageContent(contentType) && !systemRuntimeConfigReader.getBoolean(CONFIG_IMAGE_ENABLED, true)) {
            throw new MessageException(ResultCode.MSG_UNSUPPORTED_OPERATION, "图片消息已关闭");
        }
        if (isVoiceContent(contentType) && !systemRuntimeConfigReader.getBoolean(CONFIG_VOICE_ENABLED, true)) {
            throw new MessageException(ResultCode.MSG_UNSUPPORTED_OPERATION, "语音消息已关闭");
        }
        if (body instanceof IMessage.TextMessageBody textBody && StringUtils.hasText(textBody.getText())) {
            int maxLength = Math.max(1, systemRuntimeConfigReader.getInt(CONFIG_MESSAGE_MAX_LENGTH, 500));
            if (textBody.getText().length() > maxLength) {
                throw new MessageException(ResultCode.PARAM_ERROR, "单条消息最大长度为 " + maxLength);
            }
        }
    }

    private void normalizeMessageActionType(IMessageAction dto) {
        if (dto != null && dto.getMessageType() == null) {
            dto.setMessageType(IMessageType.MESSAGE_OPERATION.getCode());
        }
    }

    private void validateChatQuery(MessageHistoryQueryDto query) {
        if (query == null || query.getSessionId() == null) {
            throw new MessageException(ResultCode.PARAM_ERROR, "会话ID不能为空");
        }
        if (query.getUserId() == null) {
            throw new MessageException(ResultCode.PARAM_ERROR, "用户ID不能为空");
        }
    }

    /**
     * 鉴权校验：确保请求用户是会话的合法参与者，防止 IDOR。
     *
     * @param sessionId 会话 ID
     * @param userId    请求用户 ID
     * @param chatType  1=单聊 2=群聊
     */
    private void validateSessionAccess(Long sessionId, Long userId, short chatType) {
        ImSessionPo session = messageDataRepository.findSession(sessionId);
        if (session == null) {
            throw new MessageException(ResultCode.MSG_CHAT_NOT_FOUND, "会话不存在");
        }
        if (chatType == SESSION_TYPE_SINGLE) {
            if (!Objects.equals(session.getChatType(), SESSION_TYPE_SINGLE)) {
                throw new MessageException(ResultCode.MSG_CHAT_TYPE_MISMATCH, "会话类型不匹配");
            }
            boolean isParticipant = Objects.equals(session.getUserAId(), userId)
                    || Objects.equals(session.getUserBId(), userId);
            if (!isParticipant) {
                throw new MessageException(ResultCode.MSG_CHAT_FORBIDDEN, "无权访问该会话");
            }
        } else if (chatType == SESSION_TYPE_GROUP) {
            if (!Objects.equals(session.getChatType(), SESSION_TYPE_GROUP)) {
                throw new MessageException(ResultCode.MSG_CHAT_TYPE_MISMATCH, "会话类型不匹配");
            }
            if (session.getGroupId() == null) {
                throw new MessageException(ResultCode.PARAM_ERROR, "会话缺少群组信息");
            }
            ImGroupMemberPo member = messageDataRepository.findGroupMember(session.getGroupId(), userId);
            if (member == null || !Objects.equals(member.getMemberStatus(), SESSION_STATUS_NORMAL)) {
                throw new MessageException(ResultCode.MSG_CHAT_FORBIDDEN, "无权访问该群聊会话");
            }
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

    private void ensureClientRequestId(IMessage message) {
        if (message == null || !StringUtils.hasText(message.getMessageTempId())) {
            throw new MessageException(ResultCode.PARAM_ERROR, "客户端请求ID不能为空");
        }
        if (message.getMessageTempId().length() > 64) {
            throw new MessageException(ResultCode.PARAM_ERROR, "客户端请求ID不能超过64字符");
        }
    }

    private void fillSingleMessageFromExisting(IMSingleMessage message, ImPrivateMessagePo existing) {
        fillFromExisting(message, existing.getMessageId(), existing.getSequence(), existing.getMessageTime());
    }

    private void fillGroupMessageFromExisting(IMGroupMessage message, ImGroupMessagePo existing) {
        fillFromExisting(message, existing.getMessageId(), existing.getSequence(), existing.getMessageTime());
    }

    /** 幂等命中已存在消息时，把权威 messageId/sequence/时间回填到入参 DTO。 */
    private void fillFromExisting(IMessage message, Long messageId, Long sequence, LocalDateTime messageTime) {
        message.setMessageId(String.valueOf(messageId));
        message.setSequence(sequence);
        if (messageTime != null) {
            message.setMessageTime(messageTime.toInstant(ZoneOffset.UTC).toEpochMilli());
        }
    }

    /**
     * 文本消息敏感词处置（仅文本正文，图片/文件不涉及）：
     * <ol>
     *   <li>命中「拦截」词 → 抛出 {@link ResultCode#MSG_CONTENT_HAS_SENSITIVE} 拒绝发送；</li>
     *   <li>否则命中「替换」词 → 掩码脱敏后继续落库/分发。</li>
     * </ol>
     * 过滤器自身异常放行原文、不阻断主流程；但业务拒绝异常需向上抛出，故与过滤异常分开处理。
     */
    private void maskSensitiveContent(IMessage message) {
        if (message == null || !(message.getMessageBody() instanceof IMessage.TextMessageBody body)
                || !StringUtils.hasText(body.getText())) {
            return;
        }
        if (!systemRuntimeConfigReader.getBoolean("im.message.sensitive-filter.enabled", true)) {
            return;
        }
        String text = body.getText();
        Set<String> blockedWords;
        try {
            blockedWords = blockSensitiveWordFilter.matchedWords(text);
        } catch (Exception e) {
            log.warn("敏感词拦截判定异常: event=sensitive.filter action=match-block status=degraded textLength={} reason={}",
                    text.length(), e.getMessage(), e);
            blockedWords = Set.of();
        }
        if (!blockedWords.isEmpty()) {
            recordSensitiveHits(blockedWords);
            recordSensitiveAudit(message, "block", blockedWords, text);
            throw new MessageException(ResultCode.MSG_CONTENT_HAS_SENSITIVE, "消息包含违禁内容，发送失败");
        }
        try {
            Set<String> maskedWords = sensitiveWordFilter.matchedWords(text);
            if (!maskedWords.isEmpty()) {
                recordSensitiveHits(maskedWords);
                recordSensitiveAudit(message, "mask", maskedWords, text);
                body.setText(sensitiveWordFilter.filter(text));
            }
        } catch (Exception e) {
            log.warn("敏感词脱敏异常: event=sensitive.filter action=mask status=degraded textLength={} reason={}",
                    text.length(), e.getMessage(), e);
        }
    }

    private void recordSensitiveHits(Set<String> words) {
        try {
            sensitiveWordHitRecorder.record(words);
        } catch (RuntimeException failure) {
            // 统计永远不能改变拦截/替换结果。
            log.warn("记录敏感词命中统计失败: event=sensitive.audit action=record-stats status=failed wordCount={} reason={}",
                    words == null ? 0 : words.size(), failure.getMessage(), failure);
        }
    }

    /** 逐条命中审计留痕（谁/会话/命中词/处置/截断原文）；尽力而为，绝不影响拦截/替换与消息主流程。 */
    private void recordSensitiveAudit(IMessage message, String action, Set<String> words, String originalText) {
        try {
            String scene = "unknown";
            String target = null;
            if (message instanceof IMSingleMessage single) {
                scene = "single";
                target = single.getToId();
            } else if (message instanceof IMGroupMessage group) {
                scene = "group";
                target = group.getGroupId();
            }
            SensitiveHitAudit audit = new SensitiveHitAudit(message.getFromId(), scene, target, action,
                    List.copyOf(words), sensitiveSnippet(originalText), System.currentTimeMillis());
            sensitiveWordHitRecorder.recordAudit(JacksonUtils.toJSONString(audit));
        } catch (Exception failure) {
            log.warn("记录敏感词命中审计失败: event=sensitive.audit action=record-hit status=failed action={} wordCount={} reason={}",
                    action, words == null ? 0 : words.size(), failure.getMessage(), failure);
        }
    }

    /** 审计只保留截断后的原文片段，避免留痕体积膨胀与过度留存。 */
    private static String sensitiveSnippet(String text) {
        if (text == null) {
            return "";
        }
        int max = 100;
        return text.length() <= max ? text : text.substring(0, max) + "…";
    }

    private static boolean isImageContent(Integer contentType) {
        return Objects.equals(contentType, IMessageContentType.IMAGE.getCode())
                || Objects.equals(contentType, IMessageContentType.GIF.getCode());
    }

    private static boolean isVoiceContent(Integer contentType) {
        return Objects.equals(contentType, IMessageContentType.AUDIO.getCode());
    }

    private ImSessionPo resolveOrCreateSingleSession(Long fromUserId, Long toUserId) {
        ImSessionPo cached = singleSessionCache.get(fromUserId, toUserId);
        if (cached != null) {
            return cached;
        }
        ImSessionPo session = messageDataRepository.findSessionBySingleUsers(fromUserId, toUserId);
        if (session != null) {
            singleSessionCache.put(fromUserId, toUserId, session);
            return session;
        }
        Long sessionId = messageRpcClients.getBizIdService().nextSessionId();
        ImSessionPo created = new ImSessionPo()
                .setSessionId(sessionId)
                .setChatType(SESSION_TYPE_SINGLE)
                .setUserAId(Math.min(fromUserId, toUserId))
                .setUserBId(Math.max(fromUserId, toUserId))
                .setSessionStatus(SESSION_STATUS_NORMAL);
        if (!messageDataRepository.createSession(created)) {
            ImSessionPo raced = messageDataRepository.findSessionBySingleUsers(fromUserId, toUserId);
            if (raced == null) {
                throw new MessageException(ResultCode.MSG_CHAT_OPERATION_FAILED, "创建单聊会话失败");
            }
            singleSessionCache.put(fromUserId, toUserId, raced);
            return raced;
        }
        singleSessionCache.put(fromUserId, toUserId, created);
        return created;
    }

    private ImSessionPo resolveOrCreateGroupSession(Long groupId) {
        ImSessionPo session = messageDataRepository.findSessionByGroupId(groupId);
        if (session != null) {
            return session;
        }
        Long sessionId = messageRpcClients.getBizIdService().nextSessionId();
        ImSessionPo created = new ImSessionPo()
                .setSessionId(sessionId)
                .setChatType(SESSION_TYPE_GROUP)
                .setGroupId(groupId)
                .setSessionStatus(SESSION_STATUS_NORMAL);
        if (!messageDataRepository.createSession(created)) {
            // 对齐单聊：并发首发时另一请求可能已建成同群会话（唯一冲突致 create=false），回读兜底而非直接失败
            ImSessionPo raced = messageDataRepository.findSessionByGroupId(groupId);
            if (raced == null) {
                throw new GroupException(ResultCode.MSG_GROUP_OPERATION_FAILED, "创建群聊会话失败");
            }
            return raced;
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

    private void updateGroupChatViews(Long sessionId, SessionMessageHead messageHead, Long fromUserId, Collection<Long> memberIds) {
        for (Long memberId : memberIds) {
            updateChatView(sessionId, memberId, messageHead, Objects.equals(memberId, fromUserId));
        }
    }

    /**
     * 统一回写用户会话视图，保证 `im-business` 查询会话列表时能读到最新摘要与未读数。
     */
    private void updateChatView(Long sessionId, Long userId, SessionMessageHead messageHead, boolean senderView) {
        ImChatPo head = ImChatViewSupport.buildInboundHead(sessionId, userId, messageHead);
        if (head == null) {
            return;
        }
        // 热路径：会话已存在 → DB 侧原子更新未读（接收方 +1、发送方清零），规避并发丢增与序号空洞虚高。
        if (messageDataRepository.incrementChatViewIfExists(head, senderView)) {
            return;
        }
        // 会话视图首次出现 → 补齐初值并新建
        ImChatViewSupport.initNewView(head, senderView, () -> messageRpcClients.getBizIdService().nextChatId());
        if (messageDataRepository.createChatView(head)) {
            return;
        }
        // 并发下他人已建同一会话 → 回退为原子自增
        if (!messageDataRepository.incrementChatViewIfExists(head, senderView)) {
            throw new MessageException(ResultCode.MSG_CHAT_OPERATION_FAILED, "更新会话视图失败");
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

    private <T> List<T> trimPage(List<T> messages, int limit) {
        if (messages == null || messages.size() <= limit) {
            return messages == null ? List.of() : messages;
        }
        return messages.subList(0, limit);
    }

    private MessageHistoryListVo buildHistoryVo(List<MessageRecordVo> items, boolean hasMore, Long maxSequence, long fromSequence) {
        List<MessageRecordVo> safeItems = items == null ? List.of() : items;
        Long nextSequence = safeItems.isEmpty()
                ? fromSequence
                : safeItems.get(safeItems.size() - 1).getSequence();
        return new MessageHistoryListVo(safeItems, nextSequence, Optional.ofNullable(maxSequence).orElse(0L), hasMore);
    }

    private Long nextSequence(Long sessionId, boolean groupSession) {
        // 序号生成统一走本地化块分配器：block-size=1 等价于原逐条 INCR（默认零风险），
        // >1 时块式发号摊薄 Redis 往返（配合分区亲和最优）。冷启动 baseline 由分配器内部处理。
        long result = sessionSequenceAllocator.next(sessionId, groupSession);
        if (result <= 0) {
            throw new MessageException(ResultCode.MSG_OPERATION_FAILED, "生成消息序列失败");
        }
        return result;
    }

    private String nextMessageId(IMessage message) {
        if (message instanceof IMGroupAction) {
            return messageRpcClients.getBizIdService().nextGroupActionMessageId();
        }
        if (message instanceof IMGroupMessage) {
            return messageRpcClients.getBizIdService().nextGroupMessageId();
        }
        if (message instanceof IMSingleMessage) {
            // 热路径：本地预取缓冲，摊薄逐条 Leaf RPC
            return privateMessageIdBuffer.next();
        }
        if (message instanceof IMessageAction) {
            return messageRpcClients.getBizIdService().nextMessageActionId();
        }
        return messageRpcClients.getBizIdService().nextPrivateMessageId();
    }

    private List<String> distinctUsers(Collection<String> userIds) {
        return userIds.stream()
                .filter(StringUtils::hasText)
                .distinct()
                .toList();
    }

    private IMessage.RecallMessageBody extractRecallBody(IMessageAction action) {
        if (action.getMessageBody() instanceof IMessage.RecallMessageBody recallBody) {
            return recallBody;
        }
        throw new MessageException(ResultCode.PARAM_ERROR, "消息操作体必须为撤回消息体");
    }

    private IMessage.EditMessageBody extractEditBody(IMessageAction action) {
        if (action.getMessageBody() instanceof IMessage.EditMessageBody editBody) {
            return editBody;
        }
        throw new MessageException(ResultCode.PARAM_ERROR, "消息操作体必须为编辑消息体");
    }

    private SessionMessageHead loadTargetMessage(IMessageAction action, String targetMessageIdValue) {
        Long targetMessageId = parseRequiredLong(targetMessageIdValue, "targetMessageId");
        if (StringUtils.hasText(action.getGroupId())) {
            Long groupId = parseRequiredLong(action.getGroupId(), "groupId");
            ImGroupMessagePo messagePo = Optional.ofNullable(messageDataRepository.findGroupMessage(targetMessageId))
                    .orElseThrow(() -> new MessageException(ResultCode.MSG_NOT_FOUND, "待撤回消息不存在"));
            ImSessionPo session = Optional.ofNullable(messageDataRepository.findSession(messagePo.getSessionId()))
                    .orElseThrow(() -> new MessageException(ResultCode.MSG_CHAT_NOT_FOUND, "消息所属会话不存在"));
            if (!Objects.equals(session.getGroupId(), groupId) || !Objects.equals(session.getChatType(), SESSION_TYPE_GROUP)) {
                throw new MessageException(ResultCode.MSG_RECALL_NOT_BELONG, "待撤回消息不属于当前群聊");
            }
            return SessionMessageHead.fromGroup(messagePo);
        }

        Long fromUserId = parseRequiredLong(action.getFromId(), "fromId");
        Long toUserId = parseRequiredLong(action.getToId(), "toId");
        ImPrivateMessagePo privatePo = Optional.ofNullable(messageDataRepository.findPrivateMessage(targetMessageId))
                .orElseThrow(() -> new MessageException(ResultCode.MSG_NOT_FOUND, "待撤回消息不存在"));
        ImSessionPo session = Optional.ofNullable(messageDataRepository.findSession(privatePo.getSessionId()))
                .orElseThrow(() -> new MessageException(ResultCode.MSG_CHAT_NOT_FOUND, "消息所属会话不存在"));
        boolean sessionMatched = Objects.equals(session.getChatType(), SESSION_TYPE_SINGLE)
                && ((Objects.equals(session.getUserAId(), Math.min(fromUserId, toUserId))
                && Objects.equals(session.getUserBId(), Math.max(fromUserId, toUserId))));
        if (!sessionMatched) {
            throw new MessageException(ResultCode.MSG_RECALL_NOT_BELONG, "待撤回消息不属于当前单聊会话");
        }
        return SessionMessageHead.fromPrivate(privatePo);
    }

    private void ensureRecallPermission(IMessageAction action, SessionMessageHead originalMessage) {
        Long operatorId = parseRequiredLong(action.getFromId(), "fromId");
        if (!StringUtils.hasText(action.getGroupId())) {
            ensureMessageOwner(operatorId, originalMessage, "仅支持撤回本人发送的消息");
            return;
        }
        Long groupId = parseRequiredLong(action.getGroupId(), "groupId");
        if (Objects.equals(originalMessage.fromId(), operatorId)) {
            return;
        }
        ImGroupMemberPo operator = messageDataRepository.findGroupMember(groupId, operatorId);
        if (!isAdminRole(operator)) {
            throw new GroupException(ResultCode.MSG_GROUP_FORBIDDEN, "无权限撤回群成员消息");
        }
    }

    private void ensureEditPermission(IMessageAction action, IMessage.EditMessageBody editBody, SessionMessageHead originalMessage) {
        Long operatorId = parseRequiredLong(action.getFromId(), "fromId");
        Long editorId = StringUtils.hasText(editBody.getEditorId())
                ? parseRequiredLong(editBody.getEditorId(), "editorId")
                : operatorId;
        if (!Objects.equals(operatorId, editorId)) {
            throw new MessageException(ResultCode.MSG_EDIT_OPERATOR_MISMATCH, "编辑者与操作者不一致");
        }
        ensureMessageOwner(operatorId, originalMessage, "仅支持编辑本人发送的消息");
    }

    private void ensureMessageOwner(Long operatorId, SessionMessageHead originalMessage, String errorMessage) {
        if (!Objects.equals(originalMessage.fromId(), operatorId)) {
            throw new MessageException(errorMessage);
        }
    }

    /**
     * 校验撤回时间窗口：群消息受群扩展配置 recallTimeoutSec 限制，单聊使用默认 120 秒。
     *
     * @param action          消息操作
     * @param originalMessage 原始消息
     */
    private void ensureRecallTimeWindow(IMessageAction action, SessionMessageHead originalMessage) {
        if (originalMessage.messageTime() == null) {
            return;
        }
        int timeoutSec = Math.max(1, systemRuntimeConfigReader.getInt(CONFIG_RECALL_TIMEOUT_SEC, DEFAULT_RECALL_TIMEOUT_SEC));
        if (StringUtils.hasText(action.getGroupId())) {
            Long groupId = parseRequiredLong(action.getGroupId(), "groupId");
            try {
                ImGroupExtPo groupExt = messageDataRepository.findGroupExt(groupId);
                if (groupExt != null && groupExt.getRecallTimeoutSec() != null && groupExt.getRecallTimeoutSec() > 0) {
                    timeoutSec = groupExt.getRecallTimeoutSec();
                }
            } catch (Exception e) {
                log.warn("查询群扩展配置失败: event=message.action action=load-group-ext status=degraded groupId={} fallbackTimeoutSec={} reason={}",
                        groupId, timeoutSec, e.getMessage(), e);
            }
        }
        long elapsedSec = Duration.between(
                originalMessage.messageTime(),
                LocalDateTime.now()
        ).getSeconds();
        if (elapsedSec > timeoutSec) {
            throw new MessageException(ResultCode.MSG_RECALL_TIMEOUT, "消息已超过可撤回时间窗口（" + timeoutSec + "秒），无法撤回");
        }
    }

    private boolean isAdminRole(ImGroupMemberPo member) {
        if (member == null || member.getMemberStatus() == null || member.getMemberStatus() != SESSION_STATUS_NORMAL) {
            return false;
        }
        Short groupRole = member.getGroupRole();
        return Objects.equals(groupRole, GROUP_ROLE_OWNER) || Objects.equals(groupRole, GROUP_ROLE_ADMIN);
    }

    private void persistRecallState(IMessageAction action, IMessage.RecallMessageBody recallBody, SessionMessageHead originalMessage) {
        IMessage.RecallMessageBody persistedBody = new IMessage.RecallMessageBody()
                .setMessageId(recallBody.getMessageId())
                .setOperatorId(StringUtils.hasText(recallBody.getOperatorId()) ? recallBody.getOperatorId() : action.getFromId())
                .setReason(recallBody.getReason())
                .setRecallTime(Optional.ofNullable(recallBody.getRecallTime()).orElse(action.getMessageTime()))
                .setChatId(StringUtils.hasText(recallBody.getChatId())
                        ? recallBody.getChatId()
                        : (StringUtils.hasText(action.getGroupId()) ? action.getGroupId() : action.getToId()))
                .setChatType(Optional.ofNullable(recallBody.getChatType())
                        .orElse(StringUtils.hasText(action.getGroupId())
                                ? IMessageType.GROUP_MESSAGE.getCode()
                                : IMessageType.SINGLE_MESSAGE.getCode()));
        action.setMessageBody(persistedBody);

        Map<String, Object> ext = buildRecallExt(originalMessage, action, persistedBody);

        boolean modified;
        if (StringUtils.hasText(action.getGroupId())) {
            ImGroupMessagePo updated = new ImGroupMessagePo()
                    .setMessageId(originalMessage.messageId())
                    .setMessageContentType(IMessageContentType.RECALL_MESSAGE.getCode())
                    .setMessage(messageMapper.messageBodyToObject(persistedBody))
                    .setExtra(ext);
            modified = messageDataRepository.modifyGroupMessage(updated);
        } else {
            ImPrivateMessagePo updated = new ImPrivateMessagePo()
                    .setMessageId(originalMessage.messageId())
                    .setMessageContentType(IMessageContentType.RECALL_MESSAGE.getCode())
                    .setMessage(messageMapper.messageBodyToObject(persistedBody))
                    .setExtra(ext);
            modified = messageDataRepository.modifyPrivateMessage(updated);
        }
        if (!modified) {
            throw new MessageException(ResultCode.MSG_OPERATION_FAILED, "撤回消息状态更新失败");
        }
    }

    private void persistEditState(IMessageAction action, IMessage.EditMessageBody editBody, SessionMessageHead originalMessage) {
        Integer newMessageContentType = Optional.ofNullable(editBody.getNewMessageContentType())
                .orElseThrow(() -> new MessageException(ResultCode.PARAM_ERROR, "新的消息内容类型不能为空"));
        Map<String, Object> newMessageBody = Optional.ofNullable(editBody.getNewMessageBody())
                .filter(body -> !body.isEmpty())
                .orElseThrow(() -> new MessageException(ResultCode.PARAM_ERROR, "新的消息体不能为空"));

        Map<String, Object> ext = buildEditExt(originalMessage, action, editBody);

        boolean modified;
        if (StringUtils.hasText(action.getGroupId())) {
            ImGroupMessagePo updated = new ImGroupMessagePo()
                    .setMessageId(originalMessage.messageId())
                    .setMessageContentType(newMessageContentType)
                    .setMessage(messageMapper.mapToObject(newMessageBody))
                    .setExtra(ext);
            modified = messageDataRepository.modifyGroupMessage(updated);
        } else {
            ImPrivateMessagePo updated = new ImPrivateMessagePo()
                    .setMessageId(originalMessage.messageId())
                    .setMessageContentType(newMessageContentType)
                    .setMessage(messageMapper.mapToObject(newMessageBody))
                    .setExtra(ext);
            modified = messageDataRepository.modifyPrivateMessage(updated);
        }
        if (!modified) {
            throw new MessageException(ResultCode.MSG_OPERATION_FAILED, "编辑消息状态更新失败");
        }
    }

    private Map<String, Object> buildRecallExt(SessionMessageHead originalMessage, IMessageAction action, IMessage.RecallMessageBody recallBody) {
        Map<String, Object> ext = new LinkedHashMap<>();
        ext.put("recalled", true);
        ext.put("recallActionMessageId", action.getMessageId());
        ext.put("recallOperatorId", recallBody.getOperatorId());
        ext.put("recallTime", recallBody.getRecallTime());
        ext.put("originalMessageType", originalMessage.messageContentType());
        ext.put("originalMessageBody", originalMessage.message());
        if (originalMessage.extra() != null) {
            ext.put("originalExt", originalMessage.extra());
        }
        if (StringUtils.hasText(recallBody.getReason())) {
            ext.put("recallReason", recallBody.getReason());
        }
        return ext;
    }

    private Map<String, Object> buildEditExt(SessionMessageHead originalMessage, IMessageAction action, IMessage.EditMessageBody editBody) {
        Map<String, Object> ext = new LinkedHashMap<>();
        ext.put("edited", true);
        ext.put("editActionMessageId", action.getMessageId());
        ext.put("editorId", StringUtils.hasText(editBody.getEditorId()) ? editBody.getEditorId() : action.getFromId());
        ext.put("editTime", Optional.ofNullable(editBody.getEditTime()).orElse(action.getMessageTime()));
        ext.put("originalMessageType", originalMessage.messageContentType());
        ext.put("originalMessageBody", originalMessage.message());
        if (originalMessage.extra() != null) {
            ext.put("originalExt", originalMessage.extra());
        }
        if (StringUtils.hasText(editBody.getOldPreview())) {
            ext.put("oldPreview", editBody.getOldPreview());
        }
        return ext;
    }

    private boolean isRecalled(SessionMessageHead messageHead) {
        return messageHead != null && Objects.equals(messageHead.messageContentType(), IMessageContentType.RECALL_MESSAGE.getCode());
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

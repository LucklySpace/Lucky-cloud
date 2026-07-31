package com.xy.lucky.message.service.impl;

import com.xy.lucky.core.enums.IMessageContentType;
import com.xy.lucky.core.model.IMGroupMessage;
import com.xy.lucky.core.model.IMessage;
import com.xy.lucky.core.model.IMSingleMessage;
import com.xy.lucky.domain.po.ImGroupMemberPo;
import com.xy.lucky.domain.po.ImGroupMessagePo;
import com.xy.lucky.domain.po.ImPrivateMessagePo;
import com.xy.lucky.domain.po.ImSessionPo;
import com.xy.lucky.domain.support.SessionMessageHead;
import com.xy.lucky.general.exception.GlobalException;
import com.xy.lucky.general.response.domain.ResultCode;
import com.xy.lucky.message.api.dto.MessageHistoryQueryDto;
import com.xy.lucky.message.api.vo.GroupMessageSendVo;
import com.xy.lucky.message.api.vo.MessageHistoryListVo;
import com.xy.lucky.message.api.vo.MessageRecordVo;
import com.xy.lucky.message.api.vo.SingleMessageSendVo;
import com.xy.lucky.message.config.MessageRpcClients;
import com.xy.lucky.message.config.SystemRuntimeConfigReader;
import com.xy.lucky.message.domain.mapper.MessageMapper;
import com.xy.lucky.message.group.GroupMemberPolicyGuard;
import com.xy.lucky.message.message.ChatViewAsyncUpdater;
import com.xy.lucky.message.message.ChatViewCoalescer;
import com.xy.lucky.message.message.MessageLifecycleOrchestrator;
import com.xy.lucky.message.relationship.RelationshipGuard;
import com.xy.lucky.message.repository.MessageDataRepository;
import com.xy.lucky.message.sensitive.BlockSensitiveWordFilter;
import com.xy.lucky.message.sensitive.SensitiveWordHitRecorder;
import com.xy.lucky.message.sequence.PrivateMessageIdBuffer;
import com.xy.lucky.message.sequence.SessionSequenceAllocator;
import com.xy.lucky.message.service.MuteService;
import com.xy.lucky.message.service.support.SingleSessionCache;
import com.xy.lucky.message.user.UserStateGuard;
import com.xy.lucky.sensitive.SensitiveWordFilter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MessageServiceImplTest {

    @Mock
    private MessageLifecycleOrchestrator messageLifecycleOrchestrator;
    @Mock
    private MessageMapper messageMapper;
    @Mock
    private MuteService muteService;
    @Mock
    private MessageRpcClients messageRpcClients;
    @Mock
    private MessageDataRepository messageDataRepository;
    @Mock
    private SessionSequenceAllocator sessionSequenceAllocator;
    @Mock
    private SensitiveWordFilter sensitiveWordFilter;
    @Mock
    private BlockSensitiveWordFilter blockSensitiveWordFilter;
    @Mock
    private SensitiveWordHitRecorder sensitiveWordHitRecorder;
    @Mock
    private UserStateGuard userStateGuard;
    @Mock
    private GroupMemberPolicyGuard groupMemberPolicyGuard;
    @Mock
    private RelationshipGuard relationshipGuard;
    @Mock
    private SingleSessionCache singleSessionCache;
    @Mock
    private PrivateMessageIdBuffer privateMessageIdBuffer;
    @Mock
    private ChatViewAsyncUpdater chatViewAsyncUpdater;
    @Mock
    private ChatViewCoalescer chatViewCoalescer;
    @Mock
    private SystemRuntimeConfigReader systemRuntimeConfigReader;

    private MessageServiceImpl messageService;

    @BeforeEach
    void setUp() {
        messageService = new MessageServiceImpl(
                messageLifecycleOrchestrator,
                messageMapper,
                muteService,
                messageRpcClients,
                messageDataRepository,
                sessionSequenceAllocator,
                sensitiveWordFilter,
                blockSensitiveWordFilter,
                sensitiveWordHitRecorder,
                userStateGuard,
                groupMemberPolicyGuard,
                relationshipGuard,
                singleSessionCache,
                privateMessageIdBuffer,
                chatViewAsyncUpdater,
                chatViewCoalescer,
                systemRuntimeConfigReader
        );
        lenient().when(systemRuntimeConfigReader.getBoolean("im.message.sensitive-filter.enabled", true)).thenReturn(true);
        lenient().when(systemRuntimeConfigReader.getBoolean("im.message.image.enabled", true)).thenReturn(true);
        lenient().when(systemRuntimeConfigReader.getBoolean("im.message.voice.enabled", true)).thenReturn(true);
        lenient().when(systemRuntimeConfigReader.getBoolean("im.message.recall.enabled", true)).thenReturn(true);
        lenient().when(systemRuntimeConfigReader.getInt("im.message.max-length", 500)).thenReturn(500);
        lenient().when(systemRuntimeConfigReader.getInt("message.recall.timeout-sec", 120)).thenReturn(120);
    }

    @Test
    void sendSingleMessageShouldReturnExistingWhenRequestIdRepeated() {
        IMSingleMessage message = new IMSingleMessage()
                .setToId("2")
                .setMessageType(1);
        message.setFromId("1")
                .setMessageTempId("req-1")
                .setMessageContentType(IMessageContentType.TEXT.getCode())
                .setMessageBody(new IMessage.TextMessageBody().setText("hello"));

        ImSessionPo session = new ImSessionPo()
                .setSessionId(10L)
                .setChatType((short) 1)
                .setUserAId(1L)
                .setUserBId(2L);
        LocalDateTime messageTime = LocalDateTime.of(2026, 7, 22, 10, 15, 30);
        ImPrivateMessagePo existing = new ImPrivateMessagePo()
                .setMessageId(100L)
                .setSessionId(10L)
                .setFromId(1L)
                .setToId(2L)
                .setMessageTempId("req-1")
                .setSequence(9L)
                .setMessageTime(messageTime);

        when(blockSensitiveWordFilter.matchedWords("hello")).thenReturn(Set.of());
        when(sensitiveWordFilter.matchedWords("hello")).thenReturn(Set.of());
        when(singleSessionCache.get(1L, 2L)).thenReturn(session);
        when(messageDataRepository.findPrivateMessageBySenderRequest(1L, "req-1")).thenReturn(existing);

        var result = messageService.sendSingleMessage(message);

        assertThat(result.getMessage().getMessageId()).isEqualTo("100");
        assertThat(result.getMessage().getSequence()).isEqualTo(9L);
        assertThat(result.getMessage().getMessageTime())
                .isEqualTo(messageTime.toInstant(ZoneOffset.UTC).toEpochMilli());
        verify(messageDataRepository, never()).createPrivateMessageIgnoreDuplicateRequest(any());
        verify(messageLifecycleOrchestrator, never()).dispatch(any(), any(), any(), any(), any());
    }

    @Test
    void singleListShouldReturnCursorMetadataWithLimitPlusOne() {
        MessageHistoryQueryDto query = new MessageHistoryQueryDto()
                .setSessionId(10L)
                .setUserId(1L)
                .setMinSequence(0L)
                .setLimit(2);
        ImSessionPo session = new ImSessionPo()
                .setSessionId(10L)
                .setChatType((short) 1)
                .setUserAId(1L)
                .setUserBId(2L);
        List<ImPrivateMessagePo> persisted = List.of(
                privateMessage(1L),
                privateMessage(2L),
                privateMessage(3L)
        );
        List<MessageRecordVo> records = List.of(
                new MessageRecordVo().setSequence(1L),
                new MessageRecordVo().setSequence(2L)
        );

        when(messageDataRepository.findSession(10L)).thenReturn(session);
        when(messageDataRepository.listPrivateMessages(10L, 0L, 3)).thenReturn(persisted);
        when(messageDataRepository.maxSequenceForPrivateSession(10L)).thenReturn(5L);
        when(messageMapper.toPrivateMessageRecordList(persisted.subList(0, 2))).thenReturn(records);

        MessageHistoryListVo result = messageService.singleList(query);

        assertThat(result.getItems()).hasSize(2);
        assertThat(result.getNextSequence()).isEqualTo(2L);
        assertThat(result.getMaxSequence()).isEqualTo(5L);
        assertThat(result.getHasMore()).isTrue();
    }

    @Test
    void singleListShouldKeepCursorWhenPageIsEmpty() {
        MessageHistoryQueryDto query = new MessageHistoryQueryDto()
                .setSessionId(10L)
                .setUserId(1L)
                .setMinSequence(7L)
                .setLimit(2);
        ImSessionPo session = new ImSessionPo()
                .setSessionId(10L)
                .setChatType((short) 1)
                .setUserAId(1L)
                .setUserBId(2L);

        when(messageDataRepository.findSession(10L)).thenReturn(session);
        when(messageDataRepository.listPrivateMessages(10L, 7L, 3)).thenReturn(List.of());
        when(messageDataRepository.maxSequenceForPrivateSession(10L)).thenReturn(7L);
        when(messageMapper.toPrivateMessageRecordList(List.of())).thenReturn(List.of());

        MessageHistoryListVo result = messageService.singleList(query);

        assertThat(result.getItems()).isEmpty();
        assertThat(result.getNextSequence()).isEqualTo(7L);
        assertThat(result.getMaxSequence()).isEqualTo(7L);
        assertThat(result.getHasMore()).isFalse();
    }

    // ------------------------------------------------------------------
    // SEND — 消息发送
    // ------------------------------------------------------------------

    @Test
    void sendSingleMessage_happyPath_dispatchesToBothParties() {
        IMSingleMessage message = singleText("1", "2", "req-happy", "hello");
        ImSessionPo session = singleSession(10L, 1L, 2L);

        when(blockSensitiveWordFilter.matchedWords("hello")).thenReturn(Set.of());
        when(sensitiveWordFilter.matchedWords("hello")).thenReturn(Set.of());
        when(singleSessionCache.get(1L, 2L)).thenReturn(session);
        when(messageDataRepository.findPrivateMessageBySenderRequest(1L, "req-happy")).thenReturn(null);
        when(privateMessageIdBuffer.next()).thenReturn("500");
        when(sessionSequenceAllocator.next(10L, false)).thenReturn(7L);
        when(messageMapper.toImPrivateMessagePo(message)).thenReturn(new ImPrivateMessagePo());
        when(messageDataRepository.createPrivateMessageIgnoreDuplicateRequest(any())).thenReturn(true);

        SingleMessageSendVo result = messageService.sendSingleMessage(message);

        assertThat(result.getMessage().getMessageId()).isEqualTo("500");
        assertThat(result.getMessage().getSequence()).isEqualTo(7L);
        verify(messageDataRepository).createPrivateMessageIgnoreDuplicateRequest(any());
        verify(chatViewCoalescer).enqueue(eq(10L), eq(1L), any(SessionMessageHead.class), eq(true));
        verify(chatViewCoalescer).enqueue(eq(10L), eq(2L), any(SessionMessageHead.class), eq(false));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Collection<String>> targets = ArgumentCaptor.forClass(Collection.class);
        ArgumentCaptor<String> sessionIdArg = ArgumentCaptor.forClass(String.class);
        verify(messageLifecycleOrchestrator).dispatch(any(), eq(message), targets.capture(), eq("500"), sessionIdArg.capture());
        assertThat(targets.getValue()).containsExactly("1", "2");
        assertThat(sessionIdArg.getValue()).isEqualTo("10");
    }

    @Test
    void sendGroupMessage_happyPath_dispatchesToAllMembers() {
        IMGroupMessage message = groupText("30", "1", "greq-happy", "hi");
        message.setMessageId("900");
        ImSessionPo session = groupSession(20L, 30L);

        when(blockSensitiveWordFilter.matchedWords("hi")).thenReturn(Set.of());
        when(sensitiveWordFilter.matchedWords("hi")).thenReturn(Set.of());
        when(messageDataRepository.findSessionByGroupId(30L)).thenReturn(session);
        when(messageDataRepository.listGroupMembers(30L))
                .thenReturn(List.of(normalMember(30L, 1L), normalMember(30L, 2L), normalMember(30L, 3L)));
        when(messageDataRepository.findGroupMessageBySenderRequest(1L, "greq-happy")).thenReturn(null);
        when(sessionSequenceAllocator.next(20L, true)).thenReturn(8L);
        when(messageMapper.toImGroupPo(message)).thenReturn(new ImGroupMessagePo());
        when(messageDataRepository.createGroupMessageIgnoreDuplicateRequest(any())).thenReturn(true);

        GroupMessageSendVo result = messageService.sendGroupMessage(message);

        assertThat(result.getMessage().getSequence()).isEqualTo(8L);
        verify(groupMemberPolicyGuard).enforce(message);
        verify(chatViewAsyncUpdater).submit(eq(20L), any());

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Collection<String>> targets = ArgumentCaptor.forClass(Collection.class);
        ArgumentCaptor<String> sessionIdArg = ArgumentCaptor.forClass(String.class);
        verify(messageLifecycleOrchestrator).dispatch(any(), eq(message), targets.capture(), eq("900"), sessionIdArg.capture());
        assertThat(targets.getValue()).containsExactly("1", "2", "3");
        assertThat(sessionIdArg.getValue()).isEqualTo("20");
    }

    @Test
    void sendSingleMessage_bannedSender_shortCircuitsWithoutPersistOrDispatch() {
        IMSingleMessage message = singleText("1", "2", "req-ban", "hello");
        doThrow(new com.xy.lucky.message.exception.MessageException(ResultCode.USER_DISABLED, "账号已被禁用"))
                .when(userStateGuard).assertActive("1");

        Throwable thrown = catchThrowable(() -> messageService.sendSingleMessage(message));

        assertResultCode(thrown, ResultCode.USER_DISABLED);
        verify(relationshipGuard, never()).assertCanSendPrivate(any(), any());
        verify(messageDataRepository, never()).createPrivateMessageIgnoreDuplicateRequest(any());
        verify(messageLifecycleOrchestrator, never()).dispatch(any(), any(), any(), any(), any());
    }

    @Test
    void sendSingleMessage_nonFriend_shortCircuitsWithoutPersistOrDispatch() {
        IMSingleMessage message = singleText("1", "2", "req-friend", "hello");
        doThrow(new com.xy.lucky.message.exception.MessageException(ResultCode.RELATION_NOT_FRIEND, "对方不是您的好友"))
                .when(relationshipGuard).assertCanSendPrivate("1", "2");

        Throwable thrown = catchThrowable(() -> messageService.sendSingleMessage(message));

        assertResultCode(thrown, ResultCode.RELATION_NOT_FRIEND);
        verify(messageDataRepository, never()).createPrivateMessageIgnoreDuplicateRequest(any());
        verify(messageLifecycleOrchestrator, never()).dispatch(any(), any(), any(), any(), any());
    }

    @Test
    void sendSingleMessage_mutedPrivate_throwsChatMutedWithoutPersistOrDispatch() {
        IMSingleMessage message = singleText("1", "2", "req-mute", "hello");
        when(muteService.isMutedInPrivate("1", "2")).thenReturn(true);

        Throwable thrown = catchThrowable(() -> messageService.sendSingleMessage(message));

        assertResultCode(thrown, ResultCode.MSG_CHAT_MUTED);
        verify(messageDataRepository, never()).createPrivateMessageIgnoreDuplicateRequest(any());
        verify(messageLifecycleOrchestrator, never()).dispatch(any(), any(), any(), any(), any());
    }

    @Test
    void sendGroupMessage_mutedGroup_throwsGroupMutedWithoutPersistOrDispatch() {
        IMGroupMessage message = groupText("30", "1", "greq-mute", "hi");
        when(muteService.isMutedInGroup("30", "1")).thenReturn(true);

        Throwable thrown = catchThrowable(() -> messageService.sendGroupMessage(message));

        assertResultCode(thrown, ResultCode.MSG_GROUP_MUTED);
        verify(groupMemberPolicyGuard, never()).enforce(any());
        verify(messageDataRepository, never()).createGroupMessageIgnoreDuplicateRequest(any());
        verify(messageLifecycleOrchestrator, never()).dispatch(any(), any(), any(), any(), any());
    }

    @Test
    void sendSingleMessage_blockedSensitiveWord_rejectsWithoutPersistOrDispatch() {
        IMSingleMessage message = singleText("1", "2", "req-block", "hello");
        when(blockSensitiveWordFilter.matchedWords("hello")).thenReturn(Set.of("hello"));

        Throwable thrown = catchThrowable(() -> messageService.sendSingleMessage(message));

        assertResultCode(thrown, ResultCode.MSG_CONTENT_HAS_SENSITIVE);
        verify(sensitiveWordFilter, never()).filter(any());
        verify(messageDataRepository, never()).createPrivateMessageIgnoreDuplicateRequest(any());
        verify(messageLifecycleOrchestrator, never()).dispatch(any(), any(), any(), any(), any());
    }

    @Test
    void sendSingleMessage_maskSensitiveWord_masksBodyAndStillDispatches() {
        IMessage.TextMessageBody body = new IMessage.TextMessageBody().setText("hello");
        IMSingleMessage message = new IMSingleMessage().setToId("2");
        message.setFromId("1")
                .setMessageId("600")
                .setMessageTempId("req-mask")
                .setMessageContentType(IMessageContentType.TEXT.getCode())
                .setMessageBody(body);
        ImSessionPo session = singleSession(10L, 1L, 2L);

        when(blockSensitiveWordFilter.matchedWords("hello")).thenReturn(Set.of());
        when(sensitiveWordFilter.matchedWords("hello")).thenReturn(Set.of("hello"));
        when(sensitiveWordFilter.filter("hello")).thenReturn("*****");
        when(singleSessionCache.get(1L, 2L)).thenReturn(session);
        when(messageDataRepository.findPrivateMessageBySenderRequest(1L, "req-mask")).thenReturn(null);
        when(sessionSequenceAllocator.next(10L, false)).thenReturn(3L);
        when(messageMapper.toImPrivateMessagePo(message)).thenReturn(new ImPrivateMessagePo());
        when(messageDataRepository.createPrivateMessageIgnoreDuplicateRequest(any())).thenReturn(true);

        messageService.sendSingleMessage(message);

        assertThat(body.getText()).isEqualTo("*****");
        verify(messageLifecycleOrchestrator).dispatch(any(), eq(message), any(), eq("600"), eq("10"));
    }

    @Test
    void sendGroupMessage_emptyMembers_throwsGroupNotFound() {
        IMGroupMessage message = groupText("30", "1", "greq-empty", "hi");
        ImSessionPo session = groupSession(20L, 30L);

        when(blockSensitiveWordFilter.matchedWords("hi")).thenReturn(Set.of());
        when(sensitiveWordFilter.matchedWords("hi")).thenReturn(Set.of());
        when(messageDataRepository.findSessionByGroupId(30L)).thenReturn(session);
        when(messageDataRepository.listGroupMembers(30L)).thenReturn(List.of());

        Throwable thrown = catchThrowable(() -> messageService.sendGroupMessage(message));

        assertResultCode(thrown, ResultCode.MSG_GROUP_NOT_FOUND);
        verify(messageDataRepository, never()).createGroupMessageIgnoreDuplicateRequest(any());
        verify(messageLifecycleOrchestrator, never()).dispatch(any(), any(), any(), any(), any());
    }

    @Test
    void sendSingleMessage_concurrentInsertRace_returnsExistingWithoutDispatch() {
        IMSingleMessage message = singleText("1", "2", "req-race", "hello");
        message.setMessageId("700");
        ImSessionPo session = singleSession(10L, 1L, 2L);
        ImPrivateMessagePo raced = new ImPrivateMessagePo()
                .setMessageId(123L)
                .setSessionId(10L)
                .setFromId(1L)
                .setToId(2L)
                .setSequence(42L)
                .setMessageTempId("req-race");

        when(blockSensitiveWordFilter.matchedWords("hello")).thenReturn(Set.of());
        when(sensitiveWordFilter.matchedWords("hello")).thenReturn(Set.of());
        when(singleSessionCache.get(1L, 2L)).thenReturn(session);
        // 首次幂等查询 → 未命中；建库因唯一冲突失败后再查 → 命中并发写入
        when(messageDataRepository.findPrivateMessageBySenderRequest(1L, "req-race"))
                .thenReturn(null, raced);
        when(sessionSequenceAllocator.next(10L, false)).thenReturn(5L);
        when(messageMapper.toImPrivateMessagePo(message)).thenReturn(new ImPrivateMessagePo());
        when(messageDataRepository.createPrivateMessageIgnoreDuplicateRequest(any())).thenReturn(false);

        SingleMessageSendVo result = messageService.sendSingleMessage(message);

        assertThat(result.getMessage().getMessageId()).isEqualTo("123");
        assertThat(result.getMessage().getSequence()).isEqualTo(42L);
        verify(messageDataRepository, times(2)).findPrivateMessageBySenderRequest(1L, "req-race");
        verify(messageLifecycleOrchestrator, never()).dispatch(any(), any(), any(), any(), any());
    }

    @Test
    void sendSingleMessage_concurrentInsertRaceNoReread_throwsOperationFailed() {
        IMSingleMessage message = singleText("1", "2", "req-race2", "hello");
        message.setMessageId("701");
        ImSessionPo session = singleSession(10L, 1L, 2L);

        when(blockSensitiveWordFilter.matchedWords("hello")).thenReturn(Set.of());
        when(sensitiveWordFilter.matchedWords("hello")).thenReturn(Set.of());
        when(singleSessionCache.get(1L, 2L)).thenReturn(session);
        // 两次幂等查询都未命中（default null）：保存失败且无并发写入 → 判定为真失败
        when(sessionSequenceAllocator.next(10L, false)).thenReturn(6L);
        when(messageMapper.toImPrivateMessagePo(message)).thenReturn(new ImPrivateMessagePo());
        when(messageDataRepository.createPrivateMessageIgnoreDuplicateRequest(any())).thenReturn(false);

        Throwable thrown = catchThrowable(() -> messageService.sendSingleMessage(message));

        assertResultCode(thrown, ResultCode.MSG_OPERATION_FAILED);
        verify(messageLifecycleOrchestrator, never()).dispatch(any(), any(), any(), any(), any());
    }

    // ------------------------------------------------------------------
    // SYNC — 消息同步
    // ------------------------------------------------------------------

    @Test
    void groupListShouldReturnCursorMetadataWithLimitPlusOne() {
        MessageHistoryQueryDto query = new MessageHistoryQueryDto()
                .setSessionId(20L)
                .setUserId(1L)
                .setMinSequence(0L)
                .setLimit(2);
        ImSessionPo session = groupSession(20L, 30L);
        List<ImGroupMessagePo> persisted = List.of(
                groupMessage(1L),
                groupMessage(2L),
                groupMessage(3L)
        );
        List<MessageRecordVo> records = List.of(
                new MessageRecordVo().setSequence(1L),
                new MessageRecordVo().setSequence(2L)
        );

        when(messageDataRepository.findSession(20L)).thenReturn(session);
        when(messageDataRepository.findGroupMember(30L, 1L)).thenReturn(normalMember(30L, 1L));
        when(messageDataRepository.listGroupMessages(20L, 0L, 3)).thenReturn(persisted);
        when(messageDataRepository.maxSequenceForGroupSession(20L)).thenReturn(5L);
        when(messageMapper.toGroupMessageRecordList(persisted.subList(0, 2))).thenReturn(records);

        MessageHistoryListVo result = messageService.groupList(query);

        assertThat(result.getItems()).hasSize(2);
        assertThat(result.getNextSequence()).isEqualTo(2L);
        assertThat(result.getMaxSequence()).isEqualTo(5L);
        assertThat(result.getHasMore()).isTrue();
    }

    @Test
    void singleList_sessionNotFound_throwsChatNotFound() {
        MessageHistoryQueryDto query = new MessageHistoryQueryDto()
                .setSessionId(10L)
                .setUserId(1L);
        when(messageDataRepository.findSession(10L)).thenReturn(null);

        Throwable thrown = catchThrowable(() -> messageService.singleList(query));

        assertResultCode(thrown, ResultCode.MSG_CHAT_NOT_FOUND);
        verify(messageDataRepository, never()).listPrivateMessages(any(), any(), org.mockito.ArgumentMatchers.anyInt());
    }

    @Test
    void singleList_typeMismatch_throwsChatTypeMismatch() {
        MessageHistoryQueryDto query = new MessageHistoryQueryDto()
                .setSessionId(10L)
                .setUserId(1L);
        when(messageDataRepository.findSession(10L)).thenReturn(groupSession(10L, 30L));

        Throwable thrown = catchThrowable(() -> messageService.singleList(query));

        assertResultCode(thrown, ResultCode.MSG_CHAT_TYPE_MISMATCH);
        verify(messageDataRepository, never()).listPrivateMessages(any(), any(), org.mockito.ArgumentMatchers.anyInt());
    }

    @Test
    void singleList_nonParticipant_throwsChatForbidden() {
        MessageHistoryQueryDto query = new MessageHistoryQueryDto()
                .setSessionId(10L)
                .setUserId(9L);
        when(messageDataRepository.findSession(10L)).thenReturn(singleSession(10L, 1L, 2L));

        Throwable thrown = catchThrowable(() -> messageService.singleList(query));

        assertResultCode(thrown, ResultCode.MSG_CHAT_FORBIDDEN);
        verify(messageDataRepository, never()).listPrivateMessages(any(), any(), org.mockito.ArgumentMatchers.anyInt());
    }

    @Test
    void groupList_typeMismatch_throwsChatTypeMismatch() {
        MessageHistoryQueryDto query = new MessageHistoryQueryDto()
                .setSessionId(20L)
                .setUserId(1L);
        when(messageDataRepository.findSession(20L)).thenReturn(singleSession(20L, 1L, 2L));

        Throwable thrown = catchThrowable(() -> messageService.groupList(query));

        assertResultCode(thrown, ResultCode.MSG_CHAT_TYPE_MISMATCH);
        verify(messageDataRepository, never()).listGroupMessages(any(), any(), org.mockito.ArgumentMatchers.anyInt());
    }

    @Test
    void groupList_nonMember_throwsChatForbidden() {
        MessageHistoryQueryDto query = new MessageHistoryQueryDto()
                .setSessionId(20L)
                .setUserId(9L);
        when(messageDataRepository.findSession(20L)).thenReturn(groupSession(20L, 30L));
        when(messageDataRepository.findGroupMember(30L, 9L)).thenReturn(null);

        Throwable thrown = catchThrowable(() -> messageService.groupList(query));

        assertResultCode(thrown, ResultCode.MSG_CHAT_FORBIDDEN);
        verify(messageDataRepository, never()).listGroupMessages(any(), any(), org.mockito.ArgumentMatchers.anyInt());
    }

    @Test
    void singleList_nullLimit_defaultsTo200AndQueriesLimitPlusOne() {
        MessageHistoryQueryDto query = new MessageHistoryQueryDto()
                .setSessionId(10L)
                .setUserId(1L)
                .setLimit(null);
        stubSingleListAccess();

        messageService.singleList(query);

        verify(messageDataRepository).listPrivateMessages(10L, 0L, 201);
    }

    @Test
    void singleList_limitAbove200_clampsTo200AndQueriesLimitPlusOne() {
        MessageHistoryQueryDto query = new MessageHistoryQueryDto()
                .setSessionId(10L)
                .setUserId(1L)
                .setLimit(500);
        stubSingleListAccess();

        messageService.singleList(query);

        verify(messageDataRepository).listPrivateMessages(10L, 0L, 201);
    }

    @Test
    void singleList_nonPositiveLimit_clampsTo1AndQueriesLimitPlusOne() {
        MessageHistoryQueryDto query = new MessageHistoryQueryDto()
                .setSessionId(10L)
                .setUserId(1L)
                .setLimit(0);
        stubSingleListAccess();

        messageService.singleList(query);

        verify(messageDataRepository).listPrivateMessages(10L, 0L, 2);
    }

    // ------------------------------------------------------------------
    // helpers
    // ------------------------------------------------------------------

    private void stubSingleListAccess() {
        when(messageDataRepository.findSession(10L)).thenReturn(singleSession(10L, 1L, 2L));
        lenient().when(messageDataRepository.maxSequenceForPrivateSession(10L)).thenReturn(0L);
    }

    private static IMSingleMessage singleText(String fromId, String toId, String tempId, String text) {
        IMSingleMessage message = new IMSingleMessage().setToId(toId);
        message.setFromId(fromId)
                .setMessageTempId(tempId)
                .setMessageContentType(IMessageContentType.TEXT.getCode())
                .setMessageBody(new IMessage.TextMessageBody().setText(text));
        return message;
    }

    private static IMGroupMessage groupText(String groupId, String fromId, String tempId, String text) {
        IMGroupMessage message = new IMGroupMessage().setGroupId(groupId);
        message.setFromId(fromId)
                .setMessageTempId(tempId)
                .setMessageContentType(IMessageContentType.TEXT.getCode())
                .setMessageBody(new IMessage.TextMessageBody().setText(text));
        return message;
    }

    private static ImSessionPo singleSession(long sessionId, long userA, long userB) {
        return new ImSessionPo()
                .setSessionId(sessionId)
                .setChatType((short) 1)
                .setUserAId(userA)
                .setUserBId(userB);
    }

    private static ImSessionPo groupSession(long sessionId, long groupId) {
        return new ImSessionPo()
                .setSessionId(sessionId)
                .setChatType((short) 2)
                .setGroupId(groupId);
    }

    private static ImGroupMemberPo normalMember(long groupId, long userId) {
        return new ImGroupMemberPo()
                .setGroupId(groupId)
                .setUserId(userId)
                .setMemberStatus((short) 1);
    }

    private static ImGroupMessagePo groupMessage(Long sequence) {
        return new ImGroupMessagePo()
                .setMessageId(2000L + sequence)
                .setSessionId(20L)
                .setFromId(1L)
                .setGroupId(30L)
                .setSequence(sequence);
    }

    private static void assertResultCode(Throwable thrown, ResultCode expected) {
        assertThat(thrown).isInstanceOf(GlobalException.class);
        assertThat(((GlobalException) thrown).getCode()).isEqualTo(expected.getCode());
    }

    private static ImPrivateMessagePo privateMessage(Long sequence) {
        return new ImPrivateMessagePo()
                .setMessageId(1000L + sequence)
                .setSessionId(10L)
                .setFromId(1L)
                .setToId(2L)
                .setSequence(sequence);
    }
}

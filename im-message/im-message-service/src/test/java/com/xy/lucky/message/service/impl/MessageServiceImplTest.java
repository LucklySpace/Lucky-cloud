package com.xy.lucky.message.service.impl;

import com.xy.lucky.core.enums.IMessageContentType;
import com.xy.lucky.core.model.IMessage;
import com.xy.lucky.core.model.IMSingleMessage;
import com.xy.lucky.domain.po.ImPrivateMessagePo;
import com.xy.lucky.domain.po.ImSessionPo;
import com.xy.lucky.message.api.dto.MessageHistoryQueryDto;
import com.xy.lucky.message.api.vo.MessageHistoryListVo;
import com.xy.lucky.message.api.vo.MessageRecordVo;
import com.xy.lucky.message.config.MessageRpcClients;
import com.xy.lucky.message.config.SystemRuntimeConfigReader;
import com.xy.lucky.message.domain.mapper.MessageMapper;
import com.xy.lucky.message.domain.mapper.MessageMappingConverters;
import com.xy.lucky.message.domain.mapper.OfflineMessageMapper;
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

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.lenient;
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
    private MessageMappingConverters messageMappingConverters;
    @Mock
    private OfflineMessageMapper offlineMessageMapper;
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
                messageMappingConverters,
                offlineMessageMapper,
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

    private static ImPrivateMessagePo privateMessage(Long sequence) {
        return new ImPrivateMessagePo()
                .setMessageId(1000L + sequence)
                .setSessionId(10L)
                .setFromId(1L)
                .setToId(2L)
                .setSequence(sequence);
    }
}

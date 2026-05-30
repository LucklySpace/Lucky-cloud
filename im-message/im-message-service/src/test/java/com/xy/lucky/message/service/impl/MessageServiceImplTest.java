package com.xy.lucky.message.service.impl;

import com.xy.lucky.core.enums.IMessageContentType;
import com.xy.lucky.core.enums.IMessageType;
import com.xy.lucky.core.model.IMGroupAction;
import com.xy.lucky.core.model.IMGroupMessage;
import com.xy.lucky.core.model.IMSingleMessage;
import com.xy.lucky.core.model.IMessage;
import com.xy.lucky.core.model.IMessageAction;
import com.xy.lucky.domain.po.ImChatPo;
import com.xy.lucky.domain.po.ImGroupMemberPo;
import com.xy.lucky.domain.po.ImMessagePo;
import com.xy.lucky.domain.po.ImSessionPo;
import com.xy.lucky.message.common.LeafIdGenerator;
import com.xy.lucky.message.config.IdGeneratorConstant;
import com.xy.lucky.message.domain.mapper.MessageBeanMapper;
import com.xy.lucky.message.message.MessageLifecycleOrchestrator;
import com.xy.lucky.message.service.MuteService;
import com.xy.lucky.rpc.api.database.chat.ImChatDubboService;
import com.xy.lucky.rpc.api.database.group.ImGroupMemberDubboService;
import com.xy.lucky.rpc.api.database.message.ImGroupMessageDubboService;
import com.xy.lucky.rpc.api.database.message.ImSingleMessageDubboService;
import com.xy.lucky.rpc.api.database.session.ImSessionDubboService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.times;

@ExtendWith(MockitoExtension.class)
class MessageServiceImplTest {

    @Mock
    private MessageLifecycleOrchestrator messageLifecycleOrchestrator;
    @Mock
    private MessageBeanMapper messageBeanMapper;
    @Mock
    private MuteService muteService;
    @Mock
    private RedisTemplate<String, Object> redisTemplate;
    @Mock
    private ValueOperations<String, Object> valueOperations;
    @Mock
    private ImSessionDubboService sessionDubboService;
    @Mock
    private ImSingleMessageDubboService singleMessageDubboService;
    @Mock
    private ImGroupMessageDubboService groupMessageDubboService;
    @Mock
    private ImGroupMemberDubboService groupMemberDubboService;
    @Mock
    private ImChatDubboService chatDubboService;
    @Mock
    private LeafIdGenerator leafIdGenerator;

    private MessageServiceImpl messageService;

    @BeforeEach
    void setUp() {
        messageService = new MessageServiceImpl(
                messageLifecycleOrchestrator,
                messageBeanMapper,
                muteService,
                redisTemplate,
                leafIdGenerator
        );
        ReflectionTestUtils.setField(messageService, "sessionDubboService", sessionDubboService);
        ReflectionTestUtils.setField(messageService, "singleMessageDubboService", singleMessageDubboService);
        ReflectionTestUtils.setField(messageService, "groupMessageDubboService", groupMessageDubboService);
        ReflectionTestUtils.setField(messageService, "groupMemberDubboService", groupMemberDubboService);
        ReflectionTestUtils.setField(messageService, "chatDubboService", chatDubboService);

        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(redisTemplate.hasKey(anyString())).thenReturn(true);
        when(leafIdGenerator.nextLong(anyString())).thenReturn(999L);
        when(leafIdGenerator.nextString(anyString())).thenReturn("999");
        when(messageBeanMapper.messageBodyToObject(any())).thenReturn(Map.of("serialized", true));
        when(messageBeanMapper.mapToObject(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void sendSingleMessageShouldCreateSessionPersistAndDispatch() {
        IMSingleMessage dto = IMSingleMessage.builder()
                .fromId("1")
                .toId("2")
                .messageTempId("temp-1")
                .messageType(IMessageType.SINGLE_MESSAGE.getCode())
                .messageContentType(IMessageContentType.TEXT.getCode())
                .messageTime(System.currentTimeMillis())
                .messageBody(new IMessage.TextMessageBody().setText("hello"))
                .build();

        when(muteService.isMutedInPrivate("1", "2")).thenReturn(false);
        when(sessionDubboService.queryOneBySingleUsers(1L, 2L)).thenReturn(null);
        when(sessionDubboService.create(any(ImSessionPo.class))).thenReturn(true);
        when(valueOperations.increment(anyString())).thenReturn(1L);
        when(messageBeanMapper.toImSingleMessagePo(any(IMSingleMessage.class))).thenAnswer(invocation -> {
            IMSingleMessage message = invocation.getArgument(0);
            return new ImMessagePo()
                    .setMessageId(Long.parseLong(message.getMessageId()))
                    .setFromUserId(1L)
                    .setMessageType((short) message.getMessageContentType().intValue())
                    .setMessageTime(LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(message.getMessageTime()), ZoneOffset.UTC));
        });
        when(singleMessageDubboService.create(any(ImMessagePo.class))).thenReturn(true);
        when(chatDubboService.createOrModify(any(ImChatPo.class))).thenReturn(true);

        IMSingleMessage result = messageService.sendSingleMessage(dto);

        assertNotNull(result.getMessageId());
        assertEquals(1L, result.getSequence());
        verify(sessionDubboService).create(any(ImSessionPo.class));
        verify(singleMessageDubboService).create(any(ImMessagePo.class));
        verify(chatDubboService).createOrModify(any(ImChatPo.class));
        verify(leafIdGenerator).nextString(IdGeneratorConstant.private_message_id);
        verify(leafIdGenerator).nextLong(IdGeneratorConstant.session_id);
        verify(leafIdGenerator, times(2)).nextLong(IdGeneratorConstant.chat_id);
        verify(messageLifecycleOrchestrator).dispatch(eq(IMessageType.SINGLE_MESSAGE.getCode()), eq(result), eq(List.of("1", "2")), eq(result.getMessageId()));
    }

    @Test
    void sendGroupMessageShouldPersistAndDispatchToAllMembers() {
        IMGroupMessage dto = IMGroupMessage.builder()
                .fromId("1")
                .groupId("100")
                .messageTempId("temp-2")
                .messageType(IMessageType.GROUP_MESSAGE.getCode())
                .messageContentType(IMessageContentType.TEXT.getCode())
                .messageTime(System.currentTimeMillis())
                .messageBody(new IMessage.TextMessageBody().setText("group"))
                .build();

        ImSessionPo session = new ImSessionPo().setSessionId(900L).setGroupId(100L);
        when(muteService.isMutedInGroup("100", "1")).thenReturn(false);
        when(sessionDubboService.queryOneByGroupId(100L)).thenReturn(session);
        when(groupMemberDubboService.queryList(100L)).thenReturn(List.of(
                new ImGroupMemberPo().setUserId(1L).setMemberStatus((short) 1),
                new ImGroupMemberPo().setUserId(2L).setMemberStatus((short) 1),
                new ImGroupMemberPo().setUserId(3L).setMemberStatus((short) 1)
        ));
        when(valueOperations.increment(anyString())).thenReturn(7L);
        when(messageBeanMapper.toImGroupMessagePo(any(IMGroupMessage.class))).thenAnswer(invocation -> {
            IMGroupMessage message = invocation.getArgument(0);
            return new ImMessagePo()
                    .setMessageId(Long.parseLong(message.getMessageId()))
                    .setFromUserId(1L)
                    .setMessageType((short) message.getMessageContentType().intValue())
                    .setMessageTime(LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(message.getMessageTime()), ZoneOffset.UTC));
        });
        when(groupMessageDubboService.create(any(ImMessagePo.class))).thenReturn(true);
        when(chatDubboService.createOrModify(any(ImChatPo.class))).thenReturn(true);

        IMGroupMessage result = messageService.sendGroupMessage(dto);

        assertEquals(7L, result.getSequence());
        assertEquals(List.of("1", "2", "3"), result.getToList());
        verify(groupMessageDubboService).create(any(ImMessagePo.class));
        verify(chatDubboService).createOrModify(any(ImChatPo.class));
        verify(messageLifecycleOrchestrator).dispatch(eq(IMessageType.GROUP_MESSAGE.getCode()), eq(result), eq(List.of("1", "2", "3")), eq(result.getMessageId()));
    }

    @Test
    void sendGroupMessageShouldInitializeSequenceFromPersistedMaxWhenRedisKeyMissing() {
        IMGroupMessage dto = IMGroupMessage.builder()
                .fromId("1")
                .groupId("100")
                .messageTempId("temp-seq-init")
                .messageType(IMessageType.GROUP_MESSAGE.getCode())
                .messageContentType(IMessageContentType.TEXT.getCode())
                .messageTime(System.currentTimeMillis())
                .messageBody(new IMessage.TextMessageBody().setText("group"))
                .build();

        ImSessionPo session = new ImSessionPo().setSessionId(900L).setGroupId(100L);
        when(muteService.isMutedInGroup("100", "1")).thenReturn(false);
        when(sessionDubboService.queryOneByGroupId(100L)).thenReturn(session);
        when(groupMemberDubboService.queryList(100L)).thenReturn(List.of(
                new ImGroupMemberPo().setUserId(1L).setMemberStatus((short) 1),
                new ImGroupMemberPo().setUserId(2L).setMemberStatus((short) 1)
        ));
        when(redisTemplate.hasKey("im:message:session:sequence:900")).thenReturn(false, false, false, true);
        when(valueOperations.setIfAbsent(eq("im:message:session:sequence:init:900"), eq("1"), any(Duration.class))).thenReturn(true);
        when(groupMessageDubboService.queryMaxSequenceBySession(900L)).thenReturn(7L);
        when(valueOperations.increment("im:message:session:sequence:900")).thenReturn(8L);
        when(messageBeanMapper.toImGroupMessagePo(any(IMGroupMessage.class))).thenAnswer(invocation -> {
            IMGroupMessage message = invocation.getArgument(0);
            return new ImMessagePo()
                    .setMessageId(Long.parseLong(message.getMessageId()))
                    .setFromUserId(1L)
                    .setMessageType((short) message.getMessageContentType().intValue())
                    .setMessageTime(LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(message.getMessageTime()), ZoneOffset.UTC));
        });
        when(groupMessageDubboService.create(any(ImMessagePo.class))).thenReturn(true);
        when(chatDubboService.createOrModify(any(ImChatPo.class))).thenReturn(true);

        IMGroupMessage result = messageService.sendGroupMessage(dto);

        assertEquals(8L, result.getSequence());
        verify(valueOperations).set("im:message:session:sequence:900", 7L);
        verify(groupMessageDubboService).queryMaxSequenceBySession(900L);
    }

    @Test
    void acknowledgeShouldDelegateToLifecycleOrchestrator() {
        messageService.acknowledge("m1", "u1");

        verify(messageLifecycleOrchestrator).acknowledge("m1", "u1");
    }

    @Test
    void sendGroupActionShouldPersistAndDispatchByGroupOperationType() {
        IMGroupAction dto = IMGroupAction.builder()
                .fromId("1")
                .groupId("100")
                .messageTempId("temp-group-action")
                .messageType(IMessageType.GROUP_MESSAGE.getCode())
                .messageContentType(IMessageContentType.GROUP_OPERATION.getCode())
                .messageTime(System.currentTimeMillis())
                .messageBody(IMessage.GroupOperationMessageBody.builder()
                        .operationType(IMessageContentType.MUTE_MEMBER.getCode())
                        .groupId("100")
                        .operatorId("1")
                        .operationTime(System.currentTimeMillis())
                        .description("群操作")
                        .build())
                .build();

        ImSessionPo session = new ImSessionPo().setSessionId(900L).setGroupId(100L);
        when(sessionDubboService.queryOneByGroupId(100L)).thenReturn(session);
        when(groupMemberDubboService.queryList(100L)).thenReturn(List.of(
                new ImGroupMemberPo().setUserId(1L).setMemberStatus((short) 1),
                new ImGroupMemberPo().setUserId(2L).setMemberStatus((short) 1)
        ));
        when(valueOperations.increment(anyString())).thenReturn(3L);
        when(groupMessageDubboService.create(any(ImMessagePo.class))).thenReturn(true);
        when(chatDubboService.createOrModify(any(ImChatPo.class))).thenReturn(true);

        messageService.sendGroupAction(dto);

        assertNotNull(dto.getMessageId());
        assertEquals(3L, dto.getSequence());
        assertEquals(List.of("1", "2"), dto.getToList());
        verify(groupMessageDubboService).create(any(ImMessagePo.class));
        verify(leafIdGenerator).nextString(IdGeneratorConstant.group_action_id);
        verify(messageLifecycleOrchestrator).dispatch(eq(IMessageType.GROUP_OPERATION.getCode()), eq(dto), eq(List.of("1", "2")), eq(dto.getMessageId()));
    }

    @Test
    void sendVideoMessageShouldUseVideoMessageLeafKey() {
        IMVideoMessage dto = IMVideoMessage.builder()
                .fromId("1")
                .toId("2")
                .messageType(IMessageType.VIDEO_MESSAGE.getCode())
                .messageTime(System.currentTimeMillis())
                .build();

        messageService.sendVideoMessage(dto);

        assertEquals("999", dto.getMessageId());
        verify(leafIdGenerator).nextString(IdGeneratorConstant.video_message_id);
        verify(messageLifecycleOrchestrator).dispatch(eq(IMessageType.VIDEO_MESSAGE.getCode()), eq(dto), eq(List.of("1", "2")), eq(dto.getMessageId()));
    }

    @Test
    void recallMessageShouldModifyOriginalMessageAndDispatch() {
        IMessageAction dto = IMessageAction.builder()
                .fromId("1")
                .toId("2")
                .messageTempId("temp-recall")
                .messageType(IMessageType.MESSAGE_OPERATION.getCode())
                .messageContentType(IMessageContentType.RECALL_MESSAGE.getCode())
                .messageTime(System.currentTimeMillis())
                .messageBody(new IMessage.RecallMessageBody()
                        .setMessageId("2001")
                        .setOperatorId("1")
                        .setRecallTime(System.currentTimeMillis())
                        .setReason("撤回"))
                .build();

        ImMessagePo original = new ImMessagePo()
                .setMessageId(2001L)
                .setSessionId(10L)
                .setFromUserId(1L)
                .setMessageType((short) IMessageContentType.TEXT.getCode().intValue())
                .setMessageBody(Map.of("text", "hello"))
                .setExt(Map.of("source", "unit-test"));
        ImSessionPo session = new ImSessionPo()
                .setSessionId(10L)
                .setSessionType((short) 1)
                .setUserAId(1L)
                .setUserBId(2L);
        when(singleMessageDubboService.queryOne(2001L)).thenReturn(original);
        when(sessionDubboService.queryOne(10L)).thenReturn(session);
        when(singleMessageDubboService.modify(any(ImMessagePo.class))).thenReturn(true);

        messageService.recallMessage(dto);

        ArgumentCaptor<ImMessagePo> messageCaptor = ArgumentCaptor.forClass(ImMessagePo.class);
        verify(singleMessageDubboService).modify(messageCaptor.capture());
        ImMessagePo updated = messageCaptor.getValue();
        assertEquals(2001L, updated.getMessageId());
        assertEquals((short) IMessageContentType.RECALL_MESSAGE.getCode().intValue(), updated.getMessageType());
        assertNotNull(updated.getMessageBody());
        assertTrue(updated.getExt() instanceof Map<?, ?>);
        assertNotNull(dto.getMessageId());
        verify(messageLifecycleOrchestrator).dispatch(eq(IMessageType.MESSAGE_OPERATION.getCode()), eq(dto), eq(List.of("1", "2")), eq(dto.getMessageId()));
    }

    @Test
    void editMessageShouldModifyOriginalMessageAndDispatch() {
        IMessageAction dto = IMessageAction.builder()
                .fromId("1")
                .toId("2")
                .messageTempId("temp-edit")
                .messageType(IMessageType.MESSAGE_OPERATION.getCode())
                .messageContentType(IMessageContentType.EDIT_MESSAGE.getCode())
                .messageTime(System.currentTimeMillis())
                .messageBody(new IMessage.EditMessageBody()
                        .setMessageId("3001")
                        .setEditorId("1")
                        .setEditTime(System.currentTimeMillis())
                        .setNewMessageContentType(IMessageContentType.TEXT.getCode())
                        .setNewMessageBody(Map.of("text", "edited"))
                        .setOldPreview("old"))
                .build();

        ImMessagePo original = new ImMessagePo()
                .setMessageId(3001L)
                .setSessionId(11L)
                .setFromUserId(1L)
                .setMessageType((short) IMessageContentType.TEXT.getCode().intValue())
                .setMessageBody(Map.of("text", "before"))
                .setExt(Map.of("source", "unit-test"));
        ImSessionPo session = new ImSessionPo()
                .setSessionId(11L)
                .setSessionType((short) 1)
                .setUserAId(1L)
                .setUserBId(2L);
        when(singleMessageDubboService.queryOne(3001L)).thenReturn(original);
        when(sessionDubboService.queryOne(11L)).thenReturn(session);
        when(singleMessageDubboService.modify(any(ImMessagePo.class))).thenReturn(true);

        messageService.recallMessage(dto);

        ArgumentCaptor<ImMessagePo> messageCaptor = ArgumentCaptor.forClass(ImMessagePo.class);
        verify(singleMessageDubboService).modify(messageCaptor.capture());
        ImMessagePo updated = messageCaptor.getValue();
        assertEquals(3001L, updated.getMessageId());
        assertEquals((short) IMessageContentType.TEXT.getCode().intValue(), updated.getMessageType());
        assertTrue(updated.getMessageBody() instanceof Map<?, ?>);
        assertTrue(updated.getExt() instanceof Map<?, ?>);
        assertNotNull(dto.getMessageId());
        verify(messageLifecycleOrchestrator).dispatch(eq(IMessageType.MESSAGE_OPERATION.getCode()), eq(dto), eq(List.of("1", "2")), eq(dto.getMessageId()));
    }
}

package com.xy.lucky.business.service.impl;

import com.xy.lucky.business.common.LeafIdGenerator;
import com.xy.lucky.business.common.LockExecutor;
import com.xy.lucky.business.config.IdGeneratorConstant;
import com.xy.lucky.business.domain.dto.ChatDto;
import com.xy.lucky.business.domain.mapper.ChatBeanMapper;
import com.xy.lucky.business.domain.vo.ChatVo;
import com.xy.lucky.core.enums.IMessageType;
import com.xy.lucky.domain.po.ImChatPo;
import com.xy.lucky.domain.po.ImSessionPo;
import com.xy.lucky.domain.po.ImUserDataPo;
import com.xy.lucky.rpc.api.database.chat.ImChatDubboService;
import com.xy.lucky.rpc.api.database.group.ImGroupDubboService;
import com.xy.lucky.rpc.api.database.message.ImGroupMessageDubboService;
import com.xy.lucky.rpc.api.database.message.ImSingleMessageDubboService;
import com.xy.lucky.rpc.api.database.session.ImSessionDubboService;
import com.xy.lucky.rpc.api.database.session.ImSessionReadCursorDubboService;
import com.xy.lucky.rpc.api.database.user.ImUserDataDubboService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ChatServiceImplTest {

    @Mock
    private LockExecutor lockExecutor;
    @Mock
    private ChatBeanMapper chatBeanMapper;
    @Mock
    private LeafIdGenerator leafIdGenerator;
    @Mock
    private ImChatDubboService chatDubboService;
    @Mock
    private ImSessionDubboService sessionDubboService;
    @Mock
    private ImSessionReadCursorDubboService sessionReadCursorDubboService;
    @Mock
    private ImUserDataDubboService userDataDubboService;
    @Mock
    private ImGroupDubboService groupDubboService;
    @Mock
    private ImSingleMessageDubboService singleMessageDubboService;
    @Mock
    private ImGroupMessageDubboService groupMessageDubboService;

    private ChatServiceImpl chatService;

    @BeforeEach
    void setUp() {
        chatService = new ChatServiceImpl(lockExecutor, chatBeanMapper, leafIdGenerator);
        ReflectionTestUtils.setField(chatService, "chatDubboService", chatDubboService);
        ReflectionTestUtils.setField(chatService, "sessionDubboService", sessionDubboService);
        ReflectionTestUtils.setField(chatService, "sessionReadCursorDubboService", sessionReadCursorDubboService);
        ReflectionTestUtils.setField(chatService, "userDataDubboService", userDataDubboService);
        ReflectionTestUtils.setField(chatService, "groupDubboService", groupDubboService);
        ReflectionTestUtils.setField(chatService, "singleMessageDubboService", singleMessageDubboService);
        ReflectionTestUtils.setField(chatService, "groupMessageDubboService", groupMessageDubboService);

        doAnswer(invocation -> {
            Supplier<?> supplier = invocation.getArgument(1);
            return supplier.get();
        }).when(lockExecutor).execute(anyString(), any(Supplier.class));
        when(chatBeanMapper.toChatVo(any(ImChatPo.class))).thenReturn(new ChatVo());
    }

    @Test
    void createShouldUseSessionAndChatLeafKeysForNewSingleChat() {
        ChatDto dto = new ChatDto()
                .setFromId(1L)
                .setToId(2L)
                .setChatType(IMessageType.SINGLE_MESSAGE.getCode());

        when(sessionDubboService.queryOneBySingleUsers(1L, 2L)).thenReturn(null);
        when(leafIdGenerator.nextLong(IdGeneratorConstant.session_id)).thenReturn(100L);
        when(leafIdGenerator.nextLong(IdGeneratorConstant.chat_id)).thenReturn(200L);
        when(sessionDubboService.create(any(ImSessionPo.class))).thenReturn(true);
        when(chatDubboService.queryOne(1L, 100L)).thenReturn(null);
        when(chatDubboService.create(any(ImChatPo.class))).thenReturn(true);
        when(sessionDubboService.queryOne(100L)).thenReturn(new ImSessionPo()
                .setSessionId(100L)
                .setSessionType((short) 1)
                .setUserAId(1L)
                .setUserBId(2L));
        when(userDataDubboService.queryOne(2L)).thenReturn(new ImUserDataPo()
                .setUserId(2L)
                .setNickname("u2")
                .setAvatar("a.png"));

        ChatVo result = chatService.create(dto);

        assertNotNull(result);
        assertEquals(2L, result.getToId());
        verify(leafIdGenerator).nextLong(IdGeneratorConstant.session_id);
        verify(leafIdGenerator).nextLong(IdGeneratorConstant.chat_id);

        ArgumentCaptor<ImSessionPo> sessionCaptor = ArgumentCaptor.forClass(ImSessionPo.class);
        verify(sessionDubboService).create(sessionCaptor.capture());
        assertEquals(100L, sessionCaptor.getValue().getSessionId());

        ArgumentCaptor<ImChatPo> chatCaptor = ArgumentCaptor.forClass(ImChatPo.class);
        verify(chatDubboService).create(chatCaptor.capture());
        assertEquals(200L, chatCaptor.getValue().getChatId());
    }
}

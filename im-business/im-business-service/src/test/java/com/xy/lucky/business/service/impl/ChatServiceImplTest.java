package com.xy.lucky.business.service.impl;

import com.xy.lucky.business.api.dto.chat.ChatCreateDto;
import com.xy.lucky.business.api.vo.chat.ChatSessionVo;
import com.xy.lucky.business.common.LockExecutor;
import com.xy.lucky.business.config.BusinessRpcClients;
import com.xy.lucky.business.domain.mapper.ChatMapper;
import com.xy.lucky.business.exception.ChatException;
import com.xy.lucky.business.repository.chat.ChatSessionRepository;
import com.xy.lucky.core.enums.IMessageType;
import com.xy.lucky.domain.po.ImChatPo;
import com.xy.lucky.domain.po.ImSessionPo;
import com.xy.lucky.domain.po.ImUserDataPo;
import com.xy.lucky.rpc.api.leaf.ImBizIdDubboService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.quality.Strictness;

import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ChatServiceImplTest {

    @Mock
    private LockExecutor lockExecutor;
    @Mock
    private ChatMapper chatMapper;
    @Mock
    private ChatSessionRepository chatSessionRepository;
    @Mock
    private ImBizIdDubboService bizIdService;
    @Mock
    private BusinessRpcClients businessRpcClients;

    private ChatServiceImpl chatService;

    @BeforeEach
    void setUp() {
        when(businessRpcClients.getBizIdService()).thenReturn(bizIdService);
        chatService = new ChatServiceImpl(lockExecutor, chatMapper, chatSessionRepository, businessRpcClients);

        doAnswer(invocation -> {
            Supplier<?> supplier = invocation.getArgument(1);
            return supplier.get();
        }).when(lockExecutor).execute(anyString(), any(Supplier.class));
    }

    @Test
    void createShouldUseTypedSessionAndChatIds() {
        ChatCreateDto request = new ChatCreateDto();
        request.setOwnerId(1L);
        request.setToId(2L);
        request.setChatType(IMessageType.SINGLE_MESSAGE.getCode());

        ImSessionPo session = new ImSessionPo().setSessionId(100L).setChatType((short) 1).setUserAId(1L).setUserBId(2L);
        when(chatSessionRepository.findSessionBySingleUsers(1L, 2L)).thenReturn(null);
        when(bizIdService.nextSessionId()).thenReturn(100L);
        when(chatSessionRepository.createSession(any())).thenReturn(true);
        when(chatSessionRepository.findChat(1L, 100L)).thenReturn(null);
        when(chatMapper.toNewChatPo(anyLong(), anyLong(), any(ChatCreateDto.class)))
                .thenReturn(new ImChatPo().setOwnerId(1L).setSessionId(100L));
        when(bizIdService.nextChatId()).thenReturn(200L);
        when(chatSessionRepository.createChat(any())).thenReturn(true);
        when(chatSessionRepository.findSession(100L)).thenReturn(session);
        when(chatSessionRepository.findUserData(2L)).thenReturn(new ImUserDataPo().setUserId(2L).setNickname("peer"));

        ChatSessionVo expected = new ChatSessionVo().setChatId(200L).setSessionId(100L);
        when(chatMapper.toSessionVo(any(), any(), anyLong(), any(), any(), any(), any())).thenReturn(expected);

        ChatSessionVo result = chatService.create(request);
        assertNotNull(result);
        assertEquals(200L, result.getChatId());
    }

    @Test
    void createShouldRejectSelfSingleChat() {
        ChatCreateDto request = new ChatCreateDto();
        request.setOwnerId(1L);
        request.setToId(1L);
        request.setChatType(IMessageType.SINGLE_MESSAGE.getCode());
        assertThrows(ChatException.class, () -> chatService.create(request));
    }
}

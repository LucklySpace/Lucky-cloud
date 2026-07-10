package com.xy.lucky.message.rpc;

import com.xy.lucky.core.enums.IMessageContentType;
import com.xy.lucky.core.enums.IMessageType;
import com.xy.lucky.core.model.IMGroupAction;
import com.xy.lucky.core.model.IMGroupMessage;
import com.xy.lucky.core.model.IMSingleMessage;
import com.xy.lucky.core.model.IMessage;
import com.xy.lucky.message.api.vo.GroupMessageSendVo;
import com.xy.lucky.message.api.vo.SingleMessageSendVo;
import com.xy.lucky.message.service.MessageService;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.*;

class MessageDubboServiceImplTest {

    @Test
    void sendSingleMessageShouldDelegateToMessageService() {
        MessageService messageService = mock(MessageService.class);
        MessageDubboServiceImpl dubboService = new MessageDubboServiceImpl(messageService);
        IMSingleMessage request = IMSingleMessage.builder()
                .fromId("1")
                .toId("2")
                .messageType(IMessageType.SINGLE_MESSAGE.getCode())
                .messageContentType(IMessageContentType.TEXT.getCode())
                .messageBody(new IMessage.TextMessageBody().setText("hello"))
                .build();
        IMSingleMessage response = IMSingleMessage.builder().messageId("m1").build();
        when(messageService.sendSingleMessage(request)).thenReturn(new SingleMessageSendVo(response));

        IMSingleMessage result = dubboService.sendSingleMessage(request);

        assertSame(response, result);
        verify(messageService).sendSingleMessage(request);
    }

    @Test
    void sendGroupMessageShouldDelegateToMessageService() {
        MessageService messageService = mock(MessageService.class);
        MessageDubboServiceImpl dubboService = new MessageDubboServiceImpl(messageService);
        IMGroupMessage request = IMGroupMessage.builder()
                .groupId("100")
                .fromId("1")
                .messageType(IMessageType.GROUP_MESSAGE.getCode())
                .messageContentType(IMessageContentType.TEXT.getCode())
                .messageBody(new IMessage.TextMessageBody().setText("group"))
                .build();
        IMGroupMessage response = IMGroupMessage.builder().messageId("g1").build();
        when(messageService.sendGroupMessage(request)).thenReturn(new GroupMessageSendVo(response));

        IMGroupMessage result = dubboService.sendGroupMessage(request);

        assertSame(response, result);
        verify(messageService).sendGroupMessage(request);
    }

    @Test
    void sendGroupActionShouldDelegateToMessageService() {
        MessageService messageService = mock(MessageService.class);
        MessageDubboServiceImpl dubboService = new MessageDubboServiceImpl(messageService);
        IMGroupAction request = IMGroupAction.builder()
                .groupId("100")
                .fromId("1")
                .messageType(IMessageType.GROUP_OPERATION.getCode())
                .messageContentType(IMessageContentType.GROUP_OPERATION.getCode())
                .messageBody(IMessage.GroupOperationMessageBody.builder()
                        .groupId("100")
                        .operatorId("1")
                        .operationType(IMessageContentType.SET_GROUP_ANNOUNCEMENT.getCode())
                        .description("群公告已更新")
                        .build())
                .build();

        dubboService.sendGroupAction(request);

        verify(messageService).sendGroupAction(request);
    }

    @Test
    void pushRealtimeToUserShouldDelegateToMessageService() {
        MessageService messageService = mock(MessageService.class);
        MessageDubboServiceImpl dubboService = new MessageDubboServiceImpl(messageService);
        Object payload = Map.of("eventType", "friend.request.created");

        dubboService.pushRealtimeToUser(IMessageType.BUSINESS_NOTIFICATION.getCode(), payload, "2");

        verify(messageService).pushRealtimeToUser(IMessageType.BUSINESS_NOTIFICATION.getCode(), payload, "2");
    }
}

package com.xy.lucky.message.listener;

import com.xy.lucky.core.enums.IMessageContentType;
import com.xy.lucky.core.enums.IMessageReadStatus;
import com.xy.lucky.core.enums.IMessageType;
import com.xy.lucky.core.model.IMGroupMessage;
import com.xy.lucky.core.model.IMessage;
import com.xy.lucky.message.domain.dto.MuteReleaseEvent;
import com.xy.lucky.message.service.MessageService;
import com.xy.lucky.message.service.MuteService;
import com.xy.lucky.utils.json.JacksonUtils;
import com.xy.lucky.utils.time.DateTimeUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class MuteReleaseHandler {

    private final MessageService messageService;
    private final MuteService muteService;

    public void handle(String body) {
        MuteReleaseEvent event = JacksonUtils.parseObject(body, MuteReleaseEvent.class);
        if (event == null || !StringUtils.hasText(event.getScope()) || !StringUtils.hasText(event.getGroupId())) {
            return;
        }

        if (MuteReleaseEvent.SCOPE_GROUP_ALL.equals(event.getScope())) {
            if (muteService.isGroupAllMuted(event.getGroupId())) {
                return;
            }
            sendUnmuteNotice(event.getGroupId(), null);
            return;
        }

        if (MuteReleaseEvent.SCOPE_GROUP_USER.equals(event.getScope())) {
            if (!StringUtils.hasText(event.getUserId())) {
                return;
            }
            if (muteService.isGroupUserMuted(event.getGroupId(), event.getUserId())) {
                return;
            }
            sendUnmuteNotice(event.getGroupId(), event.getUserId());
        }
    }

    private void sendUnmuteNotice(String groupId, String userId) {
        if (!StringUtils.hasText(userId)) {
            log.info("跳过全员禁言自动解除群提示: groupId={}, reason=no_actor", groupId);
            return;
        }
        messageService.sendGroupMessage(
                IMGroupMessage.builder()
                        .groupId(groupId)
                        .fromId(userId)
                        // sendGroupMessage 强制客户端请求 ID 非空；解禁提示可合法重复，随机生成勿用确定性 ID
                        .messageTempId("sys-" + UUID.randomUUID())
                        .messageType(IMessageType.GROUP_MESSAGE.getCode())
                        .messageContentType(IMessageContentType.TIP.getCode())
                        .messageTime(DateTimeUtils.getCurrentUTCTimestamp())
                        .readStatus(IMessageReadStatus.UNREAD.getCode())
                        .messageBody(new IMessage.TextMessageBody()
                                .setText("用户已解除禁言"))
                        .build()
        );
    }
}

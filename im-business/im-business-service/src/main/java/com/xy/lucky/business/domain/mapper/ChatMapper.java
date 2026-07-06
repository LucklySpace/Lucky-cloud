package com.xy.lucky.business.domain.mapper;

import com.xy.lucky.business.api.dto.chat.ChatCreateDto;
import com.xy.lucky.business.api.dto.chat.ChatUpdateDto;
import com.xy.lucky.business.api.vo.chat.ChatSessionListVo;
import com.xy.lucky.business.api.vo.chat.ChatSessionVo;
import com.xy.lucky.domain.po.ImChatPo;
import com.xy.lucky.domain.support.SessionMessageHead;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Mappings;
import org.mapstruct.NullValuePropertyMappingStrategy;

import java.util.List;

/**
 * 会话：聚合视图、创建与局部更新 → PO。
 */
@Mapper(componentModel = "spring", uses = MappingConverters.class)
public interface ChatMapper {

    @Mappings({
            @Mapping(target = "chatId", source = "chatPo.chatId"),
            @Mapping(target = "sessionId", source = "chatPo.sessionId"),
            @Mapping(target = "ownerId", source = "chatPo.ownerId"),
            @Mapping(target = "sequence", source = "chatPo.sequence"),
            @Mapping(target = "isMute", source = "chatPo.isMute", qualifiedByName = "shortToInteger"),
            @Mapping(target = "isTop", source = "chatPo.isTop", qualifiedByName = "shortToInteger"),
            @Mapping(target = "chatType", source = "chatType"),
            @Mapping(target = "toId", source = "targetId"),
            @Mapping(target = "id", source = "peerId"),
            @Mapping(target = "name", source = "peerName"),
            @Mapping(target = "avatar", source = "peerAvatar"),
            @Mapping(target = "messageContentType", source = "lastMessage.messageContentType", qualifiedByName = "shortToInteger"),
            @Mapping(target = "messageTime", source = "lastMessage.messageTime", qualifiedByName = "localDateTimeToEpochMilliSystem"),
            @Mapping(target = "unread", source = "chatPo.unreadCount", qualifiedByName = "longToUnreadInt")
    })
    ChatSessionVo toSessionVo(ImChatPo chatPo,
                              Integer chatType,
                              Long targetId,
                              Long peerId,
                              String peerName,
                              String peerAvatar,
                              SessionMessageHead lastMessage);

    @Mappings({
            @Mapping(target = "chatId", ignore = true),
            @Mapping(target = "ownerId", source = "ownerId"),
            @Mapping(target = "sessionId", source = "sessionId"),
            @Mapping(target = "isMute", expression = "java(dto.getIsMute() == null ? (short) 0 : dto.getIsMute().shortValue())"),
            @Mapping(target = "isTop", expression = "java(dto.getIsTop() == null ? (short) 0 : dto.getIsTop().shortValue())"),
            @Mapping(target = "sequence", constant = "0L"),
            @Mapping(target = "readSeq", constant = "0L"),
            @Mapping(target = "unreadCount", constant = "0L"),
            @Mapping(target = "lastMessageId", ignore = true),
            @Mapping(target = "lastChatTime", ignore = true)
    })
    ImChatPo toNewChatPo(Long ownerId, Long sessionId, ChatCreateDto dto);

    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    @Mappings({
            @Mapping(target = "chatId", source = "chatId"),
            @Mapping(target = "isMute", expression = "java(dto.getIsMute() == null ? null : dto.getIsMute().shortValue())"),
            @Mapping(target = "isTop", expression = "java(dto.getIsTop() == null ? null : dto.getIsTop().shortValue())"),
            @Mapping(target = "ownerId", ignore = true),
            @Mapping(target = "sessionId", ignore = true),
            @Mapping(target = "sequence", ignore = true),
            @Mapping(target = "readSeq", ignore = true),
            @Mapping(target = "unreadCount", ignore = true),
            @Mapping(target = "lastMessageId", ignore = true),
            @Mapping(target = "lastChatTime", ignore = true)
    })
    ImChatPo toPatchPo(Long chatId, ChatUpdateDto dto);

    default ChatSessionListVo toListVo(List<ChatSessionVo> list) {
        return new ChatSessionListVo(list == null ? List.of() : list);
    }
}

package com.xy.lucky.business.domain.mapper;

import com.xy.lucky.business.domain.dto.ChatDto;
import com.xy.lucky.business.domain.vo.ChatVo;
import com.xy.lucky.domain.po.ImChatPo;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Mappings;

import java.util.List;

/**
 * 聊天会话相关实体映射
 */
@Mapper(componentModel = "spring")
public interface ChatBeanMapper {

    /**
     * ImChatPo -> ChatVo
     */
    @Mappings({
            @Mapping(source = "userId", target = "ownerId"),
            @Mapping(source = "lastSequence", target = "sequence")
    })
    ChatVo toChatVo(ImChatPo imChatPo);

    /**
     * ChatDto -> ImChatPo
     */
    @Mappings({
            @Mapping(source = "fromId", target = "userId"),
            @Mapping(source = "sequence", target = "lastSequence"),
            @Mapping(target = "sessionId", ignore = true),
            @Mapping(target = "lastMessageId", ignore = true),
            @Mapping(target = "readSequence", ignore = true),
            @Mapping(target = "unreadCount", ignore = true),
            @Mapping(target = "lastChatTime", ignore = true)
    })
    ImChatPo toImChatPo(ChatDto chatDto);

    /**
     * ImChatPo -> ChatDto
     */
    @Mappings({
            @Mapping(source = "userId", target = "fromId"),
            @Mapping(source = "lastSequence", target = "sequence"),
            @Mapping(target = "toId", ignore = true)
    })
    ChatDto toChatDto(ImChatPo imChatPo);

    /**
     * List<ImChatPo> -> List<ChatVo>
     */
    List<ChatVo> toChatVoList(List<ImChatPo> imChatPos);
}

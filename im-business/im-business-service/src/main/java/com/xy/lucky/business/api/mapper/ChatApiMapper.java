package com.xy.lucky.business.api.mapper;

import com.xy.lucky.business.api.dto.chat.ChatCreateDto;
import com.xy.lucky.business.api.dto.chat.ChatListDto;
import com.xy.lucky.business.api.dto.chat.ChatReadDto;
import com.xy.lucky.business.api.vo.chat.ChatSessionListVo;
import com.xy.lucky.business.api.vo.chat.ChatSessionVo;
import com.xy.lucky.business.domain.dto.ChatDto;
import com.xy.lucky.business.domain.vo.ChatVo;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 会话 API 与领域 {@link ChatDto} / {@link ChatVo} 的装配器。
 */
@Component
public class ChatApiMapper {

    public ChatDto toChatDto(ChatListDto request) {
        return new ChatDto()
                .setFromId(request.getFromId())
                .setSequence(request.getSequence());
    }

    public ChatDto toChatDto(ChatReadDto request) {
        return new ChatDto()
                .setFromId(request.getFromId())
                .setToId(request.getToId())
                .setChatType(request.getChatType())
                .setSequence(request.getSequence());
    }

    public ChatDto toChatDto(ChatCreateDto request) {
        return new ChatDto()
                .setChatType(request.getChatType())
                .setFromId(request.getFromId())
                .setToId(request.getToId())
                .setIsMute(request.getIsMute())
                .setIsTop(request.getIsTop())
                .setSequence(request.getSequence());
    }

    public ChatSessionVo toResponse(ChatVo vo) {
        if (vo == null) {
            return new ChatSessionVo();
        }
        return new ChatSessionVo()
                .setChatId(vo.getChatId())
                .setChatType(vo.getChatType())
                .setOwnerId(vo.getOwnerId())
                .setToId(vo.getToId())
                .setIsMute(vo.getIsMute())
                .setIsTop(vo.getIsTop())
                .setSequence(vo.getSequence())
                .setUnreadCount(vo.getUnreadCount())
                .setName(vo.getName())
                .setAvatar(vo.getAvatar())
                .setUnread(vo.getUnread())
                .setId(vo.getId())
                .setMessage(vo.getMessage())
                .setMessageContentType(vo.getMessageContentType())
                .setMessageTime(vo.getMessageTime());
    }

    public ChatSessionListVo toListResponse(List<ChatVo> list) {
        List<ChatSessionVo> items = list == null ? List.of() : list.stream().map(this::toResponse).toList();
        return new ChatSessionListVo(items);
    }
}

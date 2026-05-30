package com.xy.lucky.message.api.mapper;

import com.xy.lucky.domain.po.ImMessagePo;
import com.xy.lucky.message.api.dto.MessageHistoryQueryDto;
import com.xy.lucky.message.api.vo.MessageRecordVo;
import com.xy.lucky.message.domain.dto.ChatDto;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 消息 API 与领域 DTO 装配。
 */
@Component
public class MessageApiMapper {

    public ChatDto toChatDto(MessageHistoryQueryDto request) {
        ChatDto dto = new ChatDto();
        BeanUtils.copyProperties(request, dto);
        return dto;
    }

    /**
     * 将持久化消息 PO 转为对外 API 视图（不包含软删标记等内部字段）。
     */
    public MessageRecordVo toMessageRecord(ImMessagePo po) {
        if (po == null) {
            return new MessageRecordVo();
        }
        Integer type = po.getMessageType() == null ? null : po.getMessageType().intValue();
        return new MessageRecordVo()
                .setMessageId(po.getMessageId())
                .setSessionId(po.getSessionId())
                .setFromUserId(po.getFromUserId())
                .setMessageType(type)
                .setMessageBody(po.getMessageBody())
                .setMessageTime(po.getMessageTime())
                .setSequence(po.getSequence())
                .setClientMessageId(po.getClientMessageId())
                .setReplyToMessageId(po.getReplyToMessageId())
                .setExt(po.getExt())
                .setCreateTime(po.getCreateTime())
                .setUpdateTime(po.getUpdateTime());
    }

    public List<MessageRecordVo> toMessageRecordList(List<ImMessagePo> list) {
        if (list == null) {
            return List.of();
        }
        return list.stream().filter(Objects::nonNull).map(this::toMessageRecord).collect(Collectors.toList());
    }
}

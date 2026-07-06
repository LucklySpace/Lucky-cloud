package com.xy.lucky.business.service;

import com.xy.lucky.business.api.dto.chat.*;
import com.xy.lucky.business.api.vo.chat.ChatSessionListVo;
import com.xy.lucky.business.api.vo.chat.ChatSessionVo;

/**
 * 会话服务：入参为 API DTO，出参为 API VO（与 im-auth 分层一致）。
 */
public interface ChatService {

    ChatSessionListVo list(ChatListDto request);

    void read(ChatReadDto request);

    ChatSessionVo create(ChatCreateDto request);

    ChatSessionVo one(Long ownerId, Long sessionId);

    ChatSessionVo updateSettings(ChatUpdateDto request);

    void clearHistory(ChatClearDto request);
}

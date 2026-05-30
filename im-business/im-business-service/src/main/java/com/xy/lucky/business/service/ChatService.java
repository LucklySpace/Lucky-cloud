package com.xy.lucky.business.service;

import com.xy.lucky.business.domain.dto.ChatDto;
import com.xy.lucky.business.domain.vo.ChatVo;

import java.util.List;

/**
 * 会话服务。
 * 负责会话列表查询、会话创建以及已读游标推进。
 */
public interface ChatService {

    /**
     * 查询用户会话列表。
     *
     * @param chatDto 查询条件
     * @return 会话视图列表
     */
    List<ChatVo> list(ChatDto chatDto);

    /**
     * 推进会话已读序列并同步未读数。
     *
     * @param chatDto 已读参数
     */
    void read(ChatDto chatDto);

    /**
     * 创建或获取一个会话入口。
     *
     * @param chatDto 会话创建参数
     * @return 会话视图
     */
    ChatVo create(ChatDto chatDto);

    /**
     * 按所有者和会话 ID 查询单个会话。
     *
     * @param ownerId   所有者 ID
     * @param sessionId 会话 ID
     * @return 会话视图
     */
    ChatVo one(Long ownerId, Long sessionId);
}

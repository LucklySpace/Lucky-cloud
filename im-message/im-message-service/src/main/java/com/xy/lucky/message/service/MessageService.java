package com.xy.lucky.message.service;


import com.xy.lucky.core.model.IMSingleMessage;
import com.xy.lucky.core.model.IMGroupMessage;
import com.xy.lucky.core.model.IMVideoMessage;
import com.xy.lucky.core.model.IMGroupAction;
import com.xy.lucky.core.model.IMessageAction;
import com.xy.lucky.message.api.dto.MessageHistoryQueryDto;
import com.xy.lucky.message.api.vo.GroupMessageSendVo;
import com.xy.lucky.message.api.vo.MessageHistoryListVo;
import com.xy.lucky.message.api.vo.SingleMessageSendVo;

/**
 * 消息业务服务，负责消息发送、消息操作、确认以及历史消息查询。
 */
public interface MessageService {

    /**
     * 发送单聊消息。
     *
     * @param singleMessageDto 单聊消息内容
     * @return 发送响应（含回填后的协议消息体）
     */
    SingleMessageSendVo sendSingleMessage(IMSingleMessage singleMessageDto);

    /**
     * 发送群聊消息。
     *
     * @param groupMessageDto 群聊消息内容
     * @return 发送响应（含回填后的协议消息体）
     */
    GroupMessageSendVo sendGroupMessage(IMGroupMessage groupMessageDto);

    /**
     * 发送视频消息。
     *
     * @param videoMessageDto 视频消息内容
     */
    void sendVideoMessage(IMVideoMessage videoMessageDto);

    /**
     * 处理消息操作。
     * 兼容既有方法名，当前支持撤回与编辑两类操作。
     *
     * @param dto 消息操作参数
     */
    void recallMessage(IMessageAction dto);

    /**
     * 发送群组操作消息。
     *
     * @param groupActionDto 群组操作内容
     */
    void sendGroupAction(IMGroupAction groupActionDto);

    /**
     * 接收客户端 ACK，更新消息送达状态。
     *
     * @param messageId 消息 ID
     * @param userId    确认用户 ID
     */
    void acknowledge(String messageId, String userId);

    /**
     * 补发用户离线期间未收到的消息。
     *
     * @param userId 用户 ID
     */
    void replayOfflineMessages(String userId);

    /**
     * 查询单聊消息列表。
     *
     * @param query 查询条件
     * @return 单聊消息历史列表
     */
    MessageHistoryListVo singleList(MessageHistoryQueryDto query);

    /**
     * 查询群聊消息列表。
     *
     * @param query 查询条件
     * @return 群聊消息历史列表
     */
    MessageHistoryListVo groupList(MessageHistoryQueryDto query);
}

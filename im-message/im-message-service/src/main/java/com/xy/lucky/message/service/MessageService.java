package com.xy.lucky.message.service;


import java.util.List;
import com.xy.lucky.core.model.IMOnlineDevice;
import com.xy.lucky.core.model.IMSingleMessage;
import com.xy.lucky.core.model.IMGroupMessage;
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
     * 处理消息操作。
     * 兼容既有方法名，当前支持撤回与编辑两类操作。
     *
     * @param dto 消息操作参数
     */
    void recallMessage(IMessageAction dto);

    /**
     * 上行 {@code MESSAGE_OPERATION(1006)} 统一入口：按 {@code messageContentType} 分发。
     * <p>
     * 瞬时控制类（如「正在输入」457）走在线直推、不落库、离线忽略；撤回/编辑等持久化操作
     * 委托 {@link #recallMessage(IMessageAction)}。
     *
     * @param dto 消息操作参数
     */
    void handleMessageAction(IMessageAction dto);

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

    /** per-device ACK（P2）：从对应设备槽同步队列删除该 messageId。 */
    void acknowledgeForDevice(String messageId, String userId, String deviceType);

    /**
     * 补发用户离线期间未收到的消息。
     *
     * @param userId 用户 ID
     */
    void replayOfflineMessages(String userId);

    /** per-device 补投（P2）：im-connect 握手/重连按设备槽触发。 */
    void replayForDevice(String userId, String deviceType);

    /**
     * 向单个在线用户推送实时控制/通知信令，不落聊天消息表。
     *
     * @param code   协议类型编码
     * @param data   信令数据
     * @param userId 目标用户 ID
     */
    void pushRealtimeToUser(Integer code, Object data, String userId);

    /** 查询某用户此刻在线的设备（注册表按 DeviceGroup 存，每组至多一台，故最多 3 条）。 */
    List<IMOnlineDevice> queryOnlineDevices(String userId, String currentDevice);

    /** 强制指定设备下线（向该用户所有 broker 广播 FORCE_LOGOUT，只有持有该端 channel 的节点会执行）。 */
    void forceLogoutDevice(String userId, String deviceType);

    /**
     * 投递一条通知给单个收件人：在线直推；离线且 {@code persist} 为真时落库补投。
     *
     * @param code        信令码（由通知类别决定）
     * @param event       通知事件
     * @param recipientId 收件人 ID
     * @param persist     离线是否持久化补投
     */
    void deliverNotification(Integer code, Object event, String recipientId, boolean persist);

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

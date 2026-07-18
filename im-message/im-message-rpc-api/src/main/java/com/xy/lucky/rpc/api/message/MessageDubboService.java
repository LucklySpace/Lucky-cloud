package com.xy.lucky.rpc.api.message;

import com.xy.lucky.core.model.IMGroupAction;
import com.xy.lucky.core.model.IMGroupMessage;
import com.xy.lucky.core.model.IMOnlineDevice;
import com.xy.lucky.core.model.IMSingleMessage;

import java.util.List;

public interface MessageDubboService {

    IMSingleMessage sendSingleMessage(IMSingleMessage dto);

    IMGroupMessage sendGroupMessage(IMGroupMessage dto);

    void sendGroupAction(IMGroupAction dto);

    void pushRealtimeToUser(Integer code, Object data, String userId);

    /**
     * 查询某用户此刻在线的设备（读 connect 层写入 Redis 的在线注册表）。
     *
     * <p>注册表按 {@code DeviceGroup}（MOBILE/DESKTOP/WEB）为键、<b>每组至多一台</b>——
     * 同组新登录会踢掉旧的，这是既有产品语义，故列表最多 3 条。
     *
     * @param userId        用户ID
     * @param currentDevice 发起查询的这一端的 deviceType，用于标记「本机」；可为 null
     * @return 在线设备列表；不在线/无记录时返回空列表（不返回 null）
     */
    List<IMOnlineDevice> queryOnlineDevices(String userId, String currentDevice);

    /**
     * 强制指定设备下线（用户在设备列表里点「退出登录」）。
     *
     * <p>广播到该用户<b>所有</b> broker：目标 channel 只存在于其中一个 connect 节点上，
     * 其余节点执行 {@code removeChannel} 时找不到该组连接即空操作，故无需先定位节点。
     *
     * @param userId     用户ID
     * @param deviceType 目标设备类型（android/ios/mac/win/linux/web）
     */
    void forceLogoutDevice(String userId, String deviceType);
}

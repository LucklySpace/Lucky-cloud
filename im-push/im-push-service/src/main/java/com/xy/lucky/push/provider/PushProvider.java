package com.xy.lucky.push.provider;

import com.xy.lucky.push.domain.PushDevicePo;
import com.xy.lucky.push.domain.PushTaskPo;
import com.xy.lucky.rpc.api.push.enums.PushChannel;

/**
 * 厂商推送通道适配器。
 *
 * <p>每个实现只负责一个通道的协议和鉴权，任务编排、重试、偏好策略放在
 * service 层，避免厂商 SDK 逻辑反向污染业务流程。</p>
 */
public interface PushProvider {

    PushChannel channel();

    boolean enabled();

    ProviderPushResult send(PushDevicePo device, PushTaskPo task);
}

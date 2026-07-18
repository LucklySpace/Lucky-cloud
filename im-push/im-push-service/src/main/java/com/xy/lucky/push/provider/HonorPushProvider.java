package com.xy.lucky.push.provider;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xy.lucky.push.config.PushProperties;
import com.xy.lucky.rpc.api.push.enums.PushChannel;
import org.springframework.stereotype.Component;

/**
 * 荣耀 通道——经**自建适配器网关**投递，非厂商直连。
 *
 * 本类不含任何 荣耀 协议：协议差异归适配器，这里只负责按统一契约把消息交出去。
 * 契约与配置见 {@link AdapterHttpPushProvider}。
 */
@Component
public class HonorPushProvider extends AdapterHttpPushProvider {
    public HonorPushProvider(PushProperties properties, PushPayloadFactory payloadFactory, ObjectMapper objectMapper) {
        super(PushChannel.HONOR, properties.getHonor(), payloadFactory, objectMapper);
    }
}

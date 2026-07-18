package com.xy.lucky.push.provider;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xy.lucky.push.config.PushProperties;
import com.xy.lucky.rpc.api.push.enums.PushChannel;
import org.springframework.stereotype.Component;

@Component
public class ApnsVoipPushProvider extends AbstractApnsPushProvider {

    public ApnsVoipPushProvider(PushProperties properties,
                                PushPayloadFactory payloadFactory,
                                ObjectMapper objectMapper) {
        super(properties.getApnsVoip(), payloadFactory, objectMapper, PushChannel.APNS_VOIP, "voip");
    }
}

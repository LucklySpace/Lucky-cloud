package com.xy.lucky.push.provider;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xy.lucky.push.config.PushProperties;
import com.xy.lucky.rpc.api.push.enums.PushChannel;
import org.springframework.stereotype.Component;

@Component
public class ApnsPushProvider extends AbstractApnsPushProvider {

    public ApnsPushProvider(PushProperties properties,
                            PushPayloadFactory payloadFactory,
                            ObjectMapper objectMapper) {
        super(properties.getApns(), payloadFactory, objectMapper, PushChannel.APNS, "alert");
    }
}

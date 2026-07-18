package com.xy.lucky.push.service.impl;

import com.xy.lucky.push.api.vo.PushProviderVo;
import com.xy.lucky.push.config.PushProperties;
import com.xy.lucky.push.provider.PushProvider;
import com.xy.lucky.push.service.PushProviderService;
import com.xy.lucky.rpc.api.push.enums.PushChannel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.Comparator;
import java.util.List;

@Service
@RequiredArgsConstructor
public class PushProviderServiceImpl implements PushProviderService {

    private final PushProperties pushProperties;
    private final List<PushProvider> providers;

    @Override
    public List<PushProviderVo> listProviders() {
        return providers.stream()
                .sorted(Comparator.comparing(provider -> provider.channel().name()))
                .map(this::toVo)
                .toList();
    }

    private PushProviderVo toVo(PushProvider provider) {
        PushProperties.Provider properties = propertiesOf(provider.channel());
        return new PushProviderVo(
                provider.channel().name(),
                pushProperties.isEnabled(),
                properties.isEnabled(),
                provider.enabled(),
                properties.isDryRun(),
                properties.isProduction(),
                StringUtils.hasText(properties.getEndpoint()),
                StringUtils.hasText(properties.getAppId()),
                StringUtils.hasText(properties.getAppKey()),
                hasSecret(properties),
                StringUtils.hasText(properties.getProjectId()),
                resolveTopic(provider.channel(), properties),
                properties.getPackageName(),
                properties.getRegion()
        );
    }

    private boolean hasSecret(PushProperties.Provider properties) {
        return StringUtils.hasText(properties.getAppSecret())
                || StringUtils.hasText(properties.getAuthKeyPath())
                || StringUtils.hasText(properties.getAuthKeyContent())
                || StringUtils.hasText(properties.getCredentialsPath())
                || StringUtils.hasText(properties.getCredentialsJson());
    }

    private PushProperties.Provider propertiesOf(PushChannel channel) {
        return switch (channel) {
            case APNS -> pushProperties.getApns();
            case APNS_VOIP -> pushProperties.getApnsVoip();
            case FCM -> pushProperties.getFcm();
            case HUAWEI -> pushProperties.getHuawei();
            case XIAOMI -> pushProperties.getXiaomi();
            case OPPO -> pushProperties.getOppo();
            case VIVO -> pushProperties.getVivo();
            case HONOR -> pushProperties.getHonor();
            case MEIZU -> pushProperties.getMeizu();
            case WEB_PUSH -> pushProperties.getWebPush();
            default -> new PushProperties.Provider();
        };
    }

    private String resolveTopic(PushChannel channel, PushProperties.Provider properties) {
        if (StringUtils.hasText(properties.getTopic())) {
            return properties.getTopic();
        }
        if (channel == PushChannel.APNS_VOIP && StringUtils.hasText(properties.getBundleId())) {
            return properties.getBundleId().endsWith(".voip") ? properties.getBundleId() : properties.getBundleId() + ".voip";
        }
        return properties.getBundleId();
    }
}

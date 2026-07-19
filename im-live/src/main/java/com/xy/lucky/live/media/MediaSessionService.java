package com.xy.lucky.live.media;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import lombok.extern.slf4j.Slf4j;

import java.util.HashMap;
import java.util.Map;

/**
 * 媒体会话选择器：按配置 {@code lucky.im.meet.media.provider} 选中激活的
 * {@link MediaSessionProvider}（livekit / srs），对上层（信令 handler）屏蔽后端差异。
 *
 * <p>自研 DI 框架的 {@code @Autowired} 只按类型注入单个 bean、不支持集合注入，
 * 故此处显式注入两个实现并在 {@link #init()} 建表，新增后端只需在此登记一行。</p>
 */
@Slf4j
@Component
public class MediaSessionService {

    @Autowired
    private LiveKitSessionProvider liveKitSessionProvider;

    @Autowired
    private SrsSessionProvider srsSessionProvider;

    @Value("${lucky.im.live.media.provider:livekit}")
    private String activeProvider;

    private final Map<String, MediaSessionProvider> providers = new HashMap<>();

    @PostConstruct
    void init() {
        register(liveKitSessionProvider);
        register(srsSessionProvider);
        // 配置来自 yml/env，归一化一次（去空白、小写）——"LiveKit "、"SRS" 之类手误不至于静默回退
        activeProvider = activeProvider == null ? "livekit" : activeProvider.trim().toLowerCase();
        if (!providers.containsKey(activeProvider)) {
            log.warn("未知媒体 provider={}，回退 livekit。可选：{}", activeProvider, providers.keySet());
        }
        log.info("媒体会话服务就绪：activeProvider={}, 可用={}", activeProvider, providers.keySet());
    }

    private void register(MediaSessionProvider provider) {
        providers.put(provider.provider(), provider);
    }

    /** 用激活的 provider 为参与者签发媒体会话。 */
    public MediaSession issue(String roomId, String userId, String displayName) {
        MediaSessionProvider provider = providers.getOrDefault(activeProvider, liveKitSessionProvider);
        return provider.issue(roomId, userId, displayName);
    }

    public String activeProvider() {
        return activeProvider;
    }
}

package com.xy.lucky.message.sensitive;

import com.xy.lucky.core.constants.RedisKeys;
import com.xy.lucky.sensitive.SensitiveWordFilter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

/**
 * 敏感词刷新广播订阅：im-system 增删改 / 启停用敏感词并写入 Redis 快照后，会向
 * {@link #REFRESH_CHANNEL} 广播一条信号；本端收到即刷新容器内全部过滤器（脱敏库 + 拦截库），
 * 使词库变更<b>秒级生效</b>，而非等 Starter 定时轮询周期。
 *
 * <p>轮询仍作兜底：广播丢失（消费端重连窗口、Redis 抖动）时按 {@code refresh-interval} 补齐。
 * 刷新经内容指纹门控，重复广播 / 无实质变化均为空操作，安全幂等；本端只订阅、不回发，无广播风暴。
 */
@Slf4j
@Configuration
public class SensitiveWordRefreshSubscriber {

    /** 刷新广播频道；须与 im-system {@code SensitiveWordPublisher.REFRESH_CHANNEL} 字面量一致。 */
    public static final String REFRESH_CHANNEL = RedisKeys.Sensitive.REFRESH_CHANNEL;

    @Bean
    public RedisMessageListenerContainer sensitiveWordRefreshContainer(RedisConnectionFactory connectionFactory,
                                                                       ObjectProvider<SensitiveWordFilter> filters) {
        RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(connectionFactory);
        container.addMessageListener((message, pattern) -> onRefresh(filters), new ChannelTopic(REFRESH_CHANNEL));
        return container;
    }

    /**
     * 逐个刷新过滤器：单个失败不影响其余（DFA 实现刷新契约本不抛异常，此处为防御性兜底）。
     * 包级可见，便于单测直接驱动而无需拉起 Redis 容器。
     */
    static void onRefresh(Iterable<SensitiveWordFilter> filters) {
        for (SensitiveWordFilter filter : filters) {
            try {
                filter.refresh();
            } catch (Exception e) {
                log.warn("刷新敏感词过滤器失败(下次轮询补齐): {}", filter.getClass().getSimpleName(), e);
            }
        }
    }
}

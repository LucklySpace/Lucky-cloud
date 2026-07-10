package com.xy.lucky.message.config;

import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import org.redisson.config.SingleServerConfig;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.StringRedisSerializer;
import org.springframework.util.StringUtils;

/**
 * Message 专属 Redis 配置
 *
 * <p>此处提供 Message 模块需要的：
 * <ul>
 *   <li>{@link org.springframework.data.redis.core.RedisTemplate} — Redis 通用读写，value 使用 Jackson JSON</li>
 *   <li>{@link RedissonClient} — 分布式锁（消息序号、会话并发控制）</li>
 * </ul>
 */
@Configuration
public class RedisConfig {

    @Value("${spring.data.redis.redisson.address}")
    private String address;

    @Value("${spring.data.redis.password}")
    private String password;

    @Bean
    public RedisTemplate<String, Object> redisTemplate(RedisConnectionFactory factory) {
        RedisTemplate<String, Object> template = new RedisTemplate<>();
        template.setConnectionFactory(factory);

        StringRedisSerializer stringSerializer = new StringRedisSerializer();
        GenericJackson2JsonRedisSerializer jsonSerializer = new GenericJackson2JsonRedisSerializer();
        template.setKeySerializer(stringSerializer);
        template.setHashKeySerializer(stringSerializer);
        template.setValueSerializer(jsonSerializer);
        template.setHashValueSerializer(jsonSerializer);
        template.afterPropertiesSet();
        return template;
    }

    /**
     * Redisson 客户端 — 分布式锁
     *
     * @return {@link RedissonClient}
     */
    @Bean(destroyMethod = "shutdown")
    public RedissonClient redisson() {
        Config config = new Config();
        SingleServerConfig singleServer = config.useSingleServer()
                .setAddress(address)
                .setDatabase(0)
                .setTimeout(3000);

        if (StringUtils.hasText(password)) {
            singleServer.setPassword(password);
        }

        return Redisson.create(config);
    }
}

package com.xy.lucky.redisson;

import org.redisson.client.RedisAuthRequiredException;
import org.redisson.client.RedisConnectionException;
import org.redisson.client.RedisException;
import org.redisson.client.RedisWrongPasswordException;
import org.springframework.boot.diagnostics.AbstractFailureAnalyzer;
import org.springframework.boot.diagnostics.FailureAnalysis;

/**
 * 将 Redisson 深层连接异常转换成可执行的启动诊断，不输出任何凭证。
 */
public final class RedissonFailureAnalyzer extends AbstractFailureAnalyzer<RedisException> {

    @Override
    protected FailureAnalysis analyze(Throwable rootFailure, RedisException cause) {
        RedisWrongPasswordException wrongPassword = findCause(rootFailure, RedisWrongPasswordException.class);
        if (wrongPassword != null) {
            return analysis(
                    "Redis 地址可达，但服务端拒绝了 Redisson 使用的用户名或密码。",
                    "核对当前 Profile 与 Nacos 中的 spring.data.redis.username/password；"
                            + "Redisson 与 Spring Data Redis 共用这组配置。修改后重启应用。",
                    wrongPassword
            );
        }

        RedisAuthRequiredException authRequired = findCause(rootFailure, RedisAuthRequiredException.class);
        if (authRequired != null) {
            return analysis(
                    "Redis 已开启认证，但 spring.data.redis.password 未生效。",
                    "通过标准属性 spring.data.redis.password 或环境变量 "
                            + "SPRING_DATA_REDIS_PASSWORD 提供密码，然后重启应用。",
                    authRequired
            );
        }

        RedisConnectionException connectionFailure = findCause(rootFailure, RedisConnectionException.class);
        if (connectionFailure != null) {
            return analysis(
                    "Redisson 无法连接到 spring.data.redis 配置的 Redis 端点。",
                    "检查 spring.data.redis.host/port、网络、防火墙和 Redis 进程状态。",
                    connectionFailure
            );
        }
        return null;
    }

    private FailureAnalysis analysis(String description, String action, Throwable cause) {
        return new FailureAnalysis(description, action, cause);
    }
}

package com.xy.lucky.connect.redis;

/**
 * Redis 基础设施异常。
 */
public class RedisOperationException extends IllegalStateException {

    public RedisOperationException(String message, Throwable cause) {
        super(message, cause);
    }
}

package com.xy.lucky.connect.mq;

import java.util.concurrent.CompletableFuture;

/**
 * connect 上行发布门面。
 *
 * <p>业务层只关心“消息是否被 broker 接收”，具体 RabbitMQ routingKey 或 Kafka topic/key
 * 由实现决定，避免 Netty 入口散落 MQ 细节。</p>
 */
public interface MessageBrokerPublisher {

    CompletableFuture<Boolean> publishConfirmed(String destination, String key, String payload, String correlationId);

    void publish(String destination, String key, String payload);

    String transport();
}

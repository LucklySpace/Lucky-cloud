package com.xy.lucky.live.mq;

public interface LiveBrokerPublisher {

    void publishDownlink(String brokerId, String payload);

    String transport();
}

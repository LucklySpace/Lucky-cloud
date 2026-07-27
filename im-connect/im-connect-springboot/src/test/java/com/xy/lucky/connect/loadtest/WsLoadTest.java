package com.xy.lucky.connect.loadtest;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/**
 * {@link WsLoadClient} 的运行入口，仅在显式开启时执行（默认不在 CI 跑）。
 * <p>示例：
 * <pre>
 * # 测最大在线（只保活，不发消息）：把 lt.connections 逐步调大直到出现 connectFail
 * mvn -o test -pl im-connect/im-connect-springboot -Dtest=WsLoadTest -Dlt.enabled=true \
 *   -Dlt.host=127.0.0.1 -Dlt.port=19000 -Dlt.connections=50000 -Dlt.rampSeconds=30 \
 *   -Dlt.holdSeconds=60 -Dlt.msgIntervalMs=0
 *
 * # 测消息吞吐/时延（每连接每秒 1 条）：
 * mvn -o test -pl im-connect/im-connect-springboot -Dtest=WsLoadTest -Dlt.enabled=true \
 *   -Dlt.port=19000 -Dlt.connections=5000 -Dlt.holdSeconds=60 -Dlt.msgIntervalMs=1000
 * </pre>
 * 前置：目标节点以 json 协议运行；已放开 fd 上限（ulimit -n）。
 */
class WsLoadTest {

    @Test
    @EnabledIfSystemProperty(named = "lt.enabled", matches = "true")
    void run() throws Exception {
        WsLoadClient.Config c = new WsLoadClient.Config();
        c.host = System.getProperty("lt.host", c.host);
        c.port = Integer.getInteger("lt.port", c.port);
        c.ports = Integer.getInteger("lt.ports", c.ports);
        c.path = System.getProperty("lt.path", c.path);
        c.protocol = System.getProperty("lt.protocol", c.protocol);
        c.deviceType = System.getProperty("lt.deviceType", c.deviceType);
        c.userPrefix = System.getProperty("lt.userPrefix", c.userPrefix);
        c.userBase = Long.getLong("lt.userBase", c.userBase);
        c.userPoolSize = Integer.getInteger("lt.userPoolSize", c.userPoolSize);
        c.connections = Integer.getInteger("lt.connections", c.connections);
        c.rampSeconds = Integer.getInteger("lt.rampSeconds", c.rampSeconds);
        c.holdSeconds = Integer.getInteger("lt.holdSeconds", c.holdSeconds);
        c.heartbeatIntervalMs = Integer.getInteger("lt.heartbeatIntervalMs", c.heartbeatIntervalMs);
        c.sendRegister = Boolean.parseBoolean(System.getProperty("lt.sendRegister", Boolean.toString(c.sendRegister)));
        c.msgIntervalMs = Integer.getInteger("lt.msgIntervalMs", c.msgIntervalMs);
        c.ioThreads = Integer.getInteger("lt.ioThreads", c.ioThreads);
        c.connectConcurrency = Integer.getInteger("lt.connectConcurrency", c.connectConcurrency);
        c.connectTimeoutMs = Integer.getInteger("lt.connectTimeoutMs", c.connectTimeoutMs);
        c.handshakeWaitSeconds = Integer.getInteger("lt.handshakeWaitSeconds", c.handshakeWaitSeconds);
        c.strict = Boolean.parseBoolean(System.getProperty("lt.strict", Boolean.toString(c.strict)));
        c.minHandshakeSuccessRate = Double.parseDouble(
                System.getProperty("lt.minHandshakeSuccessRate", Double.toString(c.minHandshakeSuccessRate)));
        c.maxUnexpectedDisconnectRate = Double.parseDouble(
                System.getProperty("lt.maxUnexpectedDisconnectRate", Double.toString(c.maxUnexpectedDisconnectRate)));

        new WsLoadClient().run(c);
    }
}

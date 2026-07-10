package com.xy.lucky.connect.count;

import com.xy.lucky.connect.domain.CountEvent;
import io.netty.channel.Channel;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.util.Collections;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 多端口连接计数器。
 */
@Component
public class PortConnectionCounterTemplate {

    private static final ConcurrentHashMap<Integer, AtomicInteger> PORT_CONNECTION_MAP = new ConcurrentHashMap<>();

    public static void increment(Channel channel) {
        Integer port = resolveLocalPort(channel);
        if (port == null) {
            return;
        }
        PORT_CONNECTION_MAP.computeIfAbsent(port, key -> new AtomicInteger()).incrementAndGet();
    }

    public static void decrement(Channel channel) {
        Integer port = resolveLocalPort(channel);
        if (port == null) {
            return;
        }
        AtomicInteger counter = PORT_CONNECTION_MAP.get(port);
        if (counter == null) {
            return;
        }
        counter.updateAndGet(value -> Math.max(0, value - 1));
    }

    public static int getConnectionCount(int port) {
        AtomicInteger counter = PORT_CONNECTION_MAP.get(port);
        return counter == null ? 0 : counter.get();
    }

    public static Map<Integer, AtomicInteger> getAllConnectionCounts() {
        return Collections.unmodifiableMap(PORT_CONNECTION_MAP);
    }

    @EventListener
    public void count(CountEvent countEvent) {
        if (countEvent == null || countEvent.getCtx() == null || countEvent.getFlag() == null) {
            return;
        }
        if (CountEvent.INCREMENT == countEvent.getFlag()) {
            increment(countEvent.getCtx());
        } else {
            decrement(countEvent.getCtx());
        }
    }

    private static Integer resolveLocalPort(Channel channel) {
        if (channel == null) {
            return null;
        }
        SocketAddress address = channel.localAddress();
        if (address instanceof InetSocketAddress socketAddress) {
            return socketAddress.getPort();
        }
        return null;
    }
}

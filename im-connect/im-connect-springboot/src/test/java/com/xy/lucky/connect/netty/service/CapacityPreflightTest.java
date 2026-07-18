package com.xy.lucky.connect.netty.service;

import com.xy.lucky.connect.config.properties.NettyProperties;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CapacityPreflightTest {

    @Test
    void acceptsOneMillionWhenBudgetsAndNativeTransportAreAvailable() {
        NettyProperties properties = millionProperties();
        assertDoesNotThrow(() -> CapacityPreflight.validate(properties,
                2_000_000L, 12L * 1024 * 1024 * 1024, true, true));
    }

    @Test
    void rejectsInsufficientFileDescriptors() {
        NettyProperties properties = millionProperties();
        assertThrows(IllegalStateException.class, () -> CapacityPreflight.validate(properties,
                1_000_000L, 12L * 1024 * 1024 * 1024, true, true));
    }

    @Test
    void rejectsInsufficientHeapOrMissingEpoll() {
        NettyProperties properties = millionProperties();
        assertThrows(IllegalStateException.class, () -> CapacityPreflight.validate(properties,
                2_000_000L, 4L * 1024 * 1024 * 1024, true, true));
        assertThrows(IllegalStateException.class, () -> CapacityPreflight.validate(properties,
                2_000_000L, 12L * 1024 * 1024 * 1024, false, true));
    }

    private static NettyProperties millionProperties() {
        NettyProperties properties = new NettyProperties();
        properties.setMaxConnections(1_050_000);
        properties.setCapacityReservedFileDescriptors(65_536L);
        properties.setEstimatedHeapBytesPerConnection(8_192L);
        properties.setCapacityReservedHeapBytes(2L * 1024 * 1024 * 1024);
        return properties;
    }
}

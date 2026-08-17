package com.xy.lucky.risk.domain;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeout;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IpNetworkTest {

    @Test
    void shouldMatchExactAddressAndCidr() {
        IpNetwork exact = IpNetwork.parse("10.20.30.40");
        IpNetwork cidr = IpNetwork.parse("192.168.16.0/20");

        assertTrue(exact.contains("10.20.30.40"));
        assertFalse(exact.contains("10.20.30.41"));
        assertTrue(cidr.contains("192.168.31.254"));
        assertFalse(cidr.contains("192.168.32.1"));
    }

    @Test
    void shouldMatchIpv6Cidr() {
        IpNetwork cidr = IpNetwork.parse("2001:db8:42::/48");

        assertTrue(cidr.contains("2001:db8:42:ffff::1"));
        assertFalse(cidr.contains("2001:db8:43::1"));
    }

    @Test
    void shouldRejectMalformedAddressWithoutDnsResolution() {
        assertThrows(IllegalArgumentException.class, () -> IpNetwork.parse("risk.example.com"));
        assertThrows(IllegalArgumentException.class, () -> IpNetwork.parse("10.0.0.256"));
        assertThrows(IllegalArgumentException.class, () -> IpNetwork.parse("10.0.0.0/33"));
    }

    @Test
    void parserShouldKeepHotPathCostBounded() {
        assertTimeout(Duration.ofSeconds(2), () -> {
            int checksum = 0;
            for (int index = 0; index < 1_000_000; index++) {
                checksum ^= IpNetwork.parseAddress("192.168.10.21");
            }
            assertTrue(checksum == 0);
        });
    }
}

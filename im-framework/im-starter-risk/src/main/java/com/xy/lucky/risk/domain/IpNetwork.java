package com.xy.lucky.risk.domain;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Arrays;

/** 启动期编译的 IPv4/IPv6 CIDR，决策时不解析规则文本。 */
public final class IpNetwork {

    private final int ipv4Network;
    private final int ipv4Mask;
    private final byte[] ipv6Network;
    private final int ipv6Prefix;

    private IpNetwork(int ipv4Network, int ipv4Mask, byte[] ipv6Network, int ipv6Prefix) {
        this.ipv4Network = ipv4Network;
        this.ipv4Mask = ipv4Mask;
        this.ipv6Network = ipv6Network;
        this.ipv6Prefix = ipv6Prefix;
    }

    public static IpNetwork parse(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("IP 规则不能为空");
        }
        String normalized = value.trim();
        int separator = normalized.indexOf('/');
        String addressText = separator < 0 ? normalized : normalized.substring(0, separator);
        String prefixText = separator < 0 ? null : normalized.substring(separator + 1);
        if (addressText.indexOf(':') >= 0) {
            int prefix = parsePrefix(prefixText, 128, normalized);
            byte[] address = parseIpv6Address(addressText);
            applyIpv6Mask(address, prefix);
            return new IpNetwork(0, 0, address, prefix);
        }
        int prefix = parsePrefix(prefixText, 32, normalized);
        int address = parseAddress(addressText);
        int mask = prefix == 0 ? 0 : -1 << (32 - prefix);
        return new IpNetwork(address & mask, mask, null, 0);
    }

    public boolean contains(String ip) {
        try {
            return ip != null && ip.indexOf(':') >= 0
                    ? contains(parseIpv6Address(ip))
                    : contains(parseAddress(ip));
        } catch (IllegalArgumentException ignored) {
            return false;
        }
    }

    public boolean contains(int address) {
        return ipv6Network == null && (address & ipv4Mask) == ipv4Network;
    }

    public boolean contains(long unsignedAddress) {
        return contains((int) unsignedAddress);
    }

    public boolean contains(byte[] address) {
        if (ipv6Network == null || address == null || address.length != ipv6Network.length) {
            return false;
        }
        int fullBytes = ipv6Prefix >>> 3;
        for (int index = 0; index < fullBytes; index++) {
            if (address[index] != ipv6Network[index]) {
                return false;
            }
        }
        int remainingBits = ipv6Prefix & 7;
        if (remainingBits == 0) {
            return true;
        }
        int mask = 0xFF << (8 - remainingBits);
        return (address[fullBytes] & mask) == (ipv6Network[fullBytes] & mask);
    }

    @Override
    public boolean equals(Object object) {
        if (this == object) {
            return true;
        }
        if (!(object instanceof IpNetwork other)) {
            return false;
        }
        return ipv4Network == other.ipv4Network
                && ipv4Mask == other.ipv4Mask
                && ipv6Prefix == other.ipv6Prefix
                && Arrays.equals(ipv6Network, other.ipv6Network);
    }

    @Override
    public int hashCode() {
        int result = Integer.hashCode(ipv4Network);
        result = 31 * result + Integer.hashCode(ipv4Mask);
        result = 31 * result + Arrays.hashCode(ipv6Network);
        return 31 * result + Integer.hashCode(ipv6Prefix);
    }

    /** 无正则、无数组分配的 IPv4 解析，供决策热路径每请求只解析一次。 */
    public static int parseAddress(String value) {
        if (value == null || value.isEmpty()) {
            throw new IllegalArgumentException("IPv4 地址为空");
        }
        int result = 0;
        int octet = 0;
        int octetDigits = 0;
        int octetCount = 0;
        for (int index = 0; index < value.length(); index++) {
            char character = value.charAt(index);
            if (character == '.') {
                if (octetDigits == 0 || octetCount >= 3) {
                    throw invalidIpv4(value);
                }
                result = (result << 8) | octet;
                octet = 0;
                octetDigits = 0;
                octetCount++;
                continue;
            }
            if (character < '0' || character > '9' || octetDigits >= 3) {
                throw invalidIpv4(value);
            }
            octet = octet * 10 + character - '0';
            if (octet > 255) {
                throw invalidIpv4(value);
            }
            octetDigits++;
        }
        if (octetCount != 3 || octetDigits == 0) {
            throw invalidIpv4(value);
        }
        return (result << 8) | octet;
    }

    public static byte[] parseIpv6Address(String value) {
        if (value == null || value.indexOf(':') < 0 || value.indexOf('%') >= 0) {
            throw new IllegalArgumentException("IPv6 地址非法: " + value);
        }
        try {
            InetAddress address = InetAddress.getByName(value);
            if (!(address instanceof Inet6Address)) {
                throw new IllegalArgumentException("IPv6 地址非法: " + value);
            }
            return address.getAddress();
        } catch (UnknownHostException exception) {
            throw new IllegalArgumentException("IPv6 地址非法: " + value, exception);
        }
    }

    private static int parsePrefix(String text, int max, String source) {
        if (text == null) {
            return max;
        }
        try {
            int prefix = Integer.parseInt(text);
            if (prefix < 0 || prefix > max) {
                throw new IllegalArgumentException("CIDR 前缀非法: " + source);
            }
            return prefix;
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("CIDR 前缀非法: " + source, exception);
        }
    }

    private static void applyIpv6Mask(byte[] address, int prefix) {
        int fullBytes = prefix >>> 3;
        int remainingBits = prefix & 7;
        if (remainingBits != 0) {
            address[fullBytes] &= (byte) (0xFF << (8 - remainingBits));
            fullBytes++;
        }
        Arrays.fill(address, fullBytes, address.length, (byte) 0);
    }

    private static IllegalArgumentException invalidIpv4(String value) {
        return new IllegalArgumentException("IPv4 地址非法: " + value);
    }
}

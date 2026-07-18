package com.xy.lucky.core.utils;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AuthTokenKeysTest {

    @Test
    void blacklistKeyIsPrefixedLowercaseSha256() {
        String key = AuthTokenKeys.blacklistKey("some.jwt.token");
        assertTrue(key.startsWith("im:auth:token:blacklist:"), "前缀须为 auth 写入口径");
        String hash = key.substring("im:auth:token:blacklist:".length());
        assertEquals(64, hash.length());
        assertTrue(hash.matches("[0-9a-f]{64}"), "须为 64 位小写十六进制");
    }

    @Test
    void sha256HexMatchesStandardVector() {
        // 标准 SHA-256("abc")，锁定与 commons-codec DigestUtils.sha256Hex 完全一致——
        // 保证 auth(写) 与 gateway(读) 对同一 token 生成同一键。
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
                AuthTokenKeys.sha256Hex("abc"));
    }

    @Test
    void sameTokenYieldsSameKey() {
        assertEquals(AuthTokenKeys.blacklistKey("t"), AuthTokenKeys.blacklistKey("t"));
    }

    @Test
    void versionKeyIsPrefixedRawUserId() {
        // 版本键用 userId 原文（非哈希），须与 im-auth TokenVersionServiceImpl 写入口径逐字一致。
        assertEquals("im:auth:token:version:42", AuthTokenKeys.versionKey("42"));
    }

    @Test
    void versionKeyTrimsUserIdSoWriteAndReadMatch() {
        // 签发端对 userId 做过 trim；键构造再 trim 一次，保证 auth(写) 与 gateway(读) 生成同一键。
        assertEquals(AuthTokenKeys.versionKey("42"), AuthTokenKeys.versionKey("  42 "));
    }

    @Test
    void versionKeyToleratesNullUserId() {
        assertEquals("im:auth:token:version:", AuthTokenKeys.versionKey(null));
    }
}

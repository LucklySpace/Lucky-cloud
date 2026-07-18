package com.xy.lucky.core.utils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * 令牌相关 Redis 键的<b>单一真相</b>——由 im-auth（写入撤销）与 im-gateway（读取校验）共用。
 *
 * <p>历史上两侧各自硬编码键格式导致漂移：auth 写 {@code im:auth:token:blacklist:<sha256(token)>}，
 * gateway 读 {@code auth:token:blacklist:<原始token>}，前缀与是否哈希都不一致 → 网关黑名单校验
 * 命中一个永远为空的键空间，<b>登出/撤销在网关这个强制点根本不生效</b>（被撤销令牌仍通行至过期）。
 * 统一到此工具后由构造保证两侧键完全一致。
 *
 * <p>键里存 token 的 SHA-256 而非原文：避免把完整可用令牌写进 Redis keyspace（泄漏面），且定长省内存。
 */
public final class AuthTokenKeys {

    /** 访问/刷新令牌撤销黑名单键前缀。 */
    public static final String BLACKLIST_KEY_PREFIX = "im:auth:token:blacklist:";

    /** 用户全局令牌版本键前缀（版本递增 = 改密码/强制全端登出，踢出该用户全部设备）。 */
    public static final String VERSION_KEY_PREFIX = "im:auth:token:version:";

    private AuthTokenKeys() {
    }

    /** 令牌黑名单键：{@code im:auth:token:blacklist:<sha256hex(token)>}。 */
    public static String blacklistKey(String token) {
        return BLACKLIST_KEY_PREFIX + sha256Hex(token);
    }

    /**
     * 令牌版本键：{@code im:auth:token:version:<userId>}——由 im-auth（签发/递增写）与 im-gateway（校验读）共用。
     *
     * <p>与 {@link #blacklistKey} 不同，此处用 userId 原文而非哈希：userId 是数值用户标识、非机密，
     * 且需与 im-auth 的 {@code TokenVersionServiceImpl} 写入口径一致。userId 去除首尾空白，
     * 保证两侧生成完全相同的键，杜绝黑名单曾出现过的「各自硬编码前缀→键空间漂移→校验静默失效」。
     */
    public static String versionKey(String userId) {
        return VERSION_KEY_PREFIX + (userId == null ? "" : userId.trim());
    }

    /** 小写十六进制 SHA-256，与 commons-codec {@code DigestUtils.sha256Hex} 口径一致（免引额外依赖）。 */
    static String sha256Hex(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value == null ? new byte[0] : value.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(Character.forDigit((b >> 4) & 0xF, 16));
                sb.append(Character.forDigit(b & 0xF, 16));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}

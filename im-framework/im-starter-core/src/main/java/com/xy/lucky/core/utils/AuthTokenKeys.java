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

    // ==================== 令牌 meta 槽（刷新校验用；im-auth 内部读写，此前散在 service 本地字面量，收口于此） ====================

    /**
     * 旧存储：每（用户，设备槽）一个 String 键 {@code im:auth:token:meta:{uid}:{deviceSlot}}。
     */
    public static final String META_KEY_PREFIX = "im:auth:token:meta:";

    /**
     * 新存储：Hash 分桶键前缀 {@code im:auth:token:meta:bucket:{n}}（field = {uid}:{deviceSlot}）。
     */
    public static final String META_BUCKET_PREFIX = "im:auth:token:meta:bucket:";

    /**
     * meta 分桶数——与 {@code RouteKeys.BUCKET_COUNT} 同口径同理由：把「每（用户,设备槽）一个 key」压成
     * {@code META_BUCKET_COUNT} 个 Hash，省掉亿级键的顶层 dict + 独立 expires 结构开销。
     *
     * <p><b>一经上线有数据即不可更改</b>：改 N 会让既有全部 field 的桶归属重排（等价整表 miss），须走全量 drain
     * （停写 → 等 7 天 refresh TTL 排空 → 改 N → 放量）。
     */
    public static final int META_BUCKET_COUNT = 16384;

    /**
     * 设备槽归一：无 deviceId 时回退单一默认槽 {@code "-"}（与历史 {@code AuthTokenServiceImpl} 一致，保证旧键字节不变）。
     */
    private static String metaDeviceSlot(String deviceId) {
        return (deviceId != null && !deviceId.trim().isEmpty()) ? deviceId.trim() : "-";
    }

    /**
     * 旧 meta 键：{@code im:auth:token:meta:{uid}:{deviceSlot}}（灰度双写/回退用，与迁移前完全一致）。
     */
    public static String metaLegacyKey(String userId, String deviceId) {
        return META_KEY_PREFIX + userId + ":" + metaDeviceSlot(deviceId);
    }

    /**
     * 该 uid 所属 meta 桶键 {@code im:auth:token:meta:bucket:{bucket}}——同一用户的所有设备槽落<b>同一桶</b>（同 cluster slot、便于共置）。
     *
     * <p>桶下标用 {@link String#hashCode()}（JLS 规定恒定、跨 JVM 一致，与 {@code RouteKeys} 同口径）+ {@code floorMod} 保非负。
     * 计算收口在此一处，任何别处改用不同散列都会读错桶。
     */
    public static String metaBucketKey(String userId) {
        return META_BUCKET_PREFIX + Math.floorMod(userId.hashCode(), META_BUCKET_COUNT);
    }

    /**
     * 桶内字段 {@code {uid}:{deviceSlot}}——多用户共桶，field 必带 uid 防跨用户碰撞。
     */
    public static String metaBucketField(String userId, String deviceId) {
        return userId + ":" + metaDeviceSlot(deviceId);
    }
}

package com.xy.lucky.core.constants;

/**
 * 在线路由表键的<b>唯一计算真源</b>。
 *
 * <p>路由表从「每用户一个 String 键 {@code im:user:{uid}}」迁移到「Hash 分桶
 * {@code im:route:{bucket}}（field=uid）」以省掉亿级键的顶层 dict + 独立 expires 结构开销。
 * bucket = {@code floorMod(uid.hashCode(), BUCKET_COUNT)}。
 *
 * <p><b>为什么 bucket 计算必须收口在这一处、且用 {@link String#hashCode()}</b>：
 * 写方（im-connect）与读方（im-message / im-live / im-gateway / im-auth）都是 JVM，
 * {@code String.hashCode()} 由 JLS 规定（{@code s[0]*31^(n-1)+...}），跨 JVM 结果恒定一致，
 * 因此各服务对同一 uid 必然落到同一 bucket。任何一处用了不同的散列/取模，就会读错桶 → 路由 miss。
 *
 * <p><b>{@link #BUCKET_COUNT} 一经上线有数据就不可更改</b>：改 N 会让既有全部 field 的 bucket 归属重排，
 * 等价于整表路由大面积 miss。确需变更须走全量 drain（停写→等 TTL 排空→改 N→放量）。
 */
public final class RouteKeys {

    private RouteKeys() {
    }

    /** 新路由表 Hash 键前缀。 */
    public static final String ROUTE_BUCKET_PREFIX = "im:route:";

    /**
     * 分桶数。取 2 的幂便于阅读，非必须。
     * <p>选值权衡：N 越大顶层键越多（{@code OnlineConnectionCountReporter} 的 HLEN 累加成本↑）、每桶字段越少；
     * N 越小每桶字段越多（HGET 仍 O(1)，但单桶体积大、rehash 抖动可感）。16384 在 1e8 用户下约 6k 字段/桶，
     * HGET/HMGET/HLEN 均廉价，且顶层键仅 16384 个。
     * <p><b>改这个值 = 全表 bucket 重排，切勿在有数据后修改（见类注释）。</b>
     */
    public static final int BUCKET_COUNT = 16384;

    /** 该 uid 所属 Hash 桶键 {@code im:route:{bucket}}。field 恒为 uid 本身。 */
    public static String bucketKey(String userId) {
        return ROUTE_BUCKET_PREFIX + bucketIndex(userId);
    }

    /** bucket 下标：{@code floorMod} 保证非负（{@code hashCode} 可能为负）。 */
    public static int bucketIndex(String userId) {
        return Math.floorMod(userId.hashCode(), BUCKET_COUNT);
    }

    /** 旧路由表 String 键 {@code im:user:{uid}}（灰度双读/回退用）。 */
    public static String legacyStringKey(String userId) {
        return IMConstant.USER_CACHE_PREFIX + userId;
    }
}

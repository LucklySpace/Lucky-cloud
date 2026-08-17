package com.xy.lucky.connect.redis;

import com.xy.lucky.core.constants.RouteKeys;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link RouteKeys} 的 bucket 计算回归：跨服务必须一致、非负、稳定、在界内。
 * bucket 计算收口在此一处，任何一处口径漂了就会读错桶 → 路由 miss。
 */
class RouteKeysTest {

    @Test
    void bucketIndexIsAlwaysNonNegativeAndWithinBound() {
        // 覆盖 hashCode 可能为负的输入（floorMod 必须给出非负下标）
        for (String uid : new String[]{"0", "1", "10001", "-1", "9223372036854775807",
                "aVeryLongSnowflakeLikeId999999999", "zzz", ""}) {
            int idx = RouteKeys.bucketIndex(uid);
            assertThat(idx).as("uid=%s", uid).isGreaterThanOrEqualTo(0).isLessThan(RouteKeys.BUCKET_COUNT);
        }
    }

    @Test
    void bucketIsDeterministicForSameUid() {
        assertThat(RouteKeys.bucketIndex("10001")).isEqualTo(RouteKeys.bucketIndex("10001"));
        assertThat(RouteKeys.bucketKey("10001")).isEqualTo(RouteKeys.bucketKey("10001"));
    }

    @Test
    void keyFormats() {
        String uid = "10001";
        int idx = RouteKeys.bucketIndex(uid);
        assertThat(RouteKeys.bucketKey(uid)).isEqualTo("im:route:" + idx);
        assertThat(RouteKeys.legacyStringKey(uid)).isEqualTo("im:user:" + uid);
    }

    @Test
    void matchesStringHashCodeContract() {
        // bucket 依赖 String.hashCode()（JLS 规定、跨 JVM 恒定），保证 connect/message/live/gateway/auth 结果一致
        String uid = "10001";
        assertThat(RouteKeys.bucketIndex(uid)).isEqualTo(Math.floorMod(uid.hashCode(), RouteKeys.BUCKET_COUNT));
    }
}

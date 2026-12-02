package com.xy.lucky.quartz.domain;

import com.xy.lucky.rpc.api.quartz.enums.RouteStrategy;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 路由策略枚举 ⇆ code 落库转换器:必须按稳定 code 存取(非 ORDINAL),否则枚举重排即错位;
 * 未知/缺省 code 回落轮询,避免脏数据导致读实体 NPE。
 */
class EnumCodeConvertersTest {

    private final EnumCodeConverters.RouteStrategyConverter converter = new EnumCodeConverters.RouteStrategyConverter();

    @Test
    void routeStrategyRoundTripsByCode() {
        for (RouteStrategy strategy : RouteStrategy.values()) {
            Integer code = converter.convertToDatabaseColumn(strategy);
            assertThat(code).isEqualTo(strategy.getCode());
            assertThat(converter.convertToEntityAttribute(code)).isEqualTo(strategy);
        }
    }

    @Test
    void handlesNullAndUnknownCode() {
        assertThat(converter.convertToDatabaseColumn(null)).isNull();
        assertThat(converter.convertToEntityAttribute(null)).isNull();
        // 未知 code 回落轮询(RouteStrategy.of 的兜底),不返回 null → 读实体不 NPE
        assertThat(converter.convertToEntityAttribute(999)).isEqualTo(RouteStrategy.ROUND_ROBIN);
    }

    @Test
    void phase2EnumsRoundTripAndAppendOnly() {
        // 新增值只追加(旧 code 不变):阻塞 0/1 保持,新增 2/3;路由 0..3 保持,新增 4
        assertThat(com.xy.lucky.rpc.api.quartz.enums.ConcurrencyStrategy.of(2))
                .isEqualTo(com.xy.lucky.rpc.api.quartz.enums.ConcurrencyStrategy.DISCARD_LATER);
        assertThat(com.xy.lucky.rpc.api.quartz.enums.ConcurrencyStrategy.of(3))
                .isEqualTo(com.xy.lucky.rpc.api.quartz.enums.ConcurrencyStrategy.COVER_EARLY);
        assertThat(RouteStrategy.of(4)).isEqualTo(RouteStrategy.SHARDING_BROADCAST);
        var misfire = new EnumCodeConverters.MisfireStrategyConverter();
        for (var v : com.xy.lucky.rpc.api.quartz.enums.MisfireStrategy.values()) {
            assertThat(misfire.convertToEntityAttribute(misfire.convertToDatabaseColumn(v))).isEqualTo(v);
        }
        var source = new EnumCodeConverters.TriggerSourceConverter();
        for (var v : com.xy.lucky.rpc.api.quartz.enums.TriggerSource.values()) {
            assertThat(source.convertToEntityAttribute(source.convertToDatabaseColumn(v))).isEqualTo(v);
        }
        // 未知 code 兜底(存量脏数据不炸)
        assertThat(com.xy.lucky.rpc.api.quartz.enums.MisfireStrategy.of(99))
                .isEqualTo(com.xy.lucky.rpc.api.quartz.enums.MisfireStrategy.FIRE_ONCE_NOW);
        assertThat(com.xy.lucky.rpc.api.quartz.enums.TriggerSource.of(99))
                .isEqualTo(com.xy.lucky.rpc.api.quartz.enums.TriggerSource.SCHEDULE);
    }
}

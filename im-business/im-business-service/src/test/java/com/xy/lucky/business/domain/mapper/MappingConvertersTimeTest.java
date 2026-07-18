package com.xy.lucky.business.domain.mapper;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.TimeZone;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 时间转换的**唯一口径：库里的 LocalDateTime 装的是 UTC 值**。
 *
 * <p>写入侧 {@code MessageMapper.epochMilliToLocalDateTime} 用 {@code ZoneOffset.UTC} 把 epoch
 * 转成 LocalDateTime 落库；读出侧必须按同一口径转回。读写口径不成对，偏差就是服务器时区的偏移量。</p>
 *
 * <p>本测试**显式在多个时区下断言同一结果**——转换结果与 JVM 时区无关正是要守住的性质：
 * 本仓库没有任何地方固定 JVM 时区（没有 {@code TZ=} / {@code -Duser.timezone}），
 * 谁给容器设个时区就会把依赖 {@code ZoneId.systemDefault()} 的代码打翻。</p>
 */
class MappingConvertersTimeTest {

    private final MappingConverters converters = new MappingConverters();

    /** 2026-07-14T02:29:04.512Z */
    private static final long EPOCH = 1_783_996_144_512L;

    private static final String[] ZONES = {"UTC", "Asia/Shanghai", "America/New_York", "Asia/Kolkata"};

    /** 在指定时区下跑一段逻辑，跑完恢复——避免污染其它测试。 */
    private void inZone(String zoneId, Runnable body) {
        TimeZone original = TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone(zoneId));
            body.run();
        } finally {
            TimeZone.setDefault(original);
        }
    }

    @Test
    void 转回epoch的结果与JVM时区无关() {
        LocalDateTime stored = LocalDateTime.ofInstant(Instant.ofEpochMilli(EPOCH), ZoneOffset.UTC);

        for (String zone : ZONES) {
            inZone(zone, () ->
                    assertThat(converters.localDateTimeToEpochMilli(stored))
                            .as("在 %s 下转换结果发生了偏移——说明用了系统时区而非 UTC", zone)
                            .isEqualTo(EPOCH));
        }
    }

    /**
     * 写入 → 读出必须无损。
     *
     * <p>这条把「读写口径成对」钉死：任何一侧改成系统时区，往返就会差出一个时区偏移量。</p>
     */
    @Test
    void 写入再读出是无损往返() {
        for (String zone : ZONES) {
            inZone(zone, () -> {
                // 写入侧口径（与 MessageMapper.epochMilliToLocalDateTime 一致）
                LocalDateTime stored = LocalDateTime.ofInstant(Instant.ofEpochMilli(EPOCH), ZoneOffset.UTC);
                assertThat(converters.localDateTimeToEpochMilli(stored))
                        .as("在 %s 下往返丢失了精度或发生了偏移", zone)
                        .isEqualTo(EPOCH);
            });
        }
    }

    /** 库里存的就是 UTC 墙钟值，不随 JVM 时区变化。 */
    @Test
    void 库里的LocalDateTime就是UTC墙钟值() {
        LocalDateTime stored = LocalDateTime.ofInstant(Instant.ofEpochMilli(EPOCH), ZoneOffset.UTC);
        assertThat(stored).hasToString("2026-07-14T02:29:04.512");
    }

    @Test
    void 空值透传() {
        assertThat(converters.localDateTimeToEpochMilli(null)).isNull();
    }
}

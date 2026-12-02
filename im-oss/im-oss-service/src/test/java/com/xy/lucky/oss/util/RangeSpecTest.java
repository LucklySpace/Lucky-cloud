package com.xy.lucky.oss.util;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * HTTP Range 头纯函数解析：闭区间归一化、后缀区间、越界截断与不可满足判定。
 */
class RangeSpecTest {

    @Test
    void noRangeHeaderReturnsNull() {
        assertThat(RangeSpec.parse(null, 100)).isNull();
        assertThat(RangeSpec.parse("  ", 100)).isNull();
        assertThat(RangeSpec.parse("items=0-1", 100)).isNull();
    }

    @Test
    void closedIntervalIsParsedAsIs() {
        RangeSpec spec = RangeSpec.parse("bytes=0-9", 100);
        assertThat(spec.start()).isZero();
        assertThat(spec.end()).isEqualTo(9);
        assertThat(spec.length()).isEqualTo(10);
    }

    @Test
    void openEndedIntervalRunsToLastByte() {
        RangeSpec spec = RangeSpec.parse("bytes=90-", 100);
        assertThat(spec).isEqualTo(new RangeSpec(90, 99));
    }

    @Test
    void endBeyondSizeIsTruncatedToLastByte() {
        assertThat(RangeSpec.parse("bytes=50-1000", 100)).isEqualTo(new RangeSpec(50, 99));
    }

    @Test
    void suffixRangeTakesLastNBytes() {
        assertThat(RangeSpec.parse("bytes=-10", 100)).isEqualTo(new RangeSpec(90, 99));
        // N 大于文件大小：取整个文件
        assertThat(RangeSpec.parse("bytes=-500", 100)).isEqualTo(new RangeSpec(0, 99));
    }

    @Test
    void unsatisfiableRangesThrow() {
        assertThatThrownBy(() -> RangeSpec.parse("bytes=100-200", 100)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> RangeSpec.parse("bytes=20-10", 100)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> RangeSpec.parse("bytes=-0", 100)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> RangeSpec.parse("bytes=-", 100)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> RangeSpec.parse("bytes=0-1,5-6", 100)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> RangeSpec.parse("bytes=a-b", 100)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> RangeSpec.parse("bytes=0-0", 0)).isInstanceOf(IllegalArgumentException.class);
    }
}
